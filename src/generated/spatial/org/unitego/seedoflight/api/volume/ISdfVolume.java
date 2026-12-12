package org.unitego.seedoflight.api.volume;

/// 有限切割体的局部空间表达式，长度单位为格。
///
/// 封闭的指令集合保证每种表达式都能编译到同一 CPU 与 GLSL 求值格式。
/// 编译后的负值表示切除区域；组合结果是距离估计，不保证处处为精确欧氏距离。
public sealed interface ISdfVolume permits SdfSphere, SdfBox, SdfCapsule, SdfCombination {
	public default ISdfVolume union(ISdfVolume other) {
		return new SdfCombination(this, SdfCombination.Operation.UNION, other);
	}

	public default ISdfVolume intersect(ISdfVolume other) {
		return new SdfCombination(this, SdfCombination.Operation.INTERSECTION, other);
	}

	/// 从当前切除区域中扣掉另一体积，顺序为当前体积减去 `other`。
	public default ISdfVolume subtract(ISdfVolume other) {
		return new SdfCombination(this, SdfCombination.Operation.SUBTRACT, other);
	}

	public default SdfProgram compile() {
		return SdfProgram.compile(this);
	}
}