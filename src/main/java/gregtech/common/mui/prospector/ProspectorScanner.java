package gregtech.common.mui.prospector;

import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.api.unification.ore.StoneType;
import gregtech.api.util.GTUtility;
import gregtech.api.util.TextFormattingUtil;
import gregtech.api.worldgen.bedrockFluids.BedrockFluidVeinHandler;
import gregtech.api.worldgen.bedrockOres.OreEntry;
import gregtech.api.worldgen.bedrockOres.OreVeinHandler;
import gregtech.api.worldgen.generator.WorldHeightCompat;
import gregtech.common.blocks.BlockLeanOre;
import gregtech.core.network.packets.PacketProspecting;

import net.minecraft.block.state.IBlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.fluids.Fluid;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;

final class ProspectorScanner {

    private final ProspectorGrid grid;
    private final ProspectorMode mode;
    private final Map<IBlockState, String> ores = new IdentityHashMap<>();

    ProspectorScanner(ProspectorGrid grid, ProspectorMode mode) {
        this.grid = grid;
        this.mode = mode;
    }

    PacketProspecting scan(World world, int index) {
        int x = grid.chunkX(index);
        int z = grid.chunkZ(index);
        Chunk chunk = world.getChunk(x, z);
        PacketProspecting packet = new PacketProspecting(x, z, grid.originChunkX, grid.originChunkZ,
                grid.blockX, grid.blockZ, mode);
        switch (mode) {
            case ORE:
            case ALL_ORES:
                scanOres(chunk, WorldHeightCompat.minY(world), packet);
                break;
            case BEDROCK_FLUID:
                scanFluid(world, x, z, packet);
                break;
            case BEDROCK_ORE:
                scanVein(world, x, z, packet);
                break;
            case POLLUTION:
                packet.addBlock(0, 1, 0, String.valueOf(PollutionScannerHelper.getChunkPollution(world, x, z)));
                break;
        }
        return packet;
    }

    private void scanOres(Chunk chunk, int minY, PacketProspecting packet) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int top = chunk.getHeightValue(x, z);
                for (int y = minY; y < top; y++) {
                    pos.setPos((chunk.x << 4) + x, y, (chunk.z << 4) + z);
                    IBlockState state = chunk.getBlockState(pos);
                    String name = ores.get(state);
                    if (name == null) {
                        name = oreName(state);
                        ores.put(state, name);
                    }
                    if (!name.isEmpty()) packet.addBlock(x, y, z, name);
                }
            }
        }
    }

    private String oreName(IBlockState state) {
        if (mode == ProspectorMode.ORE && state.getBlock() instanceof BlockLeanOre) return "";
        ItemStack stack = GTUtility.toItem(state);
        OrePrefix prefix = OreDictUnifier.getPrefix(stack);
        if (prefix == null || !prefix.name().startsWith("ore")) return "";
        Set<String> names = OreDictUnifier.getOreDictionaryNames(stack);
        if (names.isEmpty()) return "";
        String name = names.iterator().next();
        for (String candidate : names) {
            if (candidate.startsWith(prefix.name())) {
                name = candidate;
                break;
            }
        }
        for (StoneType type : StoneType.STONE_TYPE_REGISTRY) {
            if (type.processingPrefix == prefix) {
                if (!type.shouldBeDroppedAsItem && OreDictUnifier.getMaterial(stack) != null &&
                        name.startsWith(prefix.name())) {
                    return "ore" + name.substring(prefix.name().length());
                }
                break;
            }
        }
        return name;
    }

    private static void scanFluid(World world, int x, int z, PacketProspecting packet) {
        BedrockFluidVeinHandler.FluidVeinWorldEntry vein = BedrockFluidVeinHandler.getFluidVeinWorldEntry(world, x, z);
        if (vein == null || vein.getDefinition() == null) return;
        Fluid fluid = vein.getDefinition().getStoredFluid();
        if (fluid != null) packet.addBlock(0, 1, 0, fluid.getName());
        packet.addBlock(0, 2, 0, String.valueOf(vein.getFluidYield()));
        packet.addBlock(0, 3, 0, TextFormattingUtil.formatNumbers(100.0 * vein.getOperationsRemaining() /
                BedrockFluidVeinHandler.MAXIMUM_VEIN_OPERATIONS));
    }

    private static void scanVein(World world, int x, int z, PacketProspecting packet) {
        OreVeinHandler.OreVeinWorldEntry vein = OreVeinHandler.getOreVeinWorldEntry(world, x, z);
        if (vein == null || vein.getType() == null) return;
        StringJoiner names = new StringJoiner(",");
        for (OreEntry entry : vein.getType().getOrePool()) names.add(entry.oreName);
        packet.addBlock(0, 1, 0, names.length() == 0 ? vein.getType().id : names.toString());
        packet.addBlock(0, 2, 0, String.valueOf(vein.getOreYield()));
        packet.addBlock(0, 3, 0, TextFormattingUtil.formatNumbers(100.0 * vein.getOperationsRemaining() /
                OreVeinHandler.MAXIMUM_VEIN_OPERATIONS));
        packet.addBlock(0, 4, 0, vein.getType().id);
    }
}
