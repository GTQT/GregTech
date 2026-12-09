package gregtech.common.metatileentities.workbench;

import gregtech.api.capability.IQuantumController;
import gregtech.api.capability.impl.ItemHandlerDelegate;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.MetaTileEntityHolder;
import gregtech.api.pipenet.longdist.LongDistanceUnloadQueueAndBoundaryMergeTest.TestWorld;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityEnergyHatch;
import gregtech.common.metatileentities.storage.MetaTileEntityQuantumChest;
import gregtech.common.metatileentities.storage.MetaTileEntityQuantumExtender;
import gregtech.common.metatileentities.storage.MetaTileEntityQuantumProxy;
import gregtech.common.metatileentities.storage.MetaTileEntityQuantumStorageController;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.item.crafting.ShapelessRecipes;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static gregtech.api.pipenet.longdist.LongDistanceUnloadQueueAndBoundaryMergeTest.capability;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class WorkbenchQuantumDeduplicationTest {

    static final ResourceLocation ID = new ResourceLocation("gregtech", "test_workbench_quantum");
    static final BlockPos ORIGIN = new BlockPos(8, 64, 8);
    private Capability<IItemHandler> previousItemCapability;

    @BeforeEach
    void installCapability() {
        previousItemCapability = CapabilityItemHandler.ITEM_HANDLER_CAPABILITY;
        CapabilityItemHandler.ITEM_HANDLER_CAPABILITY = capability();
    }

    @AfterEach
    void restoreCapability() {
        CapabilityItemHandler.ITEM_HANDLER_CAPABILITY = previousItemCapability;
    }

    @Test
    void prefersDirectControllerInEitherScanOrderAndCommitsCrafting() {
        for (boolean proxyFirst : new boolean[] { true, false }) {
            Network network = Network.adjacent(proxyFirst);
            var workbench = place(network.world, ORIGIN, new MetaTileEntityWorkbench(ID));
            ItemHandlerList available = workbench.getAvailableHandlers();
            assertEquals(2, workbench.getConnectedInventory().getSlots());
            assertSame(network.owner.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null),
                    workbench.getConnectedInventory().getBackingHandlers().iterator().next());
            assertEquals(3, workbench.getConnectedInventory().getStackInSlot(0).getCount());

            ItemStack output = new ItemStack(Items.GOLD_INGOT);
            var ingredients = NonNullList.from(Ingredient.EMPTY, Ingredient.fromItem(Items.IRON_INGOT));
            var recipe = new ShapelessRecipes("", output, ingredients);
            ItemStackHandler grid = workbench.getCraftingGrid();
            grid.setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
            var logic = new CraftingRecipeLogic(network.world, available, grid) {
                @Override
                public IRecipe getCachedRecipe() { return recipe; }
            };
            assertEquals(Items.GOLD_INGOT, logic.consumeRecipeItemsWithResult(null).getItem());
            assertEquals(2, network.owner.getHandler().getStackInSlot(0).getCount());
        }
    }

    @Test
    void findsChestBehindSecondProxyWithoutCountingQuantumInventoryTwice() {
        var network = new Network(ORIGIN.north(2).west(2), ORIGIN.north());
        place(network.world, ORIGIN.north(2), new MetaTileEntityQuantumExtender(ID));
        place(network.world, ORIGIN.north(2).west(), new MetaTileEntityQuantumExtender(ID));
        place(network.world, ORIGIN.west(), new MetaTileEntityQuantumProxy(ID));
        place(network.world, ORIGIN.west(2), new MetaTileEntityQuantumExtender(ID));
        place(network.world, ORIGIN.west(2).north(), new MetaTileEntityQuantumExtender(ID));
        var chest = new ItemStackHandler(1);
        chest.setStackInSlot(0, new ItemStack(Items.COAL, 5));
        putInventory(network.world, ORIGIN.west().down(), chest);
        network.power();
        ItemHandlerList connected = network.scan();
        assertEquals(3, connected.getSlots());
        assertEquals(3, connected.getStackInSlot(0).getCount());
        assertEquals(2, connected.getIndexOffset(chest));
        assertEquals(5, connected.getStackInSlot(2).getCount());
    }

    @Test
    void liveProxyIdentityCannotAccessInventoryAndExpiresOnDisconnect() {
        Network network = Network.adjacent(true);
        IItemHandler items = network.proxy.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
        IQuantumController.InventoryView view = (IQuantumController.InventoryView) items;
        Object identity = view.getInventoryIdentity();
        assertNotNull(identity);
        assertSame(network.owner.getInventoryIdentity(), identity);
        assertSame(Object.class, identity.getClass());
        assertFalse(view.isDirectControllerView());
        network.proxy.setDisconnected();
        assertNull(view.getInventoryIdentity());
        assertTrue(items.extractItem(0, 1, false).isEmpty());
        assertEquals(3, network.owner.getHandler().getStackInSlot(0).getCount());
    }

    @Test
    void ordinaryDelegatesKeepTheirFilterAndIdentity() {
        Network network = Network.adjacent(true);
        var filtered = new ItemHandlerDelegate(network.proxy.getCapability(
                CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.UP)) {
            @Override
            public ItemStack extractItem(int slot, int amount, boolean simulate) { return ItemStack.EMPTY; }
        };
        putInventory(network.world, ORIGIN.down(), filtered);
        ItemHandlerList connected = network.scan();

        assertEquals(4, connected.getSlots());
        assertSame(filtered, connected.getBackingHandlers().iterator().next());
        assertTrue(connected.extractItem(0, 1, false).isEmpty());
        assertEquals(1, connected.extractItem(2, 1, false).getCount());
    }

    static final class Network {
        final TestWorld world = TestWorld.create();
        final BlockPos ownerPos;
        final MetaTileEntityQuantumStorageController owner;
        final MetaTileEntityQuantumProxy proxy;

        Network(BlockPos ownerPos, BlockPos proxyPos) {
            this(ownerPos, proxyPos, new MetaTileEntityQuantumStorageController(ID));
        }

        Network(BlockPos ownerPos, BlockPos proxyPos, MetaTileEntityQuantumStorageController owner) {
            this.ownerPos = ownerPos;
            this.owner = place(world, ownerPos, owner);
            this.proxy = place(world, proxyPos, new MetaTileEntityQuantumProxy(ID));
        }

        static Network adjacent(boolean proxyFirst) {
            var network = new Network(proxyFirst ? ORIGIN.west() : ORIGIN.north(),
                    proxyFirst ? ORIGIN.north() : ORIGIN.west());
            place(network.world, ORIGIN.north().west(), new MetaTileEntityQuantumExtender(ID));
            network.power();
            return network;
        }

        void power() {
            var hatch = place(world, ownerPos.up(), new MetaTileEntityEnergyHatch(ID, 2, 2, false));
            var chest = place(world, ownerPos.down(2), new MetaTileEntityQuantumChest(ID, 1, 10000));
            place(world, ownerPos.down(), new MetaTileEntityQuantumExtender(ID));
            hatch.getTypeValue().insertEnergy(2000);
            owner.rebuildNetwork();
            owner.update();
            assertTrue(owner.isPowered());
            assertTrue(chest.getTypeValue().insertItem(0, new ItemStack(Items.IRON_INGOT, 3), false).isEmpty());
        }

        ItemHandlerList scan() { return IWorkbenchHolder.scanConnectedInventory(world, ORIGIN); }
    }

    static <M extends MetaTileEntity> M place(TestWorld world, BlockPos pos, M machine) {
        var holder = new MetaTileEntityHolder() {
            {
                setRawMetaTileEntity(machine);
            }
            @Override public void markAsDirty() {}
            @Override public void notifyBlockUpdate() {}
            @Override public long getOffsetTimer() { return 0; }
        };
        holder.setWorld(world);
        holder.setPos(pos);
        world.chunk(pos).getTileEntityMap().put(pos, holder);
        return machine;
    }
    static void putInventory(TestWorld world, BlockPos pos, IItemHandler handler) {
        world.chunk(pos).getTileEntityMap().put(pos, new TileEntity() {
            @Override
            public <T> T getCapability(Capability<T> capability, EnumFacing side) {
                var items = CapabilityItemHandler.ITEM_HANDLER_CAPABILITY;
                return capability == items ? items.cast(handler) : null;
            }
        });
    }
}
