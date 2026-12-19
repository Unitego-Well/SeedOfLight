package org.unitego.seedoflight.api.containment;

import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.NeoForge;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface FacilityService {
	enum SiteStatus { ACTIVE, PAUSED, LEFT, INVALID }

	@FunctionalInterface
	interface Site {
		SiteStatus validate(LivingEntity worker, UUID unit, long claimVersion);
	}

	record Assignment(UUID facility, UUID unit, long claimVersion, Identifier species, Identifier workType) {
		public Assignment {
			Objects.requireNonNull(facility);
			Objects.requireNonNull(unit);
			Objects.requireNonNull(species);
			Objects.requireNonNull(workType);
			if (claimVersion < 0) throw new IllegalArgumentException("Negative specimen claim version");
		}
	}

	record Progress(boolean active, long target, long pendingEnergy, long settledEnergy,
	                long researchPoints, Set<Identifier> unlockedStages) {
		public Progress {
			unlockedStages = Set.copyOf(unlockedStages);
		}
	}
	record WorkStatus(Assignment assignment, UUID worker, int positive, int negative, int total, boolean paused) {}

	static Optional<FacilityService> find(MinecraftServer server) {
		if (!server.isSameThread()) throw new IllegalStateException("Facility operations require the server thread");
		return Optional.ofNullable(NeoForge.EVENT_BUS.post(new Lookup(server)).service);
	}

	final class Lookup extends Event {
		private final MinecraftServer server;
		private FacilityService service;

		private Lookup(MinecraftServer server) { this.server = server; }

		public MinecraftServer server() { return server; }

		public void provide(FacilityService provider) {
			if (service != null) throw new IllegalStateException("Multiple facility providers");
			service = Objects.requireNonNull(provider);
		}
	}

	UUID create(ServerPlayer supervisor);
	default double deathAttributePenalty() { return 0; }
	boolean beginShift(ServerPlayer supervisor, UUID facility, long target);
	boolean settleShift(ServerPlayer supervisor, UUID facility);
	boolean terminateShift(ServerPlayer supervisor, UUID facility, long balancePenalty);
	boolean start(ServerPlayer supervisor, LivingEntity worker, Assignment assignment, Site site);
	boolean cancel(ServerPlayer supervisor, UUID facility, UUID unit);
	Optional<WorkStatus> status(ServerPlayer supervisor, UUID facility, UUID unit);
	Optional<Progress> progress(ServerPlayer supervisor, UUID facility, Identifier species);
	Optional<WorkProgram> program(Identifier species);
	default Optional<ToolProgram> tool(Identifier species) { return Optional.empty(); }
	boolean unlock(ServerPlayer supervisor, UUID facility, Identifier species, Identifier stage);
	Map<Identifier, ResearchBlueprint> available(ServerPlayer supervisor, UUID facility, Identifier species);
	boolean manufacture(ServerPlayer supervisor, UUID facility, Identifier id, ResearchBlueprint expected);
}
