package gregtech.api.pattern;

import gregtech.api.metatileentity.multiblock.MultiblockWorldData;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.StructureGuardTestSupport;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class StructureRegistriesAndCellOverridesTest {

    @Test
    void buildToolsRegisterUnregisterAndIsolateExceptions() {
        Predicate<ItemStack> boom = stack -> {
            throw new RuntimeException("boom");
        };
        Predicate<ItemStack> matcher = stack -> stack.getItem() == Items.APPLE;
        StructureBuildTools.register(boom);
        StructureBuildTools.register(matcher);
        StructureBuildTools.register(matcher);
        try {
            assertThrows(NullPointerException.class, () -> StructureBuildTools.register(null));
            assertFalse(StructureBuildTools.isRegistered(null));
            assertFalse(StructureBuildTools.isRegistered(ItemStack.EMPTY));
            assertTrue(StructureBuildTools.isRegistered(new ItemStack(Items.APPLE)));
            assertFalse(StructureBuildTools.isRegistered(new ItemStack(Items.IRON_INGOT)));
        } finally {
            assertTrue(StructureBuildTools.unregister(boom));
            assertTrue(StructureBuildTools.unregister(matcher));
            assertFalse(StructureBuildTools.unregister(matcher));
        }
    }

    @Test
    void encodeHandlersShortCircuitIsolateExceptionsAndHandleNullController() {
        StructureGuardTestSupport.TestWorld world = StructureGuardTestSupport.createWorld();
        StructureGuardTestSupport.TestController ctrl =
                StructureGuardTestSupport.placeTwoBlockController(world, BlockPos.ORIGIN);
        StructureGuardTestSupport.TestPlayer player = StructureGuardTestSupport.createPlayer(world, false, false, true);
        StructureEncodeHandlers.Handler throwing = Mockito.mock(StructureEncodeHandlers.Handler.class);
        StructureEncodeHandlers.Handler ok = Mockito.mock(StructureEncodeHandlers.Handler.class);
        StructureEncodeHandlers.Handler skipped = Mockito.mock(StructureEncodeHandlers.Handler.class);
        when(throwing.encode(any(), any(), any())).thenThrow(new RuntimeException("encode boom"));
        when(ok.encode(any(), any(), any())).thenReturn(true);
        assertFalse(StructureEncodeHandlers.hasHandler());
        StructureEncodeHandlers.register(throwing);
        StructureEncodeHandlers.register(ok);
        StructureEncodeHandlers.register(skipped);
        try {
            assertThrows(NullPointerException.class, () -> StructureEncodeHandlers.register(null));
            assertThrows(NullPointerException.class, () -> StructureEncodeHandlers.unregister(null));
            assertTrue(StructureEncodeHandlers.hasHandler() && StructureEncodeHandlers.encode(player, ctrl, Collections.emptyList()));
            verify(skipped, never()).encode(any(), any(), any());
            assertTrue(StructureEncodeHandlers.unregister(ok) && !StructureEncodeHandlers.unregister(ok));
            assertFalse(StructureEncodeHandlers.encode(player, null, Collections.emptyList()));
        } finally {
            StructureEncodeHandlers.unregister(throwing);
            StructureEncodeHandlers.unregister(ok);
            StructureEncodeHandlers.unregister(skipped);
            MultiblockWorldData.remove(world);
        }
    }

    @Test
    void itemSourceRegistryIsolatesExceptionsAndTracksLinkedSources() {
        StructureGuardTestSupport.TestWorld world = StructureGuardTestSupport.createWorld();
        StructureGuardTestSupport.TestPlayer player = StructureGuardTestSupport.createPlayer(world, false, false, true);
        StructureItemSource throwing = Mockito.mock(StructureItemSource.class);
        StructureItemSource unlinked = Mockito.mock(StructureItemSource.class);
        StructureItemSource linked = Mockito.mock(StructureItemSource.class);
        when(throwing.isLinked(any())).thenThrow(new RuntimeException("src boom"));
        when(unlinked.isLinked(any())).thenReturn(false);
        when(linked.isLinked(any())).thenReturn(true);
        assertFalse(StructureItemSourceRegistry.hasSources() || StructureItemSourceRegistry.hasLinkedSource(player));
        StructureItemSourceRegistry.register(throwing);
        StructureItemSourceRegistry.register(unlinked);
        StructureItemSourceRegistry.register(linked);
        try {
            assertThrows(NullPointerException.class, () -> StructureItemSourceRegistry.register(null));
            assertThrows(NullPointerException.class, () -> StructureItemSourceRegistry.unregister(null));
            assertTrue(StructureItemSourceRegistry.hasSources() && StructureItemSourceRegistry.getSources().size() == 3);
            assertTrue(StructureItemSourceRegistry.hasLinkedSource(player));
            assertTrue(StructureItemSourceRegistry.unregister(linked) && !StructureItemSourceRegistry.unregister(linked));
            assertFalse(StructureItemSourceRegistry.hasLinkedSource(null));
        } finally {
            StructureItemSourceRegistry.unregister(throwing);
            StructureItemSourceRegistry.unregister(unlinked);
            StructureItemSourceRegistry.unregister(linked);
            MultiblockWorldData.remove(world);
        }
    }

    @Test
    void cellOverridesFindNormalizeAndMatchIdentity() {
        assertNull(StructureCellOverrides.find(null, BlockPos.ORIGIN));
        assertNull(StructureCellOverrides.find(Collections.emptyMap(), BlockPos.ORIGIN));
        ItemStack iron = new ItemStack(Items.IRON_INGOT, 5);
        ItemStack normalized = StructureCellOverrides.normalize(iron);
        assertNotSame(iron, normalized);
        assertEquals(1, normalized.getCount());
        assertTrue(StructureCellOverrides.normalize(ItemStack.EMPTY).isEmpty());
        assertTrue(StructureCellOverrides.matches(iron, normalized));
        assertFalse(StructureCellOverrides.matches(null, normalized));
        assertFalse(StructureCellOverrides.matches(iron, ItemStack.EMPTY));
        assertFalse(StructureCellOverrides.matches(new ItemStack(Items.GOLD_INGOT), normalized));
        assertFalse(StructureCellOverrides.matches(new ItemStack(Blocks.WOOL, 1, 0),
                new ItemStack(Blocks.WOOL, 1, 1)));
        ItemStack tagged = new ItemStack(Items.IRON_INGOT, 1);
        NBTTagCompound nbt = new NBTTagCompound();
        nbt.setInteger("k", 1);
        tagged.setTagCompound(nbt);
        assertFalse(StructureCellOverrides.matches(iron, tagged));
    }

    @Test
    void cellOverridesSanitizeDropsInvalidAndOutOfBoundsEntries() {
        ItemStack iron = new ItemStack(Items.IRON_INGOT, 5);
        int lim = StructureCellOverrides.MAX_OFFSET;
        Map<BlockPos, ItemStack> overrides = new HashMap<>();
        overrides.put(null, iron);
        overrides.put(new BlockPos(Integer.MIN_VALUE, 0, 0), iron);
        overrides.put(new BlockPos(lim + 1, 0, 0), iron);
        overrides.put(new BlockPos(0, -lim - 1, 0), iron);
        overrides.put(new BlockPos(0, lim + 1, 0), iron);
        overrides.put(new BlockPos(0, 0, -lim - 1), iron);
        overrides.put(new BlockPos(0, 0, lim + 1), iron);
        overrides.put(new BlockPos(1, 2, 3), ItemStack.EMPTY);
        overrides.put(new BlockPos(lim, -lim, lim), iron);
        StructureCellOverrides.sanitize(overrides);
        assertEquals(1, overrides.size());
        assertEquals(1, StructureCellOverrides.find(overrides, new BlockPos(lim, -lim, lim)).getCount());
    }

    @Test
    void cellOverridesSanitizeCapsMaxOverridesCount() {
        Map<BlockPos, ItemStack> many = new LinkedHashMap<>();
        ItemStack iron = new ItemStack(Items.IRON_INGOT, 2);
        for (int i = 0; i < StructureCellOverrides.MAX_OVERRIDES + 5; i++) {
            many.put(new BlockPos(i % 500, i / 500, 0), iron);
        }
        StructureCellOverrides.sanitize(many);
        assertEquals(StructureCellOverrides.MAX_OVERRIDES, many.size());
    }
}
