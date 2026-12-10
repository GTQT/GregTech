package gregtech.testutil;

import gregtech.api.capability.impl.GTFluidHandlerItemStack;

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
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;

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

    public interface ItemFluidFactory { Object create(ItemStack stack); }
}
