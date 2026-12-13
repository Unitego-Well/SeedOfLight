package org.unitego.seedoflight.api.virtual;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

public record VirtualView(long id, Identifier type, Identifier dimension, long tick, long expires, Vec3 position, Vec3 velocity) {
	static final StreamCodec<ByteBuf, VirtualView> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_LONG, VirtualView::id, Identifier.STREAM_CODEC, VirtualView::type,
			Identifier.STREAM_CODEC, VirtualView::dimension, ByteBufCodecs.VAR_LONG, VirtualView::tick,
			ByteBufCodecs.VAR_LONG, VirtualView::expires, Vec3.STREAM_CODEC, VirtualView::position,
			Vec3.STREAM_CODEC, VirtualView::velocity, VirtualView::new);

	public Vec3 sample(long now, float partial) {
		return position.add(velocity.scale(Math.clamp(now - tick + (double) partial, 0, Math.min(5L, Math.max(0L, expires - tick)))));
	}

	boolean needsUpdate(Identifier world, long now, Vec3 current, Vec3 movement) {
		return !dimension.equals(world) || now < tick || velocity.distanceToSqr(movement) > 1.0e-12
				|| now - tick >= 5 && (!position.equals(current) || movement.lengthSqr() > 0);
	}
}
