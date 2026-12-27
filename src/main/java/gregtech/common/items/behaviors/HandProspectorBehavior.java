package gregtech.common.items.behaviors;

import gregtech.api.items.metaitem.stats.IItemBehaviour;
import gregtech.api.items.metaitem.stats.IItemDurabilityManager;
import gregtech.api.util.GTUtility;
import gregtech.api.util.TextFormattingUtil;
import gregtech.api.worldgen.bedrockFluids.BedrockFluidVeinHandler;
import gregtech.api.worldgen.generator.WorldHeightCompat;
import gregtech.common.blocks.BlockLeanOre;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.BlockPos.MutableBlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * GT5U-style hand prospector: durability instead of energy, per-chunk success chance and chat-only reports.
 */
public class HandProspectorBehavior implements IItemBehaviour, IItemDurabilityManager {

    private static final String DURABILITY_KEY = "ProspectorDurability";
    private static final int[] DISTANCE_SQUARED = { 0, 4, 25, 64 };
    private static final int SCAN_DAMAGE = 15;
    private static final int FAILED_SCAN_DAMAGE = SCAN_DAMAGE / 4;

    private final int tier;
    private final int scanRadius;
    private final int maxDurability;

    public HandProspectorBehavior(int tier) {
        this.tier = tier;
        this.scanRadius = tier / 2;
        this.maxDurability = Math.max(1000, tier * 1000);
    }

    private static int amountBand(int count) {
        if (count < 10) return 1;
        if (count < 30) return 2;
        if (count < 60) return 3;
        if (count < 100) return 4;
        return 5;
    }

    private static EnumActionResult successResult() {
        return EnumActionResult.SUCCESS;
    }

