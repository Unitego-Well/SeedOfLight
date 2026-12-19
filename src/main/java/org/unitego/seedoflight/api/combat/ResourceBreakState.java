package org.unitego.seedoflight.api.combat;

import net.minecraft.core.Holder;

import java.util.Optional;

/// 缺少提供者时保留未绑定的类型引用，读取注册项前检查 Holder.isBound()。
public record ResourceBreakState(Optional<Holder<PanicType>> panicType, Optional<Holder<SoulType>> soulType,
                                 boolean panicBroken, boolean soulBroken, double soulHealthPenaltyRatio) {
	public static final ResourceBreakState EMPTY = new ResourceBreakState(Optional.empty(), Optional.empty(), false, false, 0);

	public ResourceBreakState {
		soulHealthPenaltyRatio = Double.isFinite(soulHealthPenaltyRatio) ? Math.clamp(soulHealthPenaltyRatio, 0, 1) : 0;
	}
}
