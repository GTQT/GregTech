package gregtech.core.sound;

import gregtech.api.GregTechAPI;
import gregtech.api.sound.ISoundManager;

import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

class GTSoundEventsTest {

    @Test
    void registerPopulatesEveryStaticSoundEventWithUniqueNonBlankKeys() throws Exception {
        ISoundManager originalManager = GregTechAPI.soundManager;
        Map<Field, SoundEvent> savedFields = snapshotPublicSoundFields();
        try {
            List<String> registeredNames = new ArrayList<>();
            ISoundManager mockManager = Mockito.mock(ISoundManager.class);
            when(mockManager.registerSound(anyString())).thenAnswer(inv -> {
                String name = inv.getArgument(0);
                registeredNames.add(name);
                return new SoundEvent(new ResourceLocation("gregtech", name));
            });
            GregTechAPI.soundManager = mockManager;

            GTSoundEvents.register();

            assertEquals(savedFields.size(), registeredNames.size());
            assertEquals(registeredNames.size(), new HashSet<>(registeredNames).size());
            registeredNames.forEach(name -> assertFalse(name.isEmpty()));
            for (Field field : savedFields.keySet()) {
                assertNotNull(field.get(null), "Unpopulated sound field: " + field.getName());
            }
        } finally {
            GregTechAPI.soundManager = originalManager;
            restorePublicSoundFields(savedFields);
        }
    }

    private static void restorePublicSoundFields(Map<Field, SoundEvent> savedFields) throws IllegalAccessException {
        for (Map.Entry<Field, SoundEvent> entry : savedFields.entrySet()) {
            entry.getKey().set(null, entry.getValue());
        }
    }

    private static Map<Field, SoundEvent> snapshotPublicSoundFields() throws IllegalAccessException {
        Map<Field, SoundEvent> snapshot = new HashMap<>();
        for (Field field : GTSoundEvents.class.getDeclaredFields()) {
            if (Modifier.isPublic(field.getModifiers()) && Modifier.isStatic(field.getModifiers()) &&
                    field.getType() == SoundEvent.class) {
                snapshot.put(field, (SoundEvent) field.get(null));
            }
        }
        return snapshot;
    }
}
