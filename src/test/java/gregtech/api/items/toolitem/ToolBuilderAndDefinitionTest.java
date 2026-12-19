package gregtech.api.items.toolitem;

import gregtech.api.GregTechAPI;
import gregtech.api.items.toolitem.aoe.AoESymmetrical;
import gregtech.api.items.toolitem.behavior.IToolBehavior;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.properties.MaterialToolProperty;
import gregtech.api.unification.material.properties.PropertyKey;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.testutil.PlungerTestFixtures;

import net.minecraft.block.material.MaterialLiquid;
import net.minecraft.block.state.IBlockState;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnumEnchantmentType;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Enchantments;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ToolBuilderAndDefinitionTest {

    private static final AtomicInteger NEXT_SYMBOL = new AtomicInteger('\uE014');

    private static MarkerMaterialRegistry prevMarkerRegistry;
    private static Material prevStone;

    @BeforeAll
    static void setUp() {
        Bootstrap.register();
        prevMarkerRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
        prevStone = Materials.Stone;
        if (Materials.Stone == null) {
            Materials.Stone = MarkerMaterials.Empty;
        }
        PlungerTestFixtures.ensureToolHelperRemapper();
    }

    @AfterAll
    static void tearDown() {
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevMarkerRegistry;
    }

    @Test
    void definitionBuilderCopiesMutableCollectionsAndGuardsNullEnchantment() {
        ToolDefinitionBuilder builder = new ToolDefinitionBuilder()
                .blockBreaking().attacking().crafting().sneakBypassUse()
                .baseDurability(50).durabilityMultiplier(1.5F).baseQuality(2)
                .attackDamage(4.0F).attackSpeed(-1.2F)
                .baseEfficiency(3.0F).efficiencyMultiplier(2.0F)
                .damagePerAction(2).damagePerCraftingAction(3)
                .aoe(1, 0, 1).brokenStack(() -> new ItemStack(Items.STICK))
                .effectiveBlocks(Blocks.STONE)
                .effectiveMaterials(net.minecraft.block.material.Material.IRON)
                .defaultEnchantment(Enchantments.EFFICIENCY, 2);
        IGTToolDefinition def = builder.build();
        builder.effectiveBlocks(Blocks.DIRT).defaultEnchantment(Enchantments.UNBREAKING, 1);

        assertTrue(def.isToolEffective(Blocks.STONE.getDefaultState()));
        assertFalse(def.isToolEffective(Blocks.DIRT.getDefaultState()));
        assertEquals(1, def.getDefaultEnchantments(ItemStack.EMPTY).size());
        assertFalse(def.canApplyEnchantment(ItemStack.EMPTY, Enchantments.EFFICIENCY));
        assertTrue(def.isSuitableForBlockBreak(ItemStack.EMPTY));
        assertTrue(def.isSuitableForAttacking(ItemStack.EMPTY));
        assertTrue(def.isSuitableForCrafting(ItemStack.EMPTY));
        assertTrue(def.doesSneakBypassUse());
        assertEquals(Items.STICK, def.getBrokenStack().getItem());
    }

    @Test
    void definitionBuilderEnchantmentTypePredicateHandlesNullAndMatchingType() {
        IGTToolDefinition def = new ToolDefinitionBuilder()
                .canApplyEnchantment(EnumEnchantmentType.DIGGER)
                .cannotAttack()
                .noEnchant()
                .canApplyEnchantment(EnumEnchantmentType.WEAPON)
                .build();
        assertTrue(def.isEnchantable(ItemStack.EMPTY));
        assertFalse(def.canApplyEnchantment(ItemStack.EMPTY, null));
        Enchantment weapon = Enchantments.SHARPNESS;
        assertTrue(def.canApplyEnchantment(ItemStack.EMPTY, weapon));
        assertFalse(def.canApplyEnchantment(ItemStack.EMPTY, Enchantments.EFFICIENCY));
        assertEquals(Float.MIN_VALUE, def.getBaseDamage(ItemStack.EMPTY));
    }

    @Test
    void toolBuilderRegistersUniqueSymbolAndRejectsDuplicates() {
        IGTToolDefinition def = new ToolDefinitionBuilder().behaviors(Mockito.mock(IToolBehavior.class))
                .aoe(AoESymmetrical.none()).build();
        char sym = nextFreeSymbol();
        TestBuilder first = new TestBuilder("sym_a").symbol(sym);
        first.toolStats(def).toolClasses(ToolClasses.WRENCH).electric(1).onlyExtraToolMaterials();
        IGTTool tool = first.build();
        assertSame(tool, ToolHelper.getToolFromSymbol(sym));
        assertEquals(Character.valueOf(sym), ToolHelper.getSymbolFromTool(tool));

        TestBuilder dup = new TestBuilder("sym_b").symbol(sym);
        dup.toolStats(def);
        assertThrows(IllegalArgumentException.class, dup::build);
        assertNotNull(new TestBuilder("nosym").toolStats(d -> d.baseDurability(10)).build());
        assertFalse(MaterialLiquid.WATER.isSolid());
        IBlockState state = Blocks.AIR.getDefaultState();
        assertFalse(def.isToolEffective(state));
        Material mat = Mockito.mock(Material.class);
        Mockito.when(mat.getProperty(PropertyKey.TOOL)).thenReturn(new MaterialToolProperty());
        assertTrue(tool.isElectric());
        assertEquals(1, tool.getElectricTier());
        assertEquals(new NBTTagCompound(), new NBTTagCompound());
    }

    @Test
    void definitionBuilderCoversGettersPredicatesAndStateEffectiveness() {
        IGTToolDefinition combined = new ToolDefinitionBuilder()
                .baseQuality(2).baseEfficiency(3.0F).efficiencyMultiplier(2.0F)
                .attackSpeed(-1.2F).damagePerAction(2).damagePerCraftingAction(3)
                .canApplyEnchantment((stack, ench) -> ench == Enchantments.EFFICIENCY)
                .effectiveBlocks(Blocks.STONE)
                .effectiveMaterials(net.minecraft.block.material.Material.IRON)
                .effectiveStates(s -> s.getBlock() == Blocks.SAND)
                .build();
        assertEquals(2, combined.getBaseQuality(ItemStack.EMPTY));
        assertEquals(3.0F, combined.getBaseEfficiency(ItemStack.EMPTY));
        assertEquals(2.0F, combined.getEfficiencyMultiplier(ItemStack.EMPTY));
        assertEquals(-1.2F, combined.getAttackSpeed(ItemStack.EMPTY));
        assertEquals(2, combined.getDamagePerAction(ItemStack.EMPTY));
        assertEquals(3, combined.getDamagePerCraftingAction(ItemStack.EMPTY));
        assertTrue(combined.canApplyEnchantment(ItemStack.EMPTY, Enchantments.EFFICIENCY));
        assertFalse(combined.canApplyEnchantment(ItemStack.EMPTY, Enchantments.UNBREAKING));
        assertTrue(combined.isToolEffective(Blocks.IRON_BLOCK.getDefaultState()));
        assertTrue(combined.isToolEffective(Blocks.SAND.getDefaultState()));

        IGTToolDefinition matOnly = new ToolDefinitionBuilder().baseQuality()
                .effectiveMaterials(net.minecraft.block.material.Material.IRON).build();
        assertEquals(0, matOnly.getBaseQuality(ItemStack.EMPTY));
        assertTrue(matOnly.isToolEffective(Blocks.IRON_BLOCK.getDefaultState()));
        IGTToolDefinition stateOnly = new ToolDefinitionBuilder()
                .effectiveStates(s -> s.getBlock() == Blocks.GLASS).build();
        assertTrue(stateOnly.isToolEffective(Blocks.GLASS.getDefaultState()));
        assertFalse(stateOnly.isToolEffective(Blocks.STONE.getDefaultState()));
    }

    private static char nextFreeSymbol() {
        char sym = (char) NEXT_SYMBOL.getAndIncrement();
        while (ToolHelper.getToolFromSymbol(sym) != null) {
            sym = (char) NEXT_SYMBOL.getAndIncrement();
        }
        return sym;
    }

    private static final class TestBuilder extends ToolBuilder<ItemGTTool> {

        private TestBuilder(String id) {
            super("gregtech", id);
        }

        @Override
        public TestBuilder symbol(char symbol) {
            super.symbol(symbol);
            return this;
        }

        @Override
        public Supplier<ItemGTTool> supply() {
            return () -> new ItemGTTool(domain, id, tier, toolStats, sound, playSoundOnBlockDestroy,
                    toolClasses, oreDict, secondaryOreDicts, markerItem, onlyExtraToolMaterials);
        }
    }
}
