package gregtech.common.pipelike.itempipe;

import gregtech.api.GregTechAPI;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.properties.ItemPipeProperties;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.api.util.FacingPos;
import gregtech.common.pipelike.itempipe.net.ItemRoutePath;
import gregtech.common.pipelike.itempipe.tile.TileEntityItemPipe;
import gregtech.testutil.ItemHandlerTestSupport;
import gregtech.testutil.LongDistanceTestWorld;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.FloatRange;
import net.jqwik.api.constraints.IntRange;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ItemPipeTypeAndRouteTest {

    private static Capability<IItemHandler> previousItemCap;
    private static MarkerMaterialRegistry prevMarkerRegistry;
    private static Material prevStone;

    @BeforeAll
    static void setUpCap() {
        prevMarkerRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) {
            GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        }
        prevStone = Materials.Stone;
        if (Materials.Stone == null) Materials.Stone = MarkerMaterials.Empty;
        previousItemCap = ItemHandlerTestSupport.initItemHandlerCapability();
    }

    @AfterAll
    static void tearDownCap() {
        ItemHandlerTestSupport.restoreItemHandlerCapability(previousItemCap);
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevMarkerRegistry;
    }

    @ParameterizedTest
    @CsvSource({
            "SMALL, small, small, 0.375, 0.5, 1.5, false",
            "NORMAL, normal, normal, 0.5, 1.0, 1.0, false",
            "LARGE, large, large, 0.75, 2.0, 0.75, false",
            "HUGE, huge, huge, 0.875, 4.0, 0.5, false",
            "RESTRICTIVE_SMALL, small_restrictive, small, 0.375, 0.5, 150.0, true",
            "RESTRICTIVE_NORMAL, normal_restrictive, normal, 0.5, 1.0, 100.0, true",
            "RESTRICTIVE_LARGE, large_restrictive, large, 0.75, 2.0, 75.0, true",
            "RESTRICTIVE_HUGE, huge_restrictive, huge, 0.875, 4.0, 50.0, true"
    })
    void pipeTypeReportsMetadataTextureSizeAndScaledProperties(
            ItemPipeType type, String name, String sizeTex, float thickness,
            float rateMul, float resMul, boolean restrictive) {
        ItemPipeProperties base = new ItemPipeProperties(3, 2.0f);
        ItemPipeProperties modified = type.modifyProperties(base);

        assertEquals(name, type.getName());
        assertEquals(sizeTex, type.getSizeForTexture());
        assertEquals(thickness, type.getThickness(), 1e-6f);
        assertEquals(rateMul, type.getRateMultiplier(), 1e-6f);
        assertEquals(restrictive, type.isRestrictive());
        assertTrue(type.isPaintable());
        assertEquals((int) ((3 * resMul) + 0.5), modified.getPriority());
        assertEquals(2.0f * rateMul, modified.getTransferRate(), 1e-6f);
    }

    @Test
    void pipeTypeExposesExpectedOrePrefixes() {
        assertEquals(OrePrefix.pipeSmallItem, ItemPipeType.SMALL.getOrePrefix());
        assertEquals(OrePrefix.pipeNormalItem, ItemPipeType.NORMAL.getOrePrefix());
        assertEquals(OrePrefix.pipeLargeItem, ItemPipeType.LARGE.getOrePrefix());
        assertEquals(OrePrefix.pipeHugeItem, ItemPipeType.HUGE.getOrePrefix());
        assertEquals(OrePrefix.pipeSmallRestrictive, ItemPipeType.RESTRICTIVE_SMALL.getOrePrefix());
        assertEquals(OrePrefix.pipeNormalRestrictive, ItemPipeType.RESTRICTIVE_NORMAL.getOrePrefix());
        assertEquals(OrePrefix.pipeLargeRestrictive, ItemPipeType.RESTRICTIVE_LARGE.getOrePrefix());
        assertEquals(OrePrefix.pipeHugeRestrictive, ItemPipeType.RESTRICTIVE_HUGE.getOrePrefix());
        assertEquals(8, ItemPipeType.VALUES.length);
    }

    @Test
    void routePathExposesTargetAccessorsFiltersAndNeighborHandler() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        BlockPos pipePos = new BlockPos(4, 64, 4);
        TileEntityItemPipe pipe = new TileEntityItemPipe();
        world.putTile(pipePos, pipe, true);
        ItemStackHandler chest = new ItemStackHandler(1);
        world.putTile(pipePos.east(), new LongDistanceTestWorld.CapTile<>(
                CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, chest), true);
        world.putTile(pipePos.west(), new TileEntity() {}, true);

        ItemPipeProperties props = new ItemPipeProperties(12, 1.5f);
        ItemRoutePath eastRoute = new ItemRoutePath(pipe, EnumFacing.EAST, 3, props, Arrays.asList(
                s -> s.getItem() == Items.STICK,
                s -> s.getCount() >= 2));
        ItemRoutePath westRoute = new ItemRoutePath(pipe, EnumFacing.WEST, 1, props, Collections.emptyList());

        assertSame(pipe, eastRoute.getTargetPipe());
        assertEquals(EnumFacing.EAST, eastRoute.getTargetFacing());
        assertEquals(3, eastRoute.getDistance());
        assertSame(props, eastRoute.getProperties());
        assertEquals(new FacingPos(pipePos, EnumFacing.EAST), eastRoute.toFacingPos());
        assertSame(chest, eastRoute.getHandler());
        assertNull(westRoute.getHandler());
        assertTrue(eastRoute.matchesFilters(new ItemStack(Items.STICK, 2)));
        assertFalse(eastRoute.matchesFilters(new ItemStack(Items.STICK, 1)));
        assertFalse(eastRoute.matchesFilters(new ItemStack(Items.DIAMOND, 4)));
        assertTrue(westRoute.matchesFilters(new ItemStack(Items.DIAMOND, 1)));
    }

    @Property
    void restrictiveTypesAlwaysCarryHigherPriorityThanMatchingRegularTypes(
            @ForAll @IntRange(min = 1, max = 1000) int basePriority,
            @ForAll @FloatRange(min = 0.25f, max = 64.0f) float baseRate) {
        MarkerMaterialRegistry prevReg = GregTechAPI.markerMaterialRegistry;
        Material prevSt = Materials.Stone;
        try {
            if (GregTechAPI.markerMaterialRegistry == null) {
                GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
            }
            if (Materials.Stone == null) Materials.Stone = MarkerMaterials.Empty;
            ItemPipeProperties base = new ItemPipeProperties(basePriority, baseRate);
            ItemPipeType[] regular = { ItemPipeType.SMALL, ItemPipeType.NORMAL, ItemPipeType.LARGE, ItemPipeType.HUGE };
            ItemPipeType[] restrictive = {
                    ItemPipeType.RESTRICTIVE_SMALL, ItemPipeType.RESTRICTIVE_NORMAL,
                    ItemPipeType.RESTRICTIVE_LARGE, ItemPipeType.RESTRICTIVE_HUGE
            };
            for (int i = 0; i < regular.length; i++) {
                ItemPipeProperties regProps = regular[i].modifyProperties(base);
                ItemPipeProperties resProps = restrictive[i].modifyProperties(base);
                assertTrue(resProps.getPriority() > regProps.getPriority());
                assertEquals(regProps.getTransferRate(), resProps.getTransferRate(), 1e-5f);
            }
        } finally {
            Materials.Stone = prevSt;
            GregTechAPI.markerMaterialRegistry = prevReg;
        }
    }

    @Property
    void priorityOrderingSortsRoutesByAscendingPriority(
            @ForAll @IntRange(min = 0, max = 5000) int p1,
            @ForAll @IntRange(min = 0, max = 5000) int p2,
            @ForAll @IntRange(min = 0, max = 5000) int p3) {
        MarkerMaterialRegistry prevReg = GregTechAPI.markerMaterialRegistry;
        Material prevSt = Materials.Stone;
        try {
            if (GregTechAPI.markerMaterialRegistry == null) {
                GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
            }
            if (Materials.Stone == null) Materials.Stone = MarkerMaterials.Empty;
            TileEntityItemPipe pipe = new TileEntityItemPipe();
            List<ItemRoutePath> routes = Arrays.asList(
                    new ItemRoutePath(pipe, EnumFacing.NORTH, 1, new ItemPipeProperties(p1, 1f), Collections.emptyList()),
                    new ItemRoutePath(pipe, EnumFacing.SOUTH, 2, new ItemPipeProperties(p2, 1f), Collections.emptyList()),
                    new ItemRoutePath(pipe, EnumFacing.EAST, 3, new ItemPipeProperties(p3, 1f), Collections.emptyList()));
            routes.sort(Comparator.comparingInt(inv -> inv.getProperties().getPriority()));
            assertTrue(routes.get(0).getProperties().getPriority() <= routes.get(1).getProperties().getPriority());
            assertTrue(routes.get(1).getProperties().getPriority() <= routes.get(2).getProperties().getPriority());
        } finally {
            Materials.Stone = prevSt;
            GregTechAPI.markerMaterialRegistry = prevReg;
        }
    }
}
