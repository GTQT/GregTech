package gregtech.gametest;

import gregtech.api.GTValues;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.SimpleMachineMetaTileEntity;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.common.blocks.MetaBlocks;
import gregtech.common.covers.CoverConveyor;
import gregtech.common.covers.CoverItemVoiding;
import gregtech.common.metatileentities.MetaTileEntities;
import gregtech.common.metatileentities.storage.MetaTileEntityBuffer;
import gregtech.common.metatileentities.storage.MetaTileEntityCrate;
import gregtech.common.pipelike.itempipe.BlockItemPipe;
import gregtech.common.pipelike.itempipe.ItemPipeType;
import gregtech.common.pipelike.itempipe.net.ItemNetHandler;
import gregtech.common.pipelike.itempipe.net.ItemPipeNet;
import gregtech.common.pipelike.itempipe.net.ItemRoutePath;
import gregtech.common.pipelike.itempipe.tile.TileEntityItemPipe;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class ItemTransferConservationGameTests {

    private static final int PIPE_LEN = 3;
    private static final BlockPos BASE = new BlockPos(4, 1, 5);

    private ItemTransferConservationGameTests() {}

    @GTGameTest(batch = "world.item_transfer_conservation", timeoutTicks = 100)
    public static void dualFacedPipeMachineAutoOutputConservesRemainder(GTGameTestHelper test) {
        SimpleMachineMetaTileEntity machine = placeSourceMachine(test, BASE);
        BlockPos cratePos = BASE.east(PIPE_LEN + 1);
        MetaTileEntityCrate crate = test.placeMTE(cratePos, MetaTileEntities.WOODEN_CRATE, EnumFacing.NORTH);
        TileEntityItemPipe entryPipe = placePipeRig(test, BASE, true, false);
        int groundBefore = countGroundEntities(test);
        boolean[] done = new boolean[1];

        test.runAtTick(2, () -> {
            verifyRoutes(test, entryPipe, EnumFacing.WEST, 2, true, cratePos, "DualFaceAutoOutput");
            fillCrateWithStickRoom(crate, 4);
            machine.getExportItems().setStackInSlot(0, new ItemStack(Items.STICK, 8));
            machine.setAutoOutputItems(true);
        });
        test.runAtTick(15, () -> {
            test.assertEquals(64, crate.getItemInventory().getStackInSlot(0).getCount(),
                    "DualFaceAutoOutput: chest must accept exact 4 sticks");
            test.assertEquals(4, machine.getExportItems().getStackInSlot(0).getCount(),
                    "DualFaceAutoOutput: machine export slot must keep exact 4 uninserted sticks");
            test.assertTrue(machine.getImportItems().getStackInSlot(0).isEmpty(),
                    "DualFaceAutoOutput: machine import slot must never be contaminated");
            test.assertEquals(groundBefore, countGroundEntities(test),
                    "DualFaceAutoOutput: unexpected ground drops");
            done[0] = true;
        });
        test.succeedWhen(() -> done[0]);
    }

    @GTGameTest(batch = "world.item_transfer_conservation", timeoutTicks = 100)
    public static void dualFacedPipeConveyorExportConservesRemainder(GTGameTestHelper test) {
        SimpleMachineMetaTileEntity machine = placeSourceMachine(test, BASE);
        CoverConveyor conveyor = attachConveyor(machine, EnumFacing.EAST);
        BlockPos cratePos = BASE.east(PIPE_LEN + 1);
        MetaTileEntityCrate crate = test.placeMTE(cratePos, MetaTileEntities.WOODEN_CRATE, EnumFacing.NORTH);
        TileEntityItemPipe entryPipe = placePipeRig(test, BASE, true, false);
        int groundBefore = countGroundEntities(test);
        boolean[] done = new boolean[1];

        test.runAtTick(2, () -> {
            verifyRoutes(test, entryPipe, EnumFacing.WEST, 2, true, cratePos, "DualFaceConveyor");
            fillCrateWithStickRoom(crate, 4);
            machine.getExportItems().setStackInSlot(0, new ItemStack(Items.STICK, 8));
            conveyor.setWorkingEnabled(true);
        });
        test.runAtTick(15, () -> {
            test.assertEquals(64, crate.getItemInventory().getStackInSlot(0).getCount(),
                    "DualFaceConveyor: chest must accept exact 4 sticks");
            test.assertEquals(4, machine.getExportItems().getStackInSlot(0).getCount(),
                    "DualFaceConveyor: source export slot must keep exact 4 uninserted sticks");
            test.assertTrue(machine.getImportItems().getStackInSlot(0).isEmpty(),
                    "DualFaceConveyor: source import slot must never be contaminated");
            test.assertEquals(groundBefore, countGroundEntities(test),
                    "DualFaceConveyor: unexpected ground drops");
            done[0] = true;
        });
        test.succeedWhen(() -> done[0]);
    }

    @GTGameTest(batch = "world.item_transfer_conservation", timeoutTicks = 100)
    public static void singleFacePipeControlsAutoOutputAndConveyor(GTGameTestHelper test) {
        BlockPos autoPos = new BlockPos(4, 1, 4);
        BlockPos convPos = new BlockPos(4, 1, 10);
        SimpleMachineMetaTileEntity autoMachine = placeSourceMachine(test, autoPos);
        BlockPos autoCratePos = autoPos.east(PIPE_LEN + 1);
        MetaTileEntityCrate autoCrate = test.placeMTE(autoCratePos, MetaTileEntities.WOODEN_CRATE, EnumFacing.NORTH);
        TileEntityItemPipe autoPipe = placePipeRig(test, autoPos, false, false);

        SimpleMachineMetaTileEntity convMachine = placeSourceMachine(test, convPos);
        CoverConveyor conveyor = attachConveyor(convMachine, EnumFacing.EAST);
        BlockPos convCratePos = convPos.east(PIPE_LEN + 1);
        MetaTileEntityCrate convCrate = test.placeMTE(convCratePos, MetaTileEntities.WOODEN_CRATE, EnumFacing.NORTH);
        TileEntityItemPipe convPipe = placePipeRig(test, convPos, false, false);
        boolean[] done = new boolean[1];

        test.runAtTick(2, () -> {
            verifyRoutes(test, autoPipe, EnumFacing.WEST, 1, true, autoCratePos, "ControlSingleAuto");
            verifyRoutes(test, convPipe, EnumFacing.WEST, 1, true, convCratePos, "ControlSingleConv");
            fillCrateWithStickRoom(autoCrate, 4);
            fillCrateWithStickRoom(convCrate, 4);
            autoMachine.getExportItems().setStackInSlot(0, new ItemStack(Items.STICK, 8));
            convMachine.getExportItems().setStackInSlot(0, new ItemStack(Items.STICK, 8));
            autoMachine.setAutoOutputItems(true);
            conveyor.setWorkingEnabled(true);
        });
        test.runAtTick(15, () -> {
            test.assertEquals(64, autoCrate.getItemInventory().getStackInSlot(0).getCount(), "Single auto chest");
            test.assertEquals(4, autoMachine.getExportItems().getStackInSlot(0).getCount(), "Single auto source");
            test.assertEquals(64, convCrate.getItemInventory().getStackInSlot(0).getCount(), "Single conv chest");
            test.assertEquals(4, convMachine.getExportItems().getStackInSlot(0).getCount(), "Single conv source");
            done[0] = true;
        });
        test.succeedWhen(() -> done[0]);
    }

    @GTGameTest(batch = "world.item_transfer_conservation", timeoutTicks = 100)
    public static void twoDistinctChestsControlReceivesAllEightItems(GTGameTestHelper test) {
        SimpleMachineMetaTileEntity machine = placeSourceMachine(test, BASE);
        BlockPos crateAPos = BASE.east(PIPE_LEN + 1);
        BlockPos crateBPos = BASE.east(PIPE_LEN).south();
        MetaTileEntityCrate crateA = test.placeMTE(crateAPos, MetaTileEntities.WOODEN_CRATE, EnumFacing.NORTH);
        MetaTileEntityCrate crateB = test.placeMTE(crateBPos, MetaTileEntities.WOODEN_CRATE, EnumFacing.NORTH);
        TileEntityItemPipe entryPipe = placePipeRig(test, BASE, false, true);
        boolean[] done = new boolean[1];

        test.runAtTick(2, () -> {
            verifyRoutes(test, entryPipe, EnumFacing.WEST, 2, false, null, "ControlTwoChests");
            fillCrateWithStickRoom(crateA, 4);
            fillCrateWithStickRoom(crateB, 4);
            machine.getExportItems().setStackInSlot(0, new ItemStack(Items.STICK, 8));
            machine.setAutoOutputItems(true);
        });
        test.runAtTick(15, () -> {
            test.assertEquals(64, crateA.getItemInventory().getStackInSlot(0).getCount(), "Chest A receives 4");
            test.assertEquals(64, crateB.getItemInventory().getStackInSlot(0).getCount(), "Chest B receives 4");
            test.assertTrue(machine.getExportItems().getStackInSlot(0).isEmpty(), "Source empties all 8");
            done[0] = true;
        });
        test.succeedWhen(() -> done[0]);
    }

    @GTGameTest(batch = "world.item_transfer_conservation", timeoutTicks = 100)
    public static void activeVoidingTargetControlVoidsAllEightItems(GTGameTestHelper test) {
        SimpleMachineMetaTileEntity machine = placeSourceMachine(test, BASE);
        BlockPos bufferPos = BASE.east(PIPE_LEN + 1);
        MetaTileEntityBuffer buffer = test.placeMTE(bufferPos, MetaTileEntities.BUFFER[0], EnumFacing.NORTH);
        CoverDefinition voidDef = CoverDefinition.getCoverById(new ResourceLocation("gregtech", "item_voiding"));
        CoverItemVoiding voidCover = (CoverItemVoiding) voidDef.createCover(buffer, EnumFacing.WEST);
        buffer.addCover(EnumFacing.WEST, voidCover);
        TileEntityItemPipe entryPipe = placePipeRig(test, BASE, false, false);
        boolean[] done = new boolean[1];

        test.runAtTick(2, () -> {
            verifyRoutes(test, entryPipe, EnumFacing.WEST, 1, true, bufferPos, "ControlVoiding");
            machine.getExportItems().setStackInSlot(0, new ItemStack(Items.STICK, 8));
            machine.setAutoOutputItems(true);
        });
        test.runAtTick(15, () -> {
            test.assertTrue(machine.getExportItems().getStackInSlot(0).isEmpty(), "Source empties into void cover");
            test.assertEquals(0, countByItem(buffer.getItemInventory(), Items.STICK), "Void cover stores 0");
            done[0] = true;
        });
        test.succeedWhen(() -> done[0]);
    }

    private static SimpleMachineMetaTileEntity placeSourceMachine(GTGameTestHelper test, BlockPos pos) {
        SimpleMachineMetaTileEntity mte = test.placeMTE(pos, MetaTileEntities.ELECTRIC_FURNACE[GTValues.LV],
                EnumFacing.NORTH);
        mte.setOutputFacingItems(EnumFacing.EAST);
        mte.setAutoOutputItems(false);
        return mte;
    }

    private static CoverConveyor attachConveyor(MetaTileEntity mte, EnumFacing side) {
        CoverDefinition def = CoverDefinition.getCoverById(new ResourceLocation("gregtech", "conveyor.mv"));
        CoverConveyor conveyor = (CoverConveyor) def.createCover(mte, side);
        conveyor.setConveyorMode(CoverConveyor.ConveyorMode.EXPORT);
        conveyor.setWorkingEnabled(false);
        mte.addCover(side, conveyor);
        return conveyor;
    }

    private static void fillCrateWithStickRoom(MetaTileEntityCrate crate, int freeSticks) {
        IItemHandlerModifiable inv = (IItemHandlerModifiable) crate.getItemInventory();
        for (int i = 1; i < inv.getSlots(); i++) {
            inv.setStackInSlot(i, new ItemStack(Blocks.COBBLESTONE, 64));
        }
        inv.setStackInSlot(0, new ItemStack(Items.STICK, 64 - freeSticks));
    }

    private static TileEntityItemPipe placePipeRig(GTGameTestHelper test, BlockPos origin, boolean dualFace,
                                                   boolean secondSouthChest) {
        BlockItemPipe pipeBlock = MetaBlocks.ITEM_PIPES.get(GTValues.MODID)[ItemPipeType.HUGE.ordinal()];
        Material material = pipeBlock.getEnabledMaterials().contains(Materials.Platinum)
                ? Materials.Platinum
                : pipeBlock.getEnabledMaterials().iterator().next();

        TileEntityItemPipe[] chain = new TileEntityItemPipe[PIPE_LEN];
        for (int i = 0; i < PIPE_LEN; i++) {
            chain[i] = placePipe(test, origin.east(i + 1), pipeBlock, material);
        }
        TileEntityItemPipe branchUp = null;
        TileEntityItemPipe branchTop = null;
        if (dualFace) {
            branchUp = placePipe(test, origin.east(PIPE_LEN).up(), pipeBlock, material);
            branchTop = placePipe(test, origin.east(PIPE_LEN + 1).up(), pipeBlock, material);
        }
        for (int i = 0; i < PIPE_LEN; i++) {
            chain[i].setConnection(EnumFacing.WEST, true, false);
            chain[i].setConnection(EnumFacing.EAST, true, false);
        }
        if (dualFace) {
            chain[PIPE_LEN - 1].setConnection(EnumFacing.UP, true, false);
            branchUp.setConnection(EnumFacing.DOWN, true, false);
            branchUp.setConnection(EnumFacing.EAST, true, false);
            branchTop.setConnection(EnumFacing.WEST, true, false);
            branchTop.setConnection(EnumFacing.DOWN, true, false);
        }
        if (secondSouthChest) {
            chain[PIPE_LEN - 1].setConnection(EnumFacing.SOUTH, true, false);
        }
        return chain[0];
    }

    private static TileEntityItemPipe placePipe(GTGameTestHelper test, BlockPos pos, BlockItemPipe pipeBlock,
                                                Material material) {
        test.setBlock(pos, pipeBlock.getDefaultState());
        TileEntityItemPipe pipe = (TileEntityItemPipe) test.tile(pos);
        pipe.setPipeData(pipeBlock, ItemPipeType.HUGE, material);
        return pipe;
    }

    private static void verifyRoutes(GTGameTestHelper test, TileEntityItemPipe entryPipe, EnumFacing entryFace,
                                     int expectedRoutes, boolean sameTarget, BlockPos expectedRelPos, String label) {
        IItemHandler cap = entryPipe.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, entryFace);
        test.assertTrue(cap instanceof ItemNetHandler, label + ": expected ItemNetHandler");
        ItemPipeNet net = entryPipe.getItemPipeNet();
        test.assertTrue(net != null, label + ": missing ItemPipeNet");
        List<ItemRoutePath> routes = net.getNetData(entryPipe.getPipePos(), entryFace);
        test.assertEquals(expectedRoutes, routes.size(), label + ": route count mismatch");
        Set<BlockPos> destinations = new HashSet<>();
        BlockPos expectedAbs = expectedRelPos == null ? null : test.absolute(expectedRelPos);
        for (ItemRoutePath route : routes) {
            BlockPos dest = route.getTargetPipePos().offset(route.getTargetFacing());
            destinations.add(dest);
            if (expectedAbs != null) {
                test.assertEquals(expectedAbs, dest, label + ": destination mismatch");
            }
        }
        if (sameTarget) {
            test.assertEquals(1, destinations.size(), label + ": routes must target same destination");
        } else {
            test.assertEquals(expectedRoutes, destinations.size(), label + ": routes must target distinct destinations");
        }
    }

    private static int countByItem(IItemHandler handler, Item target) {
        int total = 0;
        for (int i = 0; i < handler.getSlots(); i++) {
            ItemStack s = handler.getStackInSlot(i);
            if (!s.isEmpty() && s.getItem() == target) {
                total += s.getCount();
            }
        }
        return total;
    }

    private static int countGroundEntities(GTGameTestHelper test) {
        AxisAlignedBB box = new AxisAlignedBB(test.origin(), test.origin().add(32, 32, 32));
        int total = 0;
        for (EntityItem entity : test.world().getEntitiesWithinAABB(EntityItem.class, box)) {
            if (!entity.isDead && !entity.getItem().isEmpty()) {
                total += entity.getItem().getCount();
            }
        }
        return total;
    }
}
