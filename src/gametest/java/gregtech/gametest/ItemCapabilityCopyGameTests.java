package gregtech.gametest;

import gregtech.api.GTValues;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IElectricItem;
import gregtech.api.unification.material.Materials;
import gregtech.common.items.MetaItems;
import gregtech.common.items.armor.CoalJetpack;
import gregtech.common.items.battery.BatteryCaseBehavior;
import gregtech.common.items.battery.BatteryCaseInventory;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.EnumConnectionState;
import net.minecraft.network.EnumPacketDirection;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.PlayerInteractionManager;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.handshake.NetworkDispatcher;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;

import com.cleanroommc.modularui.factory.ItemGuiFactory;
import com.cleanroommc.modularui.screen.ModularContainer;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;

import java.util.UUID;

public final class ItemCapabilityCopyGameTests {

    private ItemCapabilityCopyGameTests() {}

    @GTGameTest(batch = "world.item_capability_copy", timeoutTicks = 60)
    public static void coalJetpackRightClickEquipPreservesWaterSteamAndFuelAcrossBoilerTicks(GTGameTestHelper test) {
        ItemStack initial = MetaItems.COAL_JETPACK.getStackForm();
        test.assertEquals(5_000, FluidUtil.getFluidHandler(initial).fill(new FluidStack(FluidRegistry.WATER, 5_000), true), "Water");
        test.assertTrue(itemInv(initial).insertItem(CoalJetpack.State.SLOT_FUEL, new ItemStack(Items.COAL, 8), false).isEmpty(), "Coal");
        NBTTagCompound serialized = initial.writeToNBT(new NBTTagCompound());
        serialized.getCompoundTag("tag").setTag("SteamTank", Materials.Steam.getFluid(2_000).writeToNBT(new NBTTagCompound()));

        PlayerSession s = createPlayer(test, "3e92a1a0-7f0d-42b9-8f41-9127a6c01001", "GTJetpackCopy", new ItemStack(serialized));
        test.runAtTick(1, () -> equipMainHand(test, s.player));
        runTicksThenVerify(test, s, 2, 26, () -> {
            ItemStack equipped = s.player.getItemStackFromSlot(EntityEquipmentSlot.CHEST);
            assertJetpackState(test, equipped, 5_000, 2_000, 7, "Equipped");
            int temp = equipped.getTagCompound().getInteger("CurrentTemperature");
            test.assertTrue(temp > 0, "Equipped boiler must heat up");
            ItemStack reloaded = new ItemStack(equipped.writeToNBT(new NBTTagCompound()));
            assertJetpackState(test, reloaded, 5_000, 2_000, 7, "Round-trip");
            test.assertEquals(temp, reloaded.getTagCompound().getInteger("CurrentTemperature"), "Round-trip temp");
            ItemStack synced = MetaItems.COAL_JETPACK.getStackForm();
            CoalJetpack.State syncedState = (CoalJetpack.State) FluidUtil.getFluidHandler(synced);
            synced.getItem().readNBTShareTag(synced, equipped.getItem().getNBTShareTag(equipped).copy());
            syncedState.save();
            assertJetpackState(test, synced, 5_000, 2_000, 7, "Share-tag synced");
            test.assertEquals(temp, synced.getTagCompound().getInteger("CurrentTemperature"), "Synced temp");
        });
    }

