package org.unitego.seedoflight.events;

import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.RegisterEvent;
import org.unitego.seedoflight.SeedOfLight;
import org.unitego.seedoflight.api.combat.CombatResources;
import org.unitego.seedoflight.api.combat.PanicType;
import org.unitego.seedoflight.api.combat.ResourceBreaks;
import org.unitego.seedoflight.api.combat.ResourceDamageEvent.Resource;
import org.unitego.seedoflight.api.combat.SoulType;

@EventBusSubscriber(modid = SeedOfLight.ID)
public final class ResourceBreakTestTypes {
	public static final DeferredHolder<PanicType, PanicType> PANIC =
			DeferredHolder.create(ResourceBreaks.PANIC_TYPE, Identifier.parse("example:panic"));
	public static final DeferredHolder<SoulType, SoulType> SOUL =
			DeferredHolder.create(ResourceBreaks.SOUL_TYPE, Identifier.parse("example:soul"));

	@SubscribeEvent
	public static void register(RegisterEvent event) {
		if (!SeedOfLight.STANDALONE) return;
		event.register(ResourceBreaks.PANIC_TYPE, PANIC.getId(), Probe::new);
		event.register(ResourceBreaks.SOUL_TYPE, SOUL.getId(), () -> new SoulType(0.25, 2, 0.4));
	}

	private static final class Probe extends PanicType {
		private void record(LivingEntity entity, String event) {
			var data = entity.getPersistentData();
			data.putString("example:events", data.getStringOr("example:events", "") + event);
		}

		@Override public void onDepleted(LivingEntity entity) {
			record(entity, ResourceBreaks.snapshot(entity).panicBroken() ? "depleted " : "stale ");
		}

		@Override public void onRecovered(LivingEntity entity) {
			record(entity, ResourceBreaks.snapshot(entity).panicBroken() ? "stale " : "recovered ");
		}

		@Override public void onRationalityChanged(LivingEntity entity) {
			record(entity, "changed ");
		}

		@Override public void tick(LivingEntity entity) {
			record(entity, "tick ");
		}

		@Override public boolean preventsCombat(LivingEntity entity) {
			return CombatResources.balance(entity, Resource.SPIRIT) < 0;
		}

		@Override public float outgoingMultiplier(LivingEntity entity) {
			return 1.5F;
		}
	}
}
