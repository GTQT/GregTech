package gregtech.gametest;

import gregtech.api.GTValues;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.items.toolitem.ItemGTToolbelt;
import gregtech.api.items.toolitem.ToolHelper;
import gregtech.api.mui.factory.CoverGuiFactory;
import gregtech.api.recipes.ModHandler;
import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.common.ConfigHolder;
import gregtech.common.covers.CoverCraftingTable;
import gregtech.common.covers.ItemFilterMode;
import gregtech.common.items.MetaItems;
import gregtech.common.items.ToolItems;
import gregtech.common.metatileentities.MetaTileEntities;
import gregtech.common.metatileentities.workbench.CraftingRecipeLogic;
import gregtech.common.metatileentities.workbench.MetaTileEntityWorkbench;
import gregtech.common.mui.widget.workbench.CraftingOutputSlot;
import gregtech.core.network.packets.PacketToolbeltSelectionChange;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Enchantments;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.network.EnumConnectionState;
import net.minecraft.network.EnumPacketDirection;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.server.SPacketSetSlot;
import net.minecraft.network.play.server.SPacketWindowItems;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.PlayerInteractionManager;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameType;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.network.handshake.NetworkDispatcher;
import net.minecraftforge.fml.common.network.internal.FMLProxyPacket;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.SlotItemHandler;
import net.minecraftforge.oredict.OreIngredient;

import com.cleanroommc.modularui.api.IGuiHolder;
import com.cleanroommc.modularui.api.widget.IWidget;
import com.cleanroommc.modularui.factory.AbstractUIFactory;
import com.cleanroommc.modularui.factory.GuiManager;
import com.cleanroommc.modularui.factory.SidedPosGuiData;
import com.cleanroommc.modularui.screen.ModularContainer;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.util.ReferenceCountUtil;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static gregtech.gametest.QuantumWorkbenchGameTests.BENCH;
import static gregtech.gametest.QuantumWorkbenchGameTests.filter;
import static gregtech.gametest.WorkbenchBackpackChecks.playerSlot;
import static gregtech.gametest.WorkbenchGameTests.clickOutput;
import static gregtech.gametest.WorkbenchGameTests.readUpdate;
import static gregtech.gametest.WorkbenchGameTests.withWorkbench;
import static gregtech.gametest.WorkbenchIdlePreviewBenchmarkGameTests.drainMissingPacket;
import static gregtech.gametest.WorkbenchSharedResourceGameTests.remember;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.bench;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.click;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.count;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.oak;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.total;
import static net.minecraft.item.ItemStack.EMPTY;

@Mod.EventBusSubscriber(modid = "gregtech_gametest")
public final class WorkbenchToolbeltDurabilityGameTests {

    private static final int HAMMER_MAX_DAMAGE = 511;
    private static final int OPEN_GUI_PACKET = 3;

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void registerShapelessTestRecipe(RegistryEvent.Register<IRecipe> event) {
        if (!Boolean.getBoolean("gt.gametest")) return;
        ModHandler.addShapelessRecipe("belt_shapeless_multi_tool", new ItemStack(Blocks.MOSSY_COBBLESTONE),
                'h', 'f', new ItemStack(Blocks.STONE));
    }

