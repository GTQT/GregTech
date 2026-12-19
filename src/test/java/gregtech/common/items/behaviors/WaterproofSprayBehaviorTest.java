package gregtech.common.items.behaviors;

import gregtech.api.GregTechAPI;
import gregtech.api.items.metaitem.StandardMetaItem;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.modules.IModuleManager;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.common.items.MetaItems;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.RecipeUnitTestFixtures;
import gregtech.testutil.StructureGuardTestSupport;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class WaterproofSprayBehaviorTest {

    private static IModuleManager prevModule;
    private static MarkerMaterialRegistry prevMarkerRegistry;
    private static Material prevStone;
    private static StandardMetaItem metaItem;
    private static WaterproofSprayBehavior spray;
    private static ItemStack sprayStack;

    private static final class StubMte extends MetaTileEntity {
        StubMte() {
            super(new ResourceLocation("gregtech", "test_waterproof_mte"));
        }

        @Override
        public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tileEntity) {
            return new StubMte();
        }
    }

    @BeforeAll
    static void init() {
        Bootstrap.register();
        prevModule = RecipeUnitTestFixtures.initHeadless();
        prevMarkerRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
        prevStone = Materials.Stone;
        if (Materials.Stone == null) {
            Materials.Stone = MarkerMaterials.Empty;
        }
        spray = new WaterproofSprayBehavior();
        metaItem = new StandardMetaItem((short) 0);
        metaItem.setRegistryName("gregtech", "test_waterproof_spray_item");
        sprayStack = metaItem.addItem(1, "test_waterproof_spray").addComponents(spray).getStackForm();
    }

    @AfterAll
    static void cleanup() {
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevMarkerRegistry;
        RecipeUnitTestFixtures.restoreModuleManager(prevModule);
    }

    @Test
    void getBehavior_findsSprayBehaviorAndRejectsOtherStacks() {
        assertSame(spray, WaterproofSprayBehavior.getBehavior(sprayStack));
        assertNull(WaterproofSprayBehavior.getBehavior(null));
        assertNull(WaterproofSprayBehavior.getBehavior(ItemStack.EMPTY));
        assertNull(WaterproofSprayBehavior.getBehavior(new ItemStack(Items.STICK)));
        assertEquals(MetaItems.SPRAY_EMPTY == null, WaterproofSprayBehavior.emptyStack().isEmpty());
    }

    @Test
    void getDurabilityForDisplay_returnsZeroWhenFullAndOneWhenEmpty() {
        ItemStack stack = sprayStack.copy();
        assertEquals(0.0D, spray.getDurabilityForDisplay(stack), 1.0E-9);
        AbstractUsableBehaviour.setUsesLeft(stack, WaterproofSprayBehavior.CAPACITY / 2);
        assertEquals(0.5D, spray.getDurabilityForDisplay(stack), 1.0E-9);
        AbstractUsableBehaviour.setUsesLeft(stack, 0);
        assertEquals(1.0D, spray.getDurabilityForDisplay(stack), 1.0E-9);
        assertFalse(spray.doDamagedStateColors(stack));
    }

    @Test
    void applyWaterproofAt_rejectsNullClientAndMissingMachineThenAppliesOnce() {
        StructureGuardTestSupport.TestWorld world = StructureGuardTestSupport.createWorld();
        BlockPos pos = new BlockPos(1, 2, 3);
        assertFalse(WaterproofSprayBehavior.applyWaterproofAt(null, pos));
        assertFalse(WaterproofSprayBehavior.applyWaterproofAt(world, null));
        assertFalse(WaterproofSprayBehavior.applyWaterproofAt(world, pos));

        StubMte mte = new StubMte();
        world.placeMte(pos, mte);
        assertFalse(mte.isWaterproof());
        assertTrue(WaterproofSprayBehavior.applyWaterproofAt(world, pos));
        assertTrue(mte.isWaterproof());
        assertFalse(WaterproofSprayBehavior.applyWaterproofAt(world, pos));
    }

    @Test
    void onItemUseFirst_passesOnNonMachineAndAlreadyWaterproofThenConsumesCharge() {
        StructureGuardTestSupport.TestWorld world = StructureGuardTestSupport.createWorld();
        EntityPlayer player = StructureGuardTestSupport.createPlayer(world, false, false, true);
        ItemStack held = sprayStack.copy();
        player.setHeldItem(EnumHand.MAIN_HAND, held);
        BlockPos pos = new BlockPos(2, 3, 4);

        assertEquals(EnumActionResult.PASS, spray.onItemUseFirst(player, world, pos, EnumFacing.UP,
                0.5F, 0.5F, 0.5F, EnumHand.MAIN_HAND));

        StubMte mte = new StubMte();
        world.placeMte(pos, mte);
        assertEquals(EnumActionResult.SUCCESS, spray.onItemUseFirst(player, world, pos, EnumFacing.UP,
                0.5F, 0.5F, 0.5F, EnumHand.MAIN_HAND));
        assertEquals(WaterproofSprayBehavior.CAPACITY - 1, spray.getUsesLeft(held));

        assertEquals(EnumActionResult.PASS, spray.onItemUseFirst(player, world, pos, EnumFacing.UP,
                0.5F, 0.5F, 0.5F, EnumHand.MAIN_HAND));
        assertEquals(WaterproofSprayBehavior.CAPACITY - 1, spray.getUsesLeft(held));
    }
}
