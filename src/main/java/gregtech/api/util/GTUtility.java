package gregtech.api.util;

import gregtech.api.GTValues;
import gregtech.api.GregTechAPI;
import gregtech.api.block.machines.MachineItemBlock;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.fluids.GTFluid;
import gregtech.api.gui.widgets.ProgressWidget;
import gregtech.api.items.behavior.CoverItemBehavior;
import gregtech.api.items.metaitem.MetaItem;
import gregtech.api.items.metaitem.stats.IItemBehaviour;
import gregtech.api.items.toolitem.ToolClasses;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.SimpleGeneratorMetaTileEntity;
import gregtech.api.metatileentity.WorkableTieredMetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.registry.MTERegistry;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.api.unification.stack.ItemAndMetadata;

import net.minecraft.block.BlockRedstoneWire;
import net.minecraft.block.BlockSnow;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.state.IBlockState;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.SoundEvents;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.common.BiomeDictionary;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;

import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.api.widget.Interactable;
import com.cleanroommc.modularui.utils.Color;
import com.cleanroommc.modularui.utils.MouseData;
import com.google.common.util.concurrent.AtomicDouble;
import it.unimi.dsi.fastutil.objects.ObjectOpenCustomHashSet;
import org.apache.commons.lang3.ArrayUtils;
import org.apache.commons.lang3.tuple.Pair;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.Range;

import java.awt.geom.Rectangle2D;
import java.time.MonthDay;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleSupplier;
import java.util.function.Function;
import java.util.function.Predicate;

public class GTUtility {

    public static <T> String[] mapToString(T[] array, Function<T, String> mapper) {
        return GTUtilityMath.mapToString(array, mapper);
    }

    // just because CCL uses a different color format
    // 0xRRGGBBAA
    public static int convertRGBtoOpaqueRGBA_CL(int colorValue) {
        return GTUtilityMath.convertRGBtoOpaqueRGBA_CL(colorValue);
    }

    public static int convertRGBtoRGBA_CL(int colorValue, int opacity) {
        return GTUtilityMath.convertRGBtoRGBA_CL(colorValue, opacity);
    }

    public static int convertOpaqueRGBA_CLtoRGB(int colorAlpha) {
        return GTUtilityMath.convertOpaqueRGBA_CLtoRGB(colorAlpha);
    }

    // 0xAARRGGBB
    public static int convertRGBtoOpaqueRGBA_MC(int colorValue) {
        return GTUtilityMath.convertRGBtoOpaqueRGBA_MC(colorValue);
    }

    public static int convertRGBtoOpaqueRGBA_MC(int colorValue, int opacity) {
        return GTUtilityMath.convertRGBtoOpaqueRGBA_MC(colorValue, opacity);
    }

    public static int convertRGBtoARGB(int colorValue) {
        return GTUtilityMath.convertRGBtoARGB(colorValue);
    }

    public static int convertRGBtoARGB(int colorValue, int opacity) {
        // preserve existing opacity if present
        return GTUtilityMath.convertRGBtoARGB(colorValue, opacity);
    }

    /**
     * Attempts to merge given ItemStack with ItemStacks in slot list supplied
     * If it's not possible to merge it fully, it will attempt to insert it into first empty slots
     *
     * @param itemStack item stack to merge. It WILL be modified.
     * @param simulate  if true, stack won't actually modify items in other slots
     * @return if merging of at least one item succeed, false otherwise
     */
    public static boolean mergeItemStack(ItemStack itemStack, List<Slot> slots, boolean simulate) {
        if (itemStack.isEmpty())
            return false; // if we are merging empty stack, return

        boolean merged = false;
        // iterate non-empty slots first
        // to try to insert stack into them
        for (Slot slot : slots) {
            if (!slot.isItemValid(itemStack))
                continue; // if itemstack cannot be placed into that slot, continue
            ItemStack stackInSlot = slot.getStack();
            if (!ItemStack.areItemsEqual(itemStack, stackInSlot) ||
                    !ItemStack.areItemStackTagsEqual(itemStack, stackInSlot))
                continue; // if itemstacks don't match, continue
            int slotMaxStackSize = Math.min(stackInSlot.getMaxStackSize(), slot.getItemStackLimit(stackInSlot));
            int amountToInsert = Math.min(itemStack.getCount(), slotMaxStackSize - stackInSlot.getCount());
            // Need to check <= 0 for the PA, which could have this value negative due to slot limits in the Machine
            // Access Interface
            if (amountToInsert <= 0)
                continue; // if we can't insert anything, continue
            // shrink our stack, grow slot's stack and mark slot as changed
            if (!simulate) {
                stackInSlot.grow(amountToInsert);
            }
            itemStack.shrink(amountToInsert);
            slot.onSlotChanged();
            merged = true;
            if (itemStack.isEmpty())
                return true; // if we inserted all items, return
        }

        // then try to insert itemstack into empty slots
        // breaking it into pieces if needed
        for (Slot slot : slots) {
            if (!slot.isItemValid(itemStack))
                continue; // if itemstack cannot be placed into that slot, continue
            if (slot.getHasStack())
                continue; // if slot contains something, continue
            int amountToInsert = Math.min(itemStack.getCount(), slot.getItemStackLimit(itemStack));
            if (amountToInsert == 0)
                continue; // if we can't insert anything, continue
            // split our stack and put result in slot
            ItemStack stackInSlot = itemStack.splitStack(amountToInsert);
            if (!simulate) {
                slot.putStack(stackInSlot);
            }
            merged = true;
            if (itemStack.isEmpty())
                return true; // if we inserted all items, return
        }
        return merged;
    }

