package gregtech.api.block.machines;

import gregtech.api.items.toolitem.ToolClasses;
import gregtech.common.ConfigHolder;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityHeatHatch;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.HeatConductorTestSupport;
import gregtech.testutil.HeatConductorTestSupport.TestConductor;
import gregtech.testutil.PlungerTestFixtures;
import gregtech.testutil.QueuedUnloadTestWorld;
import gregtech.testutil.StructureGuardTestSupport;
import gregtech.testutil.StructureGuardTestSupport.TestPlayer;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;

import codechicken.lib.raytracer.CuboidRayTraceResult;
import codechicken.lib.raytracer.IndexedCuboid6;
import codechicken.lib.vec.Cuboid6;
import codechicken.lib.vec.Vector3;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Collections;
import java.util.Set;

import static gregtech.testutil.HeatConductorTestSupport.placeConductor;
import static gregtech.testutil.HeatConductorTestSupport.placeHeatHatch;
import static net.minecraft.util.EnumFacing.EAST;
import static net.minecraft.util.EnumFacing.WEST;
import static net.minecraft.util.EnumHand.MAIN_HAND;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith({ HeadlessMteTestExtension.class, HeatConductorTestSupport.class })
class DirectionalPipePortTest {

    private static final BlockPos POS = new BlockPos(8, 64, 8);
    private boolean previousGt6;

    @BeforeEach
    void enableManualConnections() {
        previousGt6 = ConfigHolder.machines.gt6StylePipesCables;
        ConfigHolder.machines.gt6StylePipesCables = true;
    }

    @AfterEach
    void restoreManualConnections() {
        ConfigHolder.machines.gt6StylePipesCables = previousGt6;
    }

    @Test
    void rotatingHatchRetractsOldArmButDoesNotOpenNewOne() {
        QueuedUnloadTestWorld world = new QueuedUnloadTestWorld();
        MetaTileEntityHeatHatch hatch = placeHeatHatch(world, POS, WEST, false);
        TestConductor oldPipe = placeConductor(world, POS.west(), 100, EAST);
        TestConductor newPipe = placeConductor(world, POS.east(), 100);
        assertTrue(oldPipe.isConnected(EAST));
        assertFalse(newPipe.isConnected(WEST));
        hatch.setFrontFacing(EAST);
        assertFalse(oldPipe.isConnected(EAST));
        assertTrue(newPipe.getPipeBlock().canConnect(newPipe, WEST));
        assertFalse(newPipe.isConnected(WEST));
    }

    @Test
    void placementChecksTheHatchFacePointingBackToTheClickedPipe() {
        QueuedUnloadTestWorld world = new QueuedUnloadTestWorld();
        TestConductor pipe = placeConductor(world, POS, 100);
        assertNull(pipe.getNeighbor(EAST));
        placeHeatHatch(world, POS.east(), WEST, false);
        MachineItemBlock.connectToPlacedMachine(world, POS.east(), EAST);
        assertTrue(pipe.isConnected(EAST));
        placeHeatHatch(world, POS.west(), WEST, false);
        MachineItemBlock.connectToPlacedMachine(world, POS.west(), WEST);
        assertFalse(pipe.isConnected(WEST));
        assertTrue(pipe.isConnected(EAST));
    }

    @Test
    void directWrenchRejectsBackFaceWithoutDamageAndCanOpenAlignedPort() {
        QueuedUnloadTestWorld world = new QueuedUnloadTestWorld();
        MetaTileEntityHeatHatch hatch = placeHeatHatch(world, POS, EAST, false);
        TestConductor pipe = placeConductor(world, POS.west(), 100);
        TestPlayer player = wrenchPlayer(world);
        ItemStack wrench = player.getHeldItemMainhand();
        assertEquals(EnumActionResult.SUCCESS, pipe.getPipeBlock().onPipeToolUsed(
                world, pipe.getPos(), wrench, EAST, pipe, player, MAIN_HAND));
        assertFalse(pipe.isConnected(EAST));
        assertEquals(0, wrench.getItemDamage());
        assertEquals("gregtech.machine.pipe_port.wrong_side",
                assertInstanceOf(TextComponentTranslation.class, player.lastActionBar).getKey());
        hatch.setFrontFacing(WEST);
        assertFalse(pipe.isConnected(EAST));
        assertEquals(EnumActionResult.SUCCESS, pipe.getPipeBlock().onPipeToolUsed(
                world, pipe.getPos(), wrench, EAST, pipe, player, MAIN_HAND));
        assertTrue(pipe.isConnected(EAST));
        assertEquals(1, wrench.getItemDamage());
    }

