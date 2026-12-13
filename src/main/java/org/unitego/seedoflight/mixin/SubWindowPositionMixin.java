package org.unitego.seedoflight.mixin;

import com.mojang.blaze3d.platform.Window;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.unitego.seedoflight.client.window.SubWindowManager;

@Mixin(Window.class)
abstract class SubWindowPositionMixin {
	@Inject(method = "onMove(JII)V", at = @At("RETURN"), require = 1)
	private void seedOfLight$followMainWindow(long handle, int left, int top, CallbackInfo callback) {
		SubWindowManager.onMainWindowMove(handle, left, top);
	}
}
