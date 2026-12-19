package gregtech.common.items.behaviors.trolley;

import gregtech.testutil.FluidSyncTestFixtures;
import gregtech.testutil.HeadlessServerWorld;
import gregtech.testutil.StructureGuardTestSupport;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TrolleyDataEdgeTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void trolleyData_storeCopiesTagAndIgnoresNullOrEmptyStacks() {
        TrolleyData.store(null, new NBTTagCompound());
        TrolleyData.store(ItemStack.EMPTY, new NBTTagCompound());
        ItemStack stack = new ItemStack(Items.MINECART);
        TrolleyData.store(stack, null);
        assertFalse(TrolleyData.hasMachine(stack));

        NBTTagCompound stored = new NBTTagCompound();
        stored.setString(TrolleyData.REGISTRY_NAME, "gregtech:test_machine");
        stored.setString(TrolleyData.DISPLAY_KEY, "machine.test.name");
        stored.setTag(TrolleyData.BLOCK_ENTITY_NBT, new NBTTagCompound());
        TrolleyData.store(stack, stored);
        stored.setString(TrolleyData.DISPLAY_KEY, "mutated");

        assertTrue(TrolleyData.hasMachine(stack));
        assertEquals(new ResourceLocation("gregtech", "test_machine"), TrolleyData.getRegistryName(stack));
        assertEquals("machine.test.name", TrolleyData.getDisplayKey(stack));
        assertTrue(TrolleyData.getBlockEntityNbt(stack) != null);
    }

    @Test
    void trolleyData_clearDropsEmptyRootAndPreservesSiblingTags() {
        ItemStack empty = new ItemStack(Items.MINECART);
        TrolleyData.clear(null);
        TrolleyData.clear(ItemStack.EMPTY);
        TrolleyData.clear(empty);
        assertNull(empty.getTagCompound());

        NBTTagCompound stored = new NBTTagCompound();
        stored.setString(TrolleyData.DISPLAY_KEY, "");
        TrolleyData.store(empty, stored);
        assertNull(TrolleyData.getDisplayKey(empty));
        assertNull(TrolleyData.getBlockEntityNbt(empty));
        TrolleyData.clear(empty);
        assertNull(empty.getTagCompound());

        empty.getOrCreateSubCompound("Other").setInteger("k", 1);
        TrolleyData.store(empty, stored);
        TrolleyData.clear(empty);
        assertTrue(empty.getTagCompound().hasKey("Other"));
        assertFalse(TrolleyData.hasMachine(empty));
    }

    @Test
    void trolleyHelper_pickUpPassesOnClientUnloadedAndNonMachine() {
        EntityPlayer client = FluidSyncTestFixtures.newPlayer(true);
        BlockPos pos = new BlockPos(1, 64, 1);
        assertEquals(EnumActionResult.PASS,
                TrolleyHelper.pickUp(client.world, pos, new ItemStack(Items.MINECART), client));

        StructureGuardTestSupport.TestWorld world = StructureGuardTestSupport.createWorld();
        EntityPlayer player = StructureGuardTestSupport.createPlayer(world, false, false, true);
        assertEquals(EnumActionResult.PASS,
                TrolleyHelper.pickUp(new HeadlessServerWorld(), pos, new ItemStack(Items.MINECART), player));
        assertEquals(EnumActionResult.PASS,
                TrolleyHelper.pickUp(world, pos, new ItemStack(Items.MINECART), player));
        assertEquals(EnumActionResult.PASS,
                TrolleyHelper.pickUp(world, pos, new ItemStack(Items.MINECART, 2), player));
        world.protect(pos);
        assertEquals(EnumActionResult.PASS,
                TrolleyHelper.pickUp(world, pos, new ItemStack(Items.MINECART), player));
    }

    @Test
    void trolleyHelper_placePassesOnClientOrEmptyAndClearsCorruptData() {
        EntityPlayer client = FluidSyncTestFixtures.newPlayer(true);
        BlockPos pos = new BlockPos(1, 64, 1);
        assertEquals(EnumActionResult.PASS,
                TrolleyHelper.place(client.world, pos, EnumFacing.UP, new ItemStack(Items.MINECART), client));

        StructureGuardTestSupport.TestWorld world = StructureGuardTestSupport.createWorld();
        EntityPlayer server = StructureGuardTestSupport.createPlayer(world, false, false, true);
        ItemStack empty = new ItemStack(Items.MINECART);
        assertEquals(EnumActionResult.PASS, TrolleyHelper.place(world, pos, EnumFacing.UP, empty, server));

        NBTTagCompound corrupt = new NBTTagCompound();
        corrupt.setString(TrolleyData.REGISTRY_NAME, "bad");
        TrolleyData.store(empty, corrupt);
        assertEquals(EnumActionResult.SUCCESS, TrolleyHelper.place(world, pos, EnumFacing.UP, empty, server));
        assertFalse(TrolleyData.hasMachine(empty));
    }

    @Test
    void trolleyData_returnsNullForNullEmptyOrMissingStoredTags() {
        assertNull(TrolleyData.getStored(null));
        assertNull(TrolleyData.getStored(ItemStack.EMPTY));
        assertNull(TrolleyData.getDisplayKey(ItemStack.EMPTY));
        assertNull(TrolleyData.getBlockEntityNbt(ItemStack.EMPTY));

        ItemStack siblingOnly = new ItemStack(Items.MINECART);
        siblingOnly.getOrCreateSubCompound("Other").setInteger("k", 1);
        assertNull(TrolleyData.getStored(siblingOnly));
        assertNull(TrolleyData.getDisplayKey(siblingOnly));
        assertNull(TrolleyData.getBlockEntityNbt(siblingOnly));

        ItemStack wrongType = new ItemStack(Items.MINECART);
        wrongType.getOrCreateSubCompound(TrolleyData.STORED_MACHINE).setInteger(TrolleyData.DISPLAY_KEY, 42);
        assertNull(TrolleyData.getDisplayKey(wrongType));
        assertNull(TrolleyData.getBlockEntityNbt(wrongType));
    }
}
