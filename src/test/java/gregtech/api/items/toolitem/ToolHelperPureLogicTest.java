package gregtech.api.items.toolitem;

import gregtech.api.items.toolitem.aoe.AoESymmetrical;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.properties.MaterialToolProperty;
import gregtech.api.unification.material.properties.PropertyKey;
import gregtech.testutil.PlungerTestFixtures;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class ToolHelperPureLogicTest {

    @BeforeAll
    static void setUp() {
        PlungerTestFixtures.ensureToolHelperRemapper();
    }

    @Test
    void toolPredicatesAndSpecialDestroySpeedMatchExpectedBlocks() {
        assertFalse(ToolHelper.isTool(ItemStack.EMPTY));
        assertFalse(ToolHelper.isTool(ItemStack.EMPTY, ToolClasses.PICKAXE));
        assertFalse(ToolHelper.areTools(ItemStack.EMPTY, ToolClasses.PICKAXE));
        assertFalse(ToolHelper.isSprayCan(ItemStack.EMPTY));
        assertTrue(ToolHelper.isTool(new ItemStack(Items.IRON_PICKAXE)));
        assertTrue(ToolHelper.isTool(new ItemStack(Items.IRON_PICKAXE), "pickaxe"));
        assertTrue(ToolHelper.areTools(new ItemStack(Items.IRON_PICKAXE), "pickaxe"));
        assertFalse(ToolHelper.isTool(new ItemStack(Items.IRON_PICKAXE), "axe", "hoe"));
        assertTrue(ToolHelper.canMineWithPick(ToolClasses.WRENCH));
        assertTrue(ToolHelper.canMineWithPick(ToolClasses.WIRE_CUTTER));
        assertFalse(ToolHelper.canMineWithPick(ToolClasses.AXE));
        assertEquals(15.0F, ToolHelper.getDestroySpeed(Blocks.WEB.getDefaultState(),
                Collections.singleton(ToolClasses.SWORD)));
        assertEquals(1.5F, ToolHelper.getDestroySpeed(Blocks.LEAVES.getDefaultState(),
                Collections.singleton(ToolClasses.SWORD)));
        assertEquals(-1.0F, ToolHelper.getDestroySpeed(Blocks.STONE.getDefaultState(),
                Collections.singleton(ToolClasses.SWORD)));
    }

    @Test
    void isToolEffectiveCoversPickaxeShovelAxeSwordScytheFileAndCrowbar() {
        Set<String> pick = Collections.singleton(ToolClasses.PICKAXE);
        Block level3Pick = new Block(net.minecraft.block.material.Material.ROCK) {
            @Nullable @Override public String getHarvestTool(@NotNull IBlockState state) { return ToolClasses.PICKAXE; }
            @Override public int getHarvestLevel(@NotNull IBlockState state) { return 3; }
        };
        assertTrue(ToolHelper.isToolEffective(level3Pick.getDefaultState(), pick, 3));
        assertFalse(ToolHelper.isToolEffective(level3Pick.getDefaultState(), pick, 2));
        assertTrue(ToolHelper.isToolEffective(Blocks.OBSIDIAN.getDefaultState(), pick, 3));
        assertTrue(ToolHelper.isToolEffective(Blocks.DIAMOND_ORE.getDefaultState(), pick, 2));
        assertTrue(ToolHelper.isToolEffective(Blocks.IRON_ORE.getDefaultState(), pick, 1));
        assertTrue(ToolHelper.isToolEffective(Blocks.STONE.getDefaultState(), pick, 0));
        assertTrue(ToolHelper.isToolEffective(Blocks.DIRT.getDefaultState(),
                Collections.singleton(ToolClasses.SHOVEL), 0));
        assertTrue(ToolHelper.isToolEffective(Blocks.PLANKS.getDefaultState(),
                Collections.singleton(ToolClasses.AXE), 0));
        assertTrue(ToolHelper.isToolEffective(Blocks.WEB.getDefaultState(),
                Collections.singleton(ToolClasses.SWORD), 0));
        assertTrue(ToolHelper.isToolEffective(Blocks.LEAVES.getDefaultState(),
                Collections.singleton(ToolClasses.SCYTHE), 0));
        assertTrue(ToolHelper.isToolEffective(Blocks.IRON_BARS.getDefaultState(),
                Collections.singleton(ToolClasses.FILE), 0));
        assertTrue(ToolHelper.isToolEffective(Blocks.RAIL.getDefaultState(),
                Collections.singleton(ToolClasses.CROWBAR), 0));
        assertFalse(ToolHelper.isToolEffective(Blocks.STONE.getDefaultState(),
                new HashSet<>(Arrays.asList(ToolClasses.SHOVEL, ToolClasses.AXE)), 0));
    }

    @Test
    void maxDurabilityGuardsMissingToolPropertyWithoutThrowing() {
        Material withTool = Mockito.mock(Material.class);
        when(withTool.hasProperty(PropertyKey.TOOL)).thenReturn(true);
        when(withTool.getProperty(PropertyKey.TOOL)).thenReturn(new MaterialToolProperty(4.0F, 2.0F, 250, 2));
        assertEquals(250, ToolHelper.getMaxDurability(withTool));
        assertEquals(125, ToolHelper.getMaxCraftingDurability(withTool));

        Material withoutTool = Mockito.mock(Material.class);
        when(withoutTool.hasProperty(PropertyKey.TOOL)).thenReturn(false);
        when(withoutTool.getName()).thenReturn("no_tool");
        assertEquals(0, ToolHelper.getMaxDurability(withoutTool));
        assertEquals(0, ToolHelper.getMaxCraftingDurability(withoutTool));
    }

    @Test
    void hasMaterialAndTagHelpersHandleEmptyAndPopulatedStacks() {
        ItemStack plain = new ItemStack(Items.STICK);
        assertFalse(ToolHelper.hasMaterial(plain));
        assertEquals(0, ToolHelper.getFortuneOrLootingLevel(plain));
        assertTrue(ToolHelper.isItemHasFullDurability(plain));
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("k", "v");
        ToolHelper.setBehaviorsTag(plain, tag);
        assertEquals("v", ToolHelper.getBehaviorsTag(plain).getString("k"));
        ToolHelper.getToolTag(plain).setString(ToolHelper.MATERIAL_KEY, "iron");
        assertTrue(ToolHelper.hasMaterial(plain));
    }

    @Test
    void predicatesEffectiveBoundsAndHasMaterialHandleFalseBranches() {
        ItemStack stick = new ItemStack(Items.STICK);
        ItemStack pick = new ItemStack(Items.IRON_PICKAXE);
        assertFalse(ToolHelper.isTool(stick));
        assertFalse(ToolHelper.isTool(stick, ToolClasses.PICKAXE));
        assertFalse(ToolHelper.isTool(pick, ToolClasses.AXE));
        assertFalse(ToolHelper.areTools(pick, ToolClasses.PICKAXE, ToolClasses.AXE));
        assertFalse(ToolHelper.areTools(pick, ToolClasses.AXE));
        assertFalse(ToolHelper.isSprayCan(stick));
        assertEquals(AoESymmetrical.none(), ToolHelper.getMaxAoEDefinition(stick));
        ToolHelper.getToolTag(stick);
        assertFalse(ToolHelper.hasMaterial(stick));

        pick.setItemDamage(5);
        assertFalse(ToolHelper.isItemHasFullDurability(pick));
        Set<String> pickClass = Collections.singleton(ToolClasses.PICKAXE);
        assertFalse(ToolHelper.isToolEffective(Blocks.DIRT.getDefaultState(), pickClass, 2));
        assertFalse(ToolHelper.isToolEffective(Blocks.PLANKS.getDefaultState(), pickClass, 1));
        assertFalse(ToolHelper.isToolEffective(Blocks.LEAVES.getDefaultState(), pickClass, 0));
        assertFalse(ToolHelper.isToolEffective(Blocks.STONE.getDefaultState(),
                Collections.singleton(ToolClasses.CROWBAR), 0));
    }
}
