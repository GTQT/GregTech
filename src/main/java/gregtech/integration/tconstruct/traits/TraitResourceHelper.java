package gregtech.integration.tconstruct.traits;

import gregtech.api.GTValues;
import gregtech.api.GregTechAPI;
import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.properties.PropertyKey;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.api.util.IBlockOre;
import gregtech.common.blocks.BlockOre;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import org.jetbrains.annotations.Nullable;
import slimeknights.tconstruct.library.tinkering.PartMaterialType;
import slimeknights.tconstruct.library.tinkering.TinkersItem;
import slimeknights.tconstruct.library.utils.TagUtil;
import slimeknights.tconstruct.library.utils.TinkerUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Shared helpers for the resource-gathering traits. All lookups are read-only and safe to call from block-break
 * handlers.
 */
final class TraitResourceHelper {

    private TraitResourceHelper() {}

    /**
     * Resolves the GregTech material behind the head of a TiC tool. Materials registered by GTMT use the
     * {@code gregtech.<name>} identifier; materials merged into an existing TiC material use the plain material name.
     */
    @Nullable
    static Material findGtToolMaterial(ItemStack tool) {
        if (!(tool.getItem() instanceof TinkersItem tinkersItem)) return null;

        List<PartMaterialType> components = tinkersItem.getRequiredComponents();
        int headIndex = -1;
        for (int i = 0; i < components.size(); i++) {
            if (components.get(i).usesStat("head")) {
                headIndex = i;
                break;
            }
        }
        if (headIndex < 0) return null;

        List<slimeknights.tconstruct.library.materials.Material> toolMaterials = TinkerUtil
                .getMaterialsFromTagList(TagUtil.getBaseMaterialsTagList(tool));
        if (headIndex >= toolMaterials.size()) return null;

        slimeknights.tconstruct.library.materials.Material ticMaterial = toolMaterials.get(headIndex);
        if (ticMaterial == null) return null;

        String identifier = ticMaterial.identifier;
        String gtPrefix = GTValues.MODID + ".";
        String materialName = identifier.startsWith(gtPrefix) ? identifier.substring(gtPrefix.length()) : identifier;
        return GregTechAPI.materialManager.getMaterial(materialName);
    }

    /**
     * Reads the tool harvest level of the GT material behind this TiC tool's head. Returns 0 when the tool or its GT
     * material cannot be resolved.
     */
    static int getToolHarvestLevel(ItemStack tool) {
        Material material = findGtToolMaterial(tool);
        if (material == null || !material.hasProperty(PropertyKey.TOOL)) return 0;
        return material.getProperty(PropertyKey.TOOL).getToolHarvestLevel();
    }

    /**
     * Whether the broken block is a GregTech ore (any of the ore-prefixed forms, including stone variants).
     */
    static boolean isOreBlock(BlockEvent.HarvestDropsEvent event) {
        return isOreState(event.getState());
    }

    /**
     * Whether the block state is a GT ore. {@link IBlockOre} covers GT's own ore blocks; the ore dictionary fallback
     * keeps the same behaviour for other mods' ore blocks.
     */
    static boolean isOreState(IBlockState state) {
        if (state.getBlock() instanceof IBlockOre) return true;

        ItemStack blockStack = new ItemStack(state.getBlock(), 1, state.getBlock().getMetaFromState(state));
        if (blockStack.isEmpty()) return false;

        OrePrefix prefix = OreDictUnifier.getPrefix(blockStack);
        return prefix != null && prefix.name.startsWith("ore");
    }

    /**
     * Collects ore positions around {@code center} inside a sphere. The center itself is excluded.
     */
    static List<BlockPos> collectNearbyOres(World world, BlockPos center, int radius, int limit) {
        List<BlockPos> result = new ArrayList<>();
        if (limit <= 0) return result;

        int radiusSquared = radius * radius;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -radius; dy <= radius; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (dx == 0 && dy == 0 && dz == 0) continue;
                    if (dx * dx + dy * dy + dz * dz > radiusSquared) continue;
                    int y = center.getY() + dy;
                    if (y < 0 || y > 255) continue;
                    BlockPos pos = center.add(dx, dy, dz);
                    if (!world.isBlockLoaded(pos)) continue;
                    if (!isOreState(world.getBlockState(pos))) continue;
                    result.add(pos);
                    if (result.size() >= limit) return result;
                }
            }
        }
        return result;
    }

    /**
     * Picks a random raw ore drop from GT's ore blocks, mirroring GTQTCore's serendipity enchantment. Falls back to the
     * block item when the material has no raw ore form.
     */
    static ItemStack randomOreDrop(Random random) {
        List<BlockOre> blocks = getOreBlocks();
        if (blocks.isEmpty()) return ItemStack.EMPTY;
        BlockOre block = blocks.get(random.nextInt(blocks.size()));
        ItemStack rawOre = OreDictUnifier.get(OrePrefix.rawOre, block.material);
        if (!rawOre.isEmpty()) return rawOre;
        Item item = Item.getItemFromBlock(block);
        return item == null ? ItemStack.EMPTY : new ItemStack(item);
    }

    private static List<BlockOre> oreBlocks;

    private static List<BlockOre> getOreBlocks() {
        if (oreBlocks == null) {
            List<BlockOre> blocks = new ArrayList<>();
            for (Block block : ForgeRegistries.BLOCKS.getValuesCollection()) {
                if (block instanceof BlockOre) blocks.add((BlockOre) block);
            }
            oreBlocks = blocks;
        }
        return oreBlocks;
    }

    /**
     * Returns the block's own item form, used by the crystalline trait to preserve an ore block.
     */
    static ItemStack blockItem(BlockEvent.HarvestDropsEvent event) {
        IBlockState state = event.getState();
        ItemStack item = state.getBlock().getItem(event.getWorld(), event.getPos(), state);
        return item.isEmpty() ? ItemStack.EMPTY : item;
    }
}
