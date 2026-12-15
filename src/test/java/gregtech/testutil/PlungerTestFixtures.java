package gregtech.testutil;

import gregtech.api.items.toolitem.IGTTool;
import gregtech.api.items.toolitem.IGTToolDefinition;
import gregtech.api.items.toolitem.ToolHelper;
import gregtech.common.items.tool.PlungerBehavior;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.launchwrapper.LaunchClassLoader;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.templates.FluidHandlerItemStackSimple;
import net.minecraftforge.fml.common.asm.transformers.deobf.FMLDeobfuscatingRemapper;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.items.ItemStackHandler;

import com.google.common.io.ByteStreams;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.mockito.Mockito;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;

public final class PlungerTestFixtures {

    private static Item plungerItem;
    private static Item stackableEmptyBucket;
    private static Item singleFullBucket;
    private static boolean remapperSeeded;

    private PlungerTestFixtures() {}

    public static void ensureToolHelperRemapper() {
        if (remapperSeeded) {
            return;
        }
        String key = "net.minecraftforge.gradle.GradleStart.srg.srg-mcp";
        String prev = System.getProperty(key);
        Path tempSrg = null;
        try {
            tempSrg = Files.createTempFile("gt-unit-srg-", ".srg");
            String mapping = "CL: net/minecraft/block/Block net/minecraft/block/Block\n" +
                    "MD: net/minecraft/block/Block/func_180643_i " +
                    "(Lnet/minecraft/block/state/IBlockState;)Lnet/minecraft/item/ItemStack; " +
                    "net/minecraft/block/Block/getSilkTouchDrop " +
                    "(Lnet/minecraft/block/state/IBlockState;)Lnet/minecraft/item/ItemStack;\n";
            Files.write(tempSrg, mapping.getBytes(StandardCharsets.UTF_8));
            System.setProperty(key, tempSrg.toAbsolutePath().toString());
            LaunchClassLoader loader = new LaunchClassLoader(new URL[0]) {
                @Override
                public byte[] getClassBytes(String name) throws IOException {
                    try (InputStream in = Block.class.getClassLoader()
                            .getResourceAsStream(name.replace('.', '/') + ".class")) {
                        return in == null ? null : ByteStreams.toByteArray(in);
                    }
                }
            };
            FMLDeobfuscatingRemapper.INSTANCE.setup(null, loader, null);
            remapperSeeded = true;
        } catch (IOException e) {
            throw new IllegalStateException("Failed to seed SRG mapping for ToolHelper", e);
        } finally {
            if (prev == null) {
                System.clearProperty(key);
            } else {
                System.setProperty(key, prev);
            }
            if (tempSrg != null) {
                try {
                    Files.deleteIfExists(tempSrg);
                } catch (IOException ignored) {}
            }
        }
    }

    public static ItemStack plungerStack(int maxDamage, int currentDamage, boolean unbreakable) {
        ensureToolHelperRemapper();
        if (plungerItem == null) {
            ResourceLocation key = new ResourceLocation("minecraft", "test_plunger_tool_shared");
            Item existing = ForgeRegistries.ITEMS.getValue(key);
            if (existing != null) {
                plungerItem = existing;
            } else {
                IGTToolDefinition stats = Mockito.mock(IGTToolDefinition.class);
                Mockito.when(stats.getToolDamagePerCraft(Mockito.any(ItemStack.class))).thenReturn(1);
                plungerItem = new StubPlungerTool(stats, maxDamage).setRegistryName(key);
                ForgeRegistries.ITEMS.register(plungerItem);
            }
        }
        plungerItem.setMaxDamage(maxDamage);
        ItemStack stack = new ItemStack(plungerItem, 1, currentDamage);
        if (unbreakable) {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setBoolean(ToolHelper.UNBREAKABLE_KEY, true);
            stack.setTagCompound(tag);
        }
        return stack;
    }

    public static ItemStack emptyBucket16(int count) {
        ensureBucketsRegistered();
        return new ItemStack(stackableEmptyBucket, count);
    }

    public static ItemStack fullBucket1(Fluid fluid) {
        ensureBucketsRegistered();
        return FluidSyncTestFixtures.fluidCell(singleFullBucket, fluid, 1);
    }

    public static ItemStackHandler rejectRealInsertHandler(int slots) {
        return new ItemStackHandler(slots) {
            @Override
            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                return simulate ? super.insertItem(slot, stack, true) : stack;
            }
        };
    }

    public static FluidTank partialRealDrainTank(int initial, int execCap) {
        return new FluidTank(new FluidStack(FluidRegistry.WATER, initial), 4000) {
            @Override
            public FluidStack drainInternal(int maxDrain, boolean doDrain) {
                if (!doDrain) {
                    return super.drainInternal(maxDrain, false);
                }
                return execCap <= 0 ? null : super.drainInternal(Math.min(maxDrain, execCap), true);
            }
        };
    }

    private static void ensureBucketsRegistered() {
        if (stackableEmptyBucket == null) {
            stackableEmptyBucket = FluidSyncTestFixtures.registerFluidHandlerItem(
                    "test_empty_bucket_stack16",
                    s -> new FluidHandlerItemStackSimple(s, 1000) {
                        @Override
                        public int fill(FluidStack resource, boolean doFill) {
                            int filled = super.fill(resource, doFill);
                            if (filled == capacity && doFill) {
                                container = fullBucket1(resource.getFluid());
                            }
                            return filled;
                        }
                    });
            stackableEmptyBucket.setMaxStackSize(16);
        }
        if (singleFullBucket == null) {
            singleFullBucket = FluidSyncTestFixtures.registerFluidHandlerItem(
                    "test_full_bucket_stack1",
                    s -> new FluidHandlerItemStackSimple.SwapEmpty(s, new ItemStack(stackableEmptyBucket), 1000));
            singleFullBucket.setMaxStackSize(1);
        }
    }

    private static final class StubPlungerTool extends Item implements IGTTool {

        private final IGTToolDefinition toolStats;

        private StubPlungerTool(IGTToolDefinition toolStats, int maxDamage) {
            this.toolStats = toolStats;
            setMaxStackSize(1);
            setMaxDamage(maxDamage);
        }

        @Override
        public ICapabilityProvider initCapabilities(@NotNull ItemStack stack, @Nullable NBTTagCompound nbt) {
            return PlungerBehavior.INSTANCE.createProvider(stack, nbt);
        }

        @Override public String getDomain() { return "gregtech"; }
        @Override public String getToolId() { return "test_plunger"; }
        @Override public boolean isElectric() { return false; }
        @Override public int getElectricTier() { return -1; }
        @Override public IGTToolDefinition getToolStats() { return toolStats; }
        @Override @Nullable public SoundEvent getSound() { return null; }
        @Override public boolean playSoundOnBlockDestroy() { return false; }
        @Override @Nullable public String getOreDictName() { return null; }
        @Override @NotNull public List<String> getSecondaryOreDicts() { return Collections.emptyList(); }
        @Override @Nullable public Supplier<ItemStack> getMarkerItem() { return null; }
    }
}