    @GTGameTest(batch = "world.item_capability_copy", timeoutTicks = 40)
    public static void coalJetpackModularUiWithdrawalAndEquipDoesNotDuplicateCoal(GTGameTestHelper test) {
        ItemStack jetpack = MetaItems.COAL_JETPACK.getStackForm();
        test.assertTrue(itemInv(jetpack).insertItem(CoalJetpack.State.SLOT_FUEL, new ItemStack(Items.COAL, 7), false).isEmpty(), "Seed");
        PlayerSession s = createPlayer(test, "3e92a1a0-7f0d-42b9-8f41-9127a6c01003", "GTJetpackUi", jetpack);
        test.runAtTick(1, () -> {
            ItemGuiFactory.INSTANCE.open(s.player, EnumHand.MAIN_HAND);
            test.assertTrue(s.player.openContainer instanceof ModularContainer, "ModularContainer opened");
            int fuelSlot = -1, playerSlot = -1;
            for (Slot slot : s.player.openContainer.inventorySlots) {
                if (slot instanceof ModularSlot ms) {
                    if (ms.getItemHandler() instanceof CoalJetpack.Inventory && ms.getSlotIndex() == CoalJetpack.State.SLOT_FUEL) fuelSlot = slot.slotNumber;
                    else if (playerSlot < 0 && !(ms.getItemHandler() instanceof CoalJetpack.Inventory) && !slot.getHasStack()) playerSlot = slot.slotNumber;
                }
            }
            test.assertTrue(fuelSlot >= 0 && playerSlot >= 0, "Located UI slots");
            s.player.openContainer.slotClick(fuelSlot, 0, ClickType.PICKUP, s.player);
            s.player.openContainer.slotClick(playerSlot, 0, ClickType.PICKUP, s.player);
            s.player.closeScreen();
            equipMainHand(test, s.player);
        });
        runTicksThenVerify(test, s, 2, 6, () -> {
            ItemStack equipped = s.player.getItemStackFromSlot(EntityEquipmentSlot.CHEST);
            ItemStack reloaded = new ItemStack(equipped.writeToNBT(new NBTTagCompound()));
            test.assertEquals(7, countCoal(s.player), "Player holds 7 withdrawn coal");
            test.assertEquals(0, itemInv(equipped).getStackInSlot(CoalJetpack.State.SLOT_FUEL).getCount(), "Equipped fuel empty");
            test.assertEquals(0, itemInv(reloaded).getStackInSlot(CoalJetpack.State.SLOT_FUEL).getCount(), "Round-trip fuel empty");
        });
    }

    @GTGameTest(batch = "world.item_capability_copy", timeoutTicks = 40)
    public static void batteryCaseCopyPreservesBatteriesChargeAndDischargeAcrossTicks(GTGameTestHelper test) {
        ItemStack original = MetaItems.BATTERY_CASE.getStackForm();
        BatteryCaseInventory origInv = BatteryCaseBehavior.getInventory(original);
        test.assertTrue(origInv.insertItem(0, chargedEvBattery(test, 2_000_000L), false).isEmpty(), "Bat 0");
        test.assertTrue(origInv.insertItem(1, chargedEvBattery(test, 3_000_000L), false).isEmpty(), "Bat 1");
        ItemStack copy = original.copy();
        assertCaseState(test, copy, 2, 5_000_000L, "Copied");
        test.assertTrue(BatteryCaseBehavior.getInventory(copy).insertItem(2, chargedEvBattery(test, 1_000_000L), false).isEmpty(), "Bat 2");
        assertCaseState(test, copy, 3, 6_000_000L, "After 3rd");
        BatteryCaseBehavior.setInDischargeMode(copy, true);
        ItemStack tool = MetaItems.TOOL_COVER_COPY_PASTE.getStackForm();
        IElectricItem toolEnergy = electric(tool);
        PlayerSession s = createPlayer(test, "3e92a1a0-7f0d-42b9-8f41-9127a6c01002", "GTBatteryCopy", tool);
        s.player.inventory.mainInventory.set(1, copy);
        runTicksThenVerify(test, s, 1, 5, () -> {
            long charged = toolEnergy.getCharge();
            long expected = 6_000_000L - charged;
            test.assertTrue(charged > 0L, "Tool charged");
            assertCaseState(test, copy, 3, expected, "Copied after tick");
            assertCaseState(test, original, 2, 5_000_000L, "Original unmutated");
            assertCaseState(test, new ItemStack(copy.writeToNBT(new NBTTagCompound())), 3, expected, "Round-trip");
            ItemStack synced = MetaItems.BATTERY_CASE.getStackForm();
            BatteryCaseInventory syncedInv = BatteryCaseBehavior.getInventory(synced);
            synced.getItem().readNBTShareTag(synced, copy.getItem().getNBTShareTag(copy).copy());
            syncedInv.save();
            assertCaseState(test, synced, 3, expected, "Share-tag synced");
        });
    }

