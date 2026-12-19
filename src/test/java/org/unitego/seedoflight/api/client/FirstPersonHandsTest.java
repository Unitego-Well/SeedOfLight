package org.unitego.seedoflight.api.client;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ChargedProjectiles;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.mockito.MockMakers;
import org.unitego.seedoflight.api.animation.PlayerClips.Frame;
import org.unitego.seedoflight.api.animation.pose.LcSkeletalPose;
import org.unitego.seedoflight.api.client.FirstPersonHands.MapGrip;
import org.unitego.seedoflight.api.client.FirstPersonHands.Pass;
import org.unitego.seedoflight.api.transform.LcTransform;

import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;
import static net.minecraft.world.entity.HumanoidArm.LEFT;
import static net.minecraft.world.entity.HumanoidArm.RIGHT;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class FirstPersonHandsTest {
	private final ServerPlayer player = mock(ServerPlayer.class, withSettings().mockMaker(MockMakers.INLINE));
	private final Frame left = new Frame(LEFT, LcSkeletalPose.empty(), LcTransform.identity());

	private static ItemStack stack(Item item) {
		return new ItemStack(Holder.direct(item, DataComponentMap.EMPTY));
	}

	@Test void backAloneSubmitsOnceWithoutTakingEitherHand() {
		when(player.getMainHandItem()).thenReturn(ItemStack.EMPTY);
		assertNull(Pass.select(player, MAIN_HAND, RIGHT, null, false));
		assertEquals(new Pass(null, false, true), Pass.select(player, MAIN_HAND, RIGHT, null, true));
		assertNull(Pass.select(player, OFF_HAND, RIGHT, null, true));
	}

	@Test void bothPhysicalArmsFollowTheSamePoseEvenWhenTheSourceIsOffhand() {
		when(player.getMainHandItem()).thenReturn(stack(Items.IRON_SWORD));
		assertEquals(new Pass(RIGHT, false, true), Pass.select(player, MAIN_HAND, RIGHT, left, true));
		assertEquals(new Pass(LEFT, false, false), Pass.select(player, OFF_HAND, RIGHT, left, true));
		assertEquals(new Pass(LEFT, false, true), Pass.select(player, MAIN_HAND, LEFT, left, true));
		assertEquals(new Pass(RIGHT, false, false), Pass.select(player, OFF_HAND, LEFT, left, true));
	}

	@Test void bowAndChargedCrossbowUseTheOnlyDeliveredHandForTheBack() {
		var crossbow = stack(Items.CROSSBOW);
		crossbow.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.of(new ItemStackTemplate(Items.ARROW)));
		when(player.getMainHandItem()).thenReturn(crossbow);
		assertEquals(new Pass(LEFT, true, true), Pass.select(player, MAIN_HAND, LEFT, left, true));
		assertNull(Pass.select(player, OFF_HAND, LEFT, left, true));
		when(player.isUsingItem()).thenReturn(true);
		when(player.getUseItem()).thenReturn(stack(Items.BOW));
		when(player.getUsedItemHand()).thenReturn(OFF_HAND);
		assertNull(Pass.select(player, MAIN_HAND, LEFT, left, true));
		assertEquals(new Pass(null, false, true), Pass.select(player, OFF_HAND, LEFT, null, true));
		assertEquals(new Pass(RIGHT, true, true), Pass.select(player, OFF_HAND, LEFT, left, true));
	}

	@Test void scopingAndSpectatingSkipThePassButInvisibilityKeepsHeldItems() {
		when(player.getMainHandItem()).thenReturn(stack(Items.FILLED_MAP));
		when(player.isInvisible()).thenReturn(true);
		assertTrue(Pass.enabled(player));
		assertNull(Pass.select(player, MAIN_HAND, LEFT, null, true));
		assertEquals(new Pass(LEFT, false, false), Pass.select(player, MAIN_HAND, LEFT, left, true));
		when(player.isScoping()).thenReturn(true);
		assertFalse(Pass.enabled(player));
		when(player.isScoping()).thenReturn(false);
		when(player.isSpectator()).thenReturn(true);
		assertFalse(Pass.enabled(player));
	}

	@Test void mapPixelsFollowTheMirroredPalmAndOrdinaryItemsStayOnTheItemLayer() {
		assertNull(MapGrip.forItem(ItemStack.EMPTY, LEFT));
		assertNull(MapGrip.forItem(stack(Items.MAP), RIGHT));
		var map = stack(Items.FILLED_MAP);
		var leftGrip = MapGrip.forItem(map, LEFT);
		var rightGrip = MapGrip.forItem(map, RIGHT);
		var leftCenter = leftGrip.transformPosition(new Vector3f(64, 64, 0));
		var rightCenter = rightGrip.transformPosition(new Vector3f(64, 64, 0));
		assertTrue(leftCenter.equals(new Vector3f(1 / 16F, -10 / 16F, -2 / 16F), 1e-6F));
		assertTrue(rightCenter.equals(new Vector3f(-1 / 16F, -10 / 16F, -2 / 16F), 1e-6F));
		assertEquals(0.38F, rightGrip.transformDirection(new Vector3f(128, 0, 0)).length(), 1e-6F);
	}
}