    public static final String NBT_EXACT_ITEM_COUNT = GTStackUtils.NBT_EXACT_ITEM_COUNT;

    @NotNull
    public static NBTTagCompound writeItemStackWithIntCount(@NotNull ItemStack stack) {
        return GTStackUtils.writeItemStackWithIntCount(stack);
    }

    @NotNull
    public static NBTTagCompound writeItemStackWithIntCount(@NotNull ItemStack stack,
                                                            @NotNull NBTTagCompound tag) {
        return GTStackUtils.writeItemStackWithIntCount(stack, tag);
    }

    @NotNull
    public static ItemStack readItemStackWithIntCount(@NotNull NBTTagCompound tag) {
        return GTStackUtils.readItemStackWithIntCount(tag);
    }

    public static void writeItems(IItemHandler handler, String tagName, NBTTagCompound tag) {
        GTStackUtils.writeItems(handler, tagName, tag);
    }

    public static void readItems(IItemHandlerModifiable handler, String tagName, NBTTagCompound tag) {
        GTStackUtils.readItems(handler, tagName, tag);
    }

    /**
     * @param array Array sorted with natural order
     * @param value Value to search for
     * @return Index of the nearest value lesser or equal than {@code value},
     *         or {@code -1} if there's no entry matching the condition
     */
    public static int nearestLesserOrEqual(@NotNull long[] array, long value) {
        return GTUtilityMath.nearestLesserOrEqual(array, value);
    }

    /**
     * @param array Array sorted with natural order
     * @param value Value to search for
     * @return Index of the nearest value lesser than {@code value},
     *         or {@code -1} if there's no entry matching the condition
     */
    public static int nearestLesser(@NotNull long[] array, long value) {
        return GTUtilityMath.nearestLesser(array, value);
    }

    /**
     * @return Lowest tier of the voltage that can handle {@code voltage}; that is,
     *         a voltage with value greater than equal than {@code voltage}. If there's no
     *         tier that can handle it, {@code MAX} is returned.
     */
    public static byte getTierByVoltage(long voltage) {
        return GTUtilityMath.getTierByVoltage(voltage);
    }

    /**
     * @return Lowest tier of the voltage that can handle {@code voltage}, extended up to max long value; that is,
     *         a voltage with value greater than equal than {@code voltage}. If there's no
     *         tier that can handle it, {@code MAX_TRUE} is returned.
     */
    public static byte getOCTierByVoltage(long voltage) {
        return GTUtilityMath.getOCTierByVoltage(voltage);
    }

    /**
     * Ex: This method turns both 1024 and 512 into HV.
     *
     * @return the highest voltage tier with value below or equal to {@code voltage}, or
     *         {@code ULV} if there's no tier below
     */
    public static byte getFloorTierByVoltage(long voltage) {
        return GTUtilityMath.getFloorTierByVoltage(voltage);
    }

    @SuppressWarnings("deprecation")
    public static BiomeDictionary.Type getBiomeTypeTagByName(String name) {
        Map<String, BiomeDictionary.Type> byName = ReflectionHelper.getPrivateValue(BiomeDictionary.Type.class, null,
                "byName");
        return byName.get(name);
    }

    public static <T> int getRandomItem(Random random, List<? extends Entry<Integer, T>> randomList, int size) {
        return GTUtilityMath.getRandomItem(random, randomList, size);
    }

    public static <T> int getRandomItem(List<? extends Entry<Integer, T>> randomList, int size) {
        return getRandomItem(GTValues.RNG, randomList, size);
    }

    @Nullable
    public static EnumFacing determineWrenchingSide(EnumFacing facing, float x, float y, float z) {
        return GTUtilityMath.determineWrenchingSide(facing, x, y, z);
    }

