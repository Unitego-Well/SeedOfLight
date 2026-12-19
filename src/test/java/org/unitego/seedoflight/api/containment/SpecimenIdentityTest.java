package org.unitego.seedoflight.api.containment;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import org.junit.jupiter.api.Test;
import org.mockito.MockMakers;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SpecimenIdentityTest {
	@Test void ordinaryTypesIgnoreUnrelatedDefinitionDataAndNeverUseTheRegistryDefault() {
		assertTrue(SpecimenIdentity.resolve(null).isEmpty());
		var subject = mock(LivingEntity.class, withSettings().mockMaker(MockMakers.INLINE));
		var data = new CompoundTag();
		data.putString("definition", "example:other");
		when(subject.getPersistentData()).thenReturn(data);
		doReturn(EntityType.COW).when(subject).getType();
		assertEquals(Optional.of(Identifier.parse("minecraft:cow")), SpecimenIdentity.resolve(subject));
		assertFalse(SpecimenIdentity.matches(subject, null));
		var unknown = mock(EntityType.class, withSettings().mockMaker(MockMakers.INLINE));
		doReturn(unknown).when(subject).getType();
		assertTrue(SpecimenIdentity.resolve(subject).isEmpty());
	}

	@Test void aSharedTypeWithoutABindingDoesNotBecomeItsOwnSpecies() {
		var subject = mock(LivingEntity.class, withSettings().extraInterfaces(SpecimenIdentity.class));
		var shared = (SpecimenIdentity) subject;
		doReturn(EntityType.PIG).when(subject).getType();
		var id = Identifier.parse("example:orchid");
		when(shared.definitionId()).thenReturn(Optional.of(id));
		assertTrue(SpecimenIdentity.matches(subject, id));
		assertFalse(SpecimenIdentity.matches(subject, Identifier.parse("minecraft:pig")));
		when(shared.definitionId()).thenReturn(Optional.empty());
		assertTrue(SpecimenIdentity.resolve(subject).isEmpty());
		assertFalse(SpecimenIdentity.matches(subject, id));
	}
}
