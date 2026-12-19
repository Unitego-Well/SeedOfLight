package org.unitego.seedoflight.client.hud;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.GuiLayer;
import net.neoforged.neoforge.client.gui.GuiLayerManager.NamedLayer;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.joml.Matrix3x2fStack;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockMakers;
import org.unitego.seedoflight.api.combat.CombatAttachments;
import org.unitego.seedoflight.api.combat.CombatAttachments.Balances;
import org.unitego.seedoflight.api.combat.CombatAttributes;
import org.unitego.seedoflight.api.combat.CombatShields;
import org.unitego.seedoflight.api.containment.WorkRisk.Channel;
import org.unitego.seedoflight.client.hud.PlayerHudConfig.Health;
import org.unitego.seedoflight.client.hud.PlayerHudConfig.Style;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PlayerStatusHudTest {
	private static final PlayerHudConfig BOTTOM = new PlayerHudConfig(Health.DEFAULT, Style.DEFAULT, Style.DEFAULT);
	private static final PlayerHudConfig PANEL = new PlayerHudConfig(Health.NEW, Style.NEW, Style.NEW);
	private final LocalPlayer player = mock(LocalPlayer.class, withSettings().mockMaker(MockMakers.INLINE));
	private final PlayerStatusHud hud = new PlayerStatusHud();
	private final CompoundTag shields = new CompoundTag();

	@BeforeEach void setup() {
		var attribute = mock(AttributeInstance.class, withSettings().mockMaker(MockMakers.INLINE));
		when(player.getAttribute(CombatAttributes.MAX_RATIONALITY)).thenReturn(attribute);
		when(player.getAttribute(CombatAttributes.MAX_SOUL)).thenReturn(attribute);
		when(player.getAttributeValue(CombatAttributes.MAX_RATIONALITY)).thenReturn(20D);
		when(player.getAttributeValue(CombatAttributes.MAX_SOUL)).thenReturn(20D);
		when(player.getHealth()).thenReturn(16F);
		when(player.getMaxHealth()).thenReturn(20F);
		when(player.getAbsorptionAmount()).thenReturn(4F);
		when(player.getPersistentData()).thenReturn(new CompoundTag());
		when(player.getExistingDataOrNull(CombatAttachments.SHIELDS)).thenReturn(shields);
		balances(-10, 5);
	}

	private void balances(float mind, float soul) {
		when(player.getExistingDataOrNull(CombatAttachments.RESOURCES)).thenReturn(new Balances(mind, soul, 20, 20));
	}

	private void shield(Channel channel, float amount, float maximum) {
		var pool = new CompoundTag();
		pool.putFloat("amount", amount);
		pool.putFloat("maximum", maximum);
		shields.put(channel == Channel.THE_SOUL ? "soul" : channel.getSerializedName(), pool);
		when(player.hasEffect(CombatShields.effect(channel))).thenReturn(true);
	}

	@Test void registersBothRootsAndWrapsOnlyHealthAndArmor() {
		GuiLayer original = (graphics, delta) -> {};
		var layers = new ArrayList<>(List.of(new NamedLayer(VanillaGuiLayers.CAMERA_OVERLAYS, original),
				new NamedLayer(VanillaGuiLayers.PLAYER_HEALTH, original), new NamedLayer(VanillaGuiLayers.ARMOR_LEVEL, original)));
		hud.register(new RegisterGuiLayersEvent(layers));
		assertEquals(List.of(VanillaGuiLayers.CAMERA_OVERLAYS, Identifier.parse("lobecorp:event_hud"),
				VanillaGuiLayers.PLAYER_HEALTH, Identifier.parse("lobecorp:player_status_hud"), VanillaGuiLayers.ARMOR_LEVEL),
				layers.stream().map(NamedLayer::name).toList());
		assertSame(original, layers.getFirst().layer());
		assertNotSame(original, layers.get(2).layer());
		assertSame(hud, layers.get(3).layer());
		assertNotSame(original, layers.getLast().layer());
	}

	@Test void defaultsPreserveHeartsAndPlaceSignedMindAboveVanillaWithAvatarOnly() {
		var config = PlayerHudConfig.current();
		assertEquals(new PlayerHudConfig(Health.VANILLA, Style.DEFAULT, Style.DEFAULT), config);
		assertTrue(PlayerStatusHud.vanillaHearts(player, config));
		assertFalse(PlayerStatusHud.vanillaHearts(player, BOTTOM));
		assertFalse(PlayerStatusHud.vanillaHearts(player, PANEL));
		assertTrue(PlayerStatusHud.vanillaHearts(null, PANEL));
		hud.prepare(player, config, 321, 240, 1);
		assertFalse(hud.health.isVisible());
		assertTrue(hud.rationality.isVisible());
		assertEquals(55, hud.rationality.getX());
		assertEquals(189, hud.rationality.getY());
		assertEquals(12, hud.positionBars(player, config, 321, 240));
		assertEquals("-10/20", hud.rationality.valueText().getString());
		assertEquals(0.25F, hud.rationality.gauge.getFill());
		hud.panel.prepare(player, config, 1, false);
		hud.panel.layout();
		assertEquals(8, hud.panel.getX());
		assertEquals(8, hud.panel.getY());
		assertEquals(50, hud.panel.getWidth());
		assertEquals(50, hud.panel.getHeight());
		assertEquals(13.2F, hud.panel.avatar.getX(), 0.001F);
		assertEquals(23.6F, hud.panel.avatar.getWidth());
		assertEquals(38.9F, hud.panel.avatar.cutoff(8 + hud.panel.avatar.getY()), 0.001F);
	}

	@Test void normalPanelRenderClipsBothSkinLayersAtSameHeightAndDrawsSoulShield() {
		var graphics = mock(GuiGraphicsExtractor.class);
		when(graphics.pose()).thenReturn(new Matrix3x2fStack(8));
		when(player.getSkin()).thenReturn(DefaultPlayerSkin.getDefaultSkin());
		shield(Channel.THE_SOUL, 5, 80);
		hud.panel.prepare(player, BOTTOM, 1, false);
		hud.panel.render(graphics);
		verify(graphics).enableScissor(22, 22, 44, 39);
		verify(graphics).enableScissor(22, 39, 44, 44);
		verify(graphics).enableScissor(21, 21, 45, 39);
		verify(graphics).enableScissor(21, 39, 45, 45);
		verify(graphics, times(4)).disableScissor();
		verify(graphics).fillGradient(0, 0, 1, 1, 0x20A6DFFF, 0x20A6DFFF);
	}

	@Test void survivalStackReservesOnlyVisibleBarsAndUsesGrantedCapacity() {
		shield(Channel.PHYSICS, 3, 10);
		shield(Channel.SPIRIT, 7, 12);
		shield(Channel.EROSION, 4, 20);
		shield(Channel.THE_SOUL, 5, 80);
		hud.prepare(player, BOTTOM, 321, 240, 1);
		assertEquals(75, hud.positionBars(player, BOTTOM, 321, 240));
		var bars = hud.getChildren().stream().map(BottomStatusBar.class::cast).toList();
		assertEquals(List.of(201F, 188F, 175F, 162F, 149F, 136F), bars.stream().map(StatusBar::getY).toList());
		assertEquals(List.of("16+4.00/20", "-10/20", "3/10", "7/12", "4/20", "5/80"),
				bars.stream().map(bar -> bar.valueText().getString()).toList());
		assertEquals(0.8F, hud.health.gauge.getFill());
		assertEquals(0.0625F, bars.getLast().gauge.getFill());
		assertEquals(12, hud.positionBars(player, PANEL, 321, 240));
		assertEquals(List.of(bars.getLast()), bars.stream().filter(StatusBar::isVisible).toList());
		assertEquals(199, bars.getLast().getY());
		assertEquals(32, PlayerStatusPanelHud.soulShieldAlpha(player));
		when(player.hasEffect(CombatShields.effect(Channel.THE_SOUL))).thenReturn(false);
		assertEquals(1, hud.positionBars(player, PANEL, 321, 240));
		assertEquals(0, PlayerStatusPanelHud.soulShieldAlpha(player));
	}

	@Test void panelCombinesOnlyMatchingShieldsAndReflowsWhenHealthReturnsToVanilla() {
		shield(Channel.PHYSICS, 2, 20);
		shield(Channel.EROSION, 3, 10);
		shield(Channel.SPIRIT, 6, 10);
		var panel = hud.panel;
		panel.prepare(player, PANEL, 1, false);
		panel.layout();
		assertEquals("16+4+5 / 20", panel.health.valueText().getString());
		assertEquals("-10+6 / 20", panel.rationality.valueText().getString());
		assertEquals(82.5F, panel.health.getWidth());
		assertEquals(132.5F, panel.getWidth());
		assertEquals(50, panel.health.getX());
		assertEquals(8, panel.health.getY());
		assertEquals(25, panel.rationality.getY());
		var mixed = new PlayerHudConfig(Health.VANILLA, Style.NEW, Style.NEW);
		panel.prepare(player, mixed, 1, false);
		panel.layout();
		assertFalse(panel.health.isVisible());
		assertEquals(8, panel.rationality.getY());
		assertEquals(98, panel.getWidth());
		assertEquals(25, hud.positionBars(player, mixed, 321, 240));
		assertTrue(hud.getChildren().get(2).isVisible());
		assertFalse(hud.getChildren().get(3).isVisible());
		assertTrue(hud.getChildren().get(4).isVisible());
	}

	@Test void creativeKeepsMindAndPanelWhileSpectatorHiddenGuiAndMissingSessionHideBoth() {
		var level = mock(ClientLevel.class, withSettings().mockMaker(MockMakers.INLINE));
		assertFalse(hud.visible(false));
		hud.synchronizeSession(level, player);
		assertTrue(hud.visible(false));
		assertFalse(hud.visible(true));
		shield(Channel.PHYSICS, 3, 10);
		when(player.isCreative()).thenReturn(true);
		assertTrue(hud.visible(false));
		assertTrue(PlayerStatusHud.vanillaHearts(player, BOTTOM));
		assertEquals(0, hud.positionBars(player, BOTTOM, 321, 240));
		assertFalse(hud.health.isVisible());
		assertFalse(hud.getChildren().get(2).isVisible());
		assertTrue(hud.rationality.isVisible());
		assertEquals(204, hud.rationality.getY());
		hud.panel.prepare(player, PANEL, 1, false);
		assertTrue(hud.panel.health.isVisible());
		assertTrue(hud.panel.rationality.isVisible());
		when(player.isCreative()).thenReturn(false);
		when(player.isSpectator()).thenReturn(true);
		assertFalse(hud.visible(false));
		assertTrue(PlayerStatusHud.vanillaHearts(player, PANEL));
		when(player.isSpectator()).thenReturn(false);
		hud.synchronizeSession(null, player);
		assertFalse(hud.visible(false));
		hud.synchronizeSession(level, null);
		assertFalse(hud.visible(false));
	}

	@Test void bothStylesMapNegativeToPositiveLimitsAndSoulUsesItsOwnScale() {
		for (int mind : List.of(-20, -10, 0, 10, 20)) {
			balances(mind, 0);
			hud.prepare(player, BOTTOM, 320, 240, 1);
			hud.panel.prepare(player, PANEL, 1, false);
			float fill = (mind + 20) / 40F;
			assertEquals(fill, hud.rationality.gauge.getFill());
			assertEquals(fill, hud.panel.rationality.gauge.getFill());
			assertEquals(mind + " / 20", hud.panel.rationality.valueText().getString());
			assertEquals(23.6F, hud.panel.avatar.cutoff(0));
		}
		balances(12, 20);
		hud.panel.prepare(player, PANEL, 1, false);
		assertEquals(0, hud.panel.avatar.cutoff(0));
		when(player.getAttributeValue(CombatAttributes.MAX_SOUL)).thenReturn(0D);
		shield(Channel.THE_SOUL, 20, 20);
		hud.panel.prepare(player, PANEL, 1, false);
		assertEquals(23.6F, hud.panel.avatar.cutoff(0));
		assertEquals(0, PlayerStatusPanelHud.soulShieldAlpha(player));
	}

	@Test void shiftIsMomentaryAndChangesHoldThenFadeUntilSessionReset() {
		var level = mock(ClientLevel.class, withSettings().mockMaker(MockMakers.INLINE));
		hud.synchronizeSession(level, player);
		var bar = hud.panel.rationality;
		hud.panel.prepare(player, PANEL, 1, true);
		assertEquals(1, bar.numberAlpha(true));
		assertEquals(0, bar.numberAlpha(false));
		balances(0, 5);
		hud.panel.prepare(player, PANEL, 1, false);
		assertEquals(1, bar.numberAlpha(false));
		assertEquals(0, hud.panel.health.numberAlpha(false));
		hud.panel.prepare(player, PANEL, 40, false);
		assertEquals(1, bar.numberAlpha(false));
		hud.panel.prepare(player, PANEL, 2.5F, false);
		assertEquals(0.5F, bar.numberAlpha(false));
		hud.panel.prepare(player, PANEL, 0, false);
		assertEquals(0.5F, bar.numberAlpha(false));
		hud.synchronizeSession(level, player);
		assertEquals(0.5F, bar.numberAlpha(false));
		hud.synchronizeSession(null, null);
		assertEquals(0, bar.numberAlpha(false));
		assertEquals(0, bar.gauge.getFill());
	}
}