    /**
     * Calculates on which side the neighbor is relative to the main pos.
     *
     * @param main     main pos
     * @param neighbor neighbor pos
     * @return position of neighbor relative to main or null the neighbor pos is not a neighbor
     */
    @Nullable
    public static EnumFacing getFacingToNeighbor(@NotNull BlockPos main, @NotNull BlockPos neighbor) {
        return GTUtilityMath.getFacingToNeighbor(main, neighbor);
    }

    /**
     * @return a list of itemstack linked with given item handler
     *         modifications in list will reflect on item handler and wise-versa
     */
    public static List<ItemStack> itemHandlerToList(IItemHandlerModifiable inputs) {
        return GTStackUtils.itemHandlerToList(inputs);
    }

    /**
     * @return a list of fluidstack linked with given fluid handler
     *         modifications in list will reflect on fluid handler and wise-versa
     */
    public static List<FluidStack> fluidHandlerToList(IMultipleTankHandler fluidInputs) {
        return GTStackUtils.fluidHandlerToList(fluidInputs);
    }

    public static @NotNull NBTTagCompound getOrCreateNbtCompound(@NotNull ItemStack stack) {
        return GTStackUtils.getOrCreateNbtCompound(stack);
    }

    public static @NotNull List<@NotNull ItemStack> copyStackList(@NotNull List<@NotNull ItemStack> itemStacks) {
        return GTStackUtils.copyStackList(itemStacks);
    }

    public static @NotNull List<@NotNull FluidStack> copyFluidList(@NotNull List<@NotNull FluidStack> fluidStacks) {
        return GTStackUtils.copyFluidList(fluidStacks);
    }

    /**
     * Copies the ItemStack.
     *
     * @param stack item stack for copying
     * @return a copy of ItemStack, or {@link ItemStack#EMPTY} if the stack is empty
     */
    public static @NotNull ItemStack copy(@NotNull ItemStack stack) {
        return GTStackUtils.copy(stack);
    }

    /**
     * Copies the ItemStack with new stack size.
     *
     * @param stack item stack for copying
     * @return a copy of ItemStack, or {@link ItemStack#EMPTY} if the stack is empty
     */
    @NotNull
    public static ItemStack copy(int newCount, @NotNull ItemStack stack) {
        return GTStackUtils.copy(newCount, stack);
    }

    /**
     * Copies first non-empty ItemStack from stacks.
     *
     * @param stacks list of candidates for copying
     * @return a copy of ItemStack, or {@link ItemStack#EMPTY} if all the candidates are empty
     * @throws IllegalArgumentException if {@code stacks} is empty
     */
    @NotNull
    public static ItemStack copyFirst(@NotNull ItemStack... stacks) {
        return GTStackUtils.copyFirst(stacks);
    }

    /**
     * Copies first non-empty ItemStack from stacks, with new stack size.
     *
     * @param stacks list of candidates for copying
     * @return a copy of ItemStack, or {@link ItemStack#EMPTY} if all the candidates are empty
     * @throws IllegalArgumentException if {@code stacks} is empty
     */
    @NotNull
    public static ItemStack copyFirst(int newCount, @NotNull ItemStack... stacks) {
        return GTStackUtils.copyFirst(newCount, stacks);
    }

    public static int getExplosionPower(long voltage) {
        return GTUtilityMath.getExplosionPower(voltage);
    }

    public static int getRedstonePower(World world, BlockPos blockPos, EnumFacing side) {
        BlockPos offsetPos = blockPos.offset(side);
        // World#getStrongPower probes all six neighbours of offsetPos, so this reads up to two blocks away.
        // Never force-load a chunk for that: doing it from TileEntity#onLoad re-enters chunk loading and
        // throws ConcurrentModificationException in World#addTileEntities.
        if (!world.isAreaLoaded(offsetPos, 1, true)) {
            return 0;
        }
        int worldPower = world.getRedstonePower(offsetPos, side);
        if (worldPower < 15) {
            IBlockState offsetState = world.getBlockState(offsetPos);
            if (offsetState.getBlock() instanceof BlockRedstoneWire) {
                int wirePower = offsetState.getValue(BlockRedstoneWire.POWER);
                return Math.max(worldPower, wirePower);
            }
        }
        return worldPower;
    }

    public static boolean arePosEqual(BlockPos pos1, BlockPos pos2) {
        return GTUtilityMath.arePosEqual(pos1, pos2);
    }

