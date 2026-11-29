package gregtech.api.util;

import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.modules.IModuleManager;
import gregtech.common.inventory.SimpleItemInfo;
import gregtech.integration.jei.recipe.RecipeMapCategory;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.IFluidTankProperties;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class CoreHashStrategiesAndKeysTest {

    private static IModuleManager previousModuleManager;

    @BeforeAll
    static void init() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @Test
    void stackHashStrategiesUseSingletonsIsolateBuildersAndCompareFluidByName() {
        assertSame(ItemStackHashStrategy.comparingAll(), ItemStackHashStrategy.comparingAll());
        assertSame(ItemStackHashStrategy.comparingAllButCount(), ItemStackHashStrategy.comparingAllButCount());
        assertSame(ItemStackHashStrategy.comparingItemDamageCount(), ItemStackHashStrategy.comparingItemDamageCount());
        assertSame(FluidStackHashStrategy.comparingAll(), FluidStackHashStrategy.comparingAll());
        assertSame(FluidStackHashStrategy.comparingAllButAmount(), FluidStackHashStrategy.comparingAllButAmount());

        ItemStackHashStrategy.Builder builder = ItemStackHashStrategy.builder().compareItem(true);
        ItemStackHashStrategy ignoreCount = builder.build();
        builder.compareCount(true);
        assertTrue(ignoreCount.equals(new ItemStack(Items.IRON_INGOT, 1), new ItemStack(Items.IRON_INGOT, 8)));

        Fluid f1 = RecipeUnitTestFixtures.testFluid("wave5_same_name_fluid");
        Fluid f2 = RecipeUnitTestFixtures.testFluid("wave5_other_fluid");
        FluidStack s1 = new FluidStack(f1, 250);
        FluidStack s2 = new FluidStack(f1, 250);
        FluidStack s3 = new FluidStack(f1, 500);
        FluidStackHashStrategy fluidAll = FluidStackHashStrategy.comparingAll();
        FluidStackHashStrategy fluidNoAmt = FluidStackHashStrategy.comparingAllButAmount();
        assertTrue(fluidAll.equals(s1, s2));
        assertEquals(fluidAll.hashCode(s1), fluidAll.hashCode(s2));
        assertFalse(fluidAll.equals(s1, s3));
        assertTrue(fluidNoAmt.equals(s1, s3));
        assertEquals(fluidNoAmt.hashCode(s1), fluidNoAmt.hashCode(s3));
        assertFalse(fluidNoAmt.equals(s1, new FluidStack(f2, 250)));
    }

    @Test
    void simpleItemInfoEqualsMatchesAllButCountHashCode() {
        SimpleItemInfo info1 = new SimpleItemInfo(new ItemStack(Items.IRON_INGOT, 1));
        SimpleItemInfo info2 = new SimpleItemInfo(new ItemStack(Items.IRON_INGOT, 32));
        assertEquals(info1, info2);
        assertEquals(info1.hashCode(), info2.hashCode());

        ItemStack tagged = new ItemStack(Items.IRON_INGOT, 1);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("k", 1);
        tagged.setTagCompound(tag);
        assertNotEquals(info1, new SimpleItemInfo(tagged));
    }

    @Test
    void multiFluidTankEntryEnforcesSymmetryAndRecipeMapCategoryFindsDelegate() {
        FluidTank raw0 = new FluidTank(1000);
        FluidTank raw1 = new FluidTank(2000);
        FluidTankList listA = new FluidTankList(false, raw0, raw1);
        FluidTankList listB = new FluidTankList(false, raw0, raw1);
        IMultipleTankHandler.ITankEntry entryA0 = listA.getTankAt(0);
        IMultipleTankHandler.ITankEntry entryB0 = listB.getTankAt(0);

        assertEquals(entryA0, entryB0);
        assertEquals(entryB0, entryA0);
        assertEquals(entryA0.hashCode(), entryB0.hashCode());
        assertFalse(entryA0.equals(raw0));
        assertFalse(raw0.equals(entryA0));

        assertEquals(0, RecipeMapCategory.indexOfTank(listA, entryA0));
        assertEquals(0, RecipeMapCategory.indexOfTank(listA, raw0));
        assertEquals(1, RecipeMapCategory.indexOfTank(listA, raw1));
        assertEquals(-1, RecipeMapCategory.indexOfTank(listA, new FluidTank(1000)));
    }

    @Test
    void fluidTankPropertiesHashStrategyIsNullSafeAndAmountAware() {
        Fluid fluid = RecipeUnitTestFixtures.testFluid("wave5_prop_fluid");
        IFluidTankProperties p1 = mockProps(new FluidStack(fluid, 500), 1000);
        IFluidTankProperties p2 = mockProps(new FluidStack(fluid, 500), 1000);
        IFluidTankProperties diffAmount = mockProps(new FluidStack(fluid, 250), 1000);

        IFluidTankPropertiesHashStrategy strategy = IFluidTankPropertiesHashStrategy.create();
        assertSame(strategy, IFluidTankPropertiesHashStrategy.create());
        assertEquals(0, strategy.hashCode(null));
        assertTrue(strategy.equals(null, null));
        assertFalse(strategy.equals(null, p1));
        assertFalse(strategy.equals(p1, null));
        assertTrue(strategy.equals(p1, p2));
        assertEquals(strategy.hashCode(p1), strategy.hashCode(p2));
        assertFalse(strategy.equals(p1, diffAmount));
    }

    @Test
    void facingPosSnapshotsMutableBlockPosForStableHashLookup() {
        BlockPos.MutableBlockPos mutable = new BlockPos.MutableBlockPos(10, 20, 30);
        FacingPos key = new FacingPos(mutable, EnumFacing.NORTH);
        Map<FacingPos, String> cache = new HashMap<>();
        cache.put(key, "route");

        mutable.setPos(99, 88, 77);
        assertEquals(new BlockPos(10, 20, 30), key.getPos());
        assertEquals("route", cache.get(new FacingPos(new BlockPos(10, 20, 30), EnumFacing.NORTH)));
        assertEquals(new FacingPos(null, null), new FacingPos(null, null));
    }

    private static IFluidTankProperties mockProps(FluidStack contents, int capacity) {
        IFluidTankProperties props = Mockito.mock(IFluidTankProperties.class);
        when(props.getContents()).thenReturn(contents);
        when(props.getCapacity()).thenReturn(capacity);
        when(props.canFill()).thenReturn(true);
        when(props.canDrain()).thenReturn(true);
        return props;
    }
}
