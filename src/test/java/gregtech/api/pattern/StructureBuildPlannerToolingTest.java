package gregtech.api.pattern;

import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;
import gregtech.api.metatileentity.multiblock.MultiblockWorldData;
import gregtech.api.pattern.casing.DeclarativePatternBuilder;
import gregtech.api.pattern.element.Elements;
import gregtech.api.pattern.element.StructureDefinition;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.StructureGuardTestSupport;
import gregtech.testutil.StructureGuardTestSupport.TestPlayer;
import gregtech.testutil.StructureGuardTestSupport.TestWorld;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

@ExtendWith(HeadlessMteTestExtension.class)
class StructureBuildPlannerToolingTest {

    @Test
    void billTracksSelectedTemplateWithoutReplacingFormationRuntime() {
        TestWorld world = StructureGuardTestSupport.createWorld();
        try {
            ChannelController controller = new ChannelController();
            world.placeMte(new BlockPos(0, 64, 0), controller);
            TestPlayer player = StructureGuardTestSupport.createPlayer(world, false, false, true);
            player.inventory.mainInventory.set(0, new ItemStack(Blocks.GLASS, 2));
            player.inventory.mainInventory.set(1, new ItemStack(Blocks.STONE, 2));
            StructureRuntime canonical = controller.getOrCreateStructureRuntime();
            StructureOrientation facing = StructureOrientation.fromController(controller);
            StructureBuildResult selected = StructureBuildPlanner.evaluate(player, controller, facing,
                    Collections.singletonMap("medium", 7), Collections.emptyMap(), false);
            assertEquals(1, selected.getRequiredItems().size());
            assertSame(Item.getItemFromBlock(Blocks.GLASS), selected.getRequiredItems().get(0).getStack().getItem());
            StructureBuildResult fallback = StructureBuildPlanner.evaluate(player, controller, facing,
                    null, Collections.emptyMap(), false);
            assertEquals(1, fallback.getRequiredItems().size());
            assertSame(Item.getItemFromBlock(Blocks.STONE), fallback.getRequiredItems().get(0).getStack().getItem());
            assertSame(canonical, controller.getStructureRuntime());
            assertEquals(0, world.setBlockCalls);
        } finally {
            MultiblockWorldData.remove(world);
        }
    }

    private static final class ChannelController extends MultiblockControllerBase {
        ChannelController() { super(new ResourceLocation("gregtech", "test_planner_tooling")); }

        @Override
        public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tile) {
            return new ChannelController();
        }
        @Override public ItemStack getStackForm(int count) { return new ItemStack(Blocks.IRON_BLOCK, count); }
        @Override protected void updateFormedValid() {}
        @Override protected StructureDefinition<?> createStructureDefinition() { return template(Blocks.STONE); }

        @Override
        protected StructureRuntime createToolingPreviewRuntime(Map<String, Integer> channels) {
            if (channels == null || !Integer.valueOf(7).equals(channels.get("medium"))) return null;
            return createDynamicStructureRuntime(template(Blocks.GLASS));
        }

        private static StructureDefinition<?> template(Block casing) {
            return DeclarativePatternBuilder.start().aisle("S", "C").self('S', ChannelController.class)
                    .where('C', Elements.block(casing.getDefaultState())).buildStructureDefinition();
        }
    }
}
