package gregtech.testutil;

import gregtech.api.items.toolitem.IGTTool;
import gregtech.api.items.toolitem.IGTToolDefinition;
import gregtech.api.items.toolitem.ToolHelper;
import gregtech.common.items.armor.CoalJetpack;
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
import java.lang.reflect.Field;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;

public final class PlungerTestFixtures {

    private static final String[] REMAPPER_FIELDS = {
            "classNameBiMap", "rawFieldMaps", "rawMethodMaps", "fieldNameMaps",
            "methodNameMaps", "classLoader", "negativeCacheMethods", "negativeCacheFields"
    };
    private static Item plungerItem, stackableEmptyBucket, singleFullBucket, coalJetpackItem;
    private static boolean toolHelperInitialized;

    private PlungerTestFixtures() {}

    public static void ensureToolHelperRemapper() {
        if (toolHelperInitialized) return;
        String key = "net.minecraftforge.gradle.GradleStart.srg.srg-mcp";
        String prev = System.getProperty(key);
        FMLDeobfuscatingRemapper remapper = FMLDeobfuscatingRemapper.INSTANCE;
        Field[] fields = new Field[REMAPPER_FIELDS.length];
        Object[] saved = new Object[REMAPPER_FIELDS.length];
        Path tempSrg = null;
        try {
            for (int i = 0; i < REMAPPER_FIELDS.length; i++) {
                fields[i] = FMLDeobfuscatingRemapper.class.getDeclaredField(REMAPPER_FIELDS[i]);
                fields[i].setAccessible(true);
                saved[i] = fields[i].get(remapper);
            }
            tempSrg = Files.createTempFile("gt-unit-srg-", ".srg");
            String mapping = "CL: net/minecraft/block/Block net/minecraft/block/Block\n" +
                    "MD: net/minecraft/block/Block/func_180643_i " +
                    "(Lnet/minecraft/block/state/IBlockState;)Lnet/minecraft/item/ItemStack; " +
                    "net/minecraft/block/Block/getSilkTouchDrop " +
                    "(Lnet/minecraft/block/state/IBlockState;)Lnet/minecraft/item/ItemStack;\n";
            Files.write(tempSrg, mapping.getBytes(StandardCharsets.UTF_8));
            System.setProperty(key, tempSrg.toAbsolutePath().toString());
            LaunchClassLoader loader = new LaunchClassLoader(new URL[0]) {
                @Override public byte[] getClassBytes(String name) throws IOException {
                    try (InputStream in = Block.class.getClassLoader()
                            .getResourceAsStream(name.replace('.', '/') + ".class")) {
                        return in == null ? null : ByteStreams.toByteArray(in);
                    }
                }
            };
            remapper.setup(null, loader, null);
            Class.forName(ToolHelper.class.getName());
            toolHelperInitialized = true;
        } catch (IOException | ReflectiveOperationException e) {
            throw new IllegalStateException("Failed to initialize ToolHelper", e);
        } finally {
            IllegalAccessException restoreFailure = null;
            for (int i = 0; i < fields.length; i++) {
                if (fields[i] != null) {
                    try { fields[i].set(remapper, saved[i]); } catch (IllegalAccessException e) { restoreFailure = e; }
                }
            }
            if (prev == null) System.clearProperty(key); else System.setProperty(key, prev);
            if (tempSrg != null) { try { Files.deleteIfExists(tempSrg); } catch (IOException ignored) {} }
            if (restoreFailure != null) {
                throw new IllegalStateException("Failed to restore FMLDeobfuscatingRemapper", restoreFailure);
            }
        }
    }

    public static ItemStack plungerStack(int maxDamage, int currentDamage, boolean unbreakable) {
        ensureToolHelperRemapper();
        if (plungerItem == null) {
            ResourceLocation key = new ResourceLocation("minecraft", "test_plunger_tool_shared");
            plungerItem = ForgeRegistries.ITEMS.getValue(key);
            if (plungerItem == null) {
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

    public static ItemStack coalJetpackStack() {
        if (coalJetpackItem == null) {
            ResourceLocation key = new ResourceLocation("minecraft", "test_coal_jetpack_state_shared");
            coalJetpackItem = ForgeRegistries.ITEMS.getValue(key);
            if (coalJetpackItem == null) {
                coalJetpackItem = new Item() {
                    @Override public ICapabilityProvider initCapabilities(@NotNull ItemStack s, @Nullable NBTTagCompound n) {
                        return new CoalJetpack.Provider(s);
                    }
                }.setMaxStackSize(1).setRegistryName(key);
                ForgeRegistries.ITEMS.register(coalJetpackItem);
            }
        }
        return new ItemStack(coalJetpackItem, 1);
    }

    public static ItemStack emptyBucket16(int count) { ensureBucketsRegistered(); return new ItemStack(stackableEmptyBucket, count); }
    public static ItemStack fullBucket1(Fluid fluid) { ensureBucketsRegistered(); return FluidSyncTestFixtures.fluidCell(singleFullBucket, fluid, 1); }

    public static ItemStackHandler rejectRealInsertHandler(int slots) {
        return new ItemStackHandler(slots) {
            @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                return simulate ? super.insertItem(slot, stack, true) : stack;
            }
        };
    }

    public static FluidTank partialRealDrainTank(int initial, int execCap) {
        return new FluidTank(new FluidStack(FluidRegistry.WATER, initial), 4000) {
            @Override public FluidStack drainInternal(int maxDrain, boolean doDrain) {
                if (!doDrain) return super.drainInternal(maxDrain, false);
                return execCap <= 0 ? null : super.drainInternal(Math.min(maxDrain, execCap), true);
            }
        };
    }

    private static void ensureBucketsRegistered() {
        if (stackableEmptyBucket == null) {
            stackableEmptyBucket = FluidSyncTestFixtures.registerFluidHandlerItem("test_empty_bucket_stack16",
                    s -> new FluidHandlerItemStackSimple(s, 1000) {
                        @Override public int fill(FluidStack resource, boolean doFill) {
                            int filled = super.fill(resource, doFill);
                            if (filled == capacity && doFill) container = fullBucket1(resource.getFluid());
                            return filled;
                        }
                    });
            stackableEmptyBucket.setMaxStackSize(16);
        }
        if (singleFullBucket == null) {
            singleFullBucket = FluidSyncTestFixtures.registerFluidHandlerItem("test_full_bucket_stack1",
                    s -> new FluidHandlerItemStackSimple.SwapEmpty(s, new ItemStack(stackableEmptyBucket), 1000));
            singleFullBucket.setMaxStackSize(1);
        }
    }

    private static final class StubPlungerTool extends Item implements IGTTool {
        private final IGTToolDefinition toolStats;
        private StubPlungerTool(IGTToolDefinition toolStats, int maxDamage) {
            this.toolStats = toolStats; setMaxStackSize(1); setMaxDamage(maxDamage);
        }
        @Override public ICapabilityProvider initCapabilities(@NotNull ItemStack s, @Nullable NBTTagCompound n) {
            return PlungerBehavior.INSTANCE.createProvider(s, n);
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
