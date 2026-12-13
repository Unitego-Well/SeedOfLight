package org.unitego.seedoflight.api.hitbox;

/// 判断框形状尺寸的类型化公共接口。
public interface IHitboxSize {
	/// @return 与当前尺寸匹配的固定形状类型
	HitboxShapeType type();
}
