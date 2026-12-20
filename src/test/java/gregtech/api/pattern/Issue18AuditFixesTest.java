package gregtech.api.pattern;

import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.pattern.casing.CasingDefinition;
import gregtech.api.pattern.casing.DeclarativePatternBuilder;
import gregtech.api.pattern.element.CompiledStructureElement;
import gregtech.api.pattern.element.Elements;
import gregtech.api.pattern.element.FormedStructureMetadata;
import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.pattern.element.StructureCheckState;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.api.pattern.element.StructureElementCapability;
import gregtech.api.pattern.element.StructureElementPreview;
import gregtech.api.pattern.element.impl.AnyElement;
import gregtech.api.pattern.element.impl.CasingElement;
import gregtech.api.util.BlockInfo;
import gregtech.api.util.ItemStackHashStrategy;
import gregtech.api.util.RelativeDirection;
import gregtech.testutil.StructureGuardTestSupport;

import it.unimi.dsi.fastutil.objects.Object2IntOpenCustomHashMap;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3i;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

class Issue18AuditFixesTest {

    @BeforeAll static void bootstrapMinecraft() { Bootstrap.register(); }
    private static IStructureElement<?> centerEl() {
        IStructureElement<?> el = Mockito.mock(IStructureElement.class);
        when(el.isCenter()).thenReturn(true);
        when(el.getCapabilities()).thenReturn(StructureElementCapability.snapshotSafe());
        when(el.compile()).thenAnswer(inv -> CompiledStructureElement.compile(el));
        return el;
    }

    @Test
    void fixedSlidingAislesSkipPerSliceCheckpoints() {
        AtomicInteger checkpoints = new AtomicInteger();
        AtomicInteger restores = new AtomicInteger();
        int[] formed = new int[]{9};
        boolean ok = PieceRuntimeStateHelper.matchSlidingAisles(
                new int[]{2}, new int[]{2}, 0, 0, formed,
                new PieceRuntimeStateHelper.SlidingAisleOps() {
                    @Override public Object checkpoint() { checkpoints.incrementAndGet(); return 0; }
                    @Override public void restore(Object token) { restores.incrementAndGet(); }
                    @Override public boolean matchSlice(int c, int r, int z) { return r == 0; }
                });
        assertFalse(ok); assertEquals(1, checkpoints.get()); assertEquals(1, restores.get());
        assertEquals(0, formed[0]);
    }

    @Test
    void backwardAnchoringBeforeRepeatablePieceHasNoGapOrOverlap() {
        StructureOrientation o = StructureOrientation.of(EnumFacing.NORTH, EnumFacing.NORTH, EnumFacing.UP, false, false);
        IStructureElement<?> stone = new CasingElement(CasingDefinition.simple(Blocks.STONE.getDefaultState()), 0);
        MultiPiecePattern pat1 = DeclarativePatternBuilder.start(
                        RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK)
                .piece("p0").aisle("X").aisle("X").repeatablePiece("p1", 1, 3).aisle("X").piece("p2").aisle("S")
                .where('X', stone).where('S', centerEl()).buildStructureDefinition().getCompiledPattern();
        FormedStructureMetadata m1 = FormedStructureMetadata.fromCheckResult(
                Collections.singletonMap("p1", new int[]{3}), Collections.emptyMap(),
                Collections.singletonMap("p1", new BlockPos(0, 0, -1)));
        assertEquals(new BlockPos(0, 0, -5), pat1.getPieceList().get(2).getCenterPos(BlockPos.ORIGIN, o, m1));
        MultiPiecePattern pat2 = DeclarativePatternBuilder.start(
                        RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK)
                .piece("p0").aisle("X").repeatablePiece("p1", 1, 3).aisle("X").aisle("X").aisle("X").piece("p2").aisle("S")
                .where('X', stone).where('S', centerEl()).buildStructureDefinition().getCompiledPattern();
        FormedStructureMetadata m2 = FormedStructureMetadata.fromCheckResult(
                Collections.singletonMap("p1", new int[]{3}), Collections.emptyMap(),
                Collections.singletonMap("p1", new BlockPos(0, 0, -3)));
        assertEquals(new BlockPos(0, 0, -10), pat2.getPieceList().get(2).getCenterPos(BlockPos.ORIGIN, o, m2));
    }

    @Test
    void fixedAisleRepeatedNonCenterBuildsAndBlankTopLevelChannelRejected() {
        MultiPiecePattern pat = DeclarativePatternBuilder.start(
                        RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK)
                .piece("base").aisle("S").piece("body").aisleRepeated(3, "X")
                .where('X', new CasingElement(CasingDefinition.simple(Blocks.STONE.getDefaultState()), 0))
                .where('S', centerEl()).buildStructureDefinition().getCompiledPattern();
        assertEquals(2, pat.getPieceCount());
        assertEquals(3, pat.getPieceList().get(1).getTemplate().getZLength());
        assertThrows(IllegalArgumentException.class,
                () -> DeclarativePatternBuilder.start().aisle("X").withAisleChannel(" "));
    }

