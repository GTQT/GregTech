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
import net.minecraft.inventory.EntityEquipmentSlot;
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

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;

import java.util.UUID;

public final class ItemCapabilityCopyGameTests {

    private ItemCapabilityCopyGameTests() {}

    @GTGameTest(batch = "world.item_capability_copy", timeoutTicks = 60)
    public static void coalJetpackRightClickEquipPreservesWaterSteamAndFuelAcrossBoilerTicks(GTGameTestHelper test) {
        ItemStack initial = MetaItems.COAL_JETPACK.getStackForm();
        test.assertEquals(5_000, FluidUtil.getFluidHandler(initial).fill(new FluidStack(FluidRegistry.WATER, 5_000), true), "Water");
        IItemHandler initInv = initial.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
        test.assertTrue(initInv.insertItem(CoalJetpack.State.SLOT_FUEL, new ItemStack(Items.COAL, 8), false).isEmpty(), "Coal");
        NBTTagCompound serialized = initial.writeToNBT(new NBTTagCompound());
        serialized.getCompoundTag("tag").setTag("SteamTank", Materials.Steam.getFluid(2_000).writeToNBT(new NBTTagCompound()));
        ItemStack heldJetpack = new ItemStack(serialized);

        PlayerSession session = createPlayer(test, UUID.fromString("3e92a1a0-7f0d-42b9-8f41-9127a6c01001"), "GTJetpackCopy");
        session.player.inventory.currentItem = 0;
        session.player.inventory.mainInventory.set(0, heldJetpack);
        boolean[] done = new boolean[1];

        test.runAtTick(1, () -> {
            EnumActionResult res = session.player.interactionManager.processRightClick(
                    session.player, test.world(), session.player.getHeldItemMainhand(), EnumHand.MAIN_HAND);
            test.assertEquals(EnumActionResult.SUCCESS, res, "Right-click equip");
            test.assertTrue(session.player.getHeldItemMainhand().isEmpty(), "Hand empty after equip");
            test.assertTrue(!session.player.getItemStackFromSlot(EntityEquipmentSlot.CHEST).isEmpty(), "Chest equipped");
        });
        for (int t = 2; t <= 26; t++) test.runAtTick(t, session.player::onUpdateEntity);
        test.runAtTick(27, () -> {
            try {
                ItemStack equipped = session.player.getItemStackFromSlot(EntityEquipmentSlot.CHEST);
                assertJetpackState(test, equipped, 5_000, 2_000, 7, "Equipped");
                int temp = equipped.getTagCompound().getInteger("CurrentTemperature");
                test.assertTrue(temp > 0, "Equipped boiler must heat up");

                ItemStack reloaded = new ItemStack(equipped.writeToNBT(new NBTTagCompound()));
                assertJetpackState(test, reloaded, 5_000, 2_000, 7, "NBT round-trip");
                test.assertEquals(temp, reloaded.getTagCompound().getInteger("CurrentTemperature"), "Round-trip temp");

                ItemStack synced = MetaItems.COAL_JETPACK.getStackForm();
                CoalJetpack.State syncedState = (CoalJetpack.State) FluidUtil.getFluidHandler(synced);
                IItemHandler syncedInv = synced.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
                synced.getItem().readNBTShareTag(synced, equipped.getItem().getNBTShareTag(equipped).copy());
                syncedState.save();
                assertJetpackState(test, synced, 5_000, 2_000, 7, "Share-tag synced");
                test.assertEquals(7, syncedInv.getStackInSlot(CoalJetpack.State.SLOT_FUEL).getCount(), "Synced inv coal");
                test.assertEquals(temp, synced.getTagCompound().getInteger("CurrentTemperature"), "Synced temp");
                done[0] = true;
            } finally {
                session.close();
            }
        });
        test.succeedWhen(() -> done[0]);
    }

    @GTGameTest(batch = "world.item_capability_copy", timeoutTicks = 40)
    public static void batteryCaseCopyPreservesBatteriesChargeAndDischargeAcrossTicks(GTGameTestHelper test) {
        ItemStack original = MetaItems.BATTERY_CASE.getStackForm();
        BatteryCaseInventory origInv = BatteryCaseBehavior.getInventory(original);
        test.assertTrue(origInv.insertItem(0, chargedEvBattery(test, 2_000_000L), false).isEmpty(), "Insert bat 0");
        test.assertTrue(origInv.insertItem(1, chargedEvBattery(test, 3_000_000L), false).isEmpty(), "Insert bat 1");

        ItemStack copy = original.copy();
        IElectricItem copyEnergy = copy.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);
        BatteryCaseInventory copyInv = BatteryCaseBehavior.getInventory(copy);
        test.assertEquals(2, copyInv.getBatteryCount(), "Copied count");
        test.assertEquals(5_000_000L, copyEnergy.getCharge(), "Copied charge");
        test.assertTrue(copyInv.insertItem(2, chargedEvBattery(test, 1_000_000L), false).isEmpty(), "Insert bat 2");
        test.assertEquals(3, copyInv.getBatteryCount(), "All 3 batteries preserved");
        test.assertEquals(6_000_000L, copyEnergy.getCharge(), "Charge after 3rd battery");

