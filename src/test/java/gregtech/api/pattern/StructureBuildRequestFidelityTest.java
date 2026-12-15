package gregtech.api.pattern;

import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;
import gregtech.api.metatileentity.multiblock.MultiblockWorldData;
import gregtech.api.pattern.casing.DeclarativePatternBuilder;
import gregtech.api.pattern.casing.GTStructureChannels;
import gregtech.api.pattern.element.Elements;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.StructureGuardTestSupport;
import gregtech.testutil.StructureGuardTestSupport.TestPlayer;
import gregtech.testutil.StructureGuardTestSupport.TestWorld;

import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class StructureBuildRequestFidelityTest {

    private static final BlockPos CONTROLLER_POS = new BlockPos(0, 64, 0);
    private static final BlockPos BASE_CELL = new BlockPos(0, 65, 0);
    private static final BlockPos SECOND_PIECE_CELL = new BlockPos(0, 65, -1);
    private static final BlockPos SECOND_PIECE_REL = SECOND_PIECE_CELL.subtract(CONTROLLER_POS);

    @Test
    void withChannelValuesPreservesCellOverridesAndNetworkStock() {
        withTwoPieceWorld((world, controller) -> {
            TestPlayer player = StructureGuardTestSupport.createPlayer(world, false, false, true);
            BlockPos.MutableBlockPos mutableKey = new BlockPos.MutableBlockPos(SECOND_PIECE_REL);
            Map<BlockPos, ItemStack> overrides = new HashMap<>();
            overrides.put(mutableKey, new ItemStack(Blocks.BRICK_BLOCK, 5));

            StructureOperationRequest base = survivalRequest(player, controller)
                    .withCellOverrides(overrides).withNetworkStock(false);
            mutableKey.setPos(99, 99, 99);
            overrides.clear();

            StructureOperationRequest updated = base.withChannelValues(
                    Collections.singletonMap(GTStructureChannels.NO_HATCH.getName(), 1));
            assertFalse(updated.isNetworkStock());
            assertTrue(updated.isNoHatch());
            assertBrickOverride(updated);

            StructureOperationRequest cleared = updated.withChannelValues(null);
            assertNull(cleared.getChannelValues());
            assertFalse(cleared.isNetworkStock());
            assertBrickOverride(cleared);
        });
    }

    @Test
    void getCellOverridesReturnsIsolatedCopiesWhileInternalMapStaysShared() {
        withTwoPieceWorld((world, controller) -> {
            TestPlayer player = StructureGuardTestSupport.createPlayer(world, false, false, true);
            StructureOperationRequest base = survivalRequest(player, controller)
                    .withCellOverrides(Collections.singletonMap(SECOND_PIECE_REL, new ItemStack(Blocks.BRICK_BLOCK)));
            StructureOperationRequest noNetwork = base.withNetworkStock(false);
            StructureOperationRequest updatedChannels = noNetwork.withChannelValues(
                    Collections.singletonMap(GTStructureChannels.NO_HATCH.getName(), 1));

            assertSame(base.getCellOverridesInternal(), noNetwork.getCellOverridesInternal());
            assertSame(base.getCellOverridesInternal(), updatedChannels.getCellOverridesInternal());

            base.getCellOverrides().get(SECOND_PIECE_REL).setCount(0);
            assertBrickOverride(base);
            assertBrickOverride(noNetwork);
            assertBrickOverride(updatedChannels);
        });
    }

    @Test
    void multiPieceSurvivalBuildPropagatesCellOverridesAcrossPieces() {
        withTwoPieceWorld((world, controller) -> {
            assertEquals(2, controller.getOrCreateStructureRuntime().getMultiPiecePattern().getToolingPieceCount());
            TestPlayer player = StructureGuardTestSupport.createPlayer(world, false, false, true);
            player.inventory.mainInventory.set(0, new ItemStack(Blocks.STONE, 4));
            player.inventory.mainInventory.set(1, new ItemStack(Blocks.BRICK_BLOCK, 4));

            StructureOperationRequest request = survivalRequest(player, controller)
                    .withCellOverrides(Collections.singletonMap(SECOND_PIECE_REL, new ItemStack(Blocks.BRICK_BLOCK)))
                    .withNetworkStock(false);
            StructureBuildResult result = controller.getOrCreateStructureRuntime().buildAllPieces(request);

            assertEquals(2, result.getPlacedCells());
            assertEquals(Blocks.STONE, world.getBlockState(BASE_CELL).getBlock());
            assertEquals(Blocks.BRICK_BLOCK, world.getBlockState(SECOND_PIECE_CELL).getBlock());
            assertEquals(3, player.inventory.mainInventory.get(0).getCount());
            assertEquals(3, player.inventory.mainInventory.get(1).getCount());
        });
    }

    @Test
    void multiPieceCreativeBuildPropagatesCellOverridesAcrossPieces() {
        withTwoPieceWorld((world, controller) -> {
            TestPlayer player = StructureGuardTestSupport.createPlayer(world, false, true, true);
            StructureOperationRequest request = StructureOperationRequest.creativeBuild(
                    player, controller, StructureOrientation.fromController(controller), Collections.emptyMap())
                    .withCellOverrides(Collections.singletonMap(SECOND_PIECE_REL, new ItemStack(Blocks.BRICK_BLOCK)));

            StructureBuildResult result = controller.getOrCreateStructureRuntime().buildAllPieces(request);
            assertEquals(2, result.getPlacedCells());
            assertEquals(Blocks.STONE, world.getBlockState(BASE_CELL).getBlock());
            assertEquals(Blocks.BRICK_BLOCK, world.getBlockState(SECOND_PIECE_CELL).getBlock());
        });
    }

    @Test
    void multiPieceSurvivalBuildRespectsUseNetworkStockAndRestoresRegistry() {
        withTwoPieceWorld((world, controller) -> {
            assertFalse(StructureItemSourceRegistry.hasSources());
            TestPlayer player = StructureGuardTestSupport.createPlayer(world, false, false, true);
            UUID testUuid = player.getUniqueID();
            AtomicInteger withdrawals = new AtomicInteger();
            StructureItemSource source = (p, c, sim) -> testUuid.equals(p.getUniqueID())
                    && (sim || withdrawals.incrementAndGet() > 0);
            StructureItemSourceRegistry.register(source);
            try {
                StructureRuntime runtime = controller.getOrCreateStructureRuntime();
                StructureOperationRequest base = survivalRequest(player, controller);
                assertEquals(0, runtime.buildAllPieces(base.withNetworkStock(false)).getPlacedCells());
                assertEquals(0, withdrawals.get());
                assertEquals(Blocks.AIR, world.getBlockState(SECOND_PIECE_CELL).getBlock());

                assertEquals(2, runtime.buildAllPieces(base.withNetworkStock(true)).getPlacedCells());
                assertEquals(2, withdrawals.get());
                assertEquals(Blocks.STONE, world.getBlockState(SECOND_PIECE_CELL).getBlock());
            } finally {
                assertTrue(StructureItemSourceRegistry.unregister(source));
                assertFalse(StructureItemSourceRegistry.unregister(source));
                assertFalse(StructureItemSourceRegistry.hasSources());
            }
        });
    }

    private static void withTwoPieceWorld(BiConsumer<TestWorld, TwoPieceController> action) {
        TestWorld world = StructureGuardTestSupport.createWorld();
        try {
            TwoPieceController controller = new TwoPieceController();
            world.placeMte(CONTROLLER_POS, controller);
            controller.reinitializeStructurePattern();
            action.accept(world, controller);
        } finally {
            MultiblockWorldData.remove(world);
        }
    }

    private static StructureOperationRequest survivalRequest(TestPlayer player, TwoPieceController controller) {
        return StructureOperationRequest.survivalBuild(player, controller,
                StructureOrientation.fromController(controller), Collections.emptyMap(), ItemStack.EMPTY);
    }

    private static void assertBrickOverride(StructureOperationRequest request) {
        assertEquals(1, request.getCellOverrides().size());
        assertTrue(StructureCellOverrides.matches(
                new ItemStack(Blocks.BRICK_BLOCK), request.getCellOverrides().get(SECOND_PIECE_REL)));
    }

    private static final class TwoPieceController extends MultiblockControllerBase {
        private TwoPieceController() { super(new ResourceLocation("gregtech", "fidelity_test_two_piece")); }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity holder) { return new TwoPieceController(); }
        @Override public ItemStack getStackForm(int amount) { return new ItemStack(Blocks.IRON_BLOCK, amount); }
        @Override protected void updateFormedValid() {}
        @Override protected StructureDefinition<?> createStructureDefinition() {
            return DeclarativePatternBuilder.start().piece("base").aisle("S", "B").piece("extension").aisle(" ", "C")
                    .self('S', TwoPieceController.class).block('B', Blocks.STONE.getDefaultState())
                    .where('C', Elements.chain(Elements.block(Blocks.STONE.getDefaultState()),
                            Elements.block(Blocks.BRICK_BLOCK.getDefaultState()))).buildStructureDefinition();
        }
    }
}
