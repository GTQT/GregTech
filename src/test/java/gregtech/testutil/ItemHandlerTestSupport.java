package gregtech.testutil;

import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.common.covers.CoverConveyor;
import gregtech.common.covers.CoverItemFilter;
import gregtech.common.covers.ItemFilterMode;
import gregtech.common.covers.ManualImportExportMode;
import gregtech.common.covers.filter.SimpleItemFilter;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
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
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;

import com.mojang.authlib.GameProfile;
import org.mockito.Mockito;

import java.util.UUID;

public final class ItemHandlerTestSupport {

    private ItemHandlerTestSupport() {}

    @SuppressWarnings("unchecked")
    public static Capability<IItemHandler> initItemHandlerCapability() {
        Bootstrap.register();
        Capability<IItemHandler> previous = CapabilityItemHandler.ITEM_HANDLER_CAPABILITY;
        if (CapabilityItemHandler.ITEM_HANDLER_CAPABILITY == null) {
            Capability<IItemHandler> cap = Mockito.mock(Capability.class);
            Mockito.when(cap.cast(Mockito.any())).thenAnswer(inv -> inv.getArgument(0));
            CapabilityItemHandler.ITEM_HANDLER_CAPABILITY = cap;
        }
        return previous;
    }

    public static void restoreItemHandlerCapability(Capability<IItemHandler> previous) {
        CapabilityItemHandler.ITEM_HANDLER_CAPABILITY = previous;
    }

    public static IItemHandler wrapWithFilterCover(IItemHandler backing, ItemFilterMode mode, Item allowed) {
        CoverDefinition def = new CoverDefinition(
                new ResourceLocation("gregtech", "test_filter"), (d, v, s) -> null, ItemStack.EMPTY);
        CoverItemFilter cover = new CoverItemFilter(
                def, Mockito.mock(CoverableView.class), EnumFacing.NORTH, "test", null);
        SimpleItemFilter filter = new SimpleItemFilter(new ItemStack(Items.PAPER));
        filter.getFilterReader().setStackInSlot(0, new ItemStack(allowed));
        cover.getFilterContainer().setFilter(filter);
        cover.setFilterMode(mode);
        return cover.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, backing);
    }

    public static IItemHandler wrapWithConveyorCover(IItemHandler backing, CoverConveyor.ConveyorMode mode,
                                                     ManualImportExportMode manualMode, Item allowed) {
        CoverDefinition def = new CoverDefinition(
                new ResourceLocation("gregtech", "test_conveyor"), (d, v, s) -> null, ItemStack.EMPTY);
        CoverConveyor conveyor = new CoverConveyor(
                def, Mockito.mock(CoverableView.class), EnumFacing.NORTH, 1, 64);
        NBTTagCompound tag = new NBTTagCompound();
        conveyor.writeToNBT(tag);
        tag.setInteger("ConveyorMode", mode.ordinal());
        tag.setInteger("ManualImportExportMode", manualMode.ordinal());
        conveyor.readFromNBT(tag);
        if (allowed != null) {
            SimpleItemFilter filter = new SimpleItemFilter(new ItemStack(Items.PAPER));
            filter.getFilterReader().setStackInSlot(0, new ItemStack(allowed));
            conveyor.getItemFilterContainer().setFilter(filter);
        }
        return conveyor.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, backing);
    }

    public static EntityPlayer createMinimalPlayer() {
        WorldInfo info = new WorldInfo(new WorldSettings(0L, GameType.SURVIVAL, false, false, WorldType.FLAT), "t");
        WorldProvider provider = new WorldProvider() {
            @Override public DimensionType getDimensionType() { return DimensionType.OVERWORLD; }
            @Override public BlockPos getSpawnPoint() { return BlockPos.ORIGIN; }
        };
        World world = new World(null, info, provider, new Profiler(), false) {
            @Override protected IChunkProvider createChunkProvider() { return null; }
            @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) { return false; }
        };
        return new EntityPlayer(world, new GameProfile(UUID.randomUUID(), "tester")) {
            @Override public boolean isSpectator() { return false; }
            @Override public boolean isCreative() { return false; }
        };
    }
}