        BatteryCaseBehavior.setInDischargeMode(copy, true);
        ItemStack tool = MetaItems.TOOL_COVER_COPY_PASTE.getStackForm();
        IElectricItem toolEnergy = tool.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);
        test.assertEquals(0L, toolEnergy.getCharge(), "Tool starts empty");

        PlayerSession session = createPlayer(test, UUID.fromString("3e92a1a0-7f0d-42b9-8f41-9127a6c01002"), "GTBatteryCopy");
        session.player.inventory.currentItem = 0;
        session.player.inventory.mainInventory.set(0, tool);
        session.player.inventory.mainInventory.set(1, copy);
        boolean[] done = new boolean[1];

        for (int t = 1; t <= 5; t++) test.runAtTick(t, session.player::onUpdateEntity);
        test.runAtTick(6, () -> {
            try {
                long charged = toolEnergy.getCharge();
                long expected = 6_000_000L - charged;
                test.assertTrue(charged > 0L, "Discharge mode must charge held tool");
                test.assertEquals(expected, copyEnergy.getCharge(), "Copied case EU conservation");
                test.assertEquals(3, copyInv.getBatteryCount(), "Copied case retains 3 batteries");
                test.assertEquals(2, origInv.getBatteryCount(), "Original count unmutated");
                test.assertEquals(5_000_000L,
                        original.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null).getCharge(), "Original EU");

                ItemStack reloaded = new ItemStack(copy.writeToNBT(new NBTTagCompound()));
                test.assertEquals(3, BatteryCaseBehavior.getInventory(reloaded).getBatteryCount(), "Round-trip count");
                test.assertEquals(expected,
                        reloaded.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null).getCharge(), "Round-trip EU");

                ItemStack synced = MetaItems.BATTERY_CASE.getStackForm();
                BatteryCaseInventory syncedInv = BatteryCaseBehavior.getInventory(synced);
                IElectricItem syncedEnergy = synced.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);
                synced.getItem().readNBTShareTag(synced, copy.getItem().getNBTShareTag(copy).copy());
                syncedInv.save();
                test.assertEquals(3, syncedInv.getBatteryCount(), "Share-tag synced battery count");
                test.assertEquals(expected, syncedEnergy.getCharge(), "Share-tag synced charge");
                done[0] = true;
            } finally {
                session.close();
            }
        });
        test.succeedWhen(() -> done[0]);
    }

    private static void assertJetpackState(GTGameTestHelper test, ItemStack stack, int waterMb, int steamMb, int coal, String label) {
        IFluidHandlerItem fluid = FluidUtil.getFluidHandler(stack);
        IItemHandler inv = stack.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
        FluidStack water = fluid.getTankProperties()[0].getContents();
        FluidStack steam = fluid.getTankProperties()[1].getContents();
        test.assertTrue(water != null && water.amount == waterMb, label + " water: " + water);
        test.assertTrue(steam != null && steam.amount == steamMb, label + " steam: " + steam);
        test.assertEquals(coal, inv.getStackInSlot(CoalJetpack.State.SLOT_FUEL).getCount(), label + " coal");
    }

    private static ItemStack chargedEvBattery(GTGameTestHelper test, long charge) {
        ItemStack battery = MetaItems.BATTERY_EV_VANADIUM.getStackForm();
        IElectricItem electric = battery.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);
        test.assertEquals(charge, electric.charge(charge, GTValues.EV, true, false), "Charge EV battery");
        return battery;
    }

    private static PlayerSession createPlayer(GTGameTestHelper test, UUID id, String name) {
        MinecraftServer server = test.world().getMinecraftServer();
        EntityPlayerMP player = new EntityPlayerMP(server, test.world(), new GameProfile(id, name),
                new PlayerInteractionManager(test.world()));
        BlockPos pos = test.origin();
        player.setPosition(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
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

        PlayerSession(EntityPlayerMP player, EmbeddedChannel channel) {
            this.player = player;
            this.channel = channel;
        }

        void close() { channel.finishAndReleaseAll(); }
    }
}
