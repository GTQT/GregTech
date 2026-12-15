package gregtech.gametest;

import gregtech.api.cover.CoverDefinition;
import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.api.util.GTLog;
import gregtech.api.util.virtualregistry.VirtualContainerRegistry;
import gregtech.common.ConfigHolder;
import gregtech.common.covers.CoverItemFilter;
import gregtech.common.covers.ItemFilterMode;
import gregtech.common.covers.ender.CoverEnderItemLink;
import gregtech.common.covers.filter.SimpleItemFilter;
import gregtech.common.items.MetaItems;
import gregtech.common.items.ToolItems;
import gregtech.common.metatileentities.MetaTileEntities;
import gregtech.common.metatileentities.storage.MetaTileEntityBuffer;
import gregtech.common.metatileentities.workbench.MetaTileEntityWorkbench;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemMap;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.RecipesMapExtending;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.storage.MapData;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;

import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.List;
import java.util.Map;

import static gregtech.gametest.WorkbenchGameTests.clickOutput;
import static gregtech.gametest.WorkbenchGameTests.withWorkbench;

public final class WorkbenchSharedEnderAndMapGameTests {

    private static final BlockPos BENCH = new BlockPos(8, 0, 8);
    private static final ResourceLocation ENDER_ITEM_LINK_ID = new ResourceLocation("gregtech", "ender_item_link");

    // Unique public test channels (never reusing 0xFFFFFFFF or PassthroughHatchFluidGameTests 0x00601001-0x00601004)
    private static final int FREQ_A1_NORMAL = 0x64AB0001;
    private static final int FREQ_A1_SHIFT = 0x64AB0002;
    private static final int FREQ_A2_NORMAL = 0x64AB0003;
    private static final int FREQ_A2_SHIFT = 0x64AB0004;
    private static final int FREQ_A3_NORMAL = 0x64AB0005;
    private static final int FREQ_A3_SHIFT = 0x64AB0006;
    private static final int FREQ_A4_NORMAL_N = 0x64AB0007;
    private static final int FREQ_A4_NORMAL_S = 0x64AB0008;
    private static final int FREQ_A4_SHIFT_N = 0x64AB0009;
    private static final int FREQ_A4_SHIFT_S = 0x64AB000A;
    private static final int FREQ_A5_NORMAL = 0x64AB000B;
    private static final int FREQ_A5_SHIFT = 0x64AB000C;
    private static final int FREQ_B1 = 0x64AB0011;
    private static final int FREQ_B2 = 0x64AB0012;
    private static final int FREQ_B3 = 0x64AB0013;
    private static final int FREQ_B4 = 0x64AB0014;

    // ==================== Part A: Dual-entry same-channel CoverEnderItemLink 1-tool bypass ====================

    @GTGameTest(batch = "world.workbench")
    public static void partA1_singleEntryOneNeutroniumWrench_normalClick(GTGameTestHelper test) throws IOException {
        runPartASingleChannel(test, "A1-normal", FREQ_A1_NORMAL, false, Materials.Neutronium, 1, false, false);
    }

    @GTGameTest(batch = "world.workbench")
    public static void partA1_singleEntryOneNeutroniumWrench_shiftClick(GTGameTestHelper test) throws IOException {
        runPartASingleChannel(test, "A1-shift", FREQ_A1_SHIFT, false, Materials.Neutronium, 1, true, false);
    }

    @GTGameTest(batch = "world.workbench")
    public static void partA2_dualEntrySameChannelOneNeutroniumWrench_normalClick(GTGameTestHelper test)
            throws IOException {
        runPartASingleChannel(test, "A2-normal", FREQ_A2_NORMAL, true, Materials.Neutronium, 1, false, false);
    }

    @GTGameTest(batch = "world.workbench")
    public static void partA2_dualEntrySameChannelOneNeutroniumWrench_shiftClick(GTGameTestHelper test)
            throws IOException {
        runPartASingleChannel(test, "A2-shift", FREQ_A2_SHIFT, true, Materials.Neutronium, 1, true, false);
    }

