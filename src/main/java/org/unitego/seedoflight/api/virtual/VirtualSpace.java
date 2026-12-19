package org.unitego.seedoflight.api.virtual;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.unitego.seedoflight.SeedOfLight;
import org.unitego.seedoflight.api.transform.LcTransform;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

public final class VirtualSpace implements AutoCloseable {
	private static final DeferredRegister<AttachmentType<?>> TYPES = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, SeedOfLight.ID);
	private static final DeferredHolder<AttachmentType<?>, AttachmentType<VirtualSpace>> SPACE = TYPES.register("virtual_space",
			() -> AttachmentType.builder(VirtualSpace::new).build());
	private static final int VIEW_LIMIT = 256;
	private static final DeferredHolder<AttachmentType<?>, AttachmentType<List<VirtualView>>> VIEWS = TYPES.register("virtual_views",
			() -> AttachmentType.<List<VirtualView>>builder(() -> List.of()).sync((holder, player) -> holder == player,
					VirtualView.CODEC.apply(ByteBufCodecs.list(VIEW_LIMIT)).map(List::copyOf, List::copyOf)).build());
	private final Long2ObjectLinkedOpenHashMap<Node> active = new Long2ObjectLinkedOpenHashMap<>();
	private final Long2ObjectLinkedOpenHashMap<Node> visible = new Long2ObjectLinkedOpenHashMap<>();
	private boolean published;
	private final ArrayList<Node> schedule = new ArrayList<>();
	private long sequence;
	private boolean closed;
	private boolean ticking;

	VirtualSpace() {}

	public static void init(IEventBus bus) {
		TYPES.register(bus);
		NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent event) -> {
			if (!event.getEntity().level().isClientSide()) event.getEntity().removeData(VIEWS);
		});
		NeoForge.EVENT_BUS.addListener((LevelTickEvent.Post event) -> {
			if (event.getLevel() instanceof ServerLevel level) {
				var space = level.getExistingDataOrNull(SPACE);
				if (space != null) {
					space.tick();
					space.publish(level);
				}
			}
		});
		NeoForge.EVENT_BUS.addListener((LevelEvent.Unload event) -> {
			if (event.getLevel() instanceof ServerLevel level) {
				var space = level.getExistingDataOrNull(SPACE);
				if (space != null) space.close();
			}
		});
	}

	public static VirtualSpace of(ServerLevel level) {
		if (!level.getServer().isSameThread()) throw new IllegalStateException("Virtual objects require the server thread");
		return level.getData(SPACE);
	}

	public static BooleanSupplier whilePresent(ServerLevel level, Entity host) {
		return () -> host.level() == level && !host.isRemoved() && level.getEntity(host.getUUID()) == host;
	}

	public static BooleanSupplier whileLoaded(ServerLevel level, BlockPos position) {
		var anchor = position.immutable();
		return () -> level.isLoaded(anchor);
	}

	public Node spawn(LcTransform transform, int ticks, BooleanSupplier available, Predicate<Node> update) {
		return add(null, transform, ticks, available, update);
	}

	private Node add(Node parent, LcTransform local, int ticks, BooleanSupplier available, Predicate<Node> update) {
		if (closed || parent != null && parent.removed) throw new IllegalStateException("Virtual host closed");
		if (ticks <= 0) throw new IllegalArgumentException("Expected positive lifetime");
		var node = new Node(++sequence, parent, local, ticks, available, update);
		active.put(node.id, node);
		schedule.addLast(node);
		if (parent != null) parent.children.add(node);
		return node;
	}

	public Node find(long id) { return active.get(id); }
	public int size() { return active.size(); }

	public static List<VirtualView> views(Player player) {
		var current = player.getExistingDataOrNull(VIEWS);
		return current == null ? List.of() : current;
	}

	private void publish(ServerLevel level) {
		if (!published && visible.isEmpty()) return;
		var dimension = level.dimension().identifier();
		long now = level.getGameTime();

		// 当刻快照可以共享，校正的起点取各玩家上次下发的视图。
		for (var node : visible.values()) {
			node.view = null;
		}

		for (var player : level.players()) {
			var previous = views(player);
			var next = new ArrayList<VirtualView>();
			for (var node : visible.values()) {
				var point = node.world.position();
				if (player.distanceToSqr(point) > node.rangeSquared) continue;
				var chunk = ChunkPos.containing(BlockPos.containing(point));
				if (!player.getChunkTrackingView().contains(chunk.x(), chunk.z(), false)) continue;

				next.add(node.snapshot(dimension, now));
				if (next.size() == VIEW_LIMIT) break;
			}

			if (!needsSync(previous, next)) {
				continue;
			}

			if (next.isEmpty()) player.removeData(VIEWS);
			else player.setData(VIEWS, List.copyOf(next));
		}
		published = !visible.isEmpty();
	}

	private static boolean needsSync(List<VirtualView> previous, List<VirtualView> next) {
		if (previous.size() != next.size()) {
			return true;
		}

		for (int index = 0; index < next.size(); index++) {
			if (previous.get(index).needsUpdate(next.get(index))) {
				return true;
			}
		}

		return false;
	}

	void tick() {
		if (closed || schedule.isEmpty()) return;
		if (ticking) throw new IllegalStateException("Recursive virtual tick");
		ticking = true;
		try {
			int limit = schedule.size();
			for (int index = 0; index < limit && !closed; index++) {
				var node = schedule.get(index);
				if (node.removed) continue;
				try {
					if (!node.available.getAsBoolean() || node.removed) {
						node.close();
						continue;
					}
					node.previous = node.world;
					if (node.parent != null && node.parent.world != node.parentPose) node.refreshPose();
					node.age++;
					if (!node.update.test(node) || node.age >= node.lifetime) node.close();
				} catch (RuntimeException | Error failure) {
					node.close();
					throw failure;
				}
			}
		} finally {
			if (schedule.size() != active.size()) schedule.removeIf(Node::removed);
			ticking = false;
		}
	}

	@Override public void close() {
		closed = true;
		for (var node : active.values()) {
			node.removed = true;
			node.children.clear();
		}
		active.clear();
		visible.clear();
		schedule.clear();
	}

	public final class Node implements AutoCloseable {
		private final long id;
		private final Node parent;
		private final List<Node> children = new ArrayList<>();
		private final int lifetime;
		private final BooleanSupplier available;
		private final Predicate<Node> update;
		private LcTransform local;
		private LcTransform parentPose;
		private LcTransform previous;
		private LcTransform world;
		private int age;
		private boolean removed;
		private Identifier type;
		private double rangeSquared;
		private VirtualView view;

		private Node(long id, Node parent, LcTransform local, int lifetime, BooleanSupplier available, Predicate<Node> update) {
			this.id = id;
			this.parent = parent;
			this.lifetime = lifetime;
			this.available = Objects.requireNonNull(available);
			this.update = Objects.requireNonNull(update);
			setLocal(local);
			previous = world;
		}

		public long id() { return id; }
		public int age() { return age; }
		public boolean removed() { return removed; }
		public LcTransform world() { return world; }
		public LcTransform previous() { return previous; }

		public Node track(Identifier type, int range) {
			if (removed) throw new IllegalStateException("Virtual object removed");
			if (range < 1 || range > 512) throw new IllegalArgumentException("Invalid tracking range");
			this.type = Objects.requireNonNull(type);
			rangeSquared = range * range;
			visible.put(id, this);
			return this;
		}

		private VirtualView snapshot(Identifier dimension, long now) {
			if (view == null) {
				var position = world.position();
				var velocity = position.equals(previous.position()) ? Vec3.ZERO : position.subtract(previous.position());
				view = new VirtualView(id, type, dimension, now, now + lifetime - age, position, velocity);
			}

			return view;
		}

		public Node attach(LcTransform offset, int ticks, Predicate<Node> update) {
			return add(this, offset, ticks, () -> true, update);
		}

		public void setLocal(LcTransform value) {
			if (removed) throw new IllegalStateException("Virtual object removed");
			local = Objects.requireNonNull(value);
			refreshPose();
		}

		private void refreshPose() {
			parentPose = parent == null ? null : parent.world;
			world = parentPose == null ? local : parentPose.compose(local);
		}

		public void moveTo(Vec3 position) {
			setLocal(new LcTransform(position, local.rotation(), local.scale()));
		}

		@Override public void close() {
			if (removed) return;
			if (parent != null) parent.children.remove(this);
			removed = true;
			active.remove(id);
			visible.remove(id);
			if (children.isEmpty()) return;
			var descendants = new ArrayDeque<>(children);
			children.clear();
			while (!descendants.isEmpty()) {
				var child = descendants.removeFirst();
				child.removed = true;
				active.remove(child.id);
				visible.remove(child.id);
				descendants.addAll(child.children);
				child.children.clear();
			}
		}
	}
}
