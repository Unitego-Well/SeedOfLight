package org.unitego.seedoflight.api.text;

import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/// 服务端持有的文本展示实例；修改通过 setter 同步，逐字与关键帧求值留在客户端。
public class TextParticleInstance {
	/// 默认每刻显露一个字符，可通过显示规则修改。
	public static final int DEFAULT_CHARACTER_INTERVAL_TICKS = 1;
	private final ServerLevel level;
	private final UUID id = UUID.randomUUID();
	private final Map<Integer, TextGlyphAnimation> characterAnimations = new HashMap<>();
	private Component text;
	private Vec3 position;
	private Vec3 rotation = Vec3.ZERO;
	private float size;
	private TextRevealMode revealMode = TextRevealMode.DIRECT;
	private int characterIntervalTicks = DEFAULT_CHARACTER_INTERVAL_TICKS;
	private TextGlyphAnimation animation = TextGlyphAnimation.NONE;
	private int outlineColor = 0xff181820;
	private boolean faceCameraPerGlyph;
	private boolean uprightAlongBaseline;
	private int entranceTicks;
	private long revision;
	private long startedTick;
	private boolean removed;

	/// 创建尚未加入世界管理器的实例；字号是单行字符高度对应的世界格数。
	public TextParticleInstance(ServerLevel level, Vec3 position, Component text, float size) {
		this.level = Objects.requireNonNull(level);
		this.position = requireFinite(position);
		this.text = copyText(text);
		this.size = requireSize(size);
		this.startedTick = level.getGameTime();
	}

	private static Vec3 requireFinite(Vec3 vector) {
		return vector != null && vector.isFinite() ? vector : Vec3.ZERO;
	}

	private static float requireSize(float size) {
		return Float.isFinite(size) && size > 0.0F ? size : 1.0F;
	}

	public ServerLevel level() {
		return level;
	}

	public UUID id() {
		return id;
	}

	public boolean isRemoved() {
		return removed;
	}

	/// 返回独立组件树，避免外部原地修改绕过同步。
	public Component text() {
		return copyText(text);
	}

	public Vec3 position() {
		return position;
	}

	public Vec3 rotation() {
		return rotation;
	}

	public float size() {
		return size;
	}

	/// 复制完整组件树；文字或样式变化时重新开始逐字显示。
	public void setText(Component text) {
		if (removed) {
			return;
		}
		var copied = copyText(text);
		if (this.text.equals(copied)) {
			return;
		}

		this.text = copied;
		changed(true);
	}

	public void setPosition(Vec3 position) {
		if (removed || position == null || !position.isFinite()) {
			return;
		}
		this.position = position;
		changed(false);
	}

	/// 整段文字的 Euler XYZ 旋转，单位为度。
	public void setRotation(Vec3 rotation) {
		if (removed || rotation == null || !rotation.isFinite()) {
			return;
		}
		this.rotation = rotation;
		changed(false);
	}

	public void setSize(float size) {
		if (removed || !Float.isFinite(size) || size <= 0) {
			return;
		}
		this.size = size;
		changed(false);
	}

	/// 显示方式或逐字间隔变化时重新开始，字位始终按完整文本排版。
	public void setReveal(TextRevealMode mode, int characterIntervalTicks) {
		if (removed || mode == null || characterIntervalTicks < 1) {
			return;
		}

		this.revealMode = mode;
		this.characterIntervalTicks = characterIntervalTicks;
		changed(true);
	}

	/// 所有未单独覆盖的字符共用此动画，各自从显露时开始求值。
	public void setAnimation(TextGlyphAnimation animation) {
		if (removed || animation == null) {
			return;
		}
		this.animation = animation;
		changed(false);
	}

	/// 索引按本地翻译后的排版字符计数，空格计入，换行不计入。
	public void setCharacterAnimation(int index, TextGlyphAnimation animation) {
		if (removed || index < 0 || animation == null) {
			return;
		}

		characterAnimations.put(index, animation);
		changed(false);
	}

	public void clearCharacterAnimation(int index) {
		if (removed) {
			return;
		}
		if (characterAnimations.remove(index) != null) {
			changed(false);
		}
	}

	/// ARGB 描边颜色；零关闭描边，启用时使用原版一像素轮廓。
	public void setOutlineColor(int outlineColor) {
		if (removed) {
			return;
		}
		this.outlineColor = outlineColor;
		changed(false);
	}

	public void restart() {
		if (removed) {
			return;
		}
		changed(true);
	}

	public void setGlyphPresentation(boolean faceCameraPerGlyph, int entranceTicks) {
		setGlyphPresentation(faceCameraPerGlyph, entranceTicks, false);
	}

	public void setGlyphPresentation(boolean faceCameraPerGlyph, int entranceTicks, boolean uprightAlongBaseline) {
		if (removed || entranceTicks < 0 || this.faceCameraPerGlyph == faceCameraPerGlyph && this.entranceTicks == entranceTicks && this.uprightAlongBaseline == uprightAlongBaseline) return;
		this.faceCameraPerGlyph = faceCameraPerGlyph;
		this.uprightAlongBaseline = uprightAlongBaseline;
		this.entranceTicks = entranceTicks;
		changed(false);
	}

	/// 立即通知客户端移除；实例不能再次加入。
	public void remove() {
		if (removed) {
			return;
		}

		removed = true;
		TextParticles.remove(this);
	}

	/// 快照组件与实例内的可变组件树隔离，调用者不能通过快照修改实例。
	public TextParticleSnapshot snapshot() {
		return new TextParticleSnapshot(id, revision, startedTick, copyText(text), position, rotation, size,
				revealMode, characterIntervalTicks, animation, characterAnimations, outlineColor, faceCameraPerGlyph, entranceTicks, uprightAlongBaseline);
	}

	private void changed(boolean restart) {
		revision++;
		if (restart) {
			startedTick = level.getGameTime();
		}

		TextParticles.update(this);
	}

	private Component copyText(Component component) {
		var ops = level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
		var encoded = ComponentSerialization.CODEC.encodeStart(ops, Objects.requireNonNullElse(component, Component.empty())).result();
		return encoded.flatMap(value -> ComponentSerialization.CODEC.parse(ops, value).result()).orElseGet(Component::empty);
	}
}