    @Test
    void compilerPreservesDynamicOffsetTemplateAndCountedAbilityLimits() {
        PieceTemplate tpl = new PieceTemplateCompiler(
                RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK)
                .aisle("S").whereElement('S', centerEl()).buildPieceTemplate();
        IStructureElement<?> countedHatch = Elements.counted(1, 2, Elements.hatch(MultiblockAbility.IMPORT_ITEMS));
        StructureDefinition<?> def = StructureDefinition.builder(
                        RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK)
                .repeatablePiece("body", new String[][]{{"S"}}, Vec3i.NULL_VECTOR)
                    .repeatAxes(2).repeatRange(1, 3).stepSizes(1).where('S', centerEl()).end()
                .pieceFromTemplate("cap", tpl, Vec3i.NULL_VECTOR, OffsetMode.RELATIVE, null)
                    .positionedAfterRepeatable("body", new int[]{0, 0, 1}).end()
                .piece("lim", Vec3i.NULL_VECTOR, "H").where('H', countedHatch).build();
        MultiPiecePattern pat = def.getCompiledPattern();
        assertInstanceOf(DynamicOffsetPiece.class, pat.getPieceList().get(1));
        assertArrayEqualsHelper(new int[]{1, 2}, pat.getAbilityLimits().get(MultiblockAbility.IMPORT_ITEMS));
    }

    @Test
    void preferredIndexOverrideFixesReorderedNoHatchTierSelection() {
        StructureGuardTestSupport.TestWorld world = StructureGuardTestSupport.createWorld();
        StructureGuardTestSupport.TestPlayer player = StructureGuardTestSupport.createPlayer(world, false, false, true);
        ItemStack iron = new ItemStack(Blocks.IRON_BLOCK);
        ItemStack gold = new ItemStack(Blocks.GOLD_BLOCK);
        ItemStack diamond = new ItemStack(Blocks.DIAMOND_BLOCK);
        BlockInfo[] infos = {new BlockInfo(Blocks.IRON_BLOCK.getDefaultState()),
                new BlockInfo(Blocks.GOLD_BLOCK.getDefaultState()),
                new BlockInfo(Blocks.DIAMOND_BLOCK.getDefaultState())};
        List<ItemStack> stacks = Arrays.asList(iron, gold, diamond);
        StructureElementPreview.CandidateGroup group = StructureElementPreview.CandidateGroup.builder(() -> infos)
                .channel("casing").build();
        Map<String, Integer> channels = Collections.singletonMap("casing", 2);
        StructurePlacementDecision.Selection sel = StructurePlacementDecision.select(
                player, infos, stacks, group, channels, null,
                StructureEvaluationContext.Operation.CREATIVE_BUILD, false, null, 0);
        assertEquals(Blocks.IRON_BLOCK.getDefaultState(), sel.getMatchedInfo().getBlockState());
        ItemStack rep = StructurePlacementDecision.representativeRequiredStack(infos, stacks, group, channels, null, 0);
        assertEquals(iron.getItem(), rep.getItem());
    }

    @Test
    void dryRunSharedConsumedAndNegativeNanoTimeAndAnyElementPreview() {
        StructureGuardTestSupport.TestWorld world = StructureGuardTestSupport.createWorld();
        StructureGuardTestSupport.TestPlayer player = StructureGuardTestSupport.createPlayer(world, false, false, true);
        player.inventory.setInventorySlotContents(0, new ItemStack(Blocks.IRON_BLOCK, 1));
        BlockInfo[] infos = {new BlockInfo(Blocks.IRON_BLOCK.getDefaultState())};
        List<ItemStack> stacks = Collections.singletonList(new ItemStack(Blocks.IRON_BLOCK));
        Object2IntOpenCustomHashMap<ItemStack> shared =
                new Object2IntOpenCustomHashMap<>(ItemStackHashStrategy.comparingAllButCount());
        assertTrue(StructurePlacementDecision.select(player, infos, stacks, null, null, null,
                StructureEvaluationContext.Operation.DRY_RUN, false, shared, -1) != null);
        shared.addTo(new ItemStack(Blocks.IRON_BLOCK, 1), 1);
        assertTrue(StructurePlacementDecision.select(player, infos, stacks, null, null, null,
                StructureEvaluationContext.Operation.DRY_RUN, false, shared, -1) == null);
        assertFalse(StructureRuntimeHelper.shouldEmitFailureTraceLog("dup", "dup", -500L, -400L, 5000L));
        assertTrue(StructureRuntimeHelper.shouldEmitFailureTraceLog(null, "dup", -500L, -400L, 5000L));
        assertSame(StructureElementPreview.empty(), AnyElement.INSTANCE.getPreview());
    }

    @Test
    void structureCheckStatePreservesWinningFlipFailurePosition() {
        IStructureElement<?> failPos = Mockito.mock(IStructureElement.class);
        when(failPos.isCenter()).thenReturn(true);
        when(failPos.compile()).thenAnswer(inv -> CompiledStructureElement.compile(failPos));
        when(failPos.match(any())).thenAnswer(inv -> {
            StructureEvaluationContext<?> ctx = inv.getArgument(0);
            ctx.setError(new PatternStringError("err"));
            return false;
        });
        StructureDefinition<?> def = StructureDefinition.builder(
                        RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK)
                .piece("core", Vec3i.NULL_VECTOR, "S").where('S', failPos).build();
        StructureGuardTestSupport.TestWorld world = StructureGuardTestSupport.createWorld();
        StructureOrientation orient = StructureOrientation.of(
                EnumFacing.NORTH, EnumFacing.NORTH, EnumFacing.UP, false, true);
        BlockPos origin = new BlockPos(2, 3, 4);
        StructureCheckState state = def.createState();
        StructureCheckState.Result res = state.check(world, origin, orient, null);
        assertFalse(res.success);
        assertEquals(origin, state.getLastErrorPos());
    }

    private static void assertArrayEqualsHelper(int[] expected, int[] actual) {
        assertEquals(expected[0], actual[0]);
        assertEquals(expected[1], actual[1]);
    }
}
