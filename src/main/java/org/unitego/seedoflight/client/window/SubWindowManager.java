package org.unitego.seedoflight.client.window;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.event.GameShuttingDownEvent;
import org.unitego.seedoflight.SeedOfLight;
import org.unitego.seedoflight.api.client.window.SubWindow;
import org.unitego.seedoflight.api.client.window.SubWindowLayer;
import org.unitego.seedoflight.api.client.window.SubWindowOptions;
import org.unitego.seedoflight.api.client.window.SubWindowRenderContext.Frame;
import org.unitego.seedoflight.api.client.window.SubWindowRenderer;
import org.unitego.seedoflight.api.client.window.WindowRect;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@EventBusSubscriber(modid = SeedOfLight.ID, value = Dist.CLIENT)
public final class SubWindowManager {
	private static final List<ManagedWindow> WINDOWS = new ArrayList<>();
	private static final SharedOverlay OVERLAY = new SharedOverlay();
	private static final Comparator<ManagedWindow> LAYER_ORDER = Comparator.comparingInt(window -> window.order);
	private static long frameNumber;
	private static long mainHandle;
	private static boolean stopping;
	private static boolean sortNeeded;

	private SubWindowManager() {}

	public static SubWindow open(SubWindowOptions options, SubWindowRenderer renderer) {
		var content = new TextureLayer(renderer);
		content.owner = layer(0, options, content);
		return content.owner;
	}

	public static SubWindow layer(int order, SubWindowOptions options, SubWindowLayer renderer) {
		RenderSystem.assertOnRenderThread();
		if (stopping) throw new IllegalStateException("Client is stopping");
		var window = new ManagedWindow(order, options, renderer);
		sortNeeded |= !WINDOWS.isEmpty() && WINDOWS.getLast().order > order;
		WINDOWS.add(window);
		return window;
	}

	@SubscribeEvent
	public static void render(RenderFrameEvent.Post event) {
		if (WINDOWS.isEmpty()) return;
		boolean visible = false;
		for (var layer : WINDOWS) {
			if (layer.isVisible()) {
				visible = true;
				break;
			}
		}
		if (!visible) {
			WINDOWS.removeIf(layer -> layer.mode() == SubWindow.Mode.CLOSED);
			if (WINDOWS.isEmpty()) OVERLAY.close();
			else OVERLAY.park(System.nanoTime());
			return;
		}
		var client = Minecraft.getInstance();
		mainHandle = client.getWindow().handle();
		var layout = WindowSynchronizer.snapshot(client);
		var frame = new Frame(++frameNumber, System.nanoTime(),
				client.getDeltaTracker().getGameTimeDeltaPartialTick(false), layout.guiScale());
		render(layout, frame, client.getMainRenderTarget());
	}

	static void render(WindowLayout layout, Frame frame, RenderTarget main) {
		if (sortNeeded) {
			WINDOWS.sort(LAYER_ORDER);
			sortNeeded = false;
		}
		var game = layout.game();
		var overflow = WindowRect.EMPTY;
		boolean dirty = false;
		boolean follow = true;
		boolean nativeAllowed = OVERLAY.available(frame.timeNanos()) && layout.allowsOverflow();
		int count = WINDOWS.size();
		for (int index = 0; index < count; index++) {
			var layer = WINDOWS.get(index);
			try {
				var region = layer.prepare(layout, frame, game, nativeAllowed);
				layer.draw(main, game, false);
				if (!region.empty() && layer.isVisible()) {
					overflow = overflow.union(region);
					follow &= layer.options().space() == SubWindowOptions.Space.GUI;
				}
			} catch (RuntimeException failure) {
				layer.close();
				LogUtils.getLogger().error("Closed failed window layer {}", layer.options(), failure);
			}
			dirty |= layer.takeDirty();
		}
		if (!OVERLAY.present(layout, frame.timeNanos(), overflow, dirty, follow, WINDOWS, count)) {
			WINDOWS.forEach(ManagedWindow::fallback);
		}
		WINDOWS.removeIf(window -> window.mode() == SubWindow.Mode.CLOSED);
		if (WINDOWS.isEmpty()) OVERLAY.close();
	}

	public static void onMainWindowMove(long handle, int left, int top) {
		if (handle == mainHandle && mainHandle != 0) OVERLAY.follow(left, top);
	}

	@SubscribeEvent
	public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
		clear();
	}

	@SubscribeEvent
	public static void stop(GameShuttingDownEvent event) {
		stopping = true;
		clear();
	}

	static void clear() {
		mainHandle = 0;
		sortNeeded = false;
		WINDOWS.forEach(ManagedWindow::close);
		WINDOWS.clear();
		OVERLAY.close();
	}
}
