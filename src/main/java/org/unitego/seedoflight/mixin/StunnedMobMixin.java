package org.unitego.seedoflight.mixin;

import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.unitego.seedoflight.api.control.Stun;

@Mixin(Mob.class)
abstract class StunnedMobMixin {
	// Skip AI decisions while retaining travel physics and the mob's own persistent NoAI setting.
	@Inject(method = "serverAiStep", at = @At("HEAD"), cancellable = true)
	private void seedOfLight$pauseStunnedAi(CallbackInfo callback) {
		var mob = (Mob) (Object) this;
		if (!Stun.preventsActions(mob)) return;
		mob.setJumping(false);
		mob.setXxa(0);
		mob.setYya(0);
		mob.setZza(0);
		callback.cancel();
	}
}
