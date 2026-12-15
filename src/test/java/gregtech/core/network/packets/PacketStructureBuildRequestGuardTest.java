package gregtech.core.network.packets;

import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;
import gregtech.api.metatileentity.multiblock.MultiblockWorldData;
import gregtech.api.pattern.AbilityPlacementTracker;
import gregtech.api.pattern.PieceRuntimeState;
import gregtech.api.pattern.StructureBuildPlanner;
import gregtech.api.pattern.StructureBuildResult;
import gregtech.api.pattern.StructureExclusions;
import gregtech.api.pattern.StructureOperationRequest;
import gregtech.api.pattern.StructureOrientation;
import gregtech.api.pattern.casing.DeclarativePatternBuilder;
import gregtech.api.pattern.casing.GTStructureChannels;
import gregtech.api.pattern.casing.StructureChannel;
import gregtech.api.pattern.element.Elements;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.StructureGuardTestSupport;
import gregtech.testutil.StructureGuardTestSupport.TestPlayer;
import gregtech.testutil.StructureGuardTestSupport.TestWorld;

import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;

import io.netty.buffer.Unpooled;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class PacketStructureBuildRequestGuardTest {

    @Test
    void sanitizeChannelsPreservesAutoZeroClampsPositiveBoundsAndDropsUnknownKeys() {
        Map<String, int[]> ranges = new LinkedHashMap<>();
        ranges.put(GTStructureChannels.STRUCTURE_HEIGHT.getName(), new int[] { 2, 5 });
        ranges.put(GTStructureChannels.WIRE_COIL.getName(), new int[] { 0, 3 });
        ranges.put("disabled", new int[] { 0, 0 });

        Map<String, Integer> autoRequest = mapOf(GTStructureChannels.STRUCTURE_HEIGHT.getName(), 0,
                GTStructureChannels.WIRE_COIL.getName(), -2);
        autoRequest.put("disabled", 4);
        autoRequest.put("unknown_channel", 9);
        Map<String, Integer> autoSanitized = PacketStructureBuildRequest.sanitizeChannels(ranges, autoRequest);
        assertTrue(autoSanitized.isEmpty());
        assertEquals(5, PieceRuntimeState.resolveRepetitionValue(
                autoSanitized.getOrDefault(GTStructureChannels.STRUCTURE_HEIGHT.getName(), 0), 2, 5));

        Map<String, Integer> bounded = PacketStructureBuildRequest.sanitizeChannels(ranges,
                mapOf(GTStructureChannels.STRUCTURE_HEIGHT.getName(), 1, GTStructureChannels.WIRE_COIL.getName(), 99));
        assertEquals(Integer.valueOf(2), bounded.get(GTStructureChannels.STRUCTURE_HEIGHT.getName()));
        assertEquals(Integer.valueOf(3), bounded.get(GTStructureChannels.WIRE_COIL.getName()));
        assertEquals(Integer.valueOf(4), PacketStructureBuildRequest.sanitizeChannels(
                ranges, Collections.singletonMap(GTStructureChannels.STRUCTURE_HEIGHT.getName(), 4))
                .get(GTStructureChannels.STRUCTURE_HEIGHT.getName()));
    }

    @Test
    void sanitizeChannelsNormalizesSpecialKeysAndRejectsMalformedEntries() {
        Map<String, Integer> requested = new LinkedHashMap<>();
        requested.put(GTStructureChannels.NO_HATCH.getName(), 5);
        requested.put(StructureExclusions.key(2), 7);
        requested.put(StructureExclusions.PREFIX + "003", 0);
        requested.put(StructureExclusions.PREFIX + "0", 1);
        requested.put(StructureExclusions.PREFIX + "bad", 1);
        requested.put(AbilityPlacementTracker.ABILITY_COUNT_PREFIX + "import_items", 0);
        requested.put(AbilityPlacementTracker.ABILITY_COUNT_PREFIX + "export_items", -4);
        requested.put(AbilityPlacementTracker.ABILITY_COUNT_PREFIX + "energy", 5000);
        requested.put(AbilityPlacementTracker.ABILITY_COUNT_PREFIX, 3);

        Map<String, Integer> sanitized = PacketStructureBuildRequest.sanitizeChannels(Collections.emptyMap(), requested);
        assertEquals(Integer.valueOf(1), sanitized.get(GTStructureChannels.NO_HATCH.getName()));
        assertEquals(Integer.valueOf(1), sanitized.get(StructureExclusions.key(2)));
        assertEquals(Integer.valueOf(0), sanitized.get(StructureExclusions.key(3)));
        assertFalse(sanitized.containsKey(StructureExclusions.PREFIX + "0"));
        assertFalse(sanitized.containsKey(StructureExclusions.PREFIX + "bad"));
        assertEquals(Integer.valueOf(0), sanitized.get(AbilityPlacementTracker.ABILITY_COUNT_PREFIX + "import_items"));
        assertEquals(Integer.valueOf(0), sanitized.get(AbilityPlacementTracker.ABILITY_COUNT_PREFIX + "export_items"));
        assertEquals(Integer.valueOf(1024), sanitized.get(AbilityPlacementTracker.ABILITY_COUNT_PREFIX + "energy"));
        assertFalse(sanitized.containsKey(AbilityPlacementTracker.ABILITY_COUNT_PREFIX));
    }

    @Test
    void evaluateEncodeAndExecutePacketsResolveIdenticalSanitizedChannels() {
        RepeatableController controller = new RepeatableController();
        Map<String, Integer> raw = mapOf(GTStructureChannels.STRUCTURE_HEIGHT.getName(), 0,
                GTStructureChannels.WIRE_COIL.getName(), 99);
        raw.put("unknown_channel", 7);
        raw.put(GTStructureChannels.NO_HATCH.getName(), 5);
        raw.put(StructureExclusions.key(2), 3);
        raw.put(AbilityPlacementTracker.ABILITY_COUNT_PREFIX + "energy", 5000);

        BlockPos pos = new BlockPos(0, 64, 0);
        Map<String, Integer> evaluated = roundTrip(PacketStructureBuildRequest.evaluate(pos, 1, raw, null, false)).resolveChannels(controller);
        Map<String, Integer> encoded = roundTrip(PacketStructureBuildRequest.encode(pos, raw, null, false)).resolveChannels(controller);
        Map<String, Integer> executed = roundTrip(PacketStructureBuildRequest.execute(pos, raw, null, false)).resolveChannels(controller);

        assertEquals(executed, evaluated);
        assertEquals(executed, encoded);
        assertFalse(evaluated.containsKey(GTStructureChannels.STRUCTURE_HEIGHT.getName()));
        assertEquals(Integer.valueOf(3), evaluated.get(GTStructureChannels.WIRE_COIL.getName()));
        assertEquals(Integer.valueOf(1), evaluated.get(GTStructureChannels.NO_HATCH.getName()));
        assertEquals(Integer.valueOf(1), evaluated.get(StructureExclusions.key(2)));
        assertEquals(Integer.valueOf(1024), evaluated.get(AbilityPlacementTracker.ABILITY_COUNT_PREFIX + "energy"));
        assertFalse(evaluated.containsKey("unknown_channel"));
    }

    @Test
    void canEditBlockShortCircuitsAndRequiresNonSpectatorAllowEditAndModifiable() {
        int[] probes = { 0 };
        assertFalse(PacketStructureBuildRequest.canEditBlock(true, true, () -> { probes[0]++; return true; }));
        assertFalse(PacketStructureBuildRequest.canEditBlock(false, false, () -> { probes[0]++; return true; }));
        assertEquals(0, probes[0]);
        assertTrue(PacketStructureBuildRequest.canEditBlock(false, true, () -> true));
        assertFalse(PacketStructureBuildRequest.canEditBlock(false, true, () -> false));
    }

    @Test
    void sanitizedChannelsProduceIdenticalDryRunBillAndRealBuildAcrossZeroMinMidAndOverflow() {
        for (int[] pair : new int[][] { { 0, 4 }, { 1, 2 }, { 3, 3 }, { 99, 4 } }) {
            assertEvaluateMatchesBuild(pair[0], pair[1]);
        }
    }

    private static void assertEvaluateMatchesBuild(int requestedHeight, int expectedStoneBlocks) {
        TestWorld world = StructureGuardTestSupport.createWorld();
        try {
            RepeatableController controller = new RepeatableController();
            world.placeMte(new BlockPos(0, 64, 0), controller);
            TestPlayer survival = StructureGuardTestSupport.createPlayer(world, false, false, true);
            survival.inventory.mainInventory.set(0, new ItemStack(Blocks.STONE, 16));

            Map<String, Integer> raw = mapOf(GTStructureChannels.STRUCTURE_HEIGHT.getName(), requestedHeight, "unknown", 12);
            Map<String, Integer> sanitized = PacketStructureBuildRequest.sanitizeChannels(controller, raw);
            StructureOrientation orientation = StructureOrientation.fromController(controller);
            StructureBuildResult bill = StructureBuildPlanner.evaluate(
                    survival, controller, orientation, sanitized, Collections.emptyMap(), false);
            StructureBuildResult built = controller.getOrCreateStructureRuntime().buildAllPieces(
                    StructureOperationRequest.survivalBuild(survival, controller, orientation, sanitized, ItemStack.EMPTY)
                            .withNetworkStock(false));

            assertEquals(expectedStoneBlocks, bill.getPlacedCells());
            assertEquals(expectedStoneBlocks, built.getPlacedCells());
            assertEquals(expectedStoneBlocks, bill.getRequiredItems().get(0).getCount());
            assertEquals(16 - expectedStoneBlocks, survival.inventory.mainInventory.get(0).getCount());
        } finally {
            MultiblockWorldData.remove(world);
        }
    }

    private static PacketStructureBuildRequest roundTrip(PacketStructureBuildRequest original) {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            original.encode(buf);
            PacketStructureBuildRequest decoded = new PacketStructureBuildRequest();
            decoded.decode(buf);
            return decoded;
        } finally { buf.release(); }
    }

    private static Map<String, Integer> mapOf(String k1, int v1, String k2, int v2) {
        Map<String, Integer> map = new LinkedHashMap<>();
        map.put(k1, v1);
        map.put(k2, v2);
        return map;
    }

    private static final class RepeatableController extends MultiblockControllerBase {
        private RepeatableController() { super(new ResourceLocation("gregtech", "guard_repeatable_controller")); }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity holder) { return new RepeatableController(); }
        @Override public ItemStack getStackForm(int amount) { return new ItemStack(Blocks.IRON_BLOCK, amount); }
        @Override protected void updateFormedValid() {}
        @Override protected StructureDefinition<?> createStructureDefinition() {
            return DeclarativePatternBuilder.start().piece("base").aisle("S")
                    .repeatablePiece("body", 2, 4).aisle("C").withAisleChannel(GTStructureChannels.STRUCTURE_HEIGHT.getName())
                    .self('S', RepeatableController.class).where('C', Elements.block(Blocks.STONE.getDefaultState())).buildStructureDefinition();
        }
        @Override public @NotNull List<StructureChannel> getSupportedChannels() { return Arrays.asList(GTStructureChannels.STRUCTURE_HEIGHT, GTStructureChannels.WIRE_COIL); }
        @Override public int @NotNull [] getChannelRange(@NotNull StructureChannel channel) {
            if (channel == GTStructureChannels.STRUCTURE_HEIGHT) return new int[] { 2, 4 };
            return channel == GTStructureChannels.WIRE_COIL ? new int[] { 0, 3 } : new int[] { 0, 0 };
        }
    }
}