    @Test
    void wrenchRotationPromptsOnlyWhenTheAlignedPipeStillNeedsOpening() {
        QueuedUnloadTestWorld world = new QueuedUnloadTestWorld();
        MetaTileEntityHeatHatch hatch = placeHeatHatch(world, POS, EAST, false);
        TestConductor pipe = placeConductor(world, POS.west(), 100);
        TestPlayer player = wrenchPlayer(world);
        assertTrue(hatch.onWrenchClick(player, MAIN_HAND, WEST, westHit()));
        assertFalse(pipe.isConnected(EAST));
        assertEquals("gregtech.machine.pipe_port.aligned_manual_connect",
                assertInstanceOf(TextComponentTranslation.class, player.lastActionBar).getKey());
        hatch.setFrontFacing(EAST);
        pipe.setConnection(EAST, true, false);
        player.lastActionBar = null;
        assertTrue(hatch.onWrenchClick(player, MAIN_HAND, WEST, westHit()));
        assertTrue(pipe.isConnected(EAST));
        assertNull(player.lastActionBar);
    }

    @Test
    void sneakingThroughHatchRejectsWrongSideThenTogglesAlignedHeatPipe() {
        QueuedUnloadTestWorld world = new QueuedUnloadTestWorld();
        MetaTileEntityHeatHatch hatch = placeHeatHatch(world, POS, EAST, false);
        TestConductor pipe = placeConductor(world, POS.west(), 100);
        TestPlayer player = wrenchPlayer(world);
        player.setSneaking(true);
        CuboidRayTraceResult hit = westHit();
        Set<String> tools = Collections.singleton(ToolClasses.WRENCH);
        assertEquals(EnumActionResult.FAIL, hatch.onToolClickResult(player, tools, MAIN_HAND, hit));
        assertEquals("gregtech.machine.pipe_port.wrong_side",
                assertInstanceOf(TextComponentTranslation.class, player.lastActionBar).getKey());
        assertFalse(pipe.isConnected(EAST));
        assertEquals(EAST, hatch.getFrontFacing());
        hatch.setFrontFacing(WEST);
        assertEquals(EnumActionResult.SUCCESS, hatch.onToolClickResult(player, tools, MAIN_HAND, hit));
        assertTrue(pipe.isConnected(EAST));
        assertEquals(EnumActionResult.SUCCESS, hatch.onToolClickResult(player, tools, MAIN_HAND, hit));
        assertFalse(pipe.isConnected(EAST));
    }

    @Test
    void manualArmCanBeReservedInAirAndClosedAgainstAnIncompatibleFace() {
        QueuedUnloadTestWorld world = new QueuedUnloadTestWorld();
        TestConductor pipe = placeConductor(world, POS, 100);
        TestPlayer player = wrenchPlayer(world);
        ItemStack wrench = player.getHeldItemMainhand();
        assertEquals(EnumActionResult.SUCCESS, pipe.getPipeBlock().onPipeToolUsed(
                world, POS, wrench, EAST, pipe, player, MAIN_HAND));
        assertTrue(pipe.isConnected(EAST));
        placeHeatHatch(world, POS.east(), EAST, false);
        assertEquals(EnumActionResult.SUCCESS, pipe.getPipeBlock().onPipeToolUsed(
                world, POS, wrench, EAST, pipe, player, MAIN_HAND));
        assertFalse(pipe.isConnected(EAST));
        assertEquals(2, wrench.getItemDamage());
        assertNull(player.lastActionBar);
    }

    private static CuboidRayTraceResult westHit() {
        return new CuboidRayTraceResult(new Vector3(8, 64.5, 8.5), POS, WEST,
                new IndexedCuboid6(null, Cuboid6.full), 1.0);
    }

    private static TestPlayer wrenchPlayer(QueuedUnloadTestWorld world) {
        PlungerTestFixtures.ensureToolHelperRemapper();
        TestPlayer player = StructureGuardTestSupport.createPlayer(
                StructureGuardTestSupport.createWorld(), false, false, true);
        player.setWorld(world);
        Item wrench = new Item() {
            @Override
            public Set<String> getToolClasses(ItemStack stack) {
                return Collections.singleton(ToolClasses.WRENCH);
            }
        }.setMaxDamage(16);
        player.inventory.setInventorySlotContents(player.inventory.currentItem, new ItemStack(wrench));
        return player;
    }
}
