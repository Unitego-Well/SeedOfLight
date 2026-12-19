package org.unitego.seedoflight.events.client;

import com.geckolib.event.entity.CompileEntityRenderStateEvent;
import com.geckolib.event.replacedentity.CompileReplacedEntityRenderStateEvent;
import com.google.common.reflect.TypeToken;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.renderstate.RegisterRenderStateModifiersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.GameShuttingDownEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.unitego.seedoflight.SeedOfLight;
import org.unitego.seedoflight.api.client.pit.PitRendering;

@EventBusSubscriber(modid = SeedOfLight.ID, value = Dist.CLIENT)
public final class PitEvents {
	@SubscribeEvent
	public static void modifiers(RegisterRenderStateModifiersEvent event) {
		if (!PitRendering.enabled()) return;
		event.registerEntityModifier(new TypeToken<EntityRenderer<Entity, EntityRenderState>>() {}, PitRendering::extractEntity);
	}

	@SubscribeEvent
	public static void setup(FMLClientSetupEvent event) {
		if (PitRendering.enabled()) event.enqueueWork(PitEvents::register);
	}

	private static void register() {
		NeoForge.EVENT_BUS.addListener((ExtractLevelRenderStateEvent event) -> PitRendering.extract(event));
		NeoForge.EVENT_BUS.addListener((RenderLevelStageEvent.AfterTranslucentFeatures event) -> PitRendering.render());
		NeoForge.EVENT_BUS.addListener((RenderLevelStageEvent.AfterLevel event) -> PitRendering.render(event.getModelViewMatrix()));
		NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> {
			var game = Minecraft.getInstance();
			if (game.level != null && !game.isPaused()) PitRendering.tick(game.level);
		});
		NeoForge.EVENT_BUS.addListener((EntityLeaveLevelEvent event) -> {
			if (event.getLevel() instanceof ClientLevel) PitRendering.removeEntity(event.getEntity().getId());
		});
		NeoForge.EVENT_BUS.addListener((LevelEvent.Unload event) -> {
			if (event.getLevel() instanceof ClientLevel) PitRendering.clear();
		});
		NeoForge.EVENT_BUS.addListener((GameShuttingDownEvent event) -> PitRendering.close());
		if (ModList.get().isLoaded("geckolib")) Gecko.register();
	}

	private static final class Gecko {
		private static void register() {
			NeoForge.EVENT_BUS.addListener((CompileEntityRenderStateEvent<?, ?> event) ->
					PitRendering.extractEntity(event.getAnimatable(), event.getRenderState()));
			NeoForge.EVENT_BUS.addListener((CompileReplacedEntityRenderStateEvent<?, ?, ?> event) ->
					PitRendering.extractEntity(event.getReplacedEntity(), event.getRenderState()));
		}
	}
}