    @Override
    public ActionResult<ItemStack> onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand,
                                             EnumFacing facing, float hitX, float hitY, float hitZ) {
        ItemStack stack = player.getHeldItem(hand);
        if (world.isRemote) return success(stack);

        IBlockState state = world.getBlockState(pos);
        Block block = state.getBlock();
        if (block == Blocks.BEDROCK) {
            if (rollChance(world.rand)) {
                reportBedrockFluid(player, world, pos);
                damage(stack, player, world, SCAN_DAMAGE);
            }
            return success(stack);
        }

        if (state.getMaterial() == Material.ROCK || state.getMaterial() == Material.GROUND ||
                GTUtility.isOre(GTUtility.toItem(state))) {
            scanChunks(stack, player, world, pos);
            return success(stack);
        }
        return pass(stack);
    }

    private void scanChunks(ItemStack stack, EntityPlayer player, World world, BlockPos pos) {
        int chance = scanChance();
        Map<Integer, Map<String, FoundOre>> groups = new HashMap<>();
        for (int i = 0; i <= DISTANCE_SQUARED.length; i++) {
            groups.put(i, new HashMap<>());
        }

        int centerChunkX = pos.getX() >> 4;
        int centerChunkZ = pos.getZ() >> 4;
        player.sendMessage(prospectingMessage(pos));

        int failedChunks = 0;
        for (int dx = -scanRadius; dx <= scanRadius; dx++) {
            for (int dz = -scanRadius; dz <= scanRadius; dz++) {
                int group = distanceGroup(dx * dx + dz * dz);
                if (world.rand.nextInt(100) >= chance) {
                    failedChunks++;
                    damage(stack, player, world, FAILED_SCAN_DAMAGE);
                    if (stack.isEmpty()) return;
                    continue;
                }

                scanChunk(world, centerChunkX + dx, centerChunkZ + dz, group, groups);
                damage(stack, player, world, SCAN_DAMAGE);
                if (stack.isEmpty()) return;
            }
        }

        ITextComponent separator = new TextComponentString(TextFormatting.STRIKETHROUGH + "--------------------");
        player.sendMessage(separator);
        for (int group = groups.size() - 1; group >= 0; group--) {
            Map<String, FoundOre> ores = groups.get(group);
            if (ores.isEmpty()) continue;
            for (FoundOre ore : ores.values()) {
                player.sendMessage(foundOreMessage(ore, group));
            }
            player.sendMessage(separator);
        }

        ITextComponent result = failedChunks == 0 ?
                new TextComponentTranslation("detrav.scanner.success") :
                new TextComponentTranslation("detrav.scanner.fail.chunks", failedChunks);
        result.getStyle().setColor(TextFormatting.WHITE);
        player.sendMessage(result);
    }

    private void scanChunk(World world, int chunkX, int chunkZ, int group, Map<Integer, Map<String, FoundOre>> groups) {
        Chunk chunk = world.getChunk(chunkX, chunkZ);
        int minY = WorldHeightCompat.minY(world);
        Map<String, FoundOre> ores = groups.get(group);
        MutableBlockPos pos = new MutableBlockPos();

        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int height = chunk.getHeightValue(x, z);
                for (int y = minY; y < height; y++) {
                    pos.setPos(x, y, z);
                    IBlockState state = chunk.getBlockState(pos);
                    if (state.getBlock() instanceof BlockLeanOre) continue;
                    ItemStack oreStack = GTUtility.toItem(state);
                    if (!GTUtility.isOre(oreStack)) continue;

                    String key = Item.getIdFromItem(oreStack.getItem()) + ":" + oreStack.getMetadata();
                    FoundOre found = ores.get(key);
                    if (found == null) {
                        ores.put(key, new FoundOre(oreStack.copy()));
                    } else {
                        found.count++;
                    }
                }
            }
        }
    }

    private void reportBedrockFluid(EntityPlayer player, World world, BlockPos pos) {
        int chunkX = pos.getX() >> 4;
        int chunkZ = pos.getZ() >> 4;
        Fluid fluid = BedrockFluidVeinHandler.getFluidInChunk(world, chunkX, chunkZ);
        if (fluid == null) {
            player.sendMessage(new TextComponentTranslation("detrav.scanner.found.texts.0"));
            return;
        }
        int amount = BedrockFluidVeinHandler.getFluidYield(world, chunkX, chunkZ);
        player.sendMessage(new TextComponentTranslation("detrav.scanner.found.fluid",
                fluid.getLocalizedName(new FluidStack(fluid, 1)), amount));
    }

    private ITextComponent prospectingMessage(BlockPos pos) {
        ITextComponent message = new TextComponentTranslation("detrav.scanner.prospecting");
        message.getStyle().setColor(TextFormatting.GOLD);
        return message.appendSibling(new TextComponentString(" (" + pos.getX() + ", " + pos.getZ() + ")")
                .setStyle(new net.minecraft.util.text.Style().setColor(TextFormatting.BLUE)));
    }

    private ITextComponent foundOreMessage(FoundOre ore, int group) {
        int band = amountBand(ore.count);
        return new TextComponentString(ore.stack.getDisplayName())
                .appendSibling(new TextComponentTranslation("detrav.scanner.distance.texts." + group))
                .appendSibling(new TextComponentTranslation("detrav.scanner.found.texts." + band));
    }

    private int distanceGroup(int distanceSquared) {
        for (int i = 0; i < DISTANCE_SQUARED.length; i++) {
            if (distanceSquared <= DISTANCE_SQUARED[i]) return i;
        }
        return DISTANCE_SQUARED.length;
    }

    private int scanChance() {
        return Math.min((1 + tier * 2) * 8, 100);
    }

    private boolean rollChance(Random random) {
        return random.nextInt(100) < scanChance();
    }

    private int getRemaining(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        if (tag == null || !tag.hasKey(DURABILITY_KEY)) return maxDurability;
        return Math.max(0, tag.getInteger(DURABILITY_KEY));
    }

    private void damage(ItemStack stack, EntityPlayer player, World world, int amount) {
        if (player.capabilities.isCreativeMode) return;
        int remaining = Math.max(0, getRemaining(stack) - amount);
        NBTTagCompound tag = GTUtility.getOrCreateNbtCompound(stack);
        tag.setInteger(DURABILITY_KEY, remaining);
        if (remaining <= 0) {
            stack.shrink(1);
            world.playSound(null, player.getPosition(), SoundEvents.ITEM_SHIELD_BREAK, SoundCategory.PLAYERS, 1.0F,
                    1.0F);
        }
    }

    @Override
    public double getDurabilityForDisplay(ItemStack itemStack) {
        return 1.0 - (double) getRemaining(itemStack) / maxDurability;
    }

    @Override
    public void addInformation(ItemStack itemStack, List<String> lines) {
        lines.add(I18n.format("tooltip.detrav.scanner.durability",
                TextFormattingUtil.formatNumbers(getRemaining(itemStack)),
                TextFormattingUtil.formatNumbers(maxDurability)));
        lines.add(I18n.format("tooltip.detrav.scanner.range", scanRadius * 2 + 1, scanRadius * 2 + 1));
        lines.add(I18n.format("tooltip.detrav.scanner.success.chance", scanChance()));
        lines.add(I18n.format("tooltip.detrav.scanner.usage.button"));
    }

    @Override
    public ActionResult<ItemStack> success(ItemStack stack) {
        return ActionResult.newResult(successResult(), stack);
    }

    @Override
    public ActionResult<ItemStack> pass(ItemStack stack) {
        return ActionResult.newResult(EnumActionResult.PASS, stack);
    }

    private static final class FoundOre {

        private final ItemStack stack;
        private int count = 1;

        private FoundOre(@NotNull ItemStack stack) {
            this.stack = stack;
        }
    }
}
