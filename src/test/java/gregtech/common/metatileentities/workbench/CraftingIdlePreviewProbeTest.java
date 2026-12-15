package gregtech.common.metatileentities.workbench;

import gregtech.api.GTValues;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IElectricItem;
import gregtech.api.capability.impl.ElectricItem;
import gregtech.api.items.toolitem.ItemGTTool;
import gregtech.api.items.toolitem.ItemGTToolbelt;
import gregtech.api.items.toolitem.ToolDefinitionBuilder;
import gregtech.api.util.GTLog;
import gregtech.common.metatileentities.workbench.CraftingRecipeMemory.MemorizedRecipe;

import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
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
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static gregtech.common.metatileentities.workbench.CraftingChainRoundAtomicityTest.logicWithCached;
import static gregtech.common.metatileentities.workbench.CraftingChainRoundAtomicityTest.matrixOf;
import static gregtech.common.metatileentities.workbench.CraftingChainRoundAtomicityTest.shapeless;
import static gregtech.common.metatileentities.workbench.CraftingChainRoundAtomicityTest.stepOf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class CraftingIdlePreviewProbeTest {

    private static Capability<IItemHandler> prevItemCap;
    private static Capability<IElectricItem> prevElectricCap;
    private static ElectricSawItem electricSaw;
    private static ProbeToolbelt toolbelt;

    @SuppressWarnings("unchecked")
    @BeforeAll
    static void setUpClass() {
        Bootstrap.register();
        prevItemCap = CapabilityItemHandler.ITEM_HANDLER_CAPABILITY;
        if (prevItemCap == null) CapabilityItemHandler.ITEM_HANDLER_CAPABILITY = Mockito.mock(Capability.class, Mockito.CALLS_REAL_METHODS);
        prevElectricCap = GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM;
        if (prevElectricCap == null) GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM = Mockito.mock(Capability.class, Mockito.CALLS_REAL_METHODS);
        electricSaw = new ElectricSawItem();
        toolbelt = new ProbeToolbelt();
    }

    @AfterAll
    static void tearDownClass() { CapabilityItemHandler.ITEM_HANDLER_CAPABILITY = prevItemCap; GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM = prevElectricCap; }

    @Test
    void snapshotA_1Of4TinyCoalChainIdlePreviewOn2000Slots() {
        CountingInventory inv = populate2000Slots(1);
        List<IRecipe> recipes = buildChainRecipes();
        List<MemorizedRecipe> memory = buildChainMemory(recipes);
        CraftingRecipeLogic logic = logicWithCached(inv, matrixOf(new ItemStack(Items.COAL, 1, 0), new ItemStack(Items.STICK)), recipes.get(3));
        logic.refreshStackMap(); inv.reset();
        boolean skipped = runChainPoll(inv, logic, memory, recipes);
        logMetrics("SnapshotB.chainPoll_1of4TinyCoal", skipped, inv);
        assertEquals(0, inv.fillerSimExtracts); assertEquals(0, inv.realWrites); inv.reset();
        for (int tick = 1; tick <= 30; tick++) {
            logic.detectAndSendChanges(false);
            if (tick % 10 == 0) runChainPoll(inv, logic, memory, recipes);
        }
        logMetrics("SnapshotB.idleWindow30Ticks_1of4TinyCoal", false, inv);
        assertEquals(0, inv.fillerSimExtracts); assertEquals(0, inv.realWrites);
        assertEquals(4, inv.getStackInSlot(0).getCount()); assertEquals(1, inv.getStackInSlot(1).getCount());
    }

    @Test
    void snapshotA_zeroTinyCoalWithElectricToolIdlePreviewOn2000Slots() {
        CountingInventory inv = populate2000Slots(0);
        List<IRecipe> recipes = buildChainRecipes();
        CraftingRecipeLogic logic = logicWithCached(inv, matrixOf(new ItemStack(Items.COAL, 1, 0), new ItemStack(Items.STICK)), recipes.get(3));
        logic.refreshStackMap(); inv.reset();
        boolean skipped = runChainPoll(inv, logic, buildChainMemory(recipes), recipes);
        logMetrics("SnapshotB.chainPoll_0of4TinyCoal_electricTool", skipped, inv);
        assertEquals(0, inv.fillerSimExtracts); assertEquals(0, inv.realWrites);
    }

    @Test
    void snapshotA_directInputPollWithMixedElectricToolsAndToolbeltsOn2000Slots() {
        CountingInventory inv = populate2000Slots(0);
        ItemStack oak = new ItemStack(Blocks.PLANKS);
        IRecipe makeStick = shapeless(new ItemStack(Items.STICK, 4), Ingredient.fromStacks(oak), Ingredient.fromStacks(oak), Ingredient.fromItem(electricSaw));
        CraftingRecipeLogic logic = logicWithCached(inv, matrixOf(oak, oak, sawStack(0, 0L)), makeStick);
        logic.refreshStackMap(); inv.reset();
        for (int tick = 0; tick < 30; tick++) logic.detectAndSendChanges(false);
        logMetrics("SnapshotB.directInput30Ticks_mixedTools", false, inv);
        assertEquals(0, inv.fillerSimExtracts); assertEquals(0, inv.realWrites);
    }

    private static boolean runChainPoll(CountingInventory inv, CraftingRecipeLogic logic, List<MemorizedRecipe> memory, List<IRecipe> recipes) {
        logic.refreshStackMap();
        var target = MemorizedRecipe.createVirtual(logic.getCraftingMatrix(), new ItemStack(Blocks.TORCH, 4));
        var plan = new CraftingChainSolver().solve(target, memory, inv,
                g -> recipes.stream().filter(r -> r.matches(g, null)).findFirst().orElse(null), logic::countItemInInventory);
        assertFalse(plan.canExecute);
        if (logic.missingTargetIngredient(plan)) return true;
        if (plan.steps.size() > 1 && logic.trySubstituteChain(plan, null).canExecute) return false;
        logic.canCraftDirectlyInstead();
        return false;
    }

    private static List<IRecipe> buildChainRecipes() {
        ItemStack oak = new ItemStack(Blocks.PLANKS), tiny = new ItemStack(Items.COAL, 1, 1), dust = new ItemStack(Items.COAL, 1, 0);
        Ingredient tinyIng = Ingredient.fromStacks(tiny);
        return Arrays.asList(
                shapeless(new ItemStack(Blocks.PLANKS, 2), Ingredient.fromStacks(new ItemStack(Blocks.LOG))),
                shapeless(new ItemStack(Items.STICK, 4), Ingredient.fromStacks(oak), Ingredient.fromStacks(oak), Ingredient.fromItem(electricSaw)),
                shapeless(dust.copy(), tinyIng, tinyIng, tinyIng, tinyIng),
                shapeless(new ItemStack(Blocks.TORCH, 4), Ingredient.fromStacks(dust), Ingredient.fromStacks(new ItemStack(Items.STICK))));
    }

    private static List<MemorizedRecipe> buildChainMemory(List<IRecipe> r) {
        ItemStack oak = new ItemStack(Blocks.PLANKS), tiny = new ItemStack(Items.COAL, 1, 1), dust = new ItemStack(Items.COAL, 1, 0);
        return Arrays.asList(
                stepOf(r.get(0), new ItemStack(Blocks.PLANKS, 2), new ItemStack(Blocks.LOG)).recipe,
                stepOf(r.get(1), new ItemStack(Items.STICK, 4), oak, oak, sawStack(0, 0L)).recipe,
                stepOf(r.get(2), dust, tiny, tiny, tiny, tiny).recipe);
    }

    private static CountingInventory populate2000Slots(int tinyCoalCount) {
        CountingInventory inv = new CountingInventory(2000);
        inv.setStackInSlot(0, new ItemStack(Blocks.LOG, 4));
        if (tinyCoalCount > 0) inv.setStackInSlot(1, new ItemStack(Items.COAL, tinyCoalCount, 1));
        for (int i = 0; i < 10; i++) {
            ItemStack belt = new ItemStack(toolbelt);
            IItemHandler cap = belt.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
            if (i >= 3 && i < 7) cap.insertItem(0, new ItemStack(Items.IRON_PICKAXE, 1, i), false);
            else if (i >= 7) cap.insertItem(0, sawStack(99, i == 9 ? 1000L : 0L), false);
            inv.setStackInSlot(2 + i, belt); inv.setStackInSlot(12 + i, sawStack(99 - (i % 2), i == 9 ? 1000L : (i == 8 ? 100L : 0L)));
        }
        Item[] junk = { Item.getItemFromBlock(Blocks.STONE), Item.getItemFromBlock(Blocks.DIRT), Item.getItemFromBlock(Blocks.SAND), Item.getItemFromBlock(Blocks.GRAVEL) };
        for (int i = 22; i < 100; i++) inv.setStackInSlot(i, new ItemStack(junk[i % junk.length], 64));
        for (int i = 100; i < 1996; i++) inv.setStackInSlot(i, new ItemStack(Blocks.COBBLESTONE, 64));
        inv.armed = true; return inv;
    }

    private static ItemStack sawStack(int damage, long charge) {
        ItemStack s = new ItemStack(electricSaw); NBTTagCompound tag = new NBTTagCompound(); tag.setInteger("Damage", damage); s.setTagCompound(tag);
        if (charge > 0) s.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null).charge(charge, GTValues.LV, true, false);
        return s;
    }

    private static void logMetrics(String label, boolean skipped, CountingInventory inv) {
        GTLog.logger.info("{} skipped={} reads={} fillerReads={} simExtracts={} fillerSimExtracts={} simInserts={} realWrites={}", label, skipped, inv.reads, inv.fillerReads, inv.simExtracts, inv.fillerSimExtracts, inv.simInserts, inv.realWrites);
    }

    private static final class CountingInventory extends ItemStackHandler {
        long reads, fillerReads, simExtracts, fillerSimExtracts, simInserts, realWrites; boolean armed;
        CountingInventory(int size) { super(size); }
        void reset() { reads = fillerReads = simExtracts = fillerSimExtracts = simInserts = realWrites = 0; }
        @Override public @NotNull ItemStack getStackInSlot(int s) { reads++; if (s >= 22) fillerReads++; return super.getStackInSlot(s); }
        @Override public @NotNull ItemStack extractItem(int s, int a, boolean sim) { if (sim) { simExtracts++; if (s >= 22) fillerSimExtracts++; } else if (armed) realWrites++; return super.extractItem(s, a, sim); }
        @Override public @NotNull ItemStack insertItem(int s, @NotNull ItemStack st, boolean sim) { if (sim) simInserts++; else if (armed) realWrites++; return super.insertItem(s, st, sim); }
        @Override public void setStackInSlot(int s, @NotNull ItemStack st) { if (armed) realWrites++; super.setStackInSlot(s, st); }
    }

    private static <T> ICapabilityProvider singleCap(Capability<T> cap, T instance) {
        return new ICapabilityProvider() {
            @Override public boolean hasCapability(@NotNull Capability<?> c, @Nullable EnumFacing f) { return c == cap; }
            @SuppressWarnings("unchecked") @Override public <U> U getCapability(@NotNull Capability<U> c, @Nullable EnumFacing f) { return c == cap ? (U) instance : null; }
        };
    }

    private static final class ProbeToolbelt extends ItemGTToolbelt {
        ProbeToolbelt() { super("gregtech", "probe_belt", () -> ItemStack.EMPTY); }
        @Override public boolean isDamaged(@NotNull ItemStack s) { return false; }
        @Override public ICapabilityProvider initCapabilities(@NotNull ItemStack s, NBTTagCompound nbt) { return singleCap(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, new ToolStackHandler(4) { @Override public boolean isItemValid(int slot, @NotNull ItemStack st) { return true; } }); }
    }

    private static final class ElectricSawItem extends ItemGTTool {
        ElectricSawItem() { super("gregtech", "probe_electric_saw", GTValues.LV, new ToolDefinitionBuilder().crafting().damagePerCraftingAction(4).build(), null, false, Collections.emptySet(), null, Collections.emptyList(), () -> ItemStack.EMPTY); }
        @Override public boolean hasContainerItem(@NotNull ItemStack s) { return true; }
        @Override public @NotNull ItemStack getContainerItem(@NotNull ItemStack s) { return s.copy(); }
        @Override public boolean isDamaged(@NotNull ItemStack s) { return getDamage(s) > 0; }
        @Override public int getMaxDamage(@NotNull ItemStack s) { return 100; }
        @Override public int getDamage(@NotNull ItemStack s) { return s.hasTagCompound() ? s.getTagCompound().getInteger("Damage") : 0; }
        @Override public ICapabilityProvider initCapabilities(@NotNull ItemStack s, @Nullable NBTTagCompound nbt) { return singleCap(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, new ElectricItem(s, 10000L, GTValues.LV, true, false)); }
    }
}
