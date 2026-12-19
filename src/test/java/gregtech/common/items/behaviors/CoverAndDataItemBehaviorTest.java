package gregtech.common.items.behaviors;

import gregtech.api.cover.CoverDefinition;
import gregtech.testutil.FluidSyncTestFixtures;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CoverAndDataItemBehaviorTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void coverCopyPasteTool_returnsFalseForEmptyAndNonMetaItems() {
        assertFalse(CoverCopyPasteBehavior.isCoverCopyPasteTool(ItemStack.EMPTY));
        assertFalse(CoverCopyPasteBehavior.isCoverCopyPasteTool(new ItemStack(Items.STICK)));
    }

    @Test
    void wirelessCover_getRemotePosRejectsRenamedTagWithoutCoordinates() {
        ItemStack stack = new ItemStack(Items.PAPER);
        assertNull(CoverDigitalInterfaceWirelessPlaceBehaviour.getRemotePos(stack));
        assertEquals(0, CoverDigitalInterfaceWirelessPlaceBehaviour.getRemoteDim(stack));

        stack.setStackDisplayName("Custom Name");
        assertNull(CoverDigitalInterfaceWirelessPlaceBehaviour.getRemotePos(stack));

        NBTTagCompound tag = stack.getTagCompound();
        tag.setInteger("X", 10);
        tag.setInteger("Y", 64);
        assertNull(CoverDigitalInterfaceWirelessPlaceBehaviour.getRemotePos(stack));

        tag.setInteger("Z", -20);
        tag.setInteger("dimension", -1);
        assertEquals(new BlockPos(10, 64, -20), CoverDigitalInterfaceWirelessPlaceBehaviour.getRemotePos(stack));
        assertEquals(-1, CoverDigitalInterfaceWirelessPlaceBehaviour.getRemoteDim(stack));
    }

    @Test
    void wirelessCover_sneakRightClickClearsTagOnlyOnServer() {
        CoverDefinition def = new CoverDefinition(new ResourceLocation("gregtech", "test_wireless_cover"),
                (d, c, s) -> { throw new UnsupportedOperationException(); }, ItemStack.EMPTY);
        CoverDigitalInterfaceWirelessPlaceBehaviour behavior = new CoverDigitalInterfaceWirelessPlaceBehaviour(def);

        EntityPlayer client = FluidSyncTestFixtures.newPlayer(true);
        ItemStack stack = new ItemStack(Items.PAPER);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("X", 1);
        tag.setInteger("Y", 2);
        tag.setInteger("Z", 3);
        stack.setTagCompound(tag);
        client.setHeldItem(EnumHand.MAIN_HAND, stack);
        client.setSneaking(true);
        assertEquals(EnumActionResult.SUCCESS, behavior.onItemRightClick(client.world, client, EnumHand.MAIN_HAND).getType());
        assertEquals(new BlockPos(1, 2, 3), CoverDigitalInterfaceWirelessPlaceBehaviour.getRemotePos(stack));

        EntityPlayer server = FluidSyncTestFixtures.newPlayer(false);
        server.setHeldItem(EnumHand.MAIN_HAND, stack);
        server.setSneaking(true);
        ActionResult<ItemStack> res = behavior.onItemRightClick(server.world, server, EnumHand.MAIN_HAND);
        assertEquals(EnumActionResult.SUCCESS, res.getType());
        assertNull(stack.getTagCompound());
    }

    @Test
    void dataItemBehavior_exposesRequireDataBankFlag() {
        DataItemBehavior defaultBehavior = new DataItemBehavior();
        DataItemBehavior bankBehavior = new DataItemBehavior(true);
        DataItemBehavior freeBehavior = new DataItemBehavior(false);
        assertFalse(defaultBehavior.requireDataBank());
        assertTrue(bankBehavior.requireDataBank());
        assertFalse(freeBehavior.requireDataBank());
    }

    @Test
    void dataItemBehavior_passesOnClientSideWithoutWritingLocation() {
        DataItemBehavior behavior = new DataItemBehavior();
        EntityPlayer client = FluidSyncTestFixtures.newPlayer(true);
        ItemStack stack = new ItemStack(Items.PAPER);
        client.setHeldItem(EnumHand.OFF_HAND, stack);
        EnumActionResult result = behavior.onItemUseFirst(client, client.world, new BlockPos(4, 5, 6),
                EnumFacing.UP, 0.5F, 0.5F, 0.5F, EnumHand.OFF_HAND);
        assertEquals(EnumActionResult.PASS, result);
        assertNull(stack.getTagCompound());
    }
}