    public static boolean isCoverBehaviorItem(ItemStack itemStack, @Nullable BooleanSupplier hasCoverSupplier,
                                              @Nullable Predicate<CoverDefinition> canPlaceCover) {
        Item item = itemStack.getItem();
        if (item instanceof MetaItem) {
            MetaItem<?> metaItem = (MetaItem<?>) itemStack.getItem();
            MetaItem<?>.MetaValueItem valueItem = metaItem.getItem(itemStack);
            if (valueItem != null) {
                for (IItemBehaviour behaviour : valueItem.getBehaviours()) {
                    if (behaviour instanceof CoverItemBehavior coverItemBehavior) {
                        return canPlaceCover == null || canPlaceCover.test(coverItemBehavior.getDefinition());
                    }
                }
            }
        } else if (item.getToolClasses(itemStack).contains(ToolClasses.CROWBAR)) {
            return hasCoverSupplier == null || hasCoverSupplier.getAsBoolean();
        } else if (item.getToolClasses(itemStack).contains(ToolClasses.SOFT_MALLET)) {
            return hasCoverSupplier == null || hasCoverSupplier.getAsBoolean();
        }
        return false;
    }

    /**
     * Default function for tank sizes, takes a tier input and returns the corresponding size
     */
    public static final Function<Integer, Integer> defaultTankSizeFunction = GTUtilityMath::defaultTankSize;

    /**
     * Alternative function for tank sizes, takes a tier input and returns the corresponding size
     * <p>
     * This function scales the same as the default function except it stops scaling past HV
     */
    public static final Function<Integer, Integer> hvCappedTankSizeFunction = GTUtilityMath::hvCappedTankSize;

    /**
     * Alternative function for tank sizes, takes a tier input and returns the corresponding size
     * <p>
     * This function is meant for use with machines that need very large tanks, it stops scaling past HV
     */
    public static final Function<Integer, Integer> largeTankSizeFunction = GTUtilityMath::largeTankSize;

    /**
     * Alternative function for tank sizes, takes a tier input and returns the corresponding size
     * <p>
     * This function is meant for use with generators
     */
    public static final Function<Integer, Integer> steamGeneratorTankSizeFunction = GTUtilityMath::steamGeneratorTankSize;

    public static final Function<Integer, Integer> genericGeneratorTankSizeFunction = GTUtilityMath::genericGeneratorTankSize;
    /**
     * 通用发电机效率函数，根据发电机等级返回对应的效率值
     * 发电效率表：
     * 0级：100%
     * 1级：95%
     * 2级：90%
     * 3级：85%
     * 4级：80%
     * 5级：60%
     * 其他级别：100%
     *
     * @param tier 发电机等级
     * @return 对应的效率值（0.0-1.0之间）
     */
    public static final Function<Integer, Double> genericGeneratorEfficiencyFunction = GTUtilityMath::genericGeneratorEfficiency;

    /**
     * 带偏移量的通用发电机效率函数工厂方法
     * 创建一个效率函数，该函数会将输入的等级减去指定偏移量后再计算效率
     * 例如：offset=5时，输入tier=5会对应效率表中的0级（100%效率）
     *
     * @param offset 偏移量，用于调整输入等级与效率表的对应关系
     * @return 返回一个新的效率计算函数
     */
    //Function<Integer, Double> efficiencyFromTier5 = genericGeneratorEfficiencyFunctionWithOffset(5);
    public static Function<Integer, Double> genericGeneratorEfficiencyFunctionWithOffset(int offset) {
        return tier -> GTUtilityMath.genericGeneratorEfficiencyWithOffset(tier, offset);
    }

    public static ItemStack toItem(IBlockState state) {
        return toItem(state, 1);
    }

    public static ItemStack toItem(IBlockState state, int amount) {
        return new ItemStack(state.getBlock(), amount, state.getBlock().getMetaFromState(state));
    }

    public static boolean isOre(ItemStack item) {
        OrePrefix orePrefix = OreDictUnifier.getPrefix(item);
        return orePrefix != null && orePrefix.name().startsWith("ore");
    }

    /**
     * Checks whether a machine is not a multiblock and has a recipemap not present in a blacklist
     *
     * @param machineStack the ItemStack containing the machine to check the validity of
     * @return whether the machine is valid or not
     */
    public static boolean isMachineValidForMachineHatch(ItemStack machineStack, String[] recipeMapBlacklist) {
        if (machineStack == null || machineStack.isEmpty()) {
            return false;
        }

        MetaTileEntity machine = getMetaTileEntity(machineStack);
        if (machine instanceof WorkableTieredMetaTileEntity && !(machine instanceof SimpleGeneratorMetaTileEntity)) {
            RecipeMap<?> recipeMap = machine.getRecipeMap();
            return recipeMap != null && !ArrayUtils.contains(recipeMapBlacklist, recipeMap.getUnlocalizedName());
        }

        return false;
    }

