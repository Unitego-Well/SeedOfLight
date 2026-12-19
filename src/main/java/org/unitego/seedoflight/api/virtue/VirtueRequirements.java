package org.unitego.seedoflight.api.virtue;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForgeMod;
import org.unitego.seedoflight.api.combat.CombatAttributes;
import org.unitego.seedoflight.api.combat.EquipmentComponents;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/// 各规则之间为且关系；评级与原始属性值在数据中显式区分。
public record VirtueRequirements(List<Rule> rules) {
	public static final VirtueRequirements NONE = new VirtueRequirements(List.of());
	public static final Codec<VirtueRequirements> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Rule.CODEC.listOf().optionalFieldOf("rules", List.of()).forGetter(VirtueRequirements::rules)
	).apply(instance, VirtueRequirements::new));
	public VirtueRequirements {
		rules = List.copyOf(rules);
	}

	public static Builder builder() {
		return new Builder();
	}

	public VirtueRequirements forStack(ItemStack stack) {
		var data = stack.get(EquipmentComponents.REQUIREMENTS.get());
		return data == null ? this : CODEC.parse(NbtOps.INSTANCE, data.copyTag()).result().orElse(this);
	}

	/// 仅迁移旧注册：零省略，1～6 转为最低评级，大于 6 转为最低原值。
	public static VirtueRequirements fromLegacy(int fortitude, int prudence, int temperance, int justice, int composite) {
		return builder()
				.legacy(Target.FORTITUDE, fortitude)
				.legacy(Target.PRUDENCE, prudence)
				.legacy(Target.TEMPERANCE, temperance)
				.legacy(Target.JUSTICE, justice)
				.legacy(Target.COMPOSITE, composite)
				.build();
	}

	private static double attributeValue(LivingEntity entity, Holder<Attribute> attribute) {
		return entity.getAttribute(attribute) == null ? 0 : entity.getAttributeValue(attribute);
	}

	private static int rating(LivingEntity entity, Target target) {
		if (target != Target.COMPOSITE) {
			return Virtues.rating(entity, target.virtue()).wireId();
		}

		return compositeRating(entity, false);
	}

	private static int compositeRating(LivingEntity entity, boolean legacy) {
		int total = 0;
		for (var virtue : VirtueType.values()) {
			var rating = legacy ? VirtueRating.of(legacyRatingValue(entity, virtue)) : Virtues.rating(entity, virtue);
			total += rating.wireId();
		}

		return total >= 16 ? 5 : Math.clamp(total / 3, 1, 4);
	}

	private static double legacyRatingValue(LivingEntity entity, VirtueType virtue) {
		return switch (virtue) {
			case FORTITUDE -> attributeValue(entity, Attributes.MAX_HEALTH);
			case PRUDENCE -> attributeValue(entity, CombatAttributes.MAX_RATIONALITY);
			case TEMPERANCE -> rawValue(entity, Target.TEMPERANCE);
			case JUSTICE -> attributeValue(entity, Attributes.MOVEMENT_SPEED)
					+ attributeValue(entity, Attributes.ATTACK_SPEED)
					+ attributeValue(entity, NeoForgeMod.SWIM_SPEED);
		};
	}

	/// 综合数值仍使用既有综合评级公式，不另引入综合属性或四德原值求和。
	private static double rawValue(LivingEntity entity, Target target) {
		return switch (target) {
			case FORTITUDE -> entity.getMaxHealth();
			case PRUDENCE -> attributeValue(entity, CombatAttributes.MAX_RATIONALITY);
			case TEMPERANCE -> attributeValue(entity, Attributes.BLOCK_BREAK_SPEED)
					+ attributeValue(entity, Attributes.ATTACK_KNOCKBACK);
			case JUSTICE -> attributeValue(entity, Attributes.ATTACK_SPEED)
					+ attributeValue(entity, Attributes.MOVEMENT_SPEED)
					+ attributeValue(entity, NeoForgeMod.SWIM_SPEED);
			case COMPOSITE -> compositeRating(entity, true);
		};
	}

	public boolean canUse(LivingEntity entity) {
		if (entity instanceof Player player && player.isCreative()) {
			return true;
		}
		for (var rule : rules) {
			if (!matches(entity, rule)) {
				return false;
			}
		}

		return true;
	}

	public void addToTooltip(Consumer<Component> tooltipAdder) {
		addToTooltip(tooltipAdder, null, false);
	}

	public void addToTooltip(Consumer<Component> tooltipAdder, Player player, boolean missingOnly) {
		if (rules.isEmpty()) {
			return;
		}
		var check = player != null && !player.isCreative();
		if (!missingOnly) {
			tooltipAdder.accept(Component.translatable("tooltip.lobecorp.equipment_requirements.title"));
		}
		for (var rule : rules) {
			var missing = check && !matches(player, rule);
			var target = Component.translatable(rule.target().translationKey());
			if (missingOnly) {
				if (missing) {
					var threshold = rule.scale() == Scale.RATING && rule.comparison() == Comparison.AT_LEAST
							? Component.literal(rule.displayValue(rule.values().getFirst())) : rule.description();
					tooltipAdder.accept(Component.translatable("tooltip.lobecorp.equipment_requirements.missing", target, threshold)
							.withStyle(ChatFormatting.RED));
				}
				continue;
			}
			var line = Component.translatable(
					"tooltip.lobecorp.equipment_requirements.entry",
					target,
					Component.translatable(rule.scale().translationKey()),
					rule.description());
			tooltipAdder.accept(missing ? line.withStyle(ChatFormatting.RED) : line);
		}
	}

	private static boolean matches(LivingEntity entity, Rule rule) {
		return rule.matches(switch (rule.scale()) {
			case RATING -> rating(entity, rule.target());
			case RAW_VALUE -> rawValue(entity, rule.target());
			case EFFECTIVE_VALUE -> Virtues.points(entity, rule.target().virtue());
		});
	}

	public enum Target implements StringRepresentable {
		FORTITUDE, PRUDENCE, TEMPERANCE, JUSTICE, COMPOSITE;

		public static final Codec<Target> CODEC = StringRepresentable.fromEnum(Target::values);

		@Override
		public String getSerializedName() {
			return name().toLowerCase(Locale.ROOT);
		}

		private VirtueType virtue() {
			return switch (this) {
				case FORTITUDE -> VirtueType.FORTITUDE;
				case PRUDENCE -> VirtueType.PRUDENCE;
				case TEMPERANCE -> VirtueType.TEMPERANCE;
				case JUSTICE -> VirtueType.JUSTICE;
				case COMPOSITE -> throw new IllegalArgumentException("综合评级由四德评级计算");
			};
		}

		private String translationKey() {
			return "tooltip.lobecorp.equipment_requirements." + getSerializedName();
		}
	}

	public enum Scale implements StringRepresentable {
		RATING, RAW_VALUE, EFFECTIVE_VALUE;

		public static final Codec<Scale> CODEC = StringRepresentable.fromEnum(Scale::values);

		@Override
		public String getSerializedName() {
			return name().toLowerCase(Locale.ROOT);
		}

		private String translationKey() {
			return "tooltip.lobecorp.equipment_requirements." + getSerializedName();
		}
	}

	public enum Comparison implements StringRepresentable {
		AT_LEAST, AT_MOST, BETWEEN, ONE_OF;

		public static final Codec<Comparison> CODEC = StringRepresentable.fromEnum(Comparison::values);

		@Override
		public String getSerializedName() {
			return name().toLowerCase(Locale.ROOT);
		}
	}

	public record Rule(Target target, Scale scale, Comparison comparison, List<Double> values) {
		public static final Codec<Rule> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				Target.CODEC.fieldOf("target").forGetter(Rule::target),
				Scale.CODEC.fieldOf("scale").forGetter(Rule::scale),
				Comparison.CODEC.fieldOf("comparison").forGetter(Rule::comparison),
				Codec.DOUBLE.listOf().fieldOf("values").forGetter(Rule::values)
		).apply(instance, Rule::new));

		public Rule {
			Objects.requireNonNull(target);
			Objects.requireNonNull(scale);
			Objects.requireNonNull(comparison);
			if (target == Target.COMPOSITE && scale == Scale.EFFECTIVE_VALUE) {
				throw new IllegalArgumentException("综合需求不支持有效值");
			}

			values = List.copyOf(values);
			if (values.isEmpty() || (comparison == Comparison.BETWEEN && values.size() != 2)
					|| ((comparison == Comparison.AT_LEAST || comparison == Comparison.AT_MOST) && values.size() != 1)) {
				throw new IllegalArgumentException("比较方式与需求值数量不匹配");
			}

			for (double value : values) {
				if (!Double.isFinite(value) || value < 0) {
					throw new IllegalArgumentException("需求值必须是有限非负数");
				}
				if (scale == Scale.RATING
						&& (value < VirtueRating.I.wireId() || value > VirtueRating.EX.wireId() || value != Math.rint(value))) {
					throw new IllegalArgumentException("需求评级必须为 1～6 的整数");
				}
			}

			if (comparison == Comparison.BETWEEN && values.getFirst() > values.getLast()) {
				throw new IllegalArgumentException("需求区间最小值不能大于最大值");
			}
		}

		public static Rule atLeast(Target target, Scale scale, double minimum) {
			return new Rule(target, scale, Comparison.AT_LEAST, List.of(minimum));
		}

		public static Rule atMost(Target target, Scale scale, double maximum) {
			return new Rule(target, scale, Comparison.AT_MOST, List.of(maximum));
		}

		public static Rule between(Target target, Scale scale, double minimum, double maximum) {
			return new Rule(target, scale, Comparison.BETWEEN, List.of(minimum, maximum));
		}

		public static Rule oneOf(Target target, Scale scale, double... values) {
			var alternatives = new ArrayList<Double>(values.length);
			for (double value : values) {
				alternatives.add(value);
			}

			return new Rule(target, scale, Comparison.ONE_OF, alternatives);
		}

		private String displayValue(double value) {
			if (scale == Scale.RATING) {
				return VirtueRating.byWireId((int) value).name();
			}

			return Double.toString(value);
		}

		public boolean matches(double actual) {
			if (!Double.isFinite(actual)) {
				return false;
			}

			return switch (comparison) {
				case AT_LEAST -> actual >= values.getFirst();
				case AT_MOST -> actual <= values.getFirst();
				case BETWEEN -> actual >= values.getFirst() && actual <= values.getLast();
				case ONE_OF -> values.stream().anyMatch(value -> actual == value);
			};
		}

		public Component description() {
			return switch (comparison) {
				case AT_LEAST ->
						Component.translatable("tooltip.lobecorp.equipment_requirements.at_least", displayValue(values.getFirst()));
				case AT_MOST ->
						Component.translatable("tooltip.lobecorp.equipment_requirements.at_most", displayValue(values.getFirst()));
				case BETWEEN -> Component.translatable("tooltip.lobecorp.equipment_requirements.between",
						displayValue(values.getFirst()), displayValue(values.getLast()));
				case ONE_OF -> Component.translatable("tooltip.lobecorp.equipment_requirements.one_of",
						values.stream().map(this::displayValue).collect(Collectors.joining(", ")));
			};
		}
	}

	public static class Builder {
		private final List<Rule> rules = new ArrayList<>();

		private Builder legacy(Target target, int value) {
			if (value < 0) {
				throw new IllegalArgumentException("旧需求值不能为负数");
			}
			if (value != 0) {
				rule(Rule.atLeast(target, value <= VirtueRating.EX.wireId() ? Scale.RATING : Scale.RAW_VALUE, value));
			}

			return this;
		}

		public Builder rule(Rule rule) {
			rules.add(Objects.requireNonNull(rule));
			return this;
		}

		public Builder atLeast(Target target, Scale scale, double minimum) {
			return rule(Rule.atLeast(target, scale, minimum));
		}

		public Builder atMost(Target target, Scale scale, double maximum) {
			return rule(Rule.atMost(target, scale, maximum));
		}

		public Builder between(Target target, Scale scale, double minimum, double maximum) {
			return rule(Rule.between(target, scale, minimum, maximum));
		}

		public Builder oneOf(Target target, Scale scale, double... values) {
			return rule(Rule.oneOf(target, scale, values));
		}

		public VirtueRequirements build() {
			return rules.isEmpty() ? NONE : new VirtueRequirements(rules);
		}
	}
}