    private static void runTicksThenVerify(GTGameTestHelper test, PlayerSession s, int firstTick, int lastTick, Runnable check) {
        boolean[] done = new boolean[1];
        for (int t = firstTick; t <= lastTick; t++) test.runAtTick(t, s.player::onUpdateEntity);
        test.runAtTick(lastTick + 1, () -> { try { check.run(); done[0] = true; } finally { s.channel.finishAndReleaseAll(); } });
        test.succeedWhen(() -> done[0]);
    }

    private static IItemHandler itemInv(ItemStack stack) { return stack.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null); }
    private static IElectricItem electric(ItemStack stack) { return stack.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null); }

    private static void equipMainHand(GTGameTestHelper test, EntityPlayerMP player) {
        EnumActionResult res = player.interactionManager.processRightClick(player, player.world, player.getHeldItemMainhand(), EnumHand.MAIN_HAND);
        test.assertEquals(EnumActionResult.SUCCESS, res, "Right-click equip");
        test.assertTrue(player.getHeldItemMainhand().isEmpty(), "Hand empty after equip");
        test.assertTrue(!player.getItemStackFromSlot(EntityEquipmentSlot.CHEST).isEmpty(), "Chest equipped");
    }

    private static void assertJetpackState(GTGameTestHelper test, ItemStack stack, int waterMb, int steamMb, int coal, String label) {
        IFluidHandlerItem fluid = FluidUtil.getFluidHandler(stack);
        FluidStack water = fluid.getTankProperties()[0].getContents(), steam = fluid.getTankProperties()[1].getContents();
        test.assertTrue(water != null && water.amount == waterMb, label + " water: " + water);
        test.assertTrue(steam != null && steam.amount == steamMb, label + " steam: " + steam);
        test.assertEquals(coal, itemInv(stack).getStackInSlot(CoalJetpack.State.SLOT_FUEL).getCount(), label + " coal");
    }

    private static void assertCaseState(GTGameTestHelper test, ItemStack stack, int count, long eu, String label) {
        test.assertEquals(count, BatteryCaseBehavior.getInventory(stack).getBatteryCount(), label + " count");
        test.assertEquals(eu, electric(stack).getCharge(), label + " EU");
    }

    private static int countCoal(EntityPlayerMP player) {
        int total = 0;
        for (ItemStack s : player.inventory.mainInventory) if (s.getItem() == Items.COAL) total += s.getCount();
        return total;
    }

    private static ItemStack chargedEvBattery(GTGameTestHelper test, long charge) {
        ItemStack battery = MetaItems.BATTERY_EV_VANADIUM.getStackForm();
        test.assertEquals(charge, electric(battery).charge(charge, GTValues.EV, true, false), "Charge EV battery");
        return battery;
    }

    private static PlayerSession createPlayer(GTGameTestHelper test, String uuid, String name, ItemStack mainHand) {
        MinecraftServer server = test.world().getMinecraftServer();
        EntityPlayerMP player = new EntityPlayerMP(server, test.world(), new GameProfile(UUID.fromString(uuid), name), new PlayerInteractionManager(test.world()));
        BlockPos pos = test.origin();
        player.setPosition(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        player.inventory.currentItem = 0;
        player.inventory.mainInventory.set(0, mainHand);
        NetworkManager network = new NetworkManager(EnumPacketDirection.SERVERBOUND);
        EmbeddedChannel channel = new EmbeddedChannel(network);
        channel.attr(NetworkRegistry.FML_MARKER).set(Boolean.TRUE);
        network.setConnectionState(EnumConnectionState.PLAY);
        NetworkDispatcher.allocAndSet(network, server.getPlayerList());
        new NetHandlerPlayServer(server, network, player);
        return new PlayerSession(player, channel);
    }

    private static final class PlayerSession {
        final EntityPlayerMP player;
        final EmbeddedChannel channel;
        PlayerSession(EntityPlayerMP p, EmbeddedChannel c) { player = p; channel = c; }
    }
}
