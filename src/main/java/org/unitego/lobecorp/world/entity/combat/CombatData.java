package org.unitego.lobecorp.world.entity.combat;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jspecify.annotations.Nullable;
import org.unitego.seedoflight.api.combat.CombatRelations;

import java.util.*;

/// 阵营关系和群体成员独立保存，控制状态变化不隐式移除归属。
public class CombatData extends SavedData implements CombatRelations {
	public static final Codec<CombatData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.unboundedMap(Codec.STRING, Faction.CODEC).fieldOf("factions").forGetter(data -> data.factions),
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, Affiliation.CODEC).fieldOf("affiliations").forGetter(data -> data.affiliations)
	).apply(instance, CombatData::new));
	private static final SavedDataType<CombatData> TYPE =
			new SavedDataType<>(Identifier.fromNamespaceAndPath("lobecorp", "combat_relations"), CombatData::new, CODEC);
	private final Map<String, Faction> factions;
	private final Map<UUID, Affiliation> affiliations;

	public CombatData() {
		this(Map.of(), Map.of());
	}

	private CombatData(Map<String, Faction> factions, Map<UUID, Affiliation> affiliations) {
		this.factions = new HashMap<>(factions);
		this.affiliations = new HashMap<>(affiliations);
	}

	public static CombatData get(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(TYPE);
	}

	public @Nullable Faction faction(String name) {
		return factions.get(name);
	}

	@Override public Set<String> enemiesOf(String faction) {
		var entry = factions.get(faction);
		return entry == null ? Set.of() : entry.enemies();
	}

	public void putFaction(String name, Set<String> enemies) {
		var next = new Faction(enemies);
		if (!next.equals(factions.put(name, next))) {
			setDirty();
		}
	}

	public @Nullable Affiliation affiliation(UUID entity) {
		return affiliations.get(entity);
	}

	public void assign(UUID entity, String faction, String group) {
		if (!factions.containsKey(faction)) {
			return;
		}

		var next = new Affiliation(faction, group);
		if (!next.equals(affiliations.put(entity, next))) {
			setDirty();
		}
	}

	public void remove(UUID entity) {
		if (affiliations.remove(entity) != null) {
			setDirty();
		}
	}

	public boolean allied(UUID first, UUID second) {
		Affiliation left = affiliation(first);
		if (left == null) {
			return false;
		}

		Affiliation right = affiliation(second);
		return right != null && left.faction().equals(right.faction());
	}

	public boolean sameGroup(UUID first, UUID second) {
		Affiliation left = affiliation(first);
		if (left == null || left.group().isEmpty()) {
			return false;
		}

		Affiliation right = affiliation(second);
		return left.equals(right);
	}

	public boolean enemies(UUID first, UUID second) {
		Affiliation left = affiliation(first);
		Faction faction = left == null ? null : faction(left.faction());
		if (faction == null || faction.enemies().isEmpty()) {
			return false;
		}

		Affiliation right = affiliation(second);
		return right != null && faction.enemies().contains(right.faction());
	}

	public record Faction(Set<String> enemies) {
		public static final Codec<Faction> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				Codec.STRING.listOf().xmap(Set::copyOf, List::copyOf).fieldOf("enemies").forGetter(Faction::enemies)
		).apply(instance, Faction::new));

		public Faction {
			enemies = Set.copyOf(enemies);
		}
	}

	public record Affiliation(String faction, String group) {
		public static final Codec<Affiliation> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				Codec.STRING.fieldOf("faction").forGetter(Affiliation::faction),
				Codec.STRING.fieldOf("group").forGetter(Affiliation::group)
		).apply(instance, Affiliation::new));
	}
}
