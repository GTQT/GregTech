package gregtech.testutil;

import gregtech.api.capability.impl.GTFluidHandlerItemStack;
import gregtech.api.mui.sync.GTFluidSyncHandler;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.profiler.Profiler;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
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
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.templates.FluidHandlerItemStackSimple;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import com.cleanroommc.modularui.api.IPacketWriter;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import org.mockito.Mockito;

import java.io.IOException;
import java.util.UUID;

public final class FluidSyncTestFixtures {

    private FluidSyncTestFixtures() {}

    public static Item registerFluidHandlerItem(String id, ItemFluidFactory factory) {
        ResourceLocation key = new ResourceLocation("minecraft", id);
        Item existing = ForgeRegistries.ITEMS.getValue(key);
        if (existing != null) return existing;
        Item item = new Item() {
            @Override public ICapabilityProvider initCapabilities(ItemStack s, NBTTagCompound n) {
                return new ICapabilityProvider() {
                    @Override public boolean hasCapability(Capability<?> c, EnumFacing f) { return c == CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY; }
                    @SuppressWarnings("unchecked") @Override public <T> T getCapability(Capability<T> c, EnumFacing f) {
                        return c == CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY ? (T) factory.create(s) : null;
                    }
                };
            }
        }.setRegistryName(key);
        ForgeRegistries.ITEMS.register(item);
        return item;
    }

    public static ItemStack fluidCell(Item cellItem, Fluid fluid, int count) {
        ItemStack stack = new ItemStack(cellItem, 1);
        if (fluid != null) FluidUtil.getFluidHandler(stack).fill(new FluidStack(fluid, 1000), true);
        stack.setCount(count);
        return stack;
    }

    public static ItemStack fluidCell(Fluid fluid, int count) {
        return fluidCell(registerFluidHandlerItem("test_gt_fluid_cell_shared", s -> new GTFluidHandlerItemStack(s, 1000)), fluid, count);
    }

    public static ItemStack bucketStack(Fluid fluid, int count) {
        Item full = registerFluidHandlerItem("test_full_bucket_shared",
                s -> new FluidHandlerItemStackSimple.SwapEmpty(s, new ItemStack(emptyBucketItem()), 1000));
        return fluid == null ? new ItemStack(emptyBucketItem(), count) : fluidCell(full, fluid, count);
    }

    private static Item emptyBucketItem() {
        return registerFluidHandlerItem("test_empty_bucket_shared", s -> new FluidHandlerItemStackSimple(s, 1000) {
            @Override public int fill(FluidStack resource, boolean doFill) {
                int filled = super.fill(resource, doFill);
                if (filled == capacity && doFill) {
                    container = bucketStack(resource.getFluid(), 1);
                }
                return filled;
            }
        });
    }

    public static int fluidAmount(ItemStack stack, Fluid expectedFluid) {
        if (stack.isEmpty()) return 0;
        FluidStack contained = FluidUtil.getFluidContained(stack);
        if (contained == null || (expectedFluid != null && contained.getFluid() != expectedFluid)) return 0;
        return contained.amount * stack.getCount();
    }

    public static int totalFluid(IFluidTank tank, EntityPlayer player, Fluid expectedFluid) {
        int total = 0;
        FluidStack tankFluid = tank.getFluid();
        if (tankFluid != null && (expectedFluid == null || tankFluid.getFluid() == expectedFluid)) {
            total += tankFluid.amount;
        }
        total += fluidAmount(player.inventory.getItemStack(), expectedFluid);
        for (int i = 0; i < player.inventory.getSizeInventory(); i++) {
            total += fluidAmount(player.inventory.getStackInSlot(i), expectedFluid);
        }
        for (EntityItem drop : player.capturedDrops) {
            total += fluidAmount(drop.getItem(), expectedFluid);
        }
        return total;
    }

    public static PacketBuffer mouseBuf(int mouseButton) {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        buf.writeVarInt(mouseButton);
        buf.writeByte(0);
        return buf;
    }

    public static byte[] encodeStack(ItemStack stack) {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        buf.writeItemStack(stack);
        byte[] bytes = new byte[buf.readableBytes()];
        buf.readBytes(bytes);
        return bytes;
    }

    public static ItemStack decodeStack(byte[] bytes) {
        try { return new PacketBuffer(Unpooled.wrappedBuffer(bytes)).readItemStack(); }
        catch (IOException e) { throw new IllegalStateException(e); }
    }

    public static EntityPlayer newPlayer(boolean remote) {
        WorldInfo info = new WorldInfo(new WorldSettings(0L, GameType.SURVIVAL, false, false, WorldType.FLAT), "t");
        WorldProvider provider = new WorldProvider() { @Override public DimensionType getDimensionType() { return DimensionType.OVERWORLD; } @Override public BlockPos getSpawnPoint() { return BlockPos.ORIGIN; } };
        World world = new World(null, info, provider, new Profiler(), remote) { @Override protected IChunkProvider createChunkProvider() { return null; } @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) { return false; } };
        EntityPlayer p = new EntityPlayer(world, new GameProfile(new UUID(0L, 1L), "t")) { @Override public boolean isSpectator() { return false; } @Override public boolean isCreative() { return false; } };
        for (int i = 0; i < p.inventory.mainInventory.size(); i++) p.inventory.mainInventory.set(i, new ItemStack(Items.APPLE));
        return p;
    }

    public static FluidTank partialFillTank(int execCap) {
        return new FluidTank(4000) {
            @Override public int fill(FluidStack r, boolean doFill) {
                if (r == null) return 0;
                return doFill ? super.fill(new FluidStack(r, Math.min(r.amount, execCap)), true) : super.fill(r, false);
            }
        };
    }

    public static FluidTank partialDrainTank(int initial, int execCap) {
        return new FluidTank(new FluidStack(FluidRegistry.WATER, initial), 4000) {
            @Override public FluidStack drain(int maxDrain, boolean doDrain) {
                return doDrain ? super.drain(Math.min(maxDrain, execCap), true) : super.drain(maxDrain, false);
            }
        };
    }

    public static final class FluidSlotRig {
        public final EntityPlayer player = newPlayer(false);
        public final PanelSyncManager syncManager = Mockito.mock(PanelSyncManager.class);
        public final GTFluidSyncHandler handler;
        public int setCursorCalls, soundCalls;

        public FluidSlotRig(IFluidTank tank, ItemStack cursor, int freeSlots) {
            player.captureDrops = true;
            for (int i = 0; i < freeSlots; i++) player.inventory.mainInventory.set(i, ItemStack.EMPTY);
            player.inventory.setItemStack(cursor);
            handler = new GTFluidSyncHandler(tank) {
                @Override protected void sendClientPacket(int id, IPacketWriter writer) {}
                @Override protected void playSound(FluidStack fluid, boolean fill) { soundCalls++; }
            };
            handler.init("fluid:0", syncManager);
            Mockito.when(syncManager.isClient()).thenReturn(false);
            Mockito.when(syncManager.getPlayer()).thenReturn(player);
            Mockito.when(syncManager.getCursorItem()).thenAnswer(inv -> player.inventory.getItemStack());
            Mockito.doAnswer(inv -> { setCursorCalls++; player.inventory.setItemStack(inv.getArgument(0)); return null; }).when(syncManager).setCursorItem(Mockito.any());
        }
    }

    public interface ItemFluidFactory { Object create(ItemStack stack); }
}
