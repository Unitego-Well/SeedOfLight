package org.unitego.seedoflight.api.virtual;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

public record VirtualView(long id, Identifier type, Identifier dimension, long tick, long expires, Vec3 position, Vec3 velocity) {
	private static final long PREDICTION_TICKS = 5;
	private static final double EPSILON_SQUARED = 1.0e-12;

	static final StreamCodec<ByteBuf, VirtualView> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_LONG, VirtualView::id, Identifier.STREAM_CODEC, VirtualView::type,
			Identifier.STREAM_CODEC, VirtualView::dimension, ByteBufCodecs.VAR_LONG, VirtualView::tick,
			ByteBufCodecs.VAR_LONG, VirtualView::expires, Vec3.STREAM_CODEC, VirtualView::position,
			Vec3.STREAM_CODEC, VirtualView::velocity, VirtualView::new);

	public Vec3 sample(long now, float partial) {
		long limit = Math.clamp(expires - tick, 0L, PREDICTION_TICKS);
		return position.add(velocity.scale(Math.clamp(now - tick + (double) partial, 0, limit)));
	}

	boolean needsUpdate(VirtualView current) {
		return id != current.id || !type.equals(current.type) || expires != current.expires
				|| needsUpdate(current.dimension, current.tick, current.position, current.velocity);
	}

	boolean needsUpdate(Identifier world, long now, Vec3 current, Vec3 movement) {
		if (!dimension.equals(world) || now < tick || velocity.distanceToSqr(movement) > EPSILON_SQUARED) {
			return true;
		}

		long elapsed = now - tick;
		if (elapsed >= PREDICTION_TICKS) {
			return !position.equals(current) || movement.lengthSqr() > 0;
		}

		// 两次世界刻之间显式移位后，本刻速度仍可能与上次相同。
		return current.distanceToSqr(position.x + velocity.x * elapsed, position.y + velocity.y * elapsed,
				position.z + velocity.z * elapsed) > EPSILON_SQUARED;
	}
}