    @GTGameTest(batch = "world.workbench")
    public static void lowDurabilityFirstToolFallsBackToSecondTool(GTGameTestHelper test) throws IOException {
        var returned = craftCobble(test, 511, 0, 1, 1, false, 1);
        assertHammerSlot(test, returned, 0, 511);
        assertHammerSlot(test, returned, 1, 2);
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void freshFirstToolUsedBeforeLowDurabilitySecondTool(GTGameTestHelper test) throws IOException {
        var returned = craftCobble(test, 0, 511, 1, 1, false, 1);
        assertHammerSlot(test, returned, 0, 2);
        assertHammerSlot(test, returned, 1, 511);
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void twoClicksTransitionFromDepletedFirstToolToSecondTool(GTGameTestHelper test) throws IOException {
        var returned = craftCobble(test, 509, 0, 2, 2, false, 2);
        assertHammerSlot(test, returned, 0, 511);
        assertHammerSlot(test, returned, 1, 2);
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void shiftCraftTransitionsFromDepletedFirstToolToSecondTool(GTGameTestHelper test) throws IOException {
        var returned = craftCobble(test, 509, 0, 2, 1, true, 2);
        assertHammerSlot(test, returned, 0, 511);
        assertHammerSlot(test, returned, 1, 2);
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void shiftCraftBreaksLastUseFirstToolThenUsesSecondTool(GTGameTestHelper test) throws IOException {
        var returned = craftCobble(test, 510, 0, 2, 1, true, 2);
        test.assertTrue(ToolItems.TOOLBELT.getToolInSlot(returned, 0).isEmpty(), "First hammer should break");
        assertHammerSlot(test, returned, 1, 2);
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void bothLowDurabilityToolsCleanlyRejectCraft(GTGameTestHelper test) throws IOException {
        var returned = craftCobble(test, 511, 511, 1, 1, false, 0);
        assertHammerSlot(test, returned, 0, 511);
        assertHammerSlot(test, returned, 1, 511);
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void chainedMemoryRecipeFallsBackToSecondToolInBelt(GTGameTestHelper test) throws IOException {
        var bench = setupPistonBench(test, belt(test, 511, 0));
        var internal = bench.getInternalInventory();
        click(test, bench, new ItemStack(Blocks.PISTON), false, true);
        test.assertEquals(0, count(internal, new ItemStack(Blocks.STONE)), "Stone");
        test.assertEquals(0, count(internal, new ItemStack(Blocks.COBBLESTONE)), "Leftover cobblestone");
        var returned = findBelt(test, internal);
        assertHammerSlot(test, returned, 0, 511);
        assertHammerSlot(test, returned, 1, 8);
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void normalPreviewUsesSecondToolWithoutMutatingOriginalBelt(GTGameTestHelper test)
            throws IOException {
        var bench = bench(test);
        var internal = bench.getInternalInventory();
        internal.setStackInSlot(0, belt(test, 511, 0));
        internal.setStackInSlot(1, new ItemStack(Blocks.STONE, 1));
        bench.getCraftingGrid().setStackInSlot(0, ToolItems.HARD_HAMMER.get(Materials.Steel));
        bench.getCraftingGrid().setStackInSlot(3, new ItemStack(Blocks.STONE));
        withWorkbench(test, BENCH, (player, output, id, channel) -> {
            var logic = bench.getCraftingRecipeLogic();
            player.openContainer.detectAndSendChanges();
            test.assertEquals(0, missingMask(channel, id, logic, 0), "Normal preview missing");
            var stored = internal.getStackInSlot(0);
            test.assertEquals(-1, ToolItems.TOOLBELT.getSelectedSlot(stored), "Normal preview mutated selectedSlot");
            assertHammerSlot(test, stored, 0, 511);
            assertHammerSlot(test, stored, 1, 0);

            internal.setStackInSlot(0, belt(test, 511, 511));
            player.openContainer.detectAndSendChanges();
            test.assertEquals(1, missingMask(channel, id, logic, 0), "Exhausted preview should mark hammer missing");
            test.assertEquals(-1, ToolItems.TOOLBELT.getSelectedSlot(internal.getStackInSlot(0)),
                    "Exhausted preview mutated selectedSlot");
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void chainedMemoryPreviewUsesSecondToolWithoutMutatingOriginalBelt(GTGameTestHelper test)
            throws IOException {
        var chainBench = setupPistonBench(test, belt(test, 511, 0));
        var internal = chainBench.getInternalInventory();
        withWorkbench(test, BENCH, (player, output, id, channel) -> {
            var logic = chainBench.getCraftingRecipeLogic();
            var sync = output.getSyncHandler();
            sync.detectAndSendChanges(true);
            logic.detectAndSendChanges(true);
            test.assertEquals(0, drainMissingPacket(channel, id, sync), "Chain preview with [511,0] must be 0 missing");
            var stored = internal.getStackInSlot(0);
            test.assertEquals(-1, ToolItems.TOOLBELT.getSelectedSlot(stored), "Chain preview mutated selectedSlot");
            assertHammerSlot(test, stored, 0, 511);
            assertHammerSlot(test, stored, 1, 0);
            test.assertEquals(4, count(internal, new ItemStack(Blocks.STONE)), "Chain preview consumed stone");

            internal.setStackInSlot(0, belt(test, 511, 511));
            int exhaustedMissing = -1;
            for (int t = 0; t < 10; t++) {
                sync.detectAndSendChanges(false);
                int pkt = drainMissingPacket(channel, id, sync);
                if (pkt >= 0) exhaustedMissing = pkt;
            }
            test.assertTrue(exhaustedMissing > 0, "Exhausted chain preview expected missing > 0, got " + exhaustedMissing);
            test.assertEquals(-1, ToolItems.TOOLBELT.getSelectedSlot(internal.getStackInSlot(0)),
                    "Exhausted chain preview mutated selectedSlot");
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void coverCraftingTableFallsBackToSecondToolInBelt(GTGameTestHelper test) throws IOException {
        var hull = test.placeMTE(BENCH, MetaTileEntities.HULL[0], EnumFacing.NORTH);
        var def = CoverDefinition.getCoverById(new ResourceLocation("gregtech", "crafting_table"));
        var cover = (CoverCraftingTable) def.createCover(hull, EnumFacing.UP);
        hull.addCover(EnumFacing.UP, cover);
        var internal = cover.getInternalInventory();
        internal.setStackInSlot(0, belt(test, 511, 0));
        internal.setStackInSlot(1, new ItemStack(Blocks.STONE, 1));
        cover.getCraftingGrid().setStackInSlot(0, ToolItems.HARD_HAMMER.get(Materials.Steel));
        cover.getCraftingGrid().setStackInSlot(3, new ItemStack(Blocks.STONE));

        withCoverWorkbench(test, BENCH, (player, output, id, channel) -> {
            player.openContainer.detectAndSendChanges();
            clickOutput(output, id, player.connection, false);
            test.assertEquals(1, cover.getItemsCrafted(), "Cover craft count");
            test.assertTrue(ItemStack.areItemStacksEqual(new ItemStack(Blocks.COBBLESTONE),
                    player.inventory.getItemStack()), "Cover cursor");
        });
        test.assertEquals(0, count(internal, new ItemStack(Blocks.STONE)), "Cover remaining stone");
        var returned = findBelt(test, internal);
        assertHammerSlot(test, returned, 0, 511);
        assertHammerSlot(test, returned, 1, 2);
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void mixedHammerBeltBreaksOneCostCombinationWrench(GTGameTestHelper test) throws IOException {
        var combo = ToolItems.COMBINATION_WRENCH.get(Materials.Steel);
        combo.setItemDamage(combo.getMaxDamage());
        var returned = craftCobbleWithBelt(test, beltTools(test, hammer(test, 511), combo), 1, 1, false, 1,
                GameType.SURVIVAL);
        assertHammerSlot(test, returned, 0, 511);
        test.assertTrue(ToolItems.TOOLBELT.getToolInSlot(returned, 1).isEmpty(), "Combination wrench should break");
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void electricWirecutterSkipsUnchargedLowDurabilityAndSpendsEuOnSecond(GTGameTestHelper test)
            throws IOException {
        var deadCutter = ToolItems.WIRECUTTER_LV.get(Materials.Steel, 0L, 100_000L);
        deadCutter.setItemDamage(deadCutter.getMaxDamage());
        var chargedCutter = ToolItems.WIRECUTTER_LV.get(Materials.Steel, 100_000L, 100_000L);
        var returned = craftCopperWireWithBelt(test, beltTools(test, deadCutter, chargedCutter));
        var s0 = ToolItems.TOOLBELT.getToolInSlot(returned, 0);
        var s1 = ToolItems.TOOLBELT.getToolInSlot(returned, 1);
        test.assertEquals(deadCutter.getMaxDamage(), s0.getItemDamage(), "Slot 0 cutter damaged");
        test.assertEquals(0L, s0.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null).getCharge(),
                "Slot 0 charge");
        long expectedCharge = 100_000L - 4L * ConfigHolder.machines.energyUsageMultiplier;
        test.assertEquals(expectedCharge,
                s1.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null).getCharge(), "Slot 1 charge");
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void twoToolSameStepRecipeRejectsSingleBeltAndAcceptsSeparateSecondTool(GTGameTestHelper test)
            throws IOException {
        var bench = bench(test);
        var plate = OreDictUnifier.get(OrePrefix.plate, Materials.Steel);
        var file = ToolItems.FILE.get(Materials.Steel);
        var internal = bench.getInternalInventory();
        internal.setStackInSlot(0, beltTools(test, hammer(test, 0), file.copy()));
        internal.setStackInSlot(1, OreDictUnifier.get(OrePrefix.plate, Materials.Steel, 4));
        var grid = bench.getCraftingGrid();
        grid.setStackInSlot(0, ToolItems.HARD_HAMMER.get(Materials.Steel));
        grid.setStackInSlot(1, file.copy());
        for (int i : new int[] { 3, 4, 6, 7 }) grid.setStackInSlot(i, plate.copy());

        var shapeEmpty = MetaItems.SHAPE_EMPTY.getStackForm();
        click(test, bench, shapeEmpty, false, false);
        test.assertEquals(4, count(internal, plate), "Plates consumed by single belt");
        var beltAfterReject = findBelt(test, internal);
        assertHammerSlot(test, beltAfterReject, 0, 0);
        test.assertEquals(0, ToolItems.TOOLBELT.getToolInSlot(beltAfterReject, 1).getItemDamage(), "Belt file");

        internal.setStackInSlot(2, file.copy());
        click(test, bench, shapeEmpty, false, true);
        test.assertEquals(0, count(internal, plate), "Plates remaining");
        var beltAfterCraft = findBelt(test, internal);
        assertHammerSlot(test, beltAfterCraft, 0, 2);
        test.assertEquals(0, ToolItems.TOOLBELT.getToolInSlot(beltAfterCraft, 1).getItemDamage(), "Belt file untouched");
        test.assertEquals(4, internal.getStackInSlot(2).getItemDamage(), "Separate file damage");
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void creativeModeAllowsLowDurabilityBeltWithoutDamagingTools(GTGameTestHelper test) throws IOException {
        var returned = craftCobbleWithBelt(test, belt(test, 511, 511), 1, 1, false, 1, GameType.CREATIVE);
        assertHammerSlot(test, returned, 0, 511);
        assertHammerSlot(test, returned, 1, 511);
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void unbreakableFirstToolUsedWithoutDamage(GTGameTestHelper test) throws IOException {
        var unbreakable = hammer(test, 511);
        unbreakable.getTagCompound().setBoolean(ToolHelper.UNBREAKABLE_KEY, true);
        var returned = craftCobbleWithBelt(test, beltTools(test, unbreakable, hammer(test, 0)), 1, 1, false, 1,
                GameType.SURVIVAL);
        assertHammerSlot(test, returned, 0, 511);
        assertHammerSlot(test, returned, 1, 0);
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void unbreakingFirstToolWithInsufficientPhysicalDurabilitySkipped(GTGameTestHelper test)
            throws IOException {
        var enchanted = hammer(test, 511);
        enchanted.addEnchantment(Enchantments.UNBREAKING, 3);
        var returned = craftCobbleWithBelt(test, beltTools(test, enchanted, hammer(test, 0)), 1, 1, false, 1,
                GameType.SURVIVAL);
        assertHammerSlot(test, returned, 0, 511);
        assertHammerSlot(test, returned, 1, 2);
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void unchargedElectricFirstToolWithSufficientDurabilityUsed(GTGameTestHelper test)
            throws IOException {
        var uncharged = ToolItems.WIRECUTTER_LV.get(Materials.Steel, 0L, 100_000L);
        var charged = ToolItems.WIRECUTTER_LV.get(Materials.Steel, 100_000L, 100_000L);
        var wireBelt = craftCopperWireWithBelt(test, beltTools(test, uncharged, charged));
        var s0 = ToolItems.TOOLBELT.getToolInSlot(wireBelt, 0);
        var s1 = ToolItems.TOOLBELT.getToolInSlot(wireBelt, 1);
        test.assertEquals(4, s0.getItemDamage(), "Uncharged cutter physical damage");
        test.assertEquals(100_000L, s1.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null).getCharge(),
                "Charged second cutter should remain untouched");
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void fullStorageShiftRollbackPreservesBeltSelectionAndMaterials(GTGameTestHelper test)
            throws IOException {
        var bench = bench(test);
        var internal = bench.getInternalInventory();
        internal.setStackInSlot(0, belt(test, 511, 0));
        internal.setStackInSlot(1, new ItemStack(Blocks.STONE, 2));
        for (int i = 2; i < internal.getSlots(); i++) internal.setStackInSlot(i, new ItemStack(Items.FEATHER, 64));
        bench.getCraftingGrid().setStackInSlot(0, ToolItems.HARD_HAMMER.get(Materials.Steel));
        bench.getCraftingGrid().setStackInSlot(3, new ItemStack(Blocks.STONE));

        withWorkbench(test, BENCH, (player, output, id, channel) -> {
            for (int i = 0; i < 36; i++) player.inventory.setInventorySlotContents(i, new ItemStack(Items.FEATHER, 64));
            player.openContainer.detectAndSendChanges();
            clickOutput(output, id, player.connection, true);
            test.assertEquals(0, bench.getItemsCrafted(), "Rollback craft count");
            test.assertTrue(player.inventory.getItemStack().isEmpty(), "Rollback cursor");
        });
        test.assertEquals(2, count(internal, new ItemStack(Blocks.STONE)), "Rollback stone");
        test.assertEquals(0, count(internal, new ItemStack(Blocks.COBBLESTONE)), "Rollback cobble");
        var stored = internal.getStackInSlot(0);
        test.assertEquals(-1, ToolItems.TOOLBELT.getSelectedSlot(stored), "Rollback selectedSlot");
        assertHammerSlot(test, stored, 0, 511);
        assertHammerSlot(test, stored, 1, 0);
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void normalCraftingAndMaintenanceKeepOriginalSelectionBehavior(GTGameTestHelper test) {
        var maintBelt = belt(test, 511, 0);
        test.assertTrue(ToolItems.TOOLBELT.damageAgainstMaintenanceProblem(maintBelt, "hammer", null),
                "Maintenance should match slot 0 hammer");
        test.assertTrue(ToolItems.TOOLBELT.getToolInSlot(maintBelt, 0).isEmpty(),
                "Maintenance should damage slot 0 hammer");
        assertHammerSlot(test, maintBelt, 1, 0);

        var craftBelt = belt(test, 511, 0);
        var ore = new OreIngredient("craftingToolHardHammer");
        test.assertTrue(ItemGTToolbelt.checkIngredientAgainstToolbelt(craftBelt, ore),
                "Normal OreIngredient should match toolbelt");
        test.assertEquals(0, ToolItems.TOOLBELT.getSelectedSlot(craftBelt),
                "Normal crafting should keep slot 0 selection");
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void shapeEmptyBipartiteAssignsMultiBeltNormalAndShift(GTGameTestHelper test) throws IOException {
        runShapeEmptyBipartite(test, false, false);
        runShapeEmptyBipartite(test, false, true);
        runShapeEmptyBipartite(test, true, false);
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void shapelessMultiToolAlignsTwoIdenticalBelts(GTGameTestHelper test) throws IOException {
        var bench = bench(test);
        var file = ToolItems.FILE.get(Materials.Steel);
        var internal = bench.getInternalInventory();
        internal.setStackInSlot(0, beltTools(test, hammer(test, 511), hammer(test, 0), file.copy()));
        internal.setStackInSlot(1, beltTools(test, hammer(test, 511), hammer(test, 0), file.copy()));
        internal.setStackInSlot(2, new ItemStack(Blocks.STONE, 1));
        var grid = bench.getCraftingGrid();
        grid.setStackInSlot(0, ToolItems.HARD_HAMMER.get(Materials.Steel));
        grid.setStackInSlot(1, file.copy());
        grid.setStackInSlot(2, new ItemStack(Blocks.STONE));

        click(test, bench, new ItemStack(Blocks.MOSSY_COBBLESTONE), false, true);
        test.assertEquals(0, count(internal, new ItemStack(Blocks.STONE)), "Remaining stone");
        var b0 = internal.getStackInSlot(0);
        var b1 = internal.getStackInSlot(1);
        assertHammerSlot(test, b0, 0, 511);
        assertHammerSlot(test, b1, 0, 511);
        int hammerDmg = ToolItems.TOOLBELT.getToolInSlot(b0, 1).getItemDamage() +
                ToolItems.TOOLBELT.getToolInSlot(b1, 1).getItemDamage();
        int fileDmg = ToolItems.TOOLBELT.getToolInSlot(b0, 2).getItemDamage() +
                ToolItems.TOOLBELT.getToolInSlot(b1, 2).getItemDamage();
        test.assertEquals(2, hammerDmg, "Total surviving hammer damage across both belts");
        test.assertEquals(4, fileDmg, "Total file damage across both belts");
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void shapelessMultiBeltPerSlotSubstituteNormalAndShift(GTGameTestHelper test) throws IOException {
        runShapelessFileFirstThreeBelts(test, false);
        runShapelessFileFirstThreeBelts(test, true);

        var bench = bench(test);
        var file = ToolItems.FILE.get(Materials.Steel);
        var internal = bench.getInternalInventory();
        internal.setStackInSlot(0, beltTools(test, hammer(test, 511), hammer(test, 0), file.copy()));
        internal.setStackInSlot(1, beltTools(test, hammer(test, 0)));
        internal.setStackInSlot(2, new ItemStack(Blocks.STONE, 1));
        var grid = bench.getCraftingGrid();
        grid.setStackInSlot(0, ToolItems.HARD_HAMMER.get(Materials.Steel));
        grid.setStackInSlot(1, file.copy());
        grid.setStackInSlot(2, new ItemStack(Blocks.STONE));
        click(test, bench, new ItemStack(Blocks.MOSSY_COBBLESTONE), false, true);
        test.assertEquals(0, count(internal, new ItemStack(Blocks.STONE)), "Remaining stone (2-belt shapeless)");
        var outA = internal.getStackInSlot(0);
        var outB = internal.getStackInSlot(1);
        assertHammerSlot(test, outA, 0, 511);
        assertHammerSlot(test, outA, 1, 0);
        test.assertEquals(4, ToolItems.TOOLBELT.getToolInSlot(outA, 2).getItemDamage(), "Belt A file damage");
        assertHammerSlot(test, outB, 0, 2);
        test.succeedWhen(() -> true);
    }

    private static void runShapelessFileFirstThreeBelts(GTGameTestHelper test, boolean shift) throws IOException {
        var bench = bench(test);
        var file = ToolItems.FILE.get(Materials.Steel);
        var internal = bench.getInternalInventory();
        internal.setStackInSlot(0, beltTools(test, hammer(test, 511), hammer(test, 0)));
        internal.setStackInSlot(1, beltTools(test, file.copy()));
        internal.setStackInSlot(2, beltTools(test, hammer(test, 0)));
        internal.setStackInSlot(3, new ItemStack(Blocks.STONE, 1));
        var grid = bench.getCraftingGrid();
        grid.setStackInSlot(0, file.copy());
        grid.setStackInSlot(1, ToolItems.HARD_HAMMER.get(Materials.Steel));
        grid.setStackInSlot(2, new ItemStack(Blocks.STONE));

        click(test, bench, new ItemStack(Blocks.MOSSY_COBBLESTONE), shift, true);
        test.assertEquals(0, count(internal, new ItemStack(Blocks.STONE)), "Remaining stone (3-belt shapeless)");
        var outA = internal.getStackInSlot(0);
        var outB = internal.getStackInSlot(1);
        var outC = internal.getStackInSlot(2);
        assertHammerSlot(test, outA, 0, 511);
        int hammerDmg = ToolItems.TOOLBELT.getToolInSlot(outA, 1).getItemDamage() +
                ToolItems.TOOLBELT.getToolInSlot(outC, 0).getItemDamage();
        test.assertEquals(2, hammerDmg, "Total surviving hammer damage (3-belt shapeless)");
        test.assertEquals(4, ToolItems.TOOLBELT.getToolInSlot(outB, 0).getItemDamage(), "Belt B file damage");
    }

    @GTGameTest(batch = "world.workbench")
    public static void clientSyncPreviewEmitsNoBeltUpdatesOrSelectionPackets(GTGameTestHelper test) throws IOException {
        var bench = bench(test);
        var internal = bench.getInternalInventory();
        bench.getCraftingGrid().setStackInSlot(0, ToolItems.HARD_HAMMER.get(Materials.Steel));
        bench.getCraftingGrid().setStackInSlot(3, new ItemStack(Blocks.STONE));
        withWorkbench(test, BENCH, (player, output, id, channel) -> {
            int selId = probeSelectionPacketId(player, channel);
            int beltSlot = internalSlotNumber(player, internal, 0);
            internal.setStackInSlot(0, belt(test, 511, 0));
            internal.setStackInSlot(1, new ItemStack(Blocks.STONE, 1));
            player.openContainer.detectAndSendChanges();
            Map<Integer, ItemStack> mirror = new HashMap<>();
            var init = drainClientSync(channel, player.openContainer.windowId, selId, mirror);
            test.assertEquals(0, init.selectionPackets, "Init selection packets");
            assertSyncedBelt(test, mirror.get(beltSlot), -1, 511, 0);

            player.openContainer.detectAndSendChanges();
            bench.getCraftingRecipeLogic().detectAndSendChanges(false);
            var delta = drainClientSync(channel, player.openContainer.windowId, selId, mirror);
            test.assertEquals(0, delta.selectionPackets, "Preview selection packets");
            test.assertTrue(!delta.updates.containsKey(beltSlot), "Preview emitted unexpected belt slot sync");
            assertSyncedBelt(test, mirror.get(beltSlot), -1, 511, 0);
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void clientSyncNormalClickUpdatesBeltCapWithoutSelectionPacket(GTGameTestHelper test)
            throws IOException {
        var bench = bench(test);
        var internal = bench.getInternalInventory();
        bench.getCraftingGrid().setStackInSlot(0, ToolItems.HARD_HAMMER.get(Materials.Steel));
        bench.getCraftingGrid().setStackInSlot(3, new ItemStack(Blocks.STONE));
        withWorkbench(test, BENCH, (player, output, id, channel) -> {
            int selId = probeSelectionPacketId(player, channel);
            int beltSlot = internalSlotNumber(player, internal, 0);
            internal.setStackInSlot(0, belt(test, 511, 0));
            internal.setStackInSlot(1, new ItemStack(Blocks.STONE, 1));
            player.openContainer.detectAndSendChanges();
            Map<Integer, ItemStack> mirror = new HashMap<>();
            drainClientSync(channel, player.openContainer.windowId, selId, mirror);

            clickOutput(output, id, player.connection, false);
            player.openContainer.detectAndSendChanges();
            var delta = drainClientSync(channel, player.openContainer.windowId, selId, mirror);
            test.assertEquals(0, delta.selectionPackets, "Normal click selection packets");
            test.assertTrue(delta.updates.containsKey(beltSlot), "Missing belt slot sync after normal click");
            assertSyncedBelt(test, mirror.get(beltSlot), 1, 511, 2);
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void clientSyncShiftMultiCraftMatchesServerBeltState(GTGameTestHelper test) throws IOException {
        var bench = bench(test);
        var internal = bench.getInternalInventory();
        bench.getCraftingGrid().setStackInSlot(0, ToolItems.HARD_HAMMER.get(Materials.Steel));
        bench.getCraftingGrid().setStackInSlot(3, new ItemStack(Blocks.STONE));
        withWorkbench(test, BENCH, (player, output, id, channel) -> {
            int selId = probeSelectionPacketId(player, channel);
            int beltSlot = internalSlotNumber(player, internal, 0);
            internal.setStackInSlot(0, belt(test, 509, 0));
            internal.setStackInSlot(1, new ItemStack(Blocks.STONE, 2));
            player.openContainer.detectAndSendChanges();
            Map<Integer, ItemStack> mirror = new HashMap<>();
            drainClientSync(channel, player.openContainer.windowId, selId, mirror);

            clickOutput(output, id, player.connection, true);
            player.openContainer.detectAndSendChanges();
            var delta = drainClientSync(channel, player.openContainer.windowId, selId, mirror);
            test.assertEquals(0, delta.selectionPackets, "Shift craft selection packets");
            test.assertTrue(delta.updates.containsKey(beltSlot), "Missing belt slot sync after shift craft");
            assertSyncedBelt(test, mirror.get(beltSlot), 1, 511, 2);
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void clientSyncFullStorageShiftRollbackEmitsNoBeltMutation(GTGameTestHelper test) throws IOException {
        var bench = bench(test);
        var internal = bench.getInternalInventory();
        bench.getCraftingGrid().setStackInSlot(0, ToolItems.HARD_HAMMER.get(Materials.Steel));
        bench.getCraftingGrid().setStackInSlot(3, new ItemStack(Blocks.STONE));
        withWorkbench(test, BENCH, (player, output, id, channel) -> {
            int selId = probeSelectionPacketId(player, channel);
            int beltSlot = internalSlotNumber(player, internal, 0);
            internal.setStackInSlot(0, belt(test, 511, 0));
            internal.setStackInSlot(1, new ItemStack(Blocks.STONE, 2));
            for (int i = 2; i < internal.getSlots(); i++) internal.setStackInSlot(i, new ItemStack(Items.FEATHER, 64));
            for (int i = 0; i < 36; i++) player.inventory.setInventorySlotContents(i, new ItemStack(Items.FEATHER, 64));
            player.openContainer.detectAndSendChanges();
            Map<Integer, ItemStack> mirror = new HashMap<>();
            drainClientSync(channel, player.openContainer.windowId, selId, mirror);
            assertSyncedBelt(test, mirror.get(beltSlot), -1, 511, 0);

            clickOutput(output, id, player.connection, true);
            player.openContainer.detectAndSendChanges();
            var delta = drainClientSync(channel, player.openContainer.windowId, selId, mirror);
            test.assertEquals(0, delta.selectionPackets, "Rollback selection packets");
            test.assertTrue(!delta.updates.containsKey(beltSlot), "Rollback emitted unexpected belt mutation packet");
            assertSyncedBelt(test, mirror.get(beltSlot), -1, 511, 0);
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void clientSyncBeltMovedToDifferentSlotUpdatesOnlyDestination(GTGameTestHelper test)
            throws IOException {
        var buffer = test.placeMTE(BENCH.east(), MetaTileEntities.BUFFER[0], EnumFacing.NORTH);
        filter(buffer, EnumFacing.WEST, ItemFilterMode.FILTER_EXTRACT, ToolItems.TOOLBELT.get(Materials.Steel));
        buffer.getExportItems().setStackInSlot(0, belt(test, 511, 0));
        var bench = bench(test);
        var internal = bench.getInternalInventory();
        bench.getCraftingGrid().setStackInSlot(0, ToolItems.HARD_HAMMER.get(Materials.Steel));
        bench.getCraftingGrid().setStackInSlot(3, new ItemStack(Blocks.STONE));

        withWorkbench(test, BENCH, (player, output, id, channel) -> {
            int selId = probeSelectionPacketId(player, channel);
            int destSlot = internalSlotNumber(player, internal, 0);
            int exhaustedSlot = internalSlotNumber(player, internal, 2);
            int unrelatedPlayerSlot = playerSlot(player, 0);
            internal.setStackInSlot(1, new ItemStack(Blocks.STONE, 1));
            internal.setStackInSlot(2, belt(test, 511, 511));
            player.inventory.setInventorySlotContents(0, belt(test, 511, 0));
            player.openContainer.detectAndSendChanges();
            Map<Integer, ItemStack> mirror = new HashMap<>();
            drainClientSync(channel, player.openContainer.windowId, selId, mirror);
            assertSyncedBelt(test, mirror.get(exhaustedSlot), -1, 511, 511);
            assertSyncedBelt(test, mirror.get(unrelatedPlayerSlot), -1, 511, 0);

            clickOutput(output, id, player.connection, false);
            player.openContainer.detectAndSendChanges();
            var delta = drainClientSync(channel, player.openContainer.windowId, selId, mirror);
            test.assertEquals(0, delta.selectionPackets, "Moved belt selection packets");
            test.assertTrue(buffer.getExportItems().getStackInSlot(0).isEmpty(), "Source buffer slot should be empty");
            test.assertTrue(delta.updates.containsKey(destSlot), "Destination slot missing belt sync packet");
            assertSyncedBelt(test, mirror.get(destSlot), 1, 511, 2);
            test.assertTrue(!delta.updates.containsKey(exhaustedSlot), "Exhausted belt slot unexpectedly synced");
            test.assertTrue(!delta.updates.containsKey(unrelatedPlayerSlot), "Unrelated player belt unexpectedly synced");
            assertSyncedBelt(test, mirror.get(exhaustedSlot), -1, 511, 511);
            assertSyncedBelt(test, mirror.get(unrelatedPlayerSlot), -1, 511, 0);
        });
        test.succeedWhen(() -> true);
    }

    private static void runShapeEmptyBipartite(GTGameTestHelper test, boolean swapOrder, boolean shift)
            throws IOException {
        var bench = bench(test);
        var plate = OreDictUnifier.get(OrePrefix.plate, Materials.Steel);
        var file = ToolItems.FILE.get(Materials.Steel);
        var beltA = beltTools(test, hammer(test, 511), hammer(test, 0), file.copy());
        var beltB = beltTools(test, hammer(test, 0));
        var internal = bench.getInternalInventory();
        internal.setStackInSlot(0, swapOrder ? beltB : beltA);
        internal.setStackInSlot(1, OreDictUnifier.get(OrePrefix.plate, Materials.Steel, 4));
        internal.setStackInSlot(2, swapOrder ? beltA : beltB);
        var grid = bench.getCraftingGrid();
        grid.setStackInSlot(0, ToolItems.HARD_HAMMER.get(Materials.Steel));
        grid.setStackInSlot(1, file.copy());
        for (int i : new int[] { 3, 4, 6, 7 }) grid.setStackInSlot(i, plate.copy());

        click(test, bench, MetaItems.SHAPE_EMPTY.getStackForm(), shift, true);
        test.assertEquals(0, count(internal, plate), "Remaining steel plates");
        var outA = internal.getStackInSlot(swapOrder ? 2 : 0);
        var outB = internal.getStackInSlot(swapOrder ? 0 : 2);
        assertHammerSlot(test, outA, 0, 511);
        assertHammerSlot(test, outA, 1, 0);
        test.assertEquals(4, ToolItems.TOOLBELT.getToolInSlot(outA, 2).getItemDamage(), "Belt A file damage");
        assertHammerSlot(test, outB, 0, 2);
    }

    private static int probeSelectionPacketId(EntityPlayerMP player, EmbeddedChannel channel) {
        PacketToolbeltSelectionChange.toClient(0, 0, player);
        int found = -1;
        Object message;
        while ((message = channel.readOutbound()) != null) {
            try {
                if (message instanceof FMLProxyPacket proxy && GTValues.MODID.equals(proxy.channel())) {
                    PacketBuffer buf = new PacketBuffer(proxy.payload());
                    found = buf.readVarInt();
                }
            } finally {
                ReferenceCountUtil.release(message);
            }
        }
        if (found < 0) throw new AssertionError("Failed to capture PacketToolbeltSelectionChange packet id");
        return found;
    }

    private static int internalSlotNumber(EntityPlayerMP player, IItemHandler internal, int index) {
        return player.openContainer.inventorySlots.stream()
                .filter(s -> s instanceof SlotItemHandler sh && sh.getItemHandler() == internal &&
                        sh.getSlotIndex() == index)
                .findFirst().orElseThrow(AssertionError::new).slotNumber;
    }

    private static SyncCapture drainClientSync(EmbeddedChannel channel, int windowId, int selectionPacketId,
                                               Map<Integer, ItemStack> mirror) throws IOException {
        SyncCapture capture = new SyncCapture();
        Object message;
        while ((message = channel.readOutbound()) != null) {
            try {
                if (message instanceof FMLProxyPacket proxy && GTValues.MODID.equals(proxy.channel())) {
                    PacketBuffer buf = new PacketBuffer(proxy.payload());
                    if (buf.readVarInt() == selectionPacketId) capture.selectionPackets++;
                } else if (message instanceof SPacketSetSlot setSlot) {
                    PacketBuffer wire = new PacketBuffer(Unpooled.buffer());
                    try {
                        setSlot.writePacketData(wire);
                        if (wire.readUnsignedByte() == windowId) {
                            int slot = wire.readShort();
                            ItemStack decoded = wire.readItemStack();
                            capture.updates.put(slot, decoded);
                            mirror.put(slot, decoded);
                        }
                    } finally {
                        wire.release();
                    }
                } else if (message instanceof SPacketWindowItems windowItems) {
                    PacketBuffer wire = new PacketBuffer(Unpooled.buffer());
                    try {
                        windowItems.writePacketData(wire);
                        if (wire.readUnsignedByte() == windowId) {
                            int size = wire.readShort();
                            for (int i = 0; i < size; i++) {
                                ItemStack decoded = wire.readItemStack();
                                capture.updates.put(i, decoded);
                                mirror.put(i, decoded);
                            }
                        }
                    } finally {
                        wire.release();
                    }
                }
            } finally {
                ReferenceCountUtil.release(message);
            }
        }
        return capture;
    }

    private static void assertSyncedBelt(GTGameTestHelper test, ItemStack synced, int expectedSelected, int dmg0,
                                         int dmg1) {
        test.assertTrue(synced != null && synced.getItem() instanceof ItemGTToolbelt, "Expected synced toolbelt");
        test.assertEquals(expectedSelected, ToolItems.TOOLBELT.getSelectedSlot(synced), "Synced belt selectedSlot");
        assertHammerSlot(test, synced, 0, dmg0);
        assertHammerSlot(test, synced, 1, dmg1);
    }

    private static final class SyncCapture {
        final Map<Integer, ItemStack> updates = new HashMap<>();
        int selectionPackets;
    }

    private static MetaTileEntityWorkbench setupPistonBench(GTGameTestHelper test, ItemStack beltStack) {
        var bench = bench(test);
        var templateHammer = ToolItems.HARD_HAMMER.get(Materials.Steel);
        var cobble = new ItemStack(Blocks.COBBLESTONE);
        var bronze = OreDictUnifier.get(OrePrefix.ingot, Materials.Bronze);
        var redstone = new ItemStack(Items.REDSTONE);
        remember(test, bench, cobble, templateHammer, EMPTY, EMPTY, new ItemStack(Blocks.STONE));
        var internal = bench.getInternalInventory();
        internal.setStackInSlot(0, beltStack);
        internal.setStackInSlot(1, new ItemStack(Blocks.STONE, 4));
        internal.setStackInSlot(2, oak(3));
        internal.setStackInSlot(3, bronze.copy());
        internal.setStackInSlot(4, redstone.copy());
        ItemStack[] grid = { oak(1), oak(1), oak(1), cobble, bronze, cobble, cobble, redstone, cobble };
        for (int i = 0; i < grid.length; i++) bench.getCraftingGrid().setStackInSlot(i, grid[i].copy());
        return bench;
    }

    private static ItemStack craftCobble(GTGameTestHelper test, int firstDamage, int secondDamage, int stoneCount,
                                         int clicks, boolean shift, int expectedCrafted) throws IOException {
        return craftCobbleWithBelt(test, belt(test, firstDamage, secondDamage), stoneCount, clicks, shift,
                expectedCrafted, GameType.SURVIVAL);
    }

    private static ItemStack craftCobbleWithBelt(GTGameTestHelper test, ItemStack beltStack, int stoneCount,
                                                 int clicks, boolean shift, int expectedCrafted,
                                                 GameType mode) throws IOException {
        MetaTileEntityWorkbench bench = bench(test);
        var internal = bench.getInternalInventory();
        internal.setStackInSlot(0, beltStack);
        internal.setStackInSlot(1, new ItemStack(Blocks.STONE, stoneCount));
        bench.getCraftingGrid().setStackInSlot(0, ToolItems.HARD_HAMMER.get(Materials.Steel));
        bench.getCraftingGrid().setStackInSlot(3, new ItemStack(Blocks.STONE));

        var singleCobble = new ItemStack(Blocks.COBBLESTONE);
        withWorkbench(test, BENCH, (player, output, id, channel) -> {
            if (mode == GameType.CREATIVE) player.setGameType(mode);
            player.openContainer.detectAndSendChanges();
            test.assertTrue(ItemStack.areItemStacksEqual(singleCobble, output.getIngredient()), "Output template");
            for (int i = 0; i < clicks; i++) {
                clickOutput(output, id, player.connection, shift);
            }
            test.assertEquals(expectedCrafted, bench.getItemsCrafted(), "Craft count");
            var expectedCursor = (shift || expectedCrafted == 0) ? EMPTY :
                    new ItemStack(Blocks.COBBLESTONE, expectedCrafted);
            test.assertTrue(ItemStack.areItemStacksEqual(expectedCursor, player.inventory.getItemStack()),
                    "Wrong cursor");
            test.assertEquals(shift ? expectedCrafted : 0, count(internal, singleCobble), "Shift output");
            test.assertTrue(player.inventory.isEmpty(), "Unexpected player inventory changes");
            test.assertEquals(0, total(bench.getToolInventory()), "Unexpected tool slot contents");
        });
        test.assertEquals(stoneCount - expectedCrafted, count(internal, new ItemStack(Blocks.STONE)),
                "Remaining stone");
        return findBelt(test, internal);
    }

    private static ItemStack craftCopperWireWithBelt(GTGameTestHelper test, ItemStack beltStack) throws IOException {
        var bench = bench(test);
        var plate = OreDictUnifier.get(OrePrefix.plate, Materials.Copper);
        var wire = OreDictUnifier.get(OrePrefix.wireGtSingle, Materials.Copper);
        var internal = bench.getInternalInventory();
        internal.setStackInSlot(0, beltStack);
        internal.setStackInSlot(1, plate.copy());
        bench.getCraftingGrid().setStackInSlot(0, plate.copy());
        bench.getCraftingGrid().setStackInSlot(1, ToolItems.WIRE_CUTTER.get(Materials.Steel));
        click(test, bench, wire, false, true);
        test.assertEquals(0, count(internal, plate), "Remaining copper plate");
        return findBelt(test, internal);
    }

    private static ItemStack hammer(GTGameTestHelper test, int damage) {
        var stack = ToolItems.HARD_HAMMER.get(Materials.Steel);
        test.assertEquals(HAMMER_MAX_DAMAGE, stack.getMaxDamage(), "Steel hard hammer maxDamage");
        test.assertTrue(!stack.isItemEnchanted(), "Expected unenchanted hammer");
        stack.setItemDamage(damage);
        return stack;
    }

    private static ItemStack belt(GTGameTestHelper test, int firstDamage, int secondDamage) {
        return beltTools(test, hammer(test, firstDamage), hammer(test, secondDamage));
    }

    private static ItemStack beltTools(GTGameTestHelper test, ItemStack... items) {
        var belt = ToolItems.TOOLBELT.get(Materials.Steel);
        var tools = belt.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
        test.assertTrue(tools != null, "Missing toolbelt inventory");
        for (int i = 0; i < items.length; i++) {
            test.assertTrue(tools.insertItem(i, items[i], false).isEmpty(), "Belt slot " + i);
        }
        return belt;
    }

    private static ItemStack findBelt(GTGameTestHelper test, IItemHandler inventory) {
        ItemStack found = EMPTY;
        int belts = 0;
        for (int i = 0; i < inventory.getSlots(); i++) {
            var stack = inventory.getStackInSlot(i);
            if (stack.getItem() instanceof ItemGTToolbelt) {
                found = stack;
                belts++;
            }
        }
        test.assertEquals(1, belts, "Expected single toolbelt in internal inventory");
        return found;
    }

    private static void assertHammerSlot(GTGameTestHelper test, ItemStack belt, int slot, int expectedDamage) {
        var tool = ToolItems.TOOLBELT.getToolInSlot(belt, slot);
        test.assertTrue(!tool.isEmpty(), "Expected hammer in belt slot " + slot);
        test.assertEquals(ToolItems.HARD_HAMMER.get(), tool.getItem(), "Wrong item in belt slot " + slot);
        test.assertEquals(expectedDamage, tool.getItemDamage(), "Wrong hammer damage in belt slot " + slot);
    }

    private static int missingMask(EmbeddedChannel channel, int id, CraftingRecipeLogic logic, int missing)
            throws IOException {
        String key = logic.getKey();
        for (var packet = readUpdate(channel, id, key, CraftingRecipeLogic.UPDATE_INGREDIENTS);
                packet != null; packet = readUpdate(channel, id, key, CraftingRecipeLogic.UPDATE_INGREDIENTS)) {
            try {
                int size = packet.readUnsignedByte();
                for (int i = 0; i < size; i++) {
                    int bit = 1 << packet.readUnsignedByte();
                    missing = packet.readBoolean() ? missing & ~bit : missing | bit;
                }
            } finally {
                packet.release();
            }
        }
        return missing;
    }

    private static void withCoverWorkbench(GTGameTestHelper test, BlockPos pos,
                                           WorkbenchGameTests.WorkbenchAction action) throws IOException {
        MinecraftServer server = test.world().getMinecraftServer();
        EntityPlayerMP player = new EntityPlayerMP(server, test.world(),
                new GameProfile(UUID.fromString("6d4c858e-d03b-405a-be17-14df69047fef"), "GTGameTestBeltCover"),
                new PlayerInteractionManager(test.world()));
        BlockPos abs = test.absolute(pos);
        player.setPosition(abs.getX() + 0.5, abs.getY(), abs.getZ() + 0.5);
        NetworkManager network = new NetworkManager(EnumPacketDirection.SERVERBOUND);
        EmbeddedChannel channel = new EmbeddedChannel(network);
        try {
            network.setConnectionState(EnumConnectionState.PLAY);
            NetworkDispatcher.allocAndSet(network, server.getPlayerList());
            new NetHandlerPlayServer(server, network, player);
            var factory = new CapturingCoverFactory();
            GuiManager.open(factory, new SidedPosGuiData(player, abs.getX(), abs.getY(), abs.getZ(), EnumFacing.UP),
                    player);
            test.assertTrue(player.openContainer instanceof ModularContainer, "Cover container did not open");
            test.assertTrue(factory.output != null, "Cover UI has no crafting output slot");
            action.run(player, factory.output, readCoverNetworkId(test, channel, player.openContainer.windowId), channel);
        } finally {
            player.closeContainer();
            channel.finishAndReleaseAll();
        }
    }

    private static int readCoverNetworkId(GTGameTestHelper test, EmbeddedChannel channel, int windowId) {
        Object outbound;
        while ((outbound = channel.readOutbound()) != null) {
            if (outbound instanceof FMLProxyPacket proxy) {
                PacketBuffer payload = new PacketBuffer(proxy.payload());
                try {
                    if ("modularui".equals(proxy.channel()) && payload.readUnsignedByte() == OPEN_GUI_PACKET) {
                        test.assertEquals(windowId, payload.readVarInt(), "Cover open packet window ID");
                        return payload.readVarInt();
                    }
                } finally {
                    payload.release();
                }
            } else {
                ReferenceCountUtil.release(outbound);
            }
        }
        throw new AssertionError("Missing ModularUI open packet for cover");
    }

    private static CraftingOutputSlot findOutput(IWidget widget) {
        if (widget instanceof CraftingOutputSlot slot) return slot;
        for (IWidget child : widget.getChildren()) {
            CraftingOutputSlot found = findOutput(child);
            if (found != null) return found;
        }
        return null;
    }

    private static final class CapturingCoverFactory extends AbstractUIFactory<SidedPosGuiData> {

        CraftingOutputSlot output;

        CapturingCoverFactory() {
            super(CoverGuiFactory.INSTANCE.getFactoryName());
        }

        @Override
        public ModularPanel createPanel(SidedPosGuiData data, PanelSyncManager sync, UISettings settings) {
            ModularPanel panel = CoverGuiFactory.INSTANCE.createPanel(data, sync, settings);
            output = findOutput(panel);
            return panel;
        }

        @Override
        public IGuiHolder<SidedPosGuiData> getGuiHolder(SidedPosGuiData data) {
            return CoverGuiFactory.INSTANCE.getGuiHolder(data);
        }

        @Override
        public void writeGuiData(SidedPosGuiData data, PacketBuffer buffer) {
            CoverGuiFactory.INSTANCE.writeGuiData(data, buffer);
        }

        @Override
        public SidedPosGuiData readGuiData(EntityPlayer player, PacketBuffer buffer) {
            return CoverGuiFactory.INSTANCE.readGuiData(player, buffer);
        }
    }
}