    @GTGameTest(batch = "world.workbench")
    public static void partA3_dualEntrySameChannelTwoNeutroniumWrenches_normalClick(GTGameTestHelper test)
            throws IOException {
        runPartASingleChannel(test, "A3-normal", FREQ_A3_NORMAL, true, Materials.Neutronium, 2, false, true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void partA3_dualEntrySameChannelTwoNeutroniumWrenches_shiftClick(GTGameTestHelper test)
            throws IOException {
        runPartASingleChannel(test, "A3-shift", FREQ_A3_SHIFT, true, Materials.Neutronium, 2, true, true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void partA4_dualEntryDifferentChannelsOneWrenchEach_normalClick(GTGameTestHelper test)
            throws IOException {
        runPartADifferentChannels(test, "A4-normal", FREQ_A4_NORMAL_N, FREQ_A4_NORMAL_S, false);
    }

    @GTGameTest(batch = "world.workbench")
    public static void partA4_dualEntryDifferentChannelsOneWrenchEach_shiftClick(GTGameTestHelper test)
            throws IOException {
        runPartADifferentChannels(test, "A4-shift", FREQ_A4_SHIFT_N, FREQ_A4_SHIFT_S, true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void partA5_dualEntrySameChannelOneSteelWrench_normalClick(GTGameTestHelper test) throws IOException {
        runPartASingleChannel(test, "A5-normal", FREQ_A5_NORMAL, true, Materials.Steel, 1, false, false);
    }

    @GTGameTest(batch = "world.workbench")
    public static void partA5_dualEntrySameChannelOneSteelWrench_shiftClick(GTGameTestHelper test) throws IOException {
        runPartASingleChannel(test, "A5-shift", FREQ_A5_SHIFT, true, Materials.Steel, 1, true, false);
    }

    private static void runPartASingleChannel(GTGameTestHelper test, String label, int frequency, boolean dualEntry,
                                              Material toolMaterial, int wrenchCount, boolean shift,
                                              boolean expectSuccess) throws IOException {
        assertChannelAbsent(test, frequency);
        boolean prevToolSounds = ConfigHolder.client.toolCraftingSounds;
        ConfigHolder.client.toolCraftingSounds = false;
        try {
            IItemHandler northChannel = attachEnderLinkBuffer(test, EnumFacing.NORTH, frequency);
            IItemHandler southChannel = dualEntry ? attachEnderLinkBuffer(test, EnumFacing.SOUTH, frequency) : null;

            ItemStack wrenchTemplate = ToolItems.COMBINATION_WRENCH.get(toolMaterial);
            for (int i = 0; i < wrenchCount; i++) {
                test.assertTrue(northChannel.insertItem(i, wrenchTemplate.copy(), false).isEmpty(),
                        label + ": failed to load wrench #" + i);
            }
            if (dualEntry) {
                test.assertTrue(northChannel != southChannel,
                        label + ": dual CoverEnderItemLink should expose two distinct shims");
                test.assertTrue(ItemStack.areItemStacksEqual(wrenchTemplate, southChannel.getStackInSlot(0)),
                        label + ": south CoverEnderItemLink did not mirror shared channel");
            }

            ItemStack bronzePlate = OreDictUnifier.get(OrePrefix.plate, Materials.Bronze);
            ItemStack expectedPipe = OreDictUnifier.get(OrePrefix.pipeSmallFluid, Materials.Bronze);
            MetaTileEntityWorkbench bench = test.placeMTE(BENCH, MetaTileEntities.WORKBENCH, EnumFacing.NORTH);
            bench.getInternalInventory().setStackInSlot(0, bronzePlate.copy());
            bench.getCraftingGrid().setStackInSlot(0, wrenchTemplate.copy());
            bench.getCraftingGrid().setStackInSlot(1, bronzePlate.copy());
            bench.getCraftingGrid().setStackInSlot(2, wrenchTemplate.copy());

            withWorkbench(test, BENCH, (player, output, id, channel) -> {
                player.openContainer.detectAndSendChanges();
                test.assertTrue(ItemStack.areItemStacksEqual(expectedPipe, output.getIngredient()),
                        label + ": expected Small Bronze Fluid Pipe recipe output, got " + output.getIngredient());

                clickOutput(output, id, player.connection, shift);

                int crafted = bench.getItemsCrafted();
                int platesLeft = countMatching(bench.getInternalInventory(), bronzePlate);
                int pipesInInternal = countMatching(bench.getInternalInventory(), expectedPipe);
                int wrenchesInChannel = countMatching(northChannel, wrenchTemplate);
                int totalInChannel = totalCount(northChannel);
                int groundDrops = countGroundDrops(test);
                ItemStack cursor = player.inventory.getItemStack();

                GTLog.logger.info(
                        "[GT64AB-{}] connectedSlots={}, crafted={}, cursor={}, playerInvEmpty={}, platesLeft={}, pipesInInternal={}, wrenchesInChannel={}, totalInChannel={}, wrench0Damage={}, groundDrops={}",
                        label, bench.getConnectedInventory().getSlots(), crafted, cursor, player.inventory.isEmpty(),
                        platesLeft, pipesInInternal, wrenchesInChannel, totalInChannel,
                        northChannel.getStackInSlot(0).getItemDamage(), groundDrops);

                if (expectSuccess) {
                    test.assertEquals(1, crafted, label + ": expected exactly 1 pipe crafted");
                    test.assertEquals(0, platesLeft, label + ": bronze plate should be consumed");
                    if (shift) {
                        test.assertTrue(cursor.isEmpty(), label + ": shift-click cursor should stay empty");
                        test.assertEquals(1, pipesInInternal, label + ": shift-click should place pipe in internal");
                    } else {
                        test.assertTrue(ItemStack.areItemStacksEqual(expectedPipe, cursor),
                                label + ": normal-click cursor should hold Small Bronze Fluid Pipe");
                        test.assertEquals(0, pipesInInternal, label + ": normal-click should not put pipe in internal");
                    }
                } else {
                    test.assertEquals(0, crafted,
                            label + ": craft must be rejected (crafted=" + crafted + ", platesLeft=" + platesLeft +
                                    ", cursor=" + cursor + ", pipesInInternal=" + pipesInInternal + ")");
                    test.assertTrue(cursor.isEmpty(), label + ": rejected craft must leave cursor empty");
                    test.assertEquals(0, pipesInInternal, label + ": rejected craft must not produce pipe in internal");
                    test.assertEquals(1, platesLeft, label + ": bronze plate must be conserved");
                    test.assertTrue(ItemStack.areItemStacksEqual(wrenchTemplate, northChannel.getStackInSlot(0)),
                            label + ": wrench stack in channel must remain completely unchanged");
                }
                test.assertTrue(player.inventory.isEmpty(), label + ": player main inventory must stay empty");
                test.assertEquals(wrenchCount, wrenchesInChannel, label + ": channel wrench count mismatch");
                test.assertEquals(wrenchCount, totalInChannel, label + ": unexpected extra/missing items in channel");
                test.assertEquals(0, totalCount(bench.getToolInventory()), label + ": tool inventory must stay empty");
                test.assertEquals(0, groundDrops, label + ": expected 0 ground drops");
            });
            test.succeedWhen(() -> true);
        } finally {
            ConfigHolder.client.toolCraftingSounds = prevToolSounds;
            removeChannelIfPresent(frequency);
        }
    }

    private static void runPartADifferentChannels(GTGameTestHelper test, String label, int freqNorth, int freqSouth,
                                                  boolean shift) throws IOException {
        assertChannelAbsent(test, freqNorth);
        assertChannelAbsent(test, freqSouth);
        boolean prevToolSounds = ConfigHolder.client.toolCraftingSounds;
        ConfigHolder.client.toolCraftingSounds = false;
        try {
            IItemHandler northChannel = attachEnderLinkBuffer(test, EnumFacing.NORTH, freqNorth);
            IItemHandler southChannel = attachEnderLinkBuffer(test, EnumFacing.SOUTH, freqSouth);

            ItemStack wrenchTemplate = ToolItems.COMBINATION_WRENCH.get(Materials.Neutronium);
            test.assertTrue(northChannel.insertItem(0, wrenchTemplate.copy(), false).isEmpty(),
                    label + ": failed to load north channel wrench");
            test.assertTrue(southChannel.insertItem(0, wrenchTemplate.copy(), false).isEmpty(),
                    label + ": failed to load south channel wrench");

            ItemStack bronzePlate = OreDictUnifier.get(OrePrefix.plate, Materials.Bronze);
            ItemStack expectedPipe = OreDictUnifier.get(OrePrefix.pipeSmallFluid, Materials.Bronze);
            MetaTileEntityWorkbench bench = test.placeMTE(BENCH, MetaTileEntities.WORKBENCH, EnumFacing.NORTH);
            bench.getInternalInventory().setStackInSlot(0, bronzePlate.copy());
            bench.getCraftingGrid().setStackInSlot(0, wrenchTemplate.copy());
            bench.getCraftingGrid().setStackInSlot(1, bronzePlate.copy());
            bench.getCraftingGrid().setStackInSlot(2, wrenchTemplate.copy());

            withWorkbench(test, BENCH, (player, output, id, channel) -> {
                player.openContainer.detectAndSendChanges();
                test.assertTrue(ItemStack.areItemStacksEqual(expectedPipe, output.getIngredient()),
                        label + ": expected Small Bronze Fluid Pipe recipe output, got " + output.getIngredient());

                clickOutput(output, id, player.connection, shift);

                int crafted = bench.getItemsCrafted();
                int platesLeft = countMatching(bench.getInternalInventory(), bronzePlate);
                int pipesInInternal = countMatching(bench.getInternalInventory(), expectedPipe);
                int groundDrops = countGroundDrops(test);
                ItemStack cursor = player.inventory.getItemStack();

                GTLog.logger.info(
                        "[GT64AB-{}] connectedSlots={}, crafted={}, cursor={}, platesLeft={}, pipesInInternal={}, northWrenches={}, southWrenches={}, groundDrops={}",
                        label, bench.getConnectedInventory().getSlots(), crafted, cursor, platesLeft, pipesInInternal,
                        countMatching(northChannel, wrenchTemplate), countMatching(southChannel, wrenchTemplate),
                        groundDrops);

                test.assertEquals(1, crafted, label + ": expected 1 pipe crafted across two distinct channels");
                test.assertEquals(0, platesLeft, label + ": bronze plate should be consumed");
                if (shift) {
                    test.assertTrue(cursor.isEmpty(), label + ": shift-click cursor should stay empty");
                    test.assertEquals(1, pipesInInternal, label + ": shift-click should place pipe in internal");
                } else {
                    test.assertTrue(ItemStack.areItemStacksEqual(expectedPipe, cursor),
                            label + ": normal-click cursor should hold pipe");
                    test.assertEquals(0, pipesInInternal, label + ": normal-click should not put pipe in internal");
                }
                test.assertTrue(player.inventory.isEmpty(), label + ": player main inventory must stay empty");
                test.assertEquals(1, countMatching(northChannel, wrenchTemplate), label + ": north wrench intact");
                test.assertEquals(1, countMatching(southChannel, wrenchTemplate), label + ": south wrench intact");
                test.assertEquals(1, totalCount(northChannel), label + ": north channel total");
                test.assertEquals(1, totalCount(southChannel), label + ": south channel total");
                test.assertEquals(0, groundDrops, label + ": expected 0 ground drops");
            });
            test.succeedWhen(() -> true);
        } finally {
            ConfigHolder.client.toolCraftingSounds = prevToolSounds;
            removeChannelIfPresent(freqNorth);
            removeChannelIfPresent(freqSouth);
        }
    }

    // ==================== Part B: RecipesMapExtending onCreated() MapData / idcounts leak ====================

    @GTGameTest(batch = "world.workbench")
    public static void partB1_singleEntryFourPapersShift_noMapLeak(GTGameTestHelper test) throws IOException {
        runPartBMapExtending(test, "B1-single-4p-shift", FREQ_B1, false, 4, true, false);
    }

    @GTGameTest(batch = "world.workbench")
    public static void partB2_dualEntrySameChannelFourPapersNormal_noMapLeak(GTGameTestHelper test) throws IOException {
        runPartBMapExtending(test, "B2-dual-4p-normal", FREQ_B2, true, 4, false, false);
    }

    @GTGameTest(batch = "world.workbench")
    public static void partB3_dualEntrySameChannelFourPapersShift_noMapLeak(GTGameTestHelper test) throws IOException {
        runPartBMapExtending(test, "B3-dual-4p-shift", FREQ_B3, true, 4, true, false);
    }

    @GTGameTest(batch = "world.workbench")
    public static void partB4_dualEntrySameChannelEightPapersShift_extendsMapCleanly(GTGameTestHelper test)
            throws IOException {
        runPartBMapExtending(test, "B4-dual-8p-shift", FREQ_B4, true, 8, true, true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void partB6_filteredBufferRejectsExtendedMapAfterPreviewMatch_noMapLeak(GTGameTestHelper test)
            throws IOException {
        World world = test.world();
        ItemStack baseMap = ensureScalableBaseMap(test);
        int idBefore = readMapIdCount(world);
        int nextId = idBefore + 1;
        String nextMapName = "map_" + nextId;
        test.assertTrue(idBefore >= 0, "B6: idcounts map counter should be initialized");
        test.assertTrue(world.loadData(MapData.class, nextMapName) == null,
                "B6: " + nextMapName + " already existed before test");

        MetaTileEntityBuffer buffer = test.placeMTE(BENCH.north(), MetaTileEntities.BUFFER[0], EnumFacing.NORTH);
        CoverDefinition filterDef = CoverDefinition.getCoverById(new ResourceLocation("gregtech", "item_filter"));
        test.assertTrue(filterDef != null, "B6: missing item_filter cover definition");
        CoverItemFilter filterCover = (CoverItemFilter) filterDef.createCover(buffer, EnumFacing.SOUTH);
        buffer.addCover(EnumFacing.SOUTH, filterCover);
        SimpleItemFilter filter = new SimpleItemFilter(MetaItems.ITEM_FILTER.getStackForm());
        filter.getFilterReader().setIgnoreDamage(false);
        filter.getFilterReader().setIgnoreNBT(true);
        filter.getFilterReader().setStackInSlot(0, baseMap.copy());
        filterCover.getFilterContainer().setFilter(filter);
        filterCover.setFilterMode(ItemFilterMode.FILTER_INSERT);

        ItemStack previewMap = baseMap.copy();
        NBTTagCompound previewTag = new NBTTagCompound();
        previewTag.setInteger("map_scale_direction", 1);
        previewMap.setTagCompound(previewTag);
        test.assertTrue(filterCover.testItemStack(previewMap),
                "B6: filter must accept preview map_0 with map_scale_direction NBT");
        test.assertTrue(!filterCover.testItemStack(new ItemStack(Items.FILLED_MAP, 1, nextId)),
                "B6: filter must reject extended map with metadata " + nextId);

        MetaTileEntityWorkbench bench = test.placeMTE(BENCH, MetaTileEntities.WORKBENCH, EnumFacing.NORTH);
        bench.getInternalInventory().setStackInSlot(0, new ItemStack(Items.FILLED_MAP, 2, 0));
        bench.getInternalInventory().setStackInSlot(1, new ItemStack(Items.PAPER, 9));
        for (int i = 2; i < bench.getInternalInventory().getSlots(); i++) {
            bench.getInternalInventory().setStackInSlot(i, new ItemStack(Blocks.STONE, 64));
        }
        for (int slot = 0; slot < 9; slot++) {
            bench.getCraftingGrid().setStackInSlot(slot,
                    slot == 4 ? baseMap.copy() : new ItemStack(Items.PAPER));
        }

        withWorkbench(test, BENCH, (player, output, id, channel) -> {
            for (int i = 0; i < 36; i++) {
                player.inventory.setInventorySlotContents(i, new ItemStack(Blocks.STONE, 64));
            }
            player.openContainer.detectAndSendChanges();
            IRecipe matched = bench.getCraftingRecipeLogic().getCachedRecipe();
            test.assertTrue(matched instanceof RecipesMapExtending,
                    "B6: expected RecipesMapExtending, got " + matched);

            clickOutput(output, id, player.connection, true);

            int idAfter = readMapIdCount(world);
            MapData nextData = (MapData) world.loadData(MapData.class, nextMapName);
            int crafted = bench.getItemsCrafted();
            int mapsLeft = countItem(bench.getInternalInventory(), Items.FILLED_MAP);
            int papersLeft = countItem(bench.getInternalInventory(), Items.PAPER);
            int bufferTotal = totalCount(buffer.getExportItems());
            int groundDrops = countGroundDrops(test);

            GTLog.logger.info(
                    "[GT64AB-B6-filter-reject-shift] idcounts(before={}, after={}), nextMapName={}, loadData={}, nextMapScale={}, nextMapDirty={}, crafted={}, mapsLeft={}, papersLeft={}, bufferTotal={}, groundDrops={}",
                    idBefore, idAfter, nextMapName,
                    nextData == null ? "null" : nextData.mapName,
                    nextData == null ? "n/a" : nextData.scale,
                    nextData == null ? "n/a" : nextData.isDirty(),
                    crafted, mapsLeft, papersLeft, bufferTotal, groundDrops);

            test.assertEquals(0, crafted, "B6: shift craft must be rejected");
            test.assertEquals(2, mapsLeft, "B6: maps must remain intact");
            test.assertEquals(9, papersLeft, "B6: papers must remain intact");
            test.assertEquals(0, bufferTotal, "B6: filtered buffer must stay empty");
            test.assertEquals(0, groundDrops, "B6: expected 0 ground drops");
            test.assertEquals(idBefore, idAfter,
                    "B6: idcounts incremented on filtered-buffer reject (before=" + idBefore + ", after=" + idAfter +
                            ", nextMap=" + (nextData == null ? "null" :
                            nextData.mapName + "[scale=" + nextData.scale + ",dirty=" + nextData.isDirty() + "]") +
                            ")");
            test.assertTrue(nextData == null, "B6: leaked MapData " + nextMapName + " on filtered-buffer reject");
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void partB7_emptyInternalSlotShift_extendsMapAndSavesDat(GTGameTestHelper test)
            throws IOException {
        World world = test.world();
        ItemStack baseMap = ensureScalableBaseMap(test);
        int idBefore = readMapIdCount(world);
        int nextId = idBefore + 1;
        String nextMapName = "map_" + nextId;
        test.assertTrue(idBefore >= 0, "B7: idcounts map counter should be initialized");
        test.assertTrue(world.loadData(MapData.class, nextMapName) == null,
                "B7: " + nextMapName + " already existed before test");

        MetaTileEntityWorkbench bench = test.placeMTE(BENCH, MetaTileEntities.WORKBENCH, EnumFacing.NORTH);
        bench.getInternalInventory().setStackInSlot(0, new ItemStack(Items.FILLED_MAP, 2, 0));
        bench.getInternalInventory().setStackInSlot(1, new ItemStack(Items.PAPER, 9));
        bench.getInternalInventory().setStackInSlot(2, ItemStack.EMPTY);
        for (int i = 3; i < bench.getInternalInventory().getSlots(); i++) {
            bench.getInternalInventory().setStackInSlot(i, new ItemStack(Blocks.STONE, 64));
        }
        for (int slot = 0; slot < 9; slot++) {
            bench.getCraftingGrid().setStackInSlot(slot,
                    slot == 4 ? baseMap.copy() : new ItemStack(Items.PAPER));
        }

        withWorkbench(test, BENCH, (player, output, id, channel) -> {
            for (int i = 0; i < 36; i++) {
                player.inventory.setInventorySlotContents(i, new ItemStack(Blocks.STONE, 64));
            }
            player.openContainer.detectAndSendChanges();
            test.assertTrue(bench.getCraftingRecipeLogic().getCachedRecipe() instanceof RecipesMapExtending,
                    "B7: expected RecipesMapExtending");

            clickOutput(output, id, player.connection, true);
            world.getMapStorage().saveAllData();

            int idAfter = readMapIdCount(world);
            MapData nextData = (MapData) world.loadData(MapData.class, nextMapName);
            File savedMapFile = world.getSaveHandler().getMapFileFromName(nextMapName);
            ItemStack internalSlot2 = bench.getInternalInventory().getStackInSlot(2);
            int groundDrops = countGroundDrops(test);

            GTLog.logger.info(
                    "[GT64AB-B7-internal-slot-shift] idcounts(before={}, after={}), nextMapName={}, loadData={}, scale={}, mapFileExists={}, crafted={}, internalSlot2={} (meta={}, tag={}), groundDrops={}",
                    idBefore, idAfter, nextMapName,
                    nextData == null ? "null" : nextData.mapName,
                    nextData == null ? "n/a" : nextData.scale,
                    savedMapFile != null && savedMapFile.isFile(),
                    bench.getItemsCrafted(), internalSlot2, internalSlot2.getMetadata(),
                    internalSlot2.getTagCompound(), groundDrops);

            test.assertEquals(1, bench.getItemsCrafted(), "B7: expected 1 extended map crafted");
            test.assertEquals(1, bench.getInternalInventory().getStackInSlot(0).getCount(), "B7: 1 base map left");
            test.assertEquals(0, bench.getInternalInventory().getStackInSlot(0).getMetadata(), "B7: base map meta 0");
            test.assertEquals(1, countItem(bench.getInternalInventory(), Items.PAPER), "B7: 1 paper left");
            test.assertEquals(Items.FILLED_MAP, internalSlot2.getItem(), "B7: extended map should land in slot 2");
            test.assertEquals(1, internalSlot2.getCount(), "B7: expected 1 output map");
            test.assertEquals(nextId, internalSlot2.getMetadata(), "B7: output map metadata mismatch");
            NBTTagCompound outTag = internalSlot2.getTagCompound();
            test.assertTrue(outTag == null || !outTag.hasKey("map_scale_direction"),
                    "B7: output map must not retain map_scale_direction tag");
            test.assertEquals(idBefore + 1, idAfter, "B7: idcounts must increment by exactly 1");
            test.assertTrue(nextData != null, "B7: " + nextMapName + " must exist");
            test.assertEquals((byte) 1, nextData.scale, "B7: extended map scale must be 1");
            test.assertTrue(world.loadData(MapData.class, "map_" + (nextId + 1)) == null,
                    "B7: must not allocate extra map ID");
            test.assertTrue(savedMapFile != null && savedMapFile.isFile(),
                    "B7: saved " + nextMapName + ".dat must exist on disk");
            test.assertTrue(player.inventory.getItemStack().isEmpty(), "B7: cursor must stay empty");
            test.assertEquals(0, groundDrops, "B7: expected 0 ground drops");
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void partB10_unfilteredAdjacentBufferShift_extendsMapIntoBuffer(GTGameTestHelper test)
            throws IOException {
        World world = test.world();
        ItemStack baseMap = ensureScalableBaseMap(test);
        int idBefore = readMapIdCount(world);
        int nextId = idBefore + 1;
        String nextMapName = "map_" + nextId;
        test.assertTrue(idBefore >= 0, "B10: idcounts map counter should be initialized");
        test.assertTrue(world.loadData(MapData.class, nextMapName) == null,
                "B10: " + nextMapName + " already existed before test");

        MetaTileEntityBuffer buffer = test.placeMTE(BENCH.north(), MetaTileEntities.BUFFER[0], EnumFacing.NORTH);
        MetaTileEntityWorkbench bench = test.placeMTE(BENCH, MetaTileEntities.WORKBENCH, EnumFacing.NORTH);
        bench.getInternalInventory().setStackInSlot(0, new ItemStack(Items.FILLED_MAP, 2, 0));
        bench.getInternalInventory().setStackInSlot(1, new ItemStack(Items.PAPER, 9));
        for (int i = 2; i < bench.getInternalInventory().getSlots(); i++) {
            bench.getInternalInventory().setStackInSlot(i, new ItemStack(Blocks.STONE, 64));
        }
        for (int slot = 0; slot < 9; slot++) {
            bench.getCraftingGrid().setStackInSlot(slot,
                    slot == 4 ? baseMap.copy() : new ItemStack(Items.PAPER));
        }

        withWorkbench(test, BENCH, (player, output, id, channel) -> {
            for (int i = 0; i < 36; i++) {
                player.inventory.setInventorySlotContents(i, new ItemStack(Blocks.STONE, 64));
            }
            player.openContainer.detectAndSendChanges();
            test.assertTrue(bench.getCraftingRecipeLogic().getCachedRecipe() instanceof RecipesMapExtending,
                    "B10: expected RecipesMapExtending");

            clickOutput(output, id, player.connection, true);

            int idAfter = readMapIdCount(world);
            MapData nextData = (MapData) world.loadData(MapData.class, nextMapName);
            ItemStack bufferSlot0 = buffer.getExportItems().getStackInSlot(0);
            int crafted = bench.getItemsCrafted();
            int mapsLeft = countItem(bench.getInternalInventory(), Items.FILLED_MAP);
            int papersLeft = countItem(bench.getInternalInventory(), Items.PAPER);
            int groundDrops = countGroundDrops(test);

            GTLog.logger.info(
                    "[GT64AB-B10-unfiltered-buffer-shift] idcounts(before={}, after={}), nextMapName={}, loadData={}, scale={}, crafted={}, mapsLeft={}, papersLeft={}, bufferSlot0={} (meta={}, tag={}), groundDrops={}",
                    idBefore, idAfter, nextMapName,
                    nextData == null ? "null" : nextData.mapName,
                    nextData == null ? "n/a" : nextData.scale,
                    crafted, mapsLeft, papersLeft, bufferSlot0, bufferSlot0.getMetadata(),
                    bufferSlot0.getTagCompound(), groundDrops);

            test.assertEquals(1, crafted, "B10: unfiltered adjacent buffer should accept shift-crafted extended map");
            test.assertEquals(1, mapsLeft, "B10: 1 base map should remain");
            test.assertEquals(1, papersLeft, "B10: 1 paper should remain");
            test.assertEquals(Items.FILLED_MAP, bufferSlot0.getItem(), "B10: extended map should land in buffer slot 0");
            test.assertEquals(1, bufferSlot0.getCount(), "B10: expected 1 output map");
            test.assertEquals(nextId, bufferSlot0.getMetadata(), "B10: output map metadata mismatch");
            NBTTagCompound outTag = bufferSlot0.getTagCompound();
            test.assertTrue(outTag == null || !outTag.hasKey("map_scale_direction"),
                    "B10: output map must not retain map_scale_direction tag");
            test.assertEquals(idBefore + 1, idAfter, "B10: idcounts must increment by exactly 1");
            test.assertTrue(nextData != null, "B10: " + nextMapName + " must exist");
            test.assertEquals((byte) 1, nextData.scale, "B10: extended map scale must be 1");
            test.assertTrue(world.loadData(MapData.class, "map_" + (nextId + 1)) == null,
                    "B10: must not allocate extra map ID");
            test.assertTrue(player.inventory.getItemStack().isEmpty(), "B10: cursor must stay empty");
            test.assertEquals(0, groundDrops, "B10: expected 0 ground drops");
        });
        test.succeedWhen(() -> true);
    }

    private static void runPartBMapExtending(GTGameTestHelper test, String label, int frequency, boolean dualEntry,
                                             int paperCount, boolean shift, boolean expectSuccess) throws IOException {
        assertChannelAbsent(test, frequency);
        World world = test.world();
        ItemStack baseMap = ensureScalableBaseMap(test);
        int idBefore = readMapIdCount(world);
        int nextId = idBefore + 1;
        String nextMapName = "map_" + nextId;
        test.assertTrue(idBefore >= 0, label + ": idcounts map counter should be initialized (>= 0)");
        test.assertTrue(world.loadData(MapData.class, nextMapName) == null,
                label + ": " + nextMapName + " already existed before test");

        try {
            IItemHandler northChannel = attachEnderLinkBuffer(test, EnumFacing.NORTH, frequency);
            IItemHandler southChannel = dualEntry ? attachEnderLinkBuffer(test, EnumFacing.SOUTH, frequency) : null;
            test.assertTrue(northChannel.insertItem(0, new ItemStack(Items.PAPER, paperCount), false).isEmpty(),
                    label + ": failed to load paper into channel");
            if (dualEntry) {
                test.assertTrue(northChannel != southChannel,
                        label + ": dual CoverEnderItemLink should expose two distinct shims");
                test.assertEquals(paperCount, countItem(southChannel, Items.PAPER),
                        label + ": south CoverEnderItemLink did not mirror paper count");
            }

            MetaTileEntityWorkbench bench = test.placeMTE(BENCH, MetaTileEntities.WORKBENCH, EnumFacing.NORTH);
            bench.getInternalInventory().setStackInSlot(0, baseMap.copy());
            for (int slot = 0; slot < 9; slot++) {
                bench.getCraftingGrid().setStackInSlot(slot,
                        slot == 4 ? baseMap.copy() : new ItemStack(Items.PAPER));
            }

            withWorkbench(test, BENCH, (player, output, id, channel) -> {
                player.openContainer.detectAndSendChanges();
                IRecipe matched = bench.getCraftingRecipeLogic().getCachedRecipe();
                test.assertTrue(matched instanceof RecipesMapExtending,
                        label + ": expected RecipesMapExtending, got " + matched);

                File idcountsFile = world.getSaveHandler().getMapFileFromName("idcounts");
                File nextMapFile = world.getSaveHandler().getMapFileFromName(nextMapName);
                boolean nextMapFileBefore = nextMapFile != null && nextMapFile.isFile();

                clickOutput(output, id, player.connection, shift);

                int idAfter = readMapIdCount(world);
                MapData nextData = (MapData) world.loadData(MapData.class, nextMapName);
                boolean idcountsExists = idcountsFile != null && idcountsFile.isFile();
                boolean nextMapFileAfter = nextMapFile != null && nextMapFile.isFile();
                int crafted = bench.getItemsCrafted();
                int papersAfter = countItem(northChannel, Items.PAPER);
                ItemStack internalSlot0 = bench.getInternalInventory().getStackInSlot(0);
                ItemStack cursor = player.inventory.getItemStack();
                int groundDrops = countGroundDrops(test);

                GTLog.logger.info(
                        "[GT64AB-{}] idcounts(before={}, after={}, fileExists={}), nextMapName={}, loadData={}, nextMapScale={}, nextMapDirty={}, mapFile(before={}, after={}), crafted={}, papersAfter={}, internalSlot0={} (meta={}, tag={}), cursor={}, playerInvEmpty={}, groundDrops={}",
                        label, idBefore, idAfter, idcountsExists, nextMapName,
                        nextData == null ? "null" : nextData.mapName,
                        nextData == null ? "n/a" : nextData.scale,
                        nextData == null ? "n/a" : nextData.isDirty(),
                        nextMapFileBefore, nextMapFileAfter,
                        crafted, papersAfter, internalSlot0, internalSlot0.getMetadata(),
                        internalSlot0.getTagCompound(), cursor, player.inventory.isEmpty(), groundDrops);

                if (expectSuccess) {
                    test.assertEquals(1, crafted, label + ": expected 1 extended map crafted");
                    test.assertEquals(0, papersAfter, label + ": all 8 papers should be consumed");
                    test.assertEquals(idBefore + 1, idAfter, label + ": idcounts must increment by exactly 1");
                    test.assertTrue(nextData != null, label + ": " + nextMapName + " must be created");
                    test.assertEquals((byte) 1, nextData.scale, label + ": extended map scale must be 1");
                    test.assertTrue(world.loadData(MapData.class, "map_" + (nextId + 1)) == null,
                            label + ": must not allocate extra map ID beyond " + nextMapName);
                    test.assertEquals(Items.FILLED_MAP, internalSlot0.getItem(),
                            label + ": shift-crafted extended map should be placed in internal slot 0");
                    test.assertEquals(1, internalSlot0.getCount(), label + ": expected 1 output map");
                    test.assertEquals(nextId, internalSlot0.getMetadata(),
                            label + ": output map metadata should match allocated ID " + nextId);
                    NBTTagCompound outTag = internalSlot0.getTagCompound();
                    test.assertTrue(outTag == null || !outTag.hasKey("map_scale_direction"),
                            label + ": output map must not retain map_scale_direction tag, got " + outTag);
                    test.assertTrue(cursor.isEmpty(), label + ": shift-click cursor should stay empty");
                    test.assertTrue(player.inventory.isEmpty(), label + ": player main inventory should stay empty");
                    test.assertEquals(0, groundDrops, label + ": expected 0 ground drops");
                } else {
                    test.assertEquals(0, crafted, label + ": craft must be rejected");
                    test.assertEquals(paperCount, papersAfter, label + ": papers must be conserved");
                    test.assertTrue(ItemStack.areItemStacksEqual(baseMap, internalSlot0),
                            label + ": base map in internal slot 0 must stay unchanged");
                    test.assertTrue(cursor.isEmpty(), label + ": cursor must stay empty");
                    test.assertTrue(player.inventory.isEmpty(), label + ": player main inventory must stay empty");
                    test.assertEquals(0, groundDrops, label + ": expected 0 ground drops");
                    test.assertEquals(idBefore, idAfter,
                            label + ": idcounts incremented on failed craft (before=" + idBefore + ", after=" +
                                    idAfter + ", idcountsFileExists=" + idcountsExists + ", nextMap=" +
                                    (nextData == null ? "null" :
                                            nextData.mapName + "[scale=" + nextData.scale + ",dirty=" +
                                                    nextData.isDirty() + "]") +
                                    ", mapFileAfter=" + nextMapFileAfter + ")");
                    test.assertTrue(nextData == null,
                            label + ": leaked MapData " + nextMapName + " on failed craft (scale=" +
                                    (nextData == null ? "n/a" : nextData.scale) + ", dirty=" +
                                    (nextData == null ? "n/a" : nextData.isDirty()) + ", mapFileAfter=" +
                                    nextMapFileAfter + ")");
                }
            });
            test.succeedWhen(() -> true);
        } finally {
            removeChannelIfPresent(frequency);
        }
    }

    private static IItemHandler attachEnderLinkBuffer(GTGameTestHelper test, EnumFacing sideFromBench, int frequency) {
        var buffer = test.placeMTE(BENCH.offset(sideFromBench), MetaTileEntities.BUFFER[0], EnumFacing.NORTH);
        EnumFacing coverSide = sideFromBench.getOpposite();
        CoverDefinition definition = CoverDefinition.getCoverById(ENDER_ITEM_LINK_ID);
        test.assertTrue(definition != null, "Missing cover definition: " + ENDER_ITEM_LINK_ID);
        CoverEnderItemLink cover = (CoverEnderItemLink) definition.createCover(buffer, coverSide);
        buffer.addCover(coverSide, cover);
        cover.onAttachment(buffer, coverSide, FakePlayerFactory.getMinecraft(test.world()), ItemStack.EMPTY);
        cover.updateColor(String.format("%08X", frequency));
        test.assertTrue(!cover.isIOEnabled(), "CoverEnderItemLink IOAllowed must be false");
        IItemHandler handler = cover.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
        test.assertTrue(handler != null, "CoverEnderItemLink returned null item handler");
        return handler;
    }

    private static ItemStack ensureScalableBaseMap(GTGameTestHelper test) throws IOException {
        World world = test.world();
        MapData existing = (MapData) world.loadData(MapData.class, "map_0");
        if (existing != null) {
            test.assertEquals((byte) 0, existing.scale, "Pre-existing map_0 must have scale 0");
            test.assertTrue(existing.mapDecorations.isEmpty(), "Pre-existing map_0 must not be an exploration map");
            test.assertTrue(readMapIdCount(world) >= 0, "idcounts map counter must be initialized for map_0");
            return new ItemStack(Items.FILLED_MAP, 1, 0);
        }
        ItemStack created = ItemMap.setupNewMap(world, 0.0D, 0.0D, (byte) 0, true, false);
        test.assertEquals(0, created.getMetadata(), "Expected initial test map to be map_0");
        MapData data = (MapData) world.loadData(MapData.class, "map_0");
        test.assertTrue(data != null, "map_0 was not registered in world MapStorage");
        test.assertEquals((byte) 0, data.scale, "map_0 scale must be 0");
        test.assertTrue(data.mapDecorations.isEmpty(), "map_0 must not be an exploration map");
        return created;
    }

    private static int readMapIdCount(World world) throws IOException {
        File idcountsFile = world.getSaveHandler().getMapFileFromName("idcounts");
        if (idcountsFile == null || !idcountsFile.isFile()) {
            return -1;
        }
        try (DataInputStream in = new DataInputStream(new FileInputStream(idcountsFile))) {
            NBTTagCompound tag = CompressedStreamTools.read(in);
            return tag.hasKey("map", Constants.NBT.TAG_SHORT) ? tag.getShort("map") : -1;
        }
    }

    private static String channelKey(int frequency) {
        return "EILink#" + Integer.toHexString(frequency).toUpperCase();
    }

    private static boolean channelExists(int frequency) {
        Map<String, ?> publicMap = VirtualContainerRegistry.getContainerMap().get(null);
        return publicMap != null && publicMap.containsKey(channelKey(frequency));
    }

    private static void assertChannelAbsent(GTGameTestHelper test, int frequency) {
        test.assertTrue(!channelExists(frequency), "Test channel already existed before test: " + channelKey(frequency));
    }

    private static void removeChannelIfPresent(int frequency) {
        if (channelExists(frequency)) {
            VirtualContainerRegistry.delContainer(channelKey(frequency), null, true);
        }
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

    private static int countMatching(IItemHandler handler, ItemStack template) {
        int total = 0;
        for (int i = 0; i < handler.getSlots(); i++) {
            ItemStack stack = handler.getStackInSlot(i);
            if (!stack.isEmpty() && ItemStack.areItemsEqual(stack, template)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    private static int totalCount(IItemHandler handler) {
        int total = 0;
        for (int i = 0; i < handler.getSlots(); i++) {
            total += handler.getStackInSlot(i).getCount();
        }
        return total;
    }

    private static int countGroundDrops(GTGameTestHelper test) {
        AxisAlignedBB plotBox = new AxisAlignedBB(test.origin().add(0, -8, 0), test.origin().add(32, 16, 32));
        List<EntityItem> items = test.world().getEntitiesWithinAABB(EntityItem.class, plotBox);
        return items.size();
    }
}
