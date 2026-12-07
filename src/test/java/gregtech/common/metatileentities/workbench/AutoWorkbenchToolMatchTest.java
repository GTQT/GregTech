package gregtech.common.metatileentities.workbench;

import gregtech.api.items.toolitem.IGTToolDefinition;
import gregtech.api.items.toolitem.ItemGTTool;
import gregtech.api.items.toolitem.ItemGTToolbelt;
import gregtech.api.modules.IModuleManager;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AutoWorkbenchToolMatchTest {

    private static IModuleManager previousModuleManager;

    @BeforeAll
    static void initialize() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @Test
    void gtToolConsumesFinalDurabilityUseAndRetainsDamagedToolInModeZero() {
        var bench = new MetaTileEntityAutoWorkbench(new ResourceLocation("gregtech", "test_bench_gt_tool"), 1);
        ItemGTTool gtTool = createTestGtTool("test_bench_gt_tool");
        bench.getTemplateInventory().setStackInSlot(0, gtToolStack(gtTool, "iron", 0));
        bench.getBenchInventory().setStackInSlot(17, gtToolStack(gtTool, "iron", 4));

        IItemHandler outCap = bench.getExternalItemHandler(bench.getOutputFacing());
        IItemHandler sideCap = bench.getExternalItemHandler(EnumFacing.UP);
        assertTrue(outCap.extractItem(17, 1, true).isEmpty());
        assertTrue(sideCap.extractItem(17, 1, true).isEmpty());

        bench.getBenchInventory().setStackInSlot(17, gtToolStack(gtTool, "iron", 8));
        ItemStack[] grid = new ItemStack[9];
        grid[0] = gtToolStack(gtTool, "iron", 0);
        ItemStack crafted = bench.tryConsumeAndReturn(grid,
                RecipeUnitTestFixtures.craftingRecipeStub(new ItemStack(Items.STICK), false),
                new ItemStack(Items.STICK));
        assertSame(Items.STICK, crafted.getItem());
        assertTrue(bench.getBenchInventory().getStackInSlot(17).isEmpty());
        assertTrue(bench.getBenchInventory().getStackInSlot(9).isEmpty());
    }

    @Test
    void modeEightConsumesExactDamagedToolsWithoutTouchingFreshTool() {
        var bench = new MetaTileEntityAutoWorkbench(new ResourceLocation("gregtech", "test_bench_mode8_tool"), 1);
        bench.setMode(8);
        ItemGTTool gtTool = createTestGtTool("test_bench_mode8_gt_tool");
        bench.getBenchInventory().setStackInSlot(1, gtToolStack(gtTool, "iron", 6));
        bench.getBenchInventory().setStackInSlot(2, gtToolStack(gtTool, "iron", 7));
        bench.getBenchInventory().setStackInSlot(3, gtToolStack(gtTool, "iron", 0));

        ItemStack[] grid = new ItemStack[9];
        grid[0] = gtToolStack(gtTool, "iron", 6);
        grid[1] = gtToolStack(gtTool, "iron", 7);
        ItemStack repaired = bench.tryConsumeAndReturn(grid,
                RecipeUnitTestFixtures.craftingRecipeStub(gtToolStack(gtTool, "iron", 2), true),
                gtToolStack(gtTool, "iron", 2));
        assertSame(gtTool, repaired.getItem());
        assertTrue(bench.getBenchInventory().getStackInSlot(1).isEmpty());
        assertTrue(bench.getBenchInventory().getStackInSlot(2).isEmpty());
        assertEquals(0, gtTool.getDamage(bench.getBenchInventory().getStackInSlot(3)));
    }

    @Test
    void toolbeltChecksInnerToolsInsteadOfConsumingEmptyBelt() {
        var bench = new MetaTileEntityAutoWorkbench(new ResourceLocation("gregtech", "test_bench_toolbelt"), 1);
        ItemGTTool hammer = createTestGtTool("test_belt_inner_hammer");
        ItemGTToolbelt belt = createTestToolbelt("test_belt_item", hammer);
        ItemStack loadedTemplate = beltWithTool(belt, gtToolStack(hammer, "iron", 0));
        ItemStack loadedDamaged = beltWithTool(belt, gtToolStack(hammer, "iron", 4));
        bench.getTemplateInventory().setStackInSlot(0, loadedTemplate);
        bench.getBenchInventory().setStackInSlot(0, loadedDamaged.copy());
        bench.getBenchInventory().setStackInSlot(9, new ItemStack(belt));
        assertSame(belt, bench.getExternalItemHandler(bench.getOutputFacing()).extractItem(9, 1, true).getItem());
        ItemStack[] grid = new ItemStack[9];
        grid[0] = loadedTemplate;
        var stub = RecipeUnitTestFixtures.craftingRecipeStub(new ItemStack(Items.STICK), true);
        assertSame(Items.STICK, bench.tryConsumeAndReturn(grid, stub, new ItemStack(Items.STICK)).getItem());
        assertTrue(bench.getBenchInventory().getStackInSlot(0).isEmpty());
        assertSame(belt, bench.getBenchInventory().getStackInSlot(9).getItem());
        bench.setMode(9);
        bench.getBenchInventory().setStackInSlot(0, loadedDamaged.copy());
        grid[0] = loadedDamaged;
        assertSame(Items.STICK, bench.tryConsumeAndReturn(grid, stub, new ItemStack(Items.STICK)).getItem());
        assertTrue(bench.getBenchInventory().getStackInSlot(0).isEmpty());
        assertSame(belt, bench.getBenchInventory().getStackInSlot(9).getItem());
    }

    private static ItemGTTool createTestGtTool(String name) {
        IGTToolDefinition stats = mock(IGTToolDefinition.class);
        when(stats.getToolDamagePerCraft(any(ItemStack.class))).thenReturn(2);
        return new ItemGTTool("gregtech", name, -1, stats, null, false,
                Collections.emptySet(), "testBenchTool", Collections.emptyList(), null) {
            @Override
            public int getMaxDamage(ItemStack stack) { return 9; }
            @Override
            public int getDamage(ItemStack stack) {
                return stack.hasTagCompound() ? stack.getTagCompound().getCompoundTag("GT.Tool").getInteger("Durability") : 0;
            }
            @Override
            public boolean hasContainerItem(ItemStack stack) { return true; }
            @Override
            public ItemStack getContainerItem(ItemStack stack) {
                int next = getDamage(stack) + 2;
                return next > getMaxDamage(stack) ? ItemStack.EMPTY : gtToolStack(this, "iron", next);
            }
        };
    }

    private static ItemGTToolbelt createTestToolbelt(String name, ItemGTTool innerType) {
        return new ItemGTToolbelt("gregtech", name, null) {
            @Override public int getDamage(ItemStack stack) { return 0; }
            @Override public ICapabilityProvider initCapabilities(ItemStack stack, @Nullable NBTTagCompound nbt) {
                return new SimpleBeltProvider(innerType);
            }
            @Override public int getSlotCount(@NotNull ItemStack toolbelt) { return 1; }
            @Override public @NotNull ItemStack getToolInSlot(@NotNull ItemStack toolbelt, int slot) {
                IItemHandler cap = toolbelt.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
                return cap == null || slot != 0 ? ItemStack.EMPTY : cap.getStackInSlot(0);
            }
        };
    }

    private static ItemStack beltWithTool(ItemGTToolbelt belt, ItemStack tool) {
        ItemStack stack = new ItemStack(belt);
        ((ItemStackHandler) stack.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null)).setStackInSlot(0, tool);
        return stack;
    }

    private static ItemStack gtToolStack(ItemGTTool tool, String material, int durability) {
        ItemStack stack = new ItemStack(tool);
        NBTTagCompound toolTag = new NBTTagCompound();
        toolTag.setString("Material", material);
        toolTag.setInteger("Durability", durability);
        NBTTagCompound root = new NBTTagCompound();
        root.setTag("GT.Tool", toolTag);
        stack.setTagCompound(root);
        return stack;
    }

    private static final class SimpleBeltProvider extends ItemStackHandler implements ICapabilityProvider {
        private final ItemGTTool innerType;
        private SimpleBeltProvider(ItemGTTool innerType) { super(1); this.innerType = innerType; }
        @Override public boolean hasCapability(@NotNull Capability<?> cap, @Nullable EnumFacing f) {
            return cap == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY;
        }
        @Override public <T> T getCapability(@NotNull Capability<T> cap, @Nullable EnumFacing f) {
            return cap == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY ? CapabilityItemHandler.ITEM_HANDLER_CAPABILITY.cast(this) : null;
        }
        @Override public NBTTagCompound serializeNBT() {
            NBTTagCompound nbt = new NBTTagCompound();
            ItemStack s = getStackInSlot(0);
            if (!s.isEmpty() && s.getTagCompound() != null) nbt.setTag("T", s.getTagCompound().copy());
            return nbt;
        }
        @Override public void deserializeNBT(NBTTagCompound nbt) {
            setStackInSlot(0, ItemStack.EMPTY);
            if (!nbt.hasKey("T")) return;
            ItemStack s = new ItemStack(innerType);
            s.setTagCompound(nbt.getCompoundTag("T").copy());
            setStackInSlot(0, s);
        }
    }
}
