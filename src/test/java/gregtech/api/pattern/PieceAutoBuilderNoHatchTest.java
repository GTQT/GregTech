package gregtech.api.pattern;

import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;
import gregtech.api.metatileentity.multiblock.MultiblockWorldData;
import gregtech.api.pattern.casing.DeclarativePatternBuilder;
import gregtech.api.pattern.casing.GTStructureChannels;
import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.api.pattern.element.StructureElementPreview;
import gregtech.api.util.BlockInfo;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.QueuedUnloadTestWorld;
import gregtech.testutil.StructureGuardTestSupport;
import gregtech.testutil.StructureGuardTestSupport.TestAbilityPart;
import gregtech.testutil.StructureGuardTestSupport.TestController;
import gregtech.testutil.StructureGuardTestSupport.TestPlayer;
import gregtech.testutil.StructureGuardTestSupport.TestWorld;

import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Collections;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

@ExtendWith(HeadlessMteTestExtension.class)
class PieceAutoBuilderNoHatchTest {

    private static final BlockPos CONTROLLER_POS = new BlockPos(0, 64, 0);
    private static final BlockPos CASING_POS = new BlockPos(0, 65, 0);

    @Test
    void creativeBuildWithNoHatchSkipsSecondaryUpgradeOnExistingCasing() {
        TestWorld world = StructureGuardTestSupport.createWorld();
        try {
            TestController controller = StructureGuardTestSupport.placeUpgradeableController(world, CONTROLLER_POS);
            world.putBlock(CASING_POS, Blocks.STONE.getDefaultState());
            TestPlayer creative = StructureGuardTestSupport.createPlayer(world, false, true, true);

            StructureBuildResult result = runCreative(controller, creative,
                    Collections.singletonMap(GTStructureChannels.NO_HATCH.getName(), 1));

            assertEquals(0, result.getPlacedCells());
            assertEquals(Blocks.STONE, world.getBlockState(CASING_POS).getBlock());
            assertEquals(0, world.setBlockCalls);
        } finally {
            MultiblockWorldData.remove(world);
        }
    }

    @Test
    void creativeBuildWithNoHatchPlacesCasingWithoutUpgradingFromAir() {
        TestWorld world = StructureGuardTestSupport.createWorld();
        try {
            TestController controller = StructureGuardTestSupport.placeUpgradeableController(world, CONTROLLER_POS);
            TestPlayer creative = StructureGuardTestSupport.createPlayer(world, false, true, true);

            StructureBuildResult result = runCreative(controller, creative,
                    Collections.singletonMap(GTStructureChannels.NO_HATCH.getName(), 1));

            assertEquals(1, result.getPlacedCells());
            assertEquals(Blocks.STONE, world.getBlockState(CASING_POS).getBlock());
        } finally {
            MultiblockWorldData.remove(world);
        }
    }

    @Test
    void creativeBuildWithNoHatchZeroStillUpgradesExistingCasing() {
        TestWorld world = StructureGuardTestSupport.createWorld();
        try {
            TestController controller = StructureGuardTestSupport.placeUpgradeableController(world, CONTROLLER_POS);
            world.putBlock(CASING_POS, Blocks.STONE.getDefaultState());
            TestPlayer creative = StructureGuardTestSupport.createPlayer(world, false, true, true);

            StructureBuildResult result = runCreative(controller, creative,
                    Collections.singletonMap(GTStructureChannels.NO_HATCH.getName(), 0));

            assertEquals(1, result.getPlacedCells());
            assertEquals(Blocks.CHEST, world.getBlockState(CASING_POS).getBlock());
        } finally {
            MultiblockWorldData.remove(world);
        }
    }

    @Test
    void creativeBuildWithNoHatchPreservesPureHatchOnlyCell() {
        TestWorld world = StructureGuardTestSupport.createWorld();
        try {
            PureHatchController controller = new PureHatchController();
            world.placeMte(CONTROLLER_POS, controller);
            TestPlayer creative = StructureGuardTestSupport.createPlayer(world, false, true, true);

            StructureBuildResult result = runCreative(controller, creative,
                    Collections.singletonMap(GTStructureChannels.NO_HATCH.getName(), 1));

            assertEquals(1, result.getPlacedCells());
            assertEquals(Blocks.CHEST, world.getBlockState(CASING_POS).getBlock());
        } finally {
            MultiblockWorldData.remove(world);
        }
    }

    private static StructureBuildResult runCreative(MultiblockControllerBase controller,
                                                    TestPlayer player,
                                                    Map<String, Integer> channels) {
        StructureOperationRequest request = StructureOperationRequest.creativeBuild(
                player, controller, StructureOrientation.fromController(controller), channels);
        return controller.getOrCreateStructureRuntime().buildAllPieces(request);
    }

    private static final class PureHatchController extends MultiblockControllerBase {

        private PureHatchController() {
            super(new ResourceLocation("gregtech", "no_hatch_pure_hatch_controller"));
        }

        @Override
        public MetaTileEntity createMetaTileEntity(IGregTechTileEntity holder) {
            return new PureHatchController();
        }

        @Override
        public ItemStack getStackForm(int amount) {
            return new ItemStack(Blocks.IRON_BLOCK, amount);
        }

        @Override
        protected void updateFormedValid() {}

        @Override
        protected StructureDefinition<?> createStructureDefinition() {
            QueuedUnloadTestWorld.TestHolder sampleHolder = new QueuedUnloadTestWorld.TestHolder();
            sampleHolder.replace(new TestAbilityPart());
            BlockInfo hatchInfo = new BlockInfo(Blocks.CHEST.getDefaultState(), sampleHolder);
            StructureElementPreview preview = StructureElementPreview.builder()
                    .limited(StructureElementPreview.CandidateGroup.builder(() -> new BlockInfo[] { hatchInfo })
                            .global(1, 1).build())
                    .build();
            IStructureElement<Object> pureHatch = new IStructureElement<>() {

                @Override
                public boolean check(@NotNull StructureEvaluationContext<Object> context) {
                    return context.getBlockState().getBlock() == Blocks.CHEST;
                }

                @Override
                public @NotNull StructureIncrementalSupport getIncrementalSupport() {
                    return StructureIncrementalSupport.MATCH_ONLY;
                }

                @Override
                public @NotNull Set<StructureDependency> getDependencies() {
                    return Collections.emptySet();
                }

                @Override
                public boolean hasExplicitIncrementalContract() {
                    return true;
                }

                @Override
                public @NotNull BlockInfo[] getCandidates() {
                    return new BlockInfo[] { hatchInfo };
                }

                @Override
                public @NotNull StructureElementPreview getPreview() {
                    return preview;
                }
            };
            return DeclarativePatternBuilder.start().aisle("S", "H").self('S', PureHatchController.class)
                    .where('H', pureHatch).globalAbilityLimit(MultiblockAbility.IMPORT_ITEMS, 1, 1)
                    .buildStructureDefinition();
        }
    }
}
