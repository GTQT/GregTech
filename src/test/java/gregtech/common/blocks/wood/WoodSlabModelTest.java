package gregtech.common.blocks.wood;

import gregtech.common.blocks.MetaBlocksHelper;
import gregtech.common.blocks.wood.BlockGregPlanks.BlockType;

import net.minecraft.block.BlockSlab.EnumBlockHalf;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyEnum;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class WoodSlabModelTest {

    @Test
    void onlyNativeSlabMetadataRegistersAndTopItemsAliasBottomModels() {
        Map<Integer, String> registered = new HashMap<>();
        WoodSlabModel.forEachItemVariant((meta, variant) ->
                assertNull(registered.put(meta, variant), "duplicate metadata " + meta));

        assertEquals(4, registered.size());
        assertEquals("half=bottom,variant=rubber", registered.get(0));
        assertEquals("half=bottom,variant=treated", registered.get(1));
        assertEquals(registered.get(0), registered.get(8));
        assertEquals(registered.get(1), registered.get(9));
    }

    @Test
    void injectedPropertiesCannotChangeTheSlabItemModel() {
        PropertyEnum<EnumBlockHalf> half = PropertyEnum.create("half", EnumBlockHalf.class);
        PropertyEnum<BlockType> variant = PropertyEnum.create("variant", BlockType.class);
        PropertyBool waterlogged = PropertyBool.create("waterlogged");
        Map<IProperty<?>, Comparable<?>> state = new HashMap<>();
        state.put(half, EnumBlockHalf.BOTTOM);
        state.put(variant, BlockType.TREATED_PLANK);
        state.put(PropertyBool.create("extra"), true);

        for (boolean wet : new boolean[] { false, true }) {
            state.put(waterlogged, wet);
            assertEquals("extra=true,half=bottom,variant=treated,waterlogged=" + wet,
                    MetaBlocksHelper.statePropertiesToString(state));
            int meta = WoodBlockHelper.encodeHalfSlabMeta(
                    (BlockType) state.get(variant), (EnumBlockHalf) state.get(half));
            assertEquals("half=bottom,variant=treated", WoodSlabModel.variant(meta));
        }
    }

    @Test
    void itemModelsMatchTheBottomVariantsInTheBlockstateResource() throws IOException {
        String path = "/assets/gregtech/blockstates/wood_slab.json";
        JsonObject variants;
        try (InputStream in = WoodSlabModelTest.class.getResourceAsStream(path)) {
            assertNotNull(in, path);
            variants = new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("variants");
        }

        Set<String> bottom = variants.entrySet().stream().map(Map.Entry::getKey)
                .filter(key -> key.startsWith("half=bottom,")).collect(Collectors.toSet());
        Set<String> registered = new HashSet<>();
        WoodSlabModel.forEachItemVariant((meta, variant) -> registered.add(variant));
        assertEquals(bottom, registered);
        assertEquals("half_slab", variants.getAsJsonObject(WoodSlabModel.variant(0)).get("model").getAsString());
        assertEquals("gregtech:treated_slab_lower",
                variants.getAsJsonObject(WoodSlabModel.variant(1)).get("model").getAsString());
    }
}
