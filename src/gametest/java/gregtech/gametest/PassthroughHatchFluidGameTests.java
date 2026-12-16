package gregtech.gametest;

import gregtech.api.cover.Cover;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.MetaTileEntityHolder;
import gregtech.api.util.virtualregistry.EntryTypes;
import gregtech.api.util.virtualregistry.VirtualEnderRegistry;
import gregtech.api.util.virtualregistry.VirtualEntry;
import gregtech.common.covers.CoverConveyor;
import gregtech.common.covers.detector.CoverDetectorItem;
import gregtech.common.covers.detector.CoverDetectorItemAdvanced;
import gregtech.common.covers.ender.CoverEnderItemLink;
import gregtech.common.metatileentities.MetaTileEntities;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityEnergyHatch;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityPassthroughHatchFluid;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityPassthroughHatchItem;
import gregtech.common.metatileentities.storage.MetaTileEntityQuantumChest;
import gregtech.common.metatileentities.storage.MetaTileEntityQuantumStorageController;

import net.minecraft.block.BlockHopper;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntityHopper;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;

import java.util.UUID;

public final class PassthroughHatchFluidGameTests {

    private static final UUID LEGACY_PLACER = new UUID(0L, 6001L);

    @GTGameTest(batch = "world")
    public static void advancedDetectorClearsStaleSignalOnFluidHatch(GTGameTestHelper test) {
        BlockPos hatchPos = new BlockPos(8, 0, 8);
        BlockPos lampPos = hatchPos.east();
        test.placeMTE(hatchPos, MetaTileEntities.PASSTHROUGH_HATCH_FLUID, EnumFacing.NORTH);

        NBTTagCompound coverTag = advancedDetectorTag(EnumFacing.EAST, 15, false, false, 0L, 1L);
        MetaTileEntity reloaded = attachLegacyCoverAndReload(test, hatchPos, coverTag);
        Cover initial = reloaded.getCoverAtSide(EnumFacing.EAST);
        test.assertTrue(initial instanceof CoverDetectorItemAdvanced, "Advanced item detector did not survive reload");
        test.assertEquals(15, initial.getRedstoneSignalOutput(), "Initial legacy redstone signal should load as 15");

        test.runAtTick(40, () -> test.setBlock(lampPos, Blocks.REDSTONE_LAMP.getDefaultState()));
        test.runAtTick(45, () -> {
            MetaTileEntity current = ((MetaTileEntityHolder) test.tile(hatchPos)).getMetaTileEntity();
            Cover cover = current.getCoverAtSide(EnumFacing.EAST);
            test.assertTrue(cover instanceof CoverDetectorItemAdvanced, "Advanced item detector missing");
            test.assertEquals(0, cover.getRedstoneSignalOutput(), "Stale advanced detector signal was not cleared");
            test.assertEquals(Blocks.REDSTONE_LAMP, test.world().getBlockState(test.absolute(lampPos)).getBlock(),
                    "Lamp should stay unlit after stale advanced detector signal clears");
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world")
    public static void advancedDetectorLightsLampOnPopulatedCrate(GTGameTestHelper test) {
        BlockPos cratePos = new BlockPos(8, 0, 8);
        BlockPos lampPos = cratePos.east();
        test.placeMTE(cratePos, MetaTileEntities.STEEL_CRATE, EnumFacing.NORTH);
        test.insertItem(cratePos, EnumFacing.UP, 0, new ItemStack(Items.IRON_INGOT, 1));

        NBTTagCompound coverTag = advancedDetectorTag(EnumFacing.EAST, 0, false, false, 0L, 1L);
        attachLegacyCoverAndReload(test, cratePos, coverTag);
        test.setBlock(lampPos, Blocks.REDSTONE_LAMP.getDefaultState());

        test.runAtTick(40, () -> {
            MetaTileEntity current = ((MetaTileEntityHolder) test.tile(cratePos)).getMetaTileEntity();
            Cover cover = current.getCoverAtSide(EnumFacing.EAST);
            test.assertTrue(cover instanceof CoverDetectorItemAdvanced, "Advanced item detector missing on crate");
            test.assertEquals(15, cover.getRedstoneSignalOutput(), "Crate detector should emit signal 15");
            test.assertEquals(Blocks.LIT_REDSTONE_LAMP, test.world().getBlockState(test.absolute(lampPos)).getBlock(),
                    "Lamp adjacent to populated crate detector should light");
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world")
    public static void enderItemLinkTransfersOnItemHost(GTGameTestHelper test) {
        BlockPos importCratePos = new BlockPos(6, 0, 8);
        BlockPos exportCratePos = new BlockPos(10, 0, 8);
        test.placeMTE(importCratePos, MetaTileEntities.STEEL_CRATE, EnumFacing.NORTH);
        test.placeMTE(exportCratePos, MetaTileEntities.STEEL_CRATE, EnumFacing.NORTH);

        int importFreq = 0x00601003;
        int exportFreq = 0x00601004;
        IItemHandler importChannel = channelFor(test, importFreq);
        IItemHandler exportChannel = channelFor(test, exportFreq);
        exportChannel.insertItem(0, new ItemStack(Items.GOLD_INGOT, 4), false);

        test.insertItem(importCratePos, EnumFacing.UP, 0, new ItemStack(Items.IRON_INGOT, 4));
        attachLegacyCoverAndReload(test, importCratePos,
                enderLinkTag(EnumFacing.EAST, CoverConveyor.ConveyorMode.IMPORT, importFreq));
        attachLegacyCoverAndReload(test, exportCratePos,
                enderLinkTag(EnumFacing.EAST, CoverConveyor.ConveyorMode.EXPORT, exportFreq));

        test.runAtTick(30, () -> {
            IItemHandler importHost = test.tile(importCratePos)
                    .getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.UP);
            IItemHandler exportHost = test.tile(exportCratePos)
                    .getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.UP);
            test.assertEquals(0, countItem(importHost, Items.IRON_INGOT), "Import crate should empty");
            test.assertEquals(4, countItem(importChannel, Items.IRON_INGOT), "Import channel should receive ingots");
            test.assertEquals(0, countItem(exportChannel, Items.GOLD_INGOT), "Export channel should empty");
            test.assertEquals(4, countItem(exportHost, Items.GOLD_INGOT), "Export crate should receive ingots");
            removeChannel(importFreq);
            removeChannel(exportFreq);
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world")
    public static void fluidHatchRejectsSideHopperFeed(GTGameTestHelper test) {
        BlockPos hatchPos = new BlockPos(8, 0, 8);
        BlockPos hopperPos = hatchPos.west();
        test.placeMTE(hatchPos, MetaTileEntities.PASSTHROUGH_HATCH_FLUID, EnumFacing.NORTH);
        test.setBlock(hopperPos, Blocks.HOPPER.getDefaultState().withProperty(BlockHopper.FACING, EnumFacing.EAST));
        TileEntityHopper hopper = (TileEntityHopper) test.tile(hopperPos);
        hopper.setInventorySlotContents(0, new ItemStack(Items.IRON_INGOT, 1));

        test.runAtTick(28, () -> {
            ItemStack inHopper = ((TileEntityHopper) test.tile(hopperPos)).getStackInSlot(0);
            test.assertEquals(Items.IRON_INGOT, inHopper.getItem(), "Hopper lost ingot before reload");
            test.assertEquals(1, inHopper.getCount(), "Hopper ingot count changed before reload");

            MetaTileEntityHolder reloadedHolder = (MetaTileEntityHolder) test.saveAndReloadTile(hatchPos);
            MetaTileEntityPassthroughHatchFluid reloaded =
                    (MetaTileEntityPassthroughHatchFluid) reloadedHolder.getMetaTileEntity();
            test.assertEquals(0, reloaded.getItemInventory().getSlots(), "Reloaded fluid hatch must have 0 item slots");
            test.assertEquals(null, reloaded.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.WEST),
                    "Reloaded fluid hatch must expose null item capability");
        });
        test.runAtTick(40, () -> {
            ItemStack afterReload = ((TileEntityHopper) test.tile(hopperPos)).getStackInSlot(0);
            test.assertEquals(Items.IRON_INGOT, afterReload.getItem(), "Hopper lost ingot after reload");
            test.assertEquals(1, afterReload.getCount(), "Hopper ingot count changed after reload");
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world")
    public static void fluidHatchTransfersWaterAndRespectsWorkingToggle(GTGameTestHelper test) {
        BlockPos hatchPos = new BlockPos(8, 0, 8);
        BlockPos frontDrumPos = hatchPos.north();
        BlockPos backDrumPos = hatchPos.south();
        MetaTileEntityPassthroughHatchFluid hatch = test.placeMTE(
                hatchPos, MetaTileEntities.PASSTHROUGH_HATCH_FLUID, EnumFacing.NORTH);
        test.placeMTE(frontDrumPos, MetaTileEntities.STEEL_DRUM, EnumFacing.NORTH);
        test.placeMTE(backDrumPos, MetaTileEntities.STEEL_DRUM, EnumFacing.NORTH);
        test.fillFluid(frontDrumPos, EnumFacing.UP, new FluidStack(FluidRegistry.WATER, 4000));

        test.runAtTick(15, () -> {
            test.assertEquals(0, waterAmount(test, frontDrumPos), "Front drum should drain into passthrough hatch");
            test.assertEquals(0, fluidAmount(hatch.getFluidInventory()), "Hatch buffer should empty into back drum");
            test.assertEquals(4000, waterAmount(test, backDrumPos), "Back drum should conserve all transferred water");

            hatch.setWorkingEnabled(false);
            test.fillFluid(frontDrumPos, EnumFacing.UP, new FluidStack(FluidRegistry.WATER, 2000));
        });
        test.runAtTick(30, () -> {
            test.assertEquals(2000, waterAmount(test, frontDrumPos), "Disabled hatch must not pull front water");
            test.assertEquals(0, fluidAmount(hatch.getFluidInventory()), "Disabled hatch buffer must remain empty");
            test.assertEquals(4000, waterAmount(test, backDrumPos), "Disabled hatch must not push additional water");
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world")
    public static void itemHatchAcceptsFrontHopperFeedAndReloads(GTGameTestHelper test) {
        BlockPos hatchPos = new BlockPos(8, 0, 8);
        BlockPos hopperPos = hatchPos.north();
        MetaTileEntityPassthroughHatchItem itemHatch = test.placeMTE(
                hatchPos, MetaTileEntities.PASSTHROUGH_HATCH_ITEM, EnumFacing.NORTH);
        itemHatch.setWorkingEnabled(false);
        test.setBlock(hopperPos, Blocks.HOPPER.getDefaultState().withProperty(BlockHopper.FACING, EnumFacing.SOUTH));
        TileEntityHopper hopper = (TileEntityHopper) test.tile(hopperPos);
        hopper.setInventorySlotContents(0, new ItemStack(Items.IRON_INGOT, 1));

        test.runAtTick(30, () -> {
            test.assertTrue(((TileEntityHopper) test.tile(hopperPos)).getStackInSlot(0).isEmpty(),
                    "Hopper should actively push ingot into disabled item passthrough hatch front");
            MetaTileEntityHolder reloadedHolder = (MetaTileEntityHolder) test.saveAndReloadTile(hatchPos);
            MetaTileEntityPassthroughHatchItem reloaded =
                    (MetaTileEntityPassthroughHatchItem) reloadedHolder.getMetaTileEntity();
            IItemHandler back = reloaded.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.SOUTH);
            test.assertTrue(back != null, "Item passthrough hatch back capability missing");
            test.assertEquals(1, countItem(back, Items.IRON_INGOT), "Item hatch lost ingot across reload");
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world", timeoutTicks = 200)
    public static void latchedAdvancedDetectorPreservesStateAcrossQuantumOutage(GTGameTestHelper test) {
        BlockPos pos = new BlockPos(8, 0, 8);
        test.placeMTE(pos, MetaTileEntities.QUANTUM_STORAGE_CONTROLLER, EnumFacing.NORTH);
        MetaTileEntityEnergyHatch power = test.placeMTE(pos.west(), MetaTileEntities.ENERGY_INPUT_HATCH[2],
                EnumFacing.NORTH);
        power.getEnergyContainer().setEnergyStored(10_000);
        test.placeMTE(pos.up(), MetaTileEntities.QUANTUM_STORAGE_EXTENDER, EnumFacing.NORTH);
        MetaTileEntityQuantumChest chest = test.placeMTE(pos.up(2), MetaTileEntities.QUANTUM_CHEST[0],
                EnumFacing.NORTH);
        chest.getExportItems().setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 40));

        MetaTileEntityQuantumStorageController controller = (MetaTileEntityQuantumStorageController)
                attachLegacyCoverAndReload(test, pos, advancedDetectorTag(EnumFacing.EAST, 15, false, true, 10L, 30L));
        controller.rebuildNetwork();

        test.runAtTick(35, () -> {
            test.assertTrue(controller.isPowered(), "Quantum controller should be powered initially");
            test.assertEquals(0, controller.getCoverAtSide(EnumFacing.EAST).getRedstoneSignalOutput(),
                    "Latched detector should drop to 0 at 40 items");
            chest.getExportItems().setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 20));
        });
        test.runAtTick(60, () -> {
            test.assertEquals(0, controller.getCoverAtSide(EnumFacing.EAST).getRedstoneSignalOutput(),
                    "Latched detector should hold 0 at 20 items");
            power.getEnergyContainer().setEnergyStored(0);
        });
        test.runAtTick(95, () -> {
            test.assertTrue(!controller.isPowered(), "Quantum controller should lose power during outage");
            test.assertEquals(null, controller.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null),
                    "Unpowered quantum controller should expose null item capability");
            test.assertEquals(0, controller.getCoverAtSide(EnumFacing.EAST).getRedstoneSignalOutput(),
                    "Latched detector must not trip during transient quantum power outage");
            power.getEnergyContainer().setEnergyStored(10_000);
        });
        test.runAtTick(130, () -> {
            test.assertTrue(controller.isPowered(), "Quantum controller should recover after power returns");
            test.assertEquals(0, controller.getCoverAtSide(EnumFacing.EAST).getRedstoneSignalOutput(),
                    "Latched detector must remain 0 after quantum power recovery");
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world")
    public static void legacyEnderItemLinkExportConservesChannelOnFluidHatch(GTGameTestHelper test) {
        verifyLegacyEnderLinkOnFluidHatch(test, CoverConveyor.ConveyorMode.EXPORT, 0x00601002, 3);
    }

    @GTGameTest(batch = "world")
    public static void legacyEnderItemLinkImportSurvivesFluidHatchUpgrade(GTGameTestHelper test) {
        verifyLegacyEnderLinkOnFluidHatch(test, CoverConveyor.ConveyorMode.IMPORT, 0x00601001, 2);
    }

    @GTGameTest(batch = "world")
    public static void normalDetectorClearsStaleSignalAfterUninvertingOnFluidHatch(GTGameTestHelper test) {
        BlockPos hatchPos = new BlockPos(8, 0, 8);
        BlockPos lampPos = hatchPos.east();
        test.placeMTE(hatchPos, MetaTileEntities.PASSTHROUGH_HATCH_FLUID, EnumFacing.NORTH);

        NBTTagCompound coverTag = normalDetectorTag(EnumFacing.EAST, 15, true);
        MetaTileEntity reloaded = attachLegacyCoverAndReload(test, hatchPos, coverTag);
        Cover initial = reloaded.getCoverAtSide(EnumFacing.EAST);
        test.assertTrue(initial instanceof CoverDetectorItem && !(initial instanceof CoverDetectorItemAdvanced),
                "Normal item detector did not survive reload");
        test.assertEquals(15, initial.getRedstoneSignalOutput(), "Initial inverted detector signal should load as 15");

        initial.onScrewdriverClick(FakePlayerFactory.getMinecraft(test.world()), EnumHand.MAIN_HAND, null);

        test.runAtTick(40, () -> test.setBlock(lampPos, Blocks.REDSTONE_LAMP.getDefaultState()));
        test.runAtTick(45, () -> {
            MetaTileEntity current = ((MetaTileEntityHolder) test.tile(hatchPos)).getMetaTileEntity();
            Cover cover = current.getCoverAtSide(EnumFacing.EAST);
            test.assertTrue(cover instanceof CoverDetectorItem, "Normal item detector missing");
            test.assertEquals(0, cover.getRedstoneSignalOutput(), "Uninverted detector stale signal was not cleared");
            test.assertEquals(Blocks.REDSTONE_LAMP, test.world().getBlockState(test.absolute(lampPos)).getBlock(),
                    "Lamp should stay unlit after normal detector uninverts");
        });
        test.succeedWhen(() -> true);
    }

    private static void verifyLegacyEnderLinkOnFluidHatch(GTGameTestHelper test, CoverConveyor.ConveyorMode mode,
                                                          int frequency, int seededIngots) {
        BlockPos hatchPos = new BlockPos(8, 0, 8);
        test.placeMTE(hatchPos, MetaTileEntities.PASSTHROUGH_HATCH_FLUID, EnumFacing.NORTH);
        IItemHandler channel = channelFor(test, frequency);
        channel.insertItem(0, new ItemStack(Items.IRON_INGOT, seededIngots), false);

        MetaTileEntity reloaded = attachLegacyCoverAndReload(test, hatchPos,
                enderLinkTag(EnumFacing.EAST, mode, frequency));
        assertEnderLinkAttached(test, reloaded, EnumFacing.EAST, mode, seededIngots);

        test.runAtTick(30, () -> {
            MetaTileEntity current = ((MetaTileEntityHolder) test.tile(hatchPos)).getMetaTileEntity();
            assertEnderLinkAttached(test, current, EnumFacing.EAST, mode, seededIngots);
            test.assertEquals(seededIngots, countItem(channel, Items.IRON_INGOT), "Channel items were not conserved");
            removeChannel(frequency);
        });
        test.succeedWhen(() -> true);
    }

    private static MetaTileEntity attachLegacyCoverAndReload(GTGameTestHelper test, BlockPos pos,
                                                             NBTTagCompound coverTag) {
        NBTTagCompound holderNbt = test.tile(pos).writeToNBT(new NBTTagCompound());
        NBTTagCompound mteNbt = holderNbt.getCompoundTag("MetaTileEntity");
        NBTTagList covers = mteNbt.getTagList("Covers", Constants.NBT.TAG_COMPOUND);
        covers.appendTag(coverTag);
        mteNbt.setTag("Covers", covers);

        test.replaceTile(pos, holderNbt);
        MetaTileEntityHolder reloadedHolder = (MetaTileEntityHolder) test.saveAndReloadTile(pos);
        return reloadedHolder.getMetaTileEntity();
    }

    private static NBTTagCompound enderLinkTag(EnumFacing side, CoverConveyor.ConveyorMode mode, int frequency) {
        NBTTagCompound coverTag = new NBTTagCompound();
        coverTag.setString("CoverId", "gregtech:ender_item_link");
        coverTag.setByte("Side", (byte) side.getIndex());
        coverTag.setInteger("ConveyorMode", mode.ordinal());
        coverTag.setTag("Filter", new NBTTagCompound());
        coverTag.setBoolean("WorkingAllowed", true);
        coverTag.setBoolean("IOAllowed", true);
        coverTag.setBoolean("Private", false);
        coverTag.setString("PlacedUUID", LEGACY_PLACER.toString());
        coverTag.setInteger("Frequency", frequency);
        return coverTag;
    }

    private static NBTTagCompound normalDetectorTag(EnumFacing side, int redstoneSignal, boolean inverted) {
        NBTTagCompound coverTag = new NBTTagCompound();
        coverTag.setString("CoverId", "gregtech:item_detector");
        coverTag.setByte("Side", (byte) side.getIndex());
        coverTag.setInteger("RedstoneSignal", redstoneSignal);
        coverTag.setBoolean("isInverted", inverted);
        return coverTag;
    }

    private static NBTTagCompound advancedDetectorTag(EnumFacing side, int redstoneSignal, boolean inverted,
                                                      boolean latched, long min, long max) {
        NBTTagCompound coverTag = new NBTTagCompound();
        coverTag.setString("CoverId", "gregtech:item_detector_advanced");
        coverTag.setByte("Side", (byte) side.getIndex());
        coverTag.setInteger("RedstoneSignal", redstoneSignal);
        coverTag.setBoolean("isInverted", inverted);
        coverTag.setBoolean("isLatched", latched);
        coverTag.setLong("min", min);
        coverTag.setLong("max", max);
        coverTag.setTag("filter", new NBTTagCompound());
        return coverTag;
    }

    private static void assertEnderLinkAttached(GTGameTestHelper test, MetaTileEntity mte, EnumFacing side,
                                                CoverConveyor.ConveyorMode mode, int expectedIngots) {
        Cover cover = mte.getCoverAtSide(side);
        test.assertTrue(cover instanceof CoverEnderItemLink, "CoverEnderItemLink did not survive reload");
        CoverEnderItemLink link = (CoverEnderItemLink) cover;
        test.assertEquals(mode, link.getConveyorMode(), "Unexpected CoverEnderItemLink mode");
        test.assertTrue(link.isWorkingEnabled() && link.isIOEnabled(), "CoverEnderItemLink should stay enabled");
        IItemHandler channel = link.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
        test.assertEquals(expectedIngots, countItem(channel, Items.IRON_INGOT), "Linked channel count mismatch");
    }

    private static String channelKey(int frequency) {
        return "EILink#" + VirtualEntry.formatColor(frequency);
    }

    private static IItemHandler channelFor(GTGameTestHelper test, int frequency) {
        String key = channelKey(frequency);
        boolean exists = VirtualEnderRegistry.hasEntry(null, EntryTypes.ENDER_ITEM, key);
        test.assertTrue(!exists, "Test channel already existed before test: " + key);
        return VirtualEnderRegistry.getOrCreateEntry(null, EntryTypes.ENDER_ITEM, key);
    }

    private static void removeChannel(int frequency) {
        VirtualEnderRegistry.tryDeleteEntry(null, EntryTypes.ENDER_ITEM, channelKey(frequency), e -> true);
    }

    private static int countItem(IItemHandler handler, Item item) {
        int total = 0;
        for (int i = 0; i < handler.getSlots(); i++) {
            ItemStack stack = handler.getStackInSlot(i);
            if (!stack.isEmpty() && stack.getItem() == item) {
                total += stack.getCount();
            }
        }
        return total;
    }

    private static int waterAmount(GTGameTestHelper test, BlockPos pos) {
        IFluidHandler handler = test.tile(pos).getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY,
                EnumFacing.UP);
        test.assertTrue(handler != null, "Missing fluid handler at " + pos);
        return fluidAmount(handler);
    }

    private static int fluidAmount(IFluidHandler handler) {
        int total = 0;
        for (IFluidTankProperties prop : handler.getTankProperties()) {
            FluidStack contents = prop.getContents();
            if (contents != null && contents.getFluid() == FluidRegistry.WATER) {
                total += contents.amount;
            }
        }
        return total;
    }
}
