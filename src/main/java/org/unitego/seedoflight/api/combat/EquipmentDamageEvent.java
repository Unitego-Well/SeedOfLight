package org.unitego.seedoflight.api.combat;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.NeoForge;

import java.util.Objects;

public final class EquipmentDamageEvent extends Event {
	private final LivingEntity wearer;
	private final ItemStack weapon;
	private final Identifier family;
	private float amount;

	private EquipmentDamageEvent(LivingEntity wearer, ItemStack weapon, Identifier family, float amount) {
		this.wearer = Objects.requireNonNull(wearer);
		this.weapon = Objects.requireNonNull(weapon);
		this.family = Objects.requireNonNull(family);
		setAmount(amount);
	}

	public static float apply(LivingEntity wearer, ItemStack weapon, float amount) {
		if (weapon.isEmpty()) return amount;
		var family = BuiltInRegistries.ITEM.getKey(weapon.getItem());
		return NeoForge.EVENT_BUS.post(new EquipmentDamageEvent(wearer, weapon, family, amount)).amount();
	}

	public LivingEntity wearer() { return wearer; }
	public ItemStack weapon() { return weapon; }
	public Identifier family() { return family; }
	public float amount() { return amount; }

	public void setAmount(float amount) {
		if (!Float.isFinite(amount) || amount < 0) throw new IllegalArgumentException("Invalid damage: " + amount);
		this.amount = amount;
	}
}