    /**
     * Does almost the same thing as .to(LOWER_UNDERSCORE, string), but it also inserts underscores between words and
     * numbers.
     *
     * @param string Any string with ASCII characters.
     * @return A string that is all lowercase, with underscores inserted before word/number boundaries:
     *         "maragingSteel300" -> "maraging_steel_300"
     */
    public static String toLowerCaseUnderscore(String string) {
        return GTUtilityMath.toLowerCaseUnderscore(string);
    }

    /**
     * Does almost the same thing as LOWER_UNDERSCORE.to(UPPER_CAMEL, string), but it also removes underscores before
     * numbers.
     *
     * @param string Any string with ASCII characters.
     * @return A string that is all lowercase, with underscores inserted before word/number boundaries:
     *         "maraging_steel_300" -> "maragingSteel300"
     */
    public static String lowerUnderscoreToUpperCamel(String string) {
        return GTUtilityMath.lowerUnderscoreToUpperCamel(string);
    }

    /**
     * Get the {@link MetaTileEntity} at the position in the given world.
     *
     * @param world the world to check
     * @param pos   the position of the mte
     * @return the mte if there is one at the position, otherwise null
     */
    public static @Nullable MetaTileEntity getMetaTileEntity(@Nullable IBlockAccess world, @Nullable BlockPos pos) {
        if (world == null || pos == null) return null;
        TileEntity te = world.getTileEntity(pos);
        return te instanceof IGregTechTileEntity gtte ? gtte.getMetaTileEntity() : null;
    }

    public static MetaTileEntity getMetaTileEntity(ItemStack stack) {
        if (!(stack.getItem() instanceof MachineItemBlock)) return null;
        MTERegistry registry = GregTechAPI.mteManager.getRegistry(
                Objects.requireNonNull(stack.getItem().getRegistryName()).getNamespace());
        return registry.getObjectById(stack.getItemDamage());
    }

    /**
     * @param world    the world containing the block
     * @param blockPos the position of the block to check
     * @return if the block can see the sun clearly
     */
    public static boolean canSeeSunClearly(@NotNull World world, @NotNull BlockPos blockPos) {
        BlockPos up = blockPos.up();
        if (!world.canSeeSky(up)) {
            return false;
        }
        Biome biome = world.getBiome(up);
        if (world.isRaining() && (biome.canRain() || biome.getEnableSnow())) {
            return false;
        }
        Set<BiomeDictionary.Type> biomeTypes = BiomeDictionary.getTypes(biome);
        if (biomeTypes.contains(BiomeDictionary.Type.END)) {
            return false;
        }
        return world.isDaytime();
    }

    public static @NotNull MapColor getMapColor(int rgb) {
        MapColor color = MapColor.BLACK;
        int originalR = (rgb >> 16) & 0xFF;
        int originalG = (rgb >> 8) & 0xFF;
        int originalB = rgb & 0xFF;
        int distance = Integer.MAX_VALUE;

        for (MapColor mapColor : MapColor.COLORS) {
            // why is there a null in here mojang!?
            if (mapColor == null) continue;

            int colorValue = mapColor.colorValue;
            if (colorValue == 0) continue;

            int colorR = (colorValue >> 16) & 0xFF;
            int colorG = (colorValue >> 8) & 0xFF;
            int colorB = colorValue & 0xFF;

            int distR = originalR - colorR;
            int distG = originalG - colorG;
            int distB = originalB - colorB;
            int dist = distR * distR + distG * distG + distB * distB;

            if (dist < distance) {
                distance = dist;
                color = mapColor;
            }
        }
        return color;
    }

    /**
     * @param blockState the blockstate to check
     * @return if the block is a snow layer or snow block
     */
    public static boolean isBlockSnow(@NotNull IBlockState blockState) {
        return blockState.getBlock() == Blocks.SNOW_LAYER || blockState.getBlock() == Blocks.SNOW;
    }

    /**
     * Attempt to break a (single) snow layer at the given BlockPos.
     * Will also turn snow blocks into snow layers at height 7.
     *
     * @return true if the passed IBlockState was valid snow block
     */
    public static boolean tryBreakSnow(@NotNull World world, @NotNull BlockPos pos, @NotNull IBlockState state,
                                       boolean playSound) {
        boolean success = false;
        if (state.getBlock() == Blocks.SNOW) {
            world.setBlockState(pos, Blocks.SNOW_LAYER.getDefaultState().withProperty(BlockSnow.LAYERS, 7));
            success = true;
        } else if (state.getBlock() == Blocks.SNOW_LAYER) {
            int layers = state.getValue(BlockSnow.LAYERS);
            if (layers == 1) {
                world.destroyBlock(pos, false);
            } else {
                world.setBlockState(pos,
                        Blocks.SNOW_LAYER.getDefaultState().withProperty(BlockSnow.LAYERS, layers - 1));
            }
            success = true;
        }

        if (success && playSound) {
            world.playSound(null, pos.getX(), pos.getY(), pos.getZ(), SoundEvents.BLOCK_LAVA_EXTINGUISH,
                    SoundCategory.BLOCKS, 1.0f, 1.0f);
        }

        return success;
    }

