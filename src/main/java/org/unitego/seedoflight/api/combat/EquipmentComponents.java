package org.unitego.seedoflight.api.combat;

import com.mojang.serialization.Codec;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.UUID;

public final class EquipmentComponents {
	private static final DeferredRegister<DataComponentType<?>> COMPONENTS = DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, "lobecorp");
	public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> REINFORCEMENT = register("ego_reinforcement", Codec.intRange(0, 3));
	public static final DeferredHolder<DataComponentType<?>, DataComponentType<UUID>> SOURCE = register("weapon_source_id", UUIDUtil.CODEC);
	public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> DANGER_LEVEL = register("danger_level", Codec.STRING);
	public static final DeferredHolder<DataComponentType<?>, DataComponentType<CustomData>> SKILLS = register("item_skills", CustomData.CODEC);
	public static final DeferredHolder<DataComponentType<?>, DataComponentType<CustomData>> CHANNELS = register("weapon_damage_types", CustomData.CODEC);
	public static final DeferredHolder<DataComponentType<?>, DataComponentType<CustomData>> REQUIREMENTS = register("virtue_requirements", CustomData.CODEC);
	public static final DeferredHolder<DataComponentType<?>, DataComponentType<CustomData>> PENDING = register("equipment_pending", CustomData.CODEC);
	public static final DeferredHolder<DataComponentType<?>, DataComponentType<CustomData>> WARP = register("warp_anchor", CustomData.CODEC);

	private EquipmentComponents() {}
	private static <Value> DeferredHolder<DataComponentType<?>, DataComponentType<Value>> register(String path, Codec<Value> codec) {
		return COMPONENTS.register(path, () -> DataComponentType.<Value>builder().persistent(codec)
				.networkSynchronized(ByteBufCodecs.fromCodecWithRegistries(codec)).build());
	}
	public static void init(IEventBus bus) { COMPONENTS.register(bus); }
}
