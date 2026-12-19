package org.unitego.seedoflight.compat.jade;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.unitego.seedoflight.SeedOfLight;
import org.unitego.seedoflight.api.combat.CombatAttributes;
import org.unitego.seedoflight.api.combat.CombatResources;
import org.unitego.seedoflight.api.combat.DangerRating;
import org.unitego.seedoflight.api.combat.ResourceDamageEvent.Resource;
import snownee.jade.api.EntityAccessor;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;

import java.util.Arrays;
import java.util.List;

@WailaPlugin
public final class EntityInformation implements IWailaPlugin, IServerDataProvider<EntityAccessor> {
	static final Identifier UID = Identifier.parse("lobecorp:entity_information");
	static final String DATA = "lobecorp_entity_information";
	static final List<String> LEVELS = Arrays.stream(DangerRating.Grade.values()).map(Enum::name).toList();

	@Override public void register(IWailaCommonRegistration registration) {
		if (SeedOfLight.STANDALONE) registration.registerEntityDataProvider(this, Entity.class);
	}

	@Override public void registerClient(IWailaClientRegistration registration) {
		if (SeedOfLight.STANDALONE) registration.registerEntityComponent(EntityTooltip.INSTANCE, Entity.class);
	}

	@Override public Identifier getUid() { return UID; }

	@Override public void appendServerData(CompoundTag output, EntityAccessor accessor) {
		var entity = accessor.getEntity();
		var data = new CompoundTag();
		DangerRating.get(entity).ifPresent(level -> data.putInt("danger_level", level.ordinal()));
		if (entity instanceof LivingEntity living) {
			data.putDouble("PHYSICS", living.getAttributeValue(CombatAttributes.PHYSICAL));
			data.putDouble("SPIRIT", living.getAttributeValue(CombatAttributes.SPIRIT));
			data.putDouble("EROSION", living.getAttributeValue(CombatAttributes.EROSION));
			data.putDouble("THE_SOUL", living.getAttributeValue(CombatAttributes.SOUL));
			if (living.getAttribute(CombatAttributes.MAX_RATIONALITY) != null) {
				data.putFloat("rationality", CombatResources.balance(living, Resource.SPIRIT));
				data.putFloat("max_rationality", (float) living.getAttributeValue(CombatAttributes.MAX_RATIONALITY));
			}
			if (living.getAttribute(CombatAttributes.MAX_SOUL) != null) {
				data.putFloat("soul", CombatResources.balance(living, Resource.SOUL));
				data.putFloat("max_soul", (float) living.getAttributeValue(CombatAttributes.MAX_SOUL));
			}
		}
		if (!data.isEmpty()) output.put(DATA, data);
	}
}
