package org.unitego.seedoflight.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.unitego.seedoflight.SeedOfLight;
import org.unitego.seedoflight.api.control.EntityGrabUtil;

@Mixin(Entity.class)
abstract class EntityGrabMixin {
	@ModifyVariable(method = "move", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private Vec3 seedOfLight$restrictHeldMovement(Vec3 movement) {
		return SeedOfLight.STANDALONE ? EntityGrabUtil.restrictMovement((Entity) (Object) this, movement) : movement;
	}
}
