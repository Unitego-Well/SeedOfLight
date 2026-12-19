package org.unitego.seedoflight.network;

import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.unitego.seedoflight.SeedOfLight;
import org.unitego.seedoflight.api.text.TextParticleSnapshot;
import org.unitego.seedoflight.client.particle.text.TextParticleClient;

import java.util.List;
import java.util.UUID;

/// 全量包替换当前世界的实例集合，增量只更新或移除指定 ID。
public record TextParticleStatePayload(boolean full, List<TextParticleSnapshot> snapshots,
										   List<UUID> removed) implements CustomPacketPayload {
	public static final Type<TextParticleStatePayload> TYPE = new Type<>(SeedOfLight.id("text_particle_state"));
	public static final StreamCodec<RegistryFriendlyByteBuf, TextParticleStatePayload> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.BOOL, TextParticleStatePayload::full,
			TextParticleSnapshot.STREAM_CODEC.apply(ByteBufCodecs.list()), TextParticleStatePayload::snapshots,
			UUIDUtil.STREAM_CODEC.apply(ByteBufCodecs.list()), TextParticleStatePayload::removed,
			TextParticleStatePayload::new);

	public TextParticleStatePayload {
		snapshots = List.copyOf(snapshots);
		removed = List.copyOf(removed);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	public void handle(IPayloadContext context) {
		context.enqueueWork(() -> TextParticleClient.apply(full, snapshots, removed));
	}
}
