package org.unitego.seedoflight.api.horde;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

public record HordeWave(UUID id, Identifier dimension, BlockPos start, BlockPos via, BlockPos end,
                        int width, long started, long expires) {
	public static final StreamCodec<ByteBuf, HordeWave> CODEC = StreamCodec.composite(
			UUIDUtil.STREAM_CODEC, HordeWave::id, Identifier.STREAM_CODEC, HordeWave::dimension,
			BlockPos.STREAM_CODEC, HordeWave::start, BlockPos.STREAM_CODEC, HordeWave::via, BlockPos.STREAM_CODEC, HordeWave::end,
			ByteBufCodecs.VAR_INT, HordeWave::width, ByteBufCodecs.VAR_LONG, HordeWave::started,
			ByteBufCodecs.VAR_LONG, HordeWave::expires, HordeWave::new);

	public HordeWave {
		start = start.immutable();
		via = via.immutable();
		end = end.immutable();
		if (width < 1 || width > 512 || started >= expires || start.equals(via)
				|| start.distSqr(via) > 4096 || via.distSqr(end) > 4096) {
			throw new IllegalArgumentException("Invalid horde wave");
		}
	}

	public boolean visible(Identifier world, Vec3 observer, long now) {
		if (!dimension.equals(world) || now < started || now >= expires) return false;
		double range = 96 + width * 0.5;
		return distanceToSqr(observer) <= range * range;
	}

	public double distanceToSqr(Vec3 observer) {
		var bend = Vec3.atCenterOf(via);
		double first = HordeSamplingUtil.segmentDistanceSqr(observer, Vec3.atCenterOf(start), bend);
		return via.equals(end) ? first : Math.min(first, HordeSamplingUtil.segmentDistanceSqr(observer, bend, Vec3.atCenterOf(end)));
	}

	public int columns() { return Math.max(1, (int) (width / 1.8)); }

	public int rows() {
		double length = Math.sqrt(start.distSqr(via)) + Math.sqrt(via.distSqr(end));
		return Math.max(1, (int) Math.ceil(length / 1.8));
	}
}
