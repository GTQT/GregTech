package gregtech.common.wireless;

import gregtech.api.GTValues;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IElectricItem;
import gregtech.api.capability.impl.ElectricItem;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Bootstrap;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.profiler.Profiler;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.DimensionType;
import net.minecraft.world.GameType;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;

import com.mojang.authlib.GameProfile;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;

final class WirelessChargingTestSupport {

    private WirelessChargingTestSupport() {}

    static void bootstrap() { Bootstrap.register(); }

    static WirelessEnergyChannel fundedCleanChannel(int id, long balance, boolean enabled, int slotMask) {
        WirelessEnergyChannel channel = new WirelessEnergyChannel(id, "Channel " + id);
        channel.insert(balance);
        rollWindow(channel);
        channel.setWirelessChargingEnabled(enabled);
        channel.setWirelessChargingSlots(slotMask);
        channel.checkAndClearDirty();
        return channel;
    }

    static void rollWindow(WirelessEnergyChannel channel) { for (int i = 0; i < 20; i++) channel.tickStats(); }

    static void chargeWithOverrides(WirelessEnergyNetwork network, List<EntityPlayer> players) {
        Map<UUID, UUID> previous = new HashMap<>(WirelessTeamResolver.getOverrides());
        try {
            for (EntityPlayer p : players) WirelessTeamResolver.setOverride(p.getUniqueID(), network.getNetworkId());
            WirelessEnergyServiceImpl.chargeNetworkPlayers(network, players);
        } finally {
            WirelessTeamResolver.loadOverrides(previous);
        }
    }

    static long chargeOf(ItemStack stack) { return stack.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null).getCharge(); }

    static ItemStack stackWithElectricItem(IElectricItem electricItem) {
        Item item = new Item() {
            @Nullable @Override
            public ICapabilityProvider initCapabilities(@NotNull ItemStack stack, @Nullable NBTTagCompound nbt) {
                return new ICapabilityProvider() {
                    @Override
                    public boolean hasCapability(@NotNull Capability<?> capability, @Nullable EnumFacing facing) {
                        return capability == GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM;
                    }

                    @Nullable @Override @SuppressWarnings("unchecked")
                    public <T> T getCapability(@NotNull Capability<T> capability, @Nullable EnumFacing facing) {
                        return capability == GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM ? (T) electricItem : null;
                    }
                };
            }
        };
        return new ItemStack(item, 1);
    }

    static ItemStack realElectricStack(long capacity, long initialCharge,
                                       @Nullable BiConsumer<ItemStack, Long> listener) {
        Item item = new Item() {
            @Nullable @Override
            public ICapabilityProvider initCapabilities(@NotNull ItemStack stack, @Nullable NBTTagCompound nbt) {
                ElectricItem cap = new ElectricItem(stack, capacity, GTValues.EV, true, true);
                if (initialCharge > 0L) cap.setCharge(initialCharge);
                if (listener != null) cap.addChargeListener(listener);
                return cap;
            }
        };
        return new ItemStack(item, 1);
    }

    static EntityPlayer minimalPlayer(UUID id, boolean spectator, boolean creative) {
        WorldInfo info = new WorldInfo(new WorldSettings(0L, GameType.SURVIVAL, false, false, WorldType.FLAT), "t");
        WorldProvider provider = new WorldProvider() {
            @Override public DimensionType getDimensionType() { return DimensionType.OVERWORLD; }
            @Override public BlockPos getSpawnPoint() { return BlockPos.ORIGIN; }
        };
        World world = new World(null, info, provider, new Profiler(), false) {
            @Override protected IChunkProvider createChunkProvider() { return null; }
            @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) { return false; }
        };
        EntityPlayer player = new EntityPlayer(world, new GameProfile(id, "tester")) {
            @Override public boolean isSpectator() { return spectator; }
            @Override public boolean isCreative() { return creative; }
        };
        player.capabilities.isCreativeMode = creative;
        return player;
    }

    static final class NonDischargeableCoreItem implements IElectricItem {
        private final long maxCharge;
        private final boolean chargeable, infinite;
        private long charge;
        int dischargeCalls;

        NonDischargeableCoreItem(long maxCharge, long initialCharge, boolean chargeable, boolean infinite) {
            this.maxCharge = maxCharge;
            this.charge = initialCharge;
            this.chargeable = chargeable;
            this.infinite = infinite;
        }

        @Override public boolean canProvideChargeExternally() { return false; }
        @Override public boolean chargeable() { return chargeable; }
        @Override public void addChargeListener(BiConsumer<ItemStack, Long> l) {}
        @Override public long getTransferLimit() { return Long.MAX_VALUE; }
        @Override public long getMaxCharge() { return maxCharge; }
        @Override public long getCharge() { return infinite ? maxCharge : charge; }
        @Override public int getTier() { return GTValues.EV; }

        @Override
        public long charge(long amount, int tier, boolean ignoreLimit, boolean simulate) {
            if (!chargeable || infinite || amount <= 0L) return 0L;
            long accepted = Math.min(amount, Math.max(0L, maxCharge - charge));
            if (!simulate) charge += accepted;
            return accepted;
        }

        @Override public long discharge(long amount, int tier, boolean ignoreLimit, boolean externally, boolean simulate) {
            dischargeCalls++;
            return 0L;
        }
    }

    static final class OrderTrackingItem implements IElectricItem {
        private final String label;
        private final long perCallCap, maxCharge;
        private final List<String> order;
        private long charge;
        int realCalls;

        OrderTrackingItem(String label, long perCallCap, long maxCharge, List<String> order) {
            this.label = label;
            this.perCallCap = perCallCap;
            this.maxCharge = maxCharge;
            this.order = order;
        }

        @Override public boolean canProvideChargeExternally() { return false; }
        @Override public boolean chargeable() { return true; }
        @Override public void addChargeListener(BiConsumer<ItemStack, Long> l) {}
        @Override public long getTransferLimit() { return perCallCap; }
        @Override public long getMaxCharge() { return maxCharge; }
        @Override public long getCharge() { return charge; }
        @Override public int getTier() { return GTValues.EV; }
        @Override public long discharge(long amount, int tier, boolean ignoreLimit, boolean externally, boolean simulate) { return 0L; }

        @Override
        public long charge(long amount, int tier, boolean ignoreLimit, boolean simulate) {
            long accepted = Math.min(Math.min(amount, perCallCap), Math.max(0L, maxCharge - charge));
            if (!simulate && accepted > 0L) {
                charge += accepted;
                realCalls++;
                order.add(label);
            }
            return accepted;
        }
    }
}
