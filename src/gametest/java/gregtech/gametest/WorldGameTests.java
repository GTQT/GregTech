package gregtech.gametest;

import gregtech.api.metatileentity.MetaTileEntityHolder;
import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.common.blocks.BlockFissionCasing;
import gregtech.common.blocks.MetaBlocks;
import gregtech.common.metatileentities.MetaTileEntities;
import gregtech.common.metatileentities.multi.electric.generator.nuclearReactor.MetaTileEntityFissionReactor;
import gregtech.common.metatileentities.storage.MetaTileEntityQuantumChest;
import gregtech.common.metatileentities.storage.MetaTileEntityQuantumStorageController;

import net.minecraft.block.state.IBlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

public final class WorldGameTests {

    @GTGameTest(batch = "world")
    public static void lookupDoesNotReloadRemoteQuantumController(GTGameTestHelper test) {
        BlockPos local = new BlockPos(15, 0, 8);
        BlockPos remote = local.east();
        MetaTileEntityQuantumStorageController controller = test.placeMTE(remote,
                MetaTileEntities.QUANTUM_STORAGE_CONTROLLER, EnumFacing.NORTH);
        MetaTileEntityQuantumChest storage = test.placeMTE(local, MetaTileEntities.QUANTUM_CHEST[0], EnumFacing.NORTH);
        storage.setConnected(controller);
        test.assertEquals(controller, storage.getQuantumController(), "Loaded controller must resolve");
        test.runAtTick(1, () -> test.unloadChunk(remote));

        test.succeedWhen(() -> {
            if (test.world().isBlockLoaded(test.absolute(remote), false)) return false;
            test.assertEquals(null, storage.getQuantumController(), "Cached controller survived chunk unload");
            test.assertTrue(!test.world().isBlockLoaded(test.absolute(remote), false),
                    "Cached controller lookup reloaded the remote chunk");
            MetaTileEntityHolder holder = (MetaTileEntityHolder) test.saveAndReloadTile(local);
            MetaTileEntityQuantumChest restored = (MetaTileEntityQuantumChest) holder.getMetaTileEntity();
            test.assertTrue(restored.isConnected(), "The reloaded storage lost its controller coordinate");
            test.assertEquals(test.absolute(remote), restored.getControllerPos(), "Saved controller coordinate");
            test.assertEquals(null, restored.getQuantumController(), "Unloaded controller must be unavailable");
            test.assertTrue(!test.world().isBlockLoaded(test.absolute(remote), false),
                    "Controller lookup synchronously loaded an unloaded chunk");
            return true;
        });
    }

    @GTGameTest(batch = "world")
    public static void fissionKeepsWarmSnapshotThroughPendingLock(GTGameTestHelper test) {
        BlockPos center = new BlockPos(8, 0, 8);
        BlockPos control = center.north(2);
        IBlockState casing = MetaTileEntityFissionReactor.getCasingState();
        String[] slice = { " ### ", "#####", "#####", "#####", " ### " };
        for (int dz = -2; dz <= 2; dz++) {
            for (int dx = -2; dx <= 2; dx++) {
                if (slice[dz + 2].charAt(dx + 2) == '#') {
                    test.setBlock(center.add(dx, 1, dz), casing);
                    test.setBlock(center.add(dx, -1, dz), casing);
                    if (Math.abs(dx) == 2 || Math.abs(dz) == 2) {
                        test.setBlock(center.add(dx, 0, dz), casing);
                    }
                }
            }
        }

        test.setBlock(center, MetaBlocks.FISSION_CASING.getState(BlockFissionCasing.FissionCasingType.FUEL_CHANNEL));
        test.placeMTE(center.south(2), MetaTileEntities.MAINTENANCE_HATCH, EnumFacing.SOUTH);
        test.placeMTE(center.up(), MetaTileEntities.FUEL_ROD_INPUT, EnumFacing.UP);
        test.placeMTE(center.down(), MetaTileEntities.FUEL_ROD_OUTPUT, EnumFacing.DOWN);
        ItemStack fuel = OreDictUnifier.get(OrePrefix.fuelRod, Materials.LEU235);
        test.assertTrue(!fuel.isEmpty(), "Registered LEU-235 fuel rod is required");
        test.insertItem(center.up(), EnumFacing.UP, 0, fuel);
        MetaTileEntityFissionReactor reactor = test.placeMTE(control, MetaTileEntities.FISSION_REACTOR, EnumFacing.NORTH);
        test.formMultiblock(reactor);
        reactor.setControlRodInsertion(0.45);

        NBTTagCompound tileData = test.tile(control).writeToNBT(new NBTTagCompound());
        NBTTagCompound controllerData = tileData.getCompoundTag("MetaTileEntity");
        NBTTagCompound warm = controllerData.getCompoundTag("transientData");
        warm.setDouble("Temperature", 650.0);
        warm.setDouble("PrevTemperature", 649.0);
        warm.setBoolean("IsOn", true);
        controllerData.setBoolean("locked", true);
        NBTTagCompound expectedSnapshot = warm.copy();
        MetaTileEntityHolder reloaded = (MetaTileEntityHolder) test.replaceTile(control, tileData);
        MetaTileEntityFissionReactor pending = (MetaTileEntityFissionReactor) reloaded.getMetaTileEntity();
        test.formMultiblock(pending);

        test.succeedWhen(() -> {
            NBTTagCompound saved = pending.writeToNBT(new NBTTagCompound());
            test.assertTrue(saved.getBoolean("locked"), "A lock requested by saved NBT must survive every write");
            test.assertEquals(0.45, pending.getControlRodInsertion(), "Control rod insertion was lost");
            if (!pending.isLocked()) {
                test.assertEquals(expectedSnapshot, saved.getCompoundTag("transientData"),
                        "The warm snapshot was lost while awaiting the next 20-tick lock cycle");
                return false;
            }
            // The lock tick advances the simulation, so compare against a value well above ambient.
            double restoredTemperature = saved.getCompoundTag("transientData").getDouble("Temperature");
            test.assertTrue(restoredTemperature > 400.0,
                    "The 650 K snapshot restored at " + restoredTemperature + " K");
            return true;
        });
    }
}
