package gregtech.common.metatileentities.storage;

import gregtech.common.covers.ItemFilterMode;
import gregtech.common.covers.filter.SimpleItemFilter;
import gregtech.common.metatileentities.storage.QuantumStorageTestHarness.QuantumTestWorld;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static gregtech.common.metatileentities.storage.WorkbenchLiveClickTestSupport.countItem;
import static gregtech.common.metatileentities.storage.WorkbenchLiveClickTestSupport.createHolder;
import static gregtech.common.metatileentities.storage.WorkbenchLiveClickTestSupport.fillInventory;
import static gregtech.common.metatileentities.storage.WorkbenchLiveClickTestSupport.fillPlayerInventory;
import static gregtech.common.metatileentities.storage.WorkbenchLiveClickTestSupport.openSession;
import static gregtech.common.metatileentities.storage.WorkbenchLiveClickTestSupport.setGrid;
import static gregtech.testutil.ItemHandlerTestSupport.filterCover;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class WorkbenchLiveFilterAndOutputSideTest {

    private static final BlockPos ORIGIN = new BlockPos(8, 64, 8);
    private QuantumTestWorld world;

    @BeforeAll
    static void registerRecipes() { WorkbenchLiveClickTestSupport.registerRecipes(); }

    @AfterAll
    static void unregisterRecipes() { WorkbenchLiveClickTestSupport.unregisterRecipes(); }

    @BeforeEach
    void setUp() { world = new QuantumTestWorld(); }

    @AfterEach
    void tearDown() { world.close(); }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void addingAndTogglingExtractFilterOnAdjacentBufferTakesEffectImmediately(boolean useCover) {
        var buffer = new MetaTileEntityBuffer(new ResourceLocation("gregtech", "test63_buffer"), 1);
        world.place(ORIGIN.north(), buffer);
        buffer.getExportItems().setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 3));
        var holder = createHolder(world, ORIGIN, useCover);
        setGrid(holder, Items.IRON_INGOT);
        var session = openSession(holder, false);

        session.click(false);
        assertEquals(Items.IRON_NUGGET, session.player.inventory.getItemStack().getItem());
        assertEquals(2, buffer.getExportItems().getStackInSlot(0).getCount());

        var filter = filterCover(ItemFilterMode.FILTER_EXTRACT, Items.DIAMOND);
        buffer.addCover(EnumFacing.SOUTH, filter);
        session.player.inventory.setItemStack(ItemStack.EMPTY);
        session.click(false);
        assertTrue(session.player.inventory.getItemStack().isEmpty());
        assertEquals(2, buffer.getExportItems().getStackInSlot(0).getCount());

        ((SimpleItemFilter) filter.getFilter()).getFilterReader().setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
        session.click(false);
        assertEquals(Items.IRON_NUGGET, session.player.inventory.getItemStack().getItem());
        assertEquals(1, buffer.getExportItems().getStackInSlot(0).getCount());
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void addingAndUpdatingExtractFilterOnAdjacentQuantumChestTakesEffectImmediately(boolean useCover) {
        var chest = QuantumStorageTestHarness.newChest();
        world.place(ORIGIN.north(), chest);
        chest.getCombinedInventory().insertItem(1, new ItemStack(Items.IRON_INGOT, 3), false);
        var holder = createHolder(world, ORIGIN, useCover);
        setGrid(holder, Items.IRON_INGOT);
        var session = openSession(holder, false);

        var filter = filterCover(ItemFilterMode.FILTER_EXTRACT, Items.DIAMOND);
        chest.addCover(EnumFacing.SOUTH, filter);
        session.click(false);
        assertTrue(session.player.inventory.getItemStack().isEmpty());
        assertEquals(3, chest.getCombinedInventory().getStackInSlot(1).getCount());

        ((SimpleItemFilter) filter.getFilter()).getFilterReader().setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
        session.click(false);
        assertEquals(Items.IRON_NUGGET, session.player.inventory.getItemStack().getItem());
        assertEquals(2, chest.getCombinedInventory().getStackInSlot(1).getCount());

        filter.setFilterMode(ItemFilterMode.FILTER_INSERT);
        session.player.inventory.setItemStack(ItemStack.EMPTY);
        session.click(false);
        assertTrue(session.player.inventory.getItemStack().isEmpty());
        assertEquals(2, chest.getCombinedInventory().getStackInSlot(1).getCount());
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void disablingAllowInputFromOutputSideBlocksReturnAndReenablingRestoresIt(boolean useCover) {
        var chest = QuantumStorageTestHarness.newChest();
        world.place(ORIGIN.north(), chest);
        chest.setFrontFacing(EnumFacing.NORTH);
        chest.setOutputFacing(EnumFacing.SOUTH);
        chest.setAllowInputFromOutputSide(true);
        chest.getCombinedInventory().insertItem(1, new ItemStack(Items.MILK_BUCKET), false);

        var holder = createHolder(world, ORIGIN, useCover);
        holder.getInternalInventory().setStackInSlot(0, new ItemStack(Items.SUGAR, 2));
        holder.getInternalInventory().setStackInSlot(1, new ItemStack(Items.COAL, 2));
        fillInventory(holder.getInternalInventory(), 2, new ItemStack(Blocks.STONE, 64));
        fillInventory(holder.getToolInventory(), 0, new ItemStack(Blocks.STONE, 1));
        setGrid(holder, Items.MILK_BUCKET, Items.SUGAR, Items.COAL);
        var session = openSession(holder, false);
        fillPlayerInventory(session.player, -1);

        chest.setAllowInputFromOutputSide(false);
        session.click(false);
        assertTrue(session.player.inventory.getItemStack().isEmpty());
        assertEquals(1, countItem(chest.getCombinedInventory(), Items.MILK_BUCKET));
        assertEquals(0, countItem(chest.getCombinedInventory(), Items.BUCKET));
        assertEquals(2, holder.getInternalInventory().getStackInSlot(0).getCount());
        assertEquals(2, holder.getInternalInventory().getStackInSlot(1).getCount());

        session.player.inventory.setInventorySlotContents(0, ItemStack.EMPTY);
        session.click(false);
        assertEquals(Items.COOKIE, session.player.inventory.getItemStack().getItem());
        assertEquals(0, countItem(chest.getCombinedInventory(), Items.MILK_BUCKET));
        assertEquals(0, countItem(chest.getCombinedInventory(), Items.BUCKET));
        assertEquals(Items.BUCKET, session.player.inventory.getStackInSlot(0).getItem());

        chest.getCombinedInventory().insertItem(1, new ItemStack(Items.MILK_BUCKET), false);
        fillPlayerInventory(session.player, -1);
        session.player.inventory.setItemStack(ItemStack.EMPTY);
        chest.setAllowInputFromOutputSide(true);
        session.click(false);
        assertEquals(Items.COOKIE, session.player.inventory.getItemStack().getItem());
        assertEquals(1, countItem(chest.getCombinedInventory(), Items.BUCKET));
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void disablingAllowInputFromOutputSideStillAllowsExtractingIngredients(boolean useCover) {
        var chest = QuantumStorageTestHarness.newChest();
        world.place(ORIGIN.north(), chest);
        chest.setFrontFacing(EnumFacing.NORTH);
        chest.setOutputFacing(EnumFacing.SOUTH);
        chest.setAllowInputFromOutputSide(true);
        chest.getCombinedInventory().insertItem(1, new ItemStack(Items.IRON_INGOT, 2), false);

        var holder = createHolder(world, ORIGIN, useCover);
        setGrid(holder, Items.IRON_INGOT);
        var session = openSession(holder, false);

        chest.setAllowInputFromOutputSide(false);
        session.click(false);
        assertEquals(Items.IRON_NUGGET, session.player.inventory.getItemStack().getItem());
        assertEquals(1, countItem(chest.getCombinedInventory(), Items.IRON_INGOT));
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void emptyQuantumControllerAddingMemberChestCraftsImmediately(boolean useCover) {
        var controller = QuantumStorageTestHarness.newController();
        world.place(ORIGIN.north(), controller);
        world.place(ORIGIN.north().west(), QuantumStorageTestHarness.newEnergyHatch(10_000L));
        controller.onPlacement(null);
        controller.update();
        assertTrue(controller.isPowered());

        var holder = createHolder(world, ORIGIN, useCover);
        setGrid(holder, Items.IRON_INGOT);
        var session = openSession(holder, false);
        assertEquals(0, holder.getConnectedInventory().getSlots());

        var chest = QuantumStorageTestHarness.newChest();
        world.place(ORIGIN.north().east(), chest);
        chest.getCombinedInventory().insertItem(1, new ItemStack(Items.IRON_INGOT, 4), false);
        controller.rebuildNetwork();

        session.click(false);
        assertEquals(Items.IRON_NUGGET, session.player.inventory.getItemStack().getItem());
        assertEquals(3, countItem(chest.getCombinedInventory(), Items.IRON_INGOT));
    }
}