    /**
     * Returns all known sub-variant of an {@code item}. The sub-variants
     * are set of ItemStacks returned from
     * {@link Item#getSubItems(CreativeTabs, NonNullList)}.
     * <p>
     * Due to how the aforementioned method works, it may not generate all
     * existing variants, especially item variants hidden from creative tab.
     *
     * @param item item
     * @return all the sub-items of an item
     */
    @NotNull
    public static Set<ItemStack> getAllSubItems(@NotNull Item item) {
        NonNullList<ItemStack> subItems = NonNullList.create();
        for (CreativeTabs tab : item.getCreativeTabs()) {
            if (tab == null || tab == CreativeTabs.SEARCH) continue;
            item.getSubItems(tab, subItems);
        }
        return new ObjectOpenCustomHashSet<>(subItems, ItemStackHashStrategy.comparingItemDamageCount());
    }

    /**
     * Get fluidstack from a container.
     *
     * @param ingredient the fluidstack or fluid container item
     * @return the fluidstack in container
     */
    @Nullable
    public static FluidStack getFluidFromContainer(Object ingredient) {
        if (ingredient instanceof FluidStack) {
            return (FluidStack) ingredient;
        } else if (ingredient instanceof ItemStack) {
            ItemStack itemStack = (ItemStack) ingredient;
            IFluidHandlerItem fluidHandler = itemStack
                    .getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null);
            if (fluidHandler != null)
                return fluidHandler.drain(Integer.MAX_VALUE, false);
        }
        return null;
    }

    /**
     * Create a new {@link ResourceLocation} with {@link GTValues#MODID} as the namespace and a specified path
     *
     * @param path the path in the location
     * @return the new location
     */
    @NotNull
    public static ResourceLocation gregtechId(@NotNull String path) {
        return new ResourceLocation(GTValues.MODID, path);
    }

    @Contract("null -> null")
    public static TextComponentTranslation getFluidTranslation(@Nullable FluidStack stack) {
        if (stack == null) return null;
        if (stack.getFluid() instanceof GTFluid.GTMaterialFluid materialFluid) {
            return materialFluid.toTextComponentTranslation();
        }

        return new TextComponentTranslation(stack.getUnlocalizedName());
    }

    @Contract("null -> null")
    public static TextComponentTranslation getFluidTranslation(@Nullable Fluid fluid) {
        if (fluid == null) return null;
        if (fluid instanceof GTFluid.GTMaterialFluid materialFluid) {
            return materialFluid.toTextComponentTranslation();
        }
        return new TextComponentTranslation(fluid.getUnlocalizedName());
    }

    public static @NotNull Pair<DoubleSupplier, DoubleSupplier> createPairedSupplier(int ticksPerCycle, int width,
                                                                                     double splitPoint) {
        AtomicDouble tracker = new AtomicDouble(0.0);
        DoubleSupplier supplier1 = new ProgressWidget.TimedProgressSupplier(ticksPerCycle, width, false) {

            @Override
            public double getAsDouble() {
                double val = super.getAsDouble();
                tracker.set(val);
                return val >= splitPoint ? 1.0 : (1.0 / splitPoint) * val;
            }
        };
        DoubleSupplier supplier2 = () -> tracker.get() >= splitPoint ?
                (1.0 / (1 - splitPoint)) * (tracker.get() - splitPoint) : 0;
        return Pair.of(supplier1, supplier2);
    }

    /**
     * Safely multiply two Integers without overflow or underflow, returning {@link Integer#MAX_VALUE} or
     * {@link Integer#MIN_VALUE} if it would have.
     *
     * @param num The Long value to cast to an Int.
     */
    public static int safeCastLongToInt(long num) {
        return GTUtilityMath.safeCastLongToInt(num);
    }

    /**
     * Safely multiply two Ints without overflow or underflow.
     */
    public static int multiplySaturated(int a, int b) {
        return GTUtilityMath.multiplySaturated(a, b);
    }

    /**
     * Safely multiply two Longs without overflow or underflow, returning {@link Long#MAX_VALUE} or
     * {@link Long#MIN_VALUE} if it would have.
     */
    public static long multiplySaturated(long a, long b) {
        return GTUtilityMath.multiplySaturated(a, b);
    }

    /**
     * Scales a proposed recipe voltage according to a provided Material working tier.
     *
     * @param voltage     The suggested base voltage for the recipe.
     * @param workingTier The voltage tier ({@link GTValues#V}) to conform this recipe to.
     *
     * @return The new recipe voltage.
     */
    public static long scaleVoltage(long voltage, int workingTier) {
        return GTUtilityMath.scaleVoltage(voltage, workingTier);
    }

    public static void collapseFluidTankContents(FluidTankList fluidInventory) {
        GTStackUtils.collapseFluidTankContents(fluidInventory);
    }

    /**
     * @param map the map to get from
     * @param key the key to retrieve with
     * @return value corresponding to the given key or its wildcard counterpart
     */
    public static <T> @Nullable T getOrWildcardMeta(@NotNull Map<ItemAndMetadata, T> map,
                                                    @NotNull ItemAndMetadata key) {
        return GTStackUtils.getOrWildcardMeta(map, key);
    }

    /**
     * Attempts to collapse a {@link List} of {@link ItemStack}s by combining similar stacks downwards (towards index
     * 0). <br>
     * WARNING: Mutates original item stacks and list, you might want to make a new list with copies!
     *
     * @param stacks       the list to collapse
     * @param maxStackSize the max stack size of the to-be combined stack
     * @param removeEmpty  if true, will remove entries from the list if they're empty after collapsing
     */
    public static void collapseItemList(@NotNull List<ItemStack> stacks,
                                        @Range(from = 1, to = Integer.MAX_VALUE) int maxStackSize,
                                        boolean removeEmpty) {
        GTStackUtils.collapseItemList(stacks, maxStackSize, removeEmpty);
    }

    /**
     * The same as {@link #collapseItemList(List, int, boolean)} but has a stack size limit of {@link Integer#MAX_VALUE}
     * and removes empty stacks. <br>
     * WARNING: Mutates original item stacks, you might want to make a new list with copies!
     */
    public static void collapseItemList(List<ItemStack> stacks) {
        GTStackUtils.collapseItemList(stacks);
    }

    /**
     * Attempts to collapse a {@link List} of {@link FluidStack}s by combining similar stacks downwards (towards index
     * 0). <br>
     * WARNING: Mutates original fluid stacks and list, you might want to make a new list with copies!
     *
     * @param stacks       the list to collapse
     * @param maxStackSize the max stack size of the to-be combined stack
     * @param removeEmpty  if true, will remove entries from the list if they're empty after collapsing
     */
    public static void collapseFluidList(@NotNull List<FluidStack> stacks,
                                         @Range(from = 1, to = Integer.MAX_VALUE) int maxStackSize,
                                         boolean removeEmpty) {
        GTStackUtils.collapseFluidList(stacks, maxStackSize, removeEmpty);
    }

    /**
     * The same as {@link #collapseFluidList(List, int, boolean)} but has a stack size limit of
     * {@link Integer#MAX_VALUE} and removes empty stacks. <br>
     * WARNING: Mutates original fluid stacks, you might want to make a new list with copies!
     */
    public static void collapseFluidList(List<FluidStack> stacks) {
        GTStackUtils.collapseFluidList(stacks);
    }

    public static boolean areFluidStacksEqual(@Nullable FluidStack a, @Nullable FluidStack b) {
        return GTStackUtils.areFluidStacksEqual(a, b);
    }

    /**
     * Copies the FluidStack with new stack size.
     *
     * @param stack item stack for copying
     * @return a copy of FluidStack, or {@code null} if the stack is empty
     */
    @Nullable
    public static FluidStack copy(int newCount, @Nullable FluidStack stack) {
        return GTStackUtils.copy(newCount, stack);
    }

    /**
     * Copies the FluidStack.
     *
     * @param stack fluid stack for copying
     * @return a copy of FluidStack, or {@code null} if the stack is empty
     */
    @Nullable
    public static FluidStack copy(@Nullable FluidStack stack) {
        return GTStackUtils.copy(stack);
    }
    /**
     * @param stack fluid stack to check if empty
     * @return true if the stack is null or amount is <= 0
     */
    public static boolean isEmpty(FluidStack stack) {
        return GTStackUtils.isEmpty(stack);
    }

    public static ItemStack getItemStack(String itemstr) {
        return getItemStack(itemstr, 0);
    }

    public static ItemStack getItemStack(String itemstr, long num) {
        ItemStack item = getItemStack(itemstr, 0);
        if (item.isEmpty()) {
            return ItemStack.EMPTY;
        }
        item.setCount(safeCastLongToInt(num));
        return item;
    }

    public static ItemStack getItemStack(String itemstr, int meta) {
        if (itemstr == null) {
            return ItemStack.EMPTY;
        }
        if (itemstr.startsWith("<") && itemstr.endsWith(">"))
            itemstr = itemstr.substring(1, itemstr.length() - 1);
        String[] str = itemstr.split(":");
        if (str.length < 2) {
            return ItemStack.EMPTY;
        }
        Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(str[0], str[1]));
        if (item != null) {
            if (str.length == 3)
                return new ItemStack(item, 1, Integer.parseInt(str[2]));
            return new ItemStack(item, 1, meta);
        } else {
            return ItemStack.EMPTY;
        }
    }

    public static void collapseInventorySlotContents(IItemHandlerModifiable inventory) {
        GTStackUtils.collapseInventorySlotContents(inventory);
    }

    public static boolean hasMatchingItem(ItemStack targetItem, IItemHandlerModifiable importItems) {
        return GTStackUtils.hasMatchingItem(targetItem, importItems);
    }

    public static boolean hasMatchingFluid(FluidStack targetFluid, FluidTankList fluidTankList) {
        return GTStackUtils.hasMatchingFluid(targetFluid, fluidTankList);
    }

    /**
     * Calculate the durability percentage based on how much damage something has taken
     *
     * @param damageTaken   how many points of durability damage the item has
     * @param maxDurability the maximum durability the item can have
     * @return 0 = full durability, 1 = zero durability
     */
    public static double calculateDurabilityFromDamageTaken(int damageTaken, int maxDurability) {
        return GTUtilityMath.calculateDurabilityFromDamageTaken(damageTaken, maxDurability);
    }

    /**
     * Calculate the durability percentage based on how much durability out of the maximum is remaining
     *
     * @param remainingDurability how much durability out of the maximum the item has left
     * @param maxDurability       the maximum durability the item can have
     * @return 0 = full durability, 1 = zero durability
     */
    public static double calculateDurabilityFromRemaining(int remainingDurability, int maxDurability) {
        return GTUtilityMath.calculateDurabilityFromRemaining(remainingDurability, maxDurability);
    }

    public static int getIncrementValue(MouseData data) {
        return GTUtilityMath.computeButtonIncrement(data.shift, data.ctrl, data.alt);
    }

    public static IKey createAdjustOverlay(boolean increment) {
        final StringBuilder builder = new StringBuilder();
        builder.append(increment ? '+' : '-');
        builder.append(getIncrementValue(MouseData.create(-1)));

        float scale = GTUtilityMath.computeAdjustOverlayScale(builder.length());
        return IKey.str(builder.toString())
                .color(Color.WHITE.main)
                .scale(scale);
    }

    public static void spawnDropsAtPlayer(List<ItemStack> drops, EntityPlayer player, World world, Random random) {
        BlockPos spawnPos = player.getPosition().up(); // 玩家脚上方1格

        for (ItemStack drop : drops) {
            if (drop.isEmpty()) continue;

            // 分散生成避免卡顿
            double offsetX = (random.nextDouble() - 0.5) * 0.8;
            double offsetZ = (random.nextDouble() - 0.5) * 0.8;

            EntityItem entity = new EntityItem(
                    world,
                    spawnPos.getX() + 0.5 + offsetX,
                    spawnPos.getY() + 0.1, // 贴近地面
                    spawnPos.getZ() + 0.5 + offsetZ,
                    drop.copy()
            );

            world.spawnEntity(entity);
        }
    }

    public static <T> @NotNull List<T> unmodifiableOrEmpty(@Nullable List<T> sourceList) {
        return GTStackUtils.unmodifiableOrEmpty(sourceList);
    }

    public static boolean isToday(@NotNull MonthDay monthDay, @Nullable ZoneId tz) {
        MonthDay now = tz == null ? MonthDay.now() : MonthDay.now(tz);
        return now.equals(monthDay);
    }

    public static boolean isToday(@NotNull MonthDay monthDay) {
        return isToday(monthDay, null);
    }

    public static boolean rectanglesCollide(@NotNull Rectangle2D a, @NotNull Rectangle2D b) {
        return GTUtilityMath.rectanglesCollide(a, b);
    }

    /**
     * Get a value multiplier based on what modifier keys the player is holding down. <br/>
     * Returns {@code 1} if no modifiers are pressed, otherwise: <br/>
     * - {@code shift}: x4 <br/>
     * - {@code ctrl}: x16 <br/>
     * - {@code alt}: x64 <br/>
     * Holding down multiple modifiers multiplies their effects, so if the player is holding down {@code shift},
     * {@code ctrl}, and {@code alt} all at the same time, this method will return {@code 4096}.
     */
    @SideOnly(Side.CLIENT)
    public static int getButtonIncrementValue() {
        return GTUtilityMath.computeButtonIncrement(
                Interactable.hasShiftDown(),
                Interactable.hasControlDown(),
                Interactable.hasAltDown());
    }

    public static String replace(String str, int index, char replace) {
        return GTUtilityMath.replace(str, index, replace);
    }
}
