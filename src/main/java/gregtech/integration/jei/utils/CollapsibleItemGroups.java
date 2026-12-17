package gregtech.integration.jei.utils;

import gregtech.api.GTValues;
import gregtech.api.GregTechAPI;
import gregtech.api.items.materialitem.MetaPrefixItem;
import gregtech.api.items.metaitem.MetaItem;
import gregtech.api.items.metaitem.MetaItem.MetaValueItem;
import gregtech.api.items.toolitem.IGTTool;
import gregtech.api.items.toolitem.ItemGTToolbelt;
import gregtech.api.metatileentity.ITieredMetaTileEntity;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.registry.MTERegistry;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.common.ConfigHolder;
import gregtech.common.blocks.BlockCompressed;
import gregtech.common.blocks.BlockFrame;
import gregtech.common.blocks.BlockLamp;
import gregtech.common.blocks.BlockLeanOre;
import gregtech.common.blocks.BlockOre;
import gregtech.common.blocks.BlockSheet;
import gregtech.common.blocks.MetaBlocks;
import gregtech.common.blocks.StoneVariantBlock;
import gregtech.common.items.MetaItems;
import gregtech.common.items.ToolItems;
import gregtech.common.pipelike.cable.BlockCable;
import gregtech.common.pipelike.fluidpipe.BlockFluidPipe;
import gregtech.common.pipelike.heat.BlockHeatConductor;
import gregtech.common.pipelike.itempipe.BlockItemPipe;

import net.minecraft.block.Block;
import net.minecraft.client.resources.I18n;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import mezz.jei.api.ICollapsibleGroupRegistry;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * Builds JEI collapsible groups for GregTech's variant-heavy items so that
 * dusts, plates, cables, pipes, ores, etc. each fold into a single entry
 * in the JEI item list.
 */
@ApiStatus.Internal
public final class CollapsibleItemGroups {

    private static final String GROUP_LANG_PREFIX = "gregtech.jei.group.";
    private static final Pattern FORMAT_CODE = Pattern.compile("\u00a7.");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final Pattern TRAILING_PAREN_VOLTAGE = Pattern.compile(
            "\\s*[(\uff08]\\s*(?:ULV|LV|MV|HV|EV|IV|LuV|ZPM|UV|UHV|UEV|UIV|UXV|OpV|MAX)\\s*[)\uff09]\\s*$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern TRAILING_MARK_OR_ROMAN = Pattern.compile(
            "(?:\\s*[- ]?\\s*(?:Mk\\.?|Mark)\\s*[- ]?(?:[IVX]+|[\u2160-\u216F]|\\d+)|\\s+(?:[IVX]+|[\u2160-\u216F]))$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern LEADING_FULL_VOLTAGE_EN = Pattern.compile(
            "^(?:Ultra Low|Low|Medium|High|Extreme|Insane|Ludicrous|ZPM|Ultimate|Highly Ultimate|" +
                    "Extremely Ultimate|Insanely Ultimate|Mega Ultimate|Extended Mega Ultimate|Maximum) Voltage\\s+",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern LEADING_SHORT_VOLTAGE = Pattern.compile(
            "^(?:ULV|LV|MV|HV|EV|IV|LuV|ZPM|UV|UHV|UEV|UIV|UXV|OpV|MAX)(?:\\s+|(?=[\\u4E00-\\u9FFF]))",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern EMBEDDED_CJK_VOLTAGE = Pattern.compile(
            "(?<=[\\u4E00-\\u9FFF])(?:ULV|LV|MV|HV|EV|IV|LuV|ZPM|UV|UHV|UEV|UIV|UXV|OpV|MAX)(?=[\\u4E00-\\u9FFF])");
    private static final Pattern LEADING_TIER_EN = Pattern.compile(
            "^(?:Primitive|Basic|Advanced|Turbo|Elite|Ultimate|Epic|Legendary|High-Tech|Easy|Simple)\\s+",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern LEADING_TIER_ZH = Pattern.compile(
            "^(?:基础|进阶|高级|涡轮|精英|终极|顶级|史诗|传奇|原始|初级|简易|超低压|低压|中压|高压|超高压|剧差压|极限压|零点压|终极压|极终压|超终压|剧终压|超级终压|超限压|最大压)\\s*");

    enum GroupCategory {
        ORE_PREFIX(0x334A6B8A, 0xCC6E9BC5),
        CABLES_AND_PIPES(0x338A6238, 0xCCC9935B),
        ORES_AND_BLOCKS(0x335D7349, 0xCC8FB072),
        TOOLS(0x336B5288, 0xCCA17EC7),
        MACHINES(0x333A7A7A, 0xCC5AB2B2),
        MOLDS_LENSES_CELLS(0x33884D63, 0xCCC77594);

        final int backgroundColor;
        final int borderColor;

        GroupCategory(int backgroundColor, int borderColor) {
            this.backgroundColor = backgroundColor;
            this.borderColor = borderColor;
        }
    }

    private CollapsibleItemGroups() {}

    /** Registers all GTCEu collapsible groups when enabled in config. */
    public static void registerGroups(ICollapsibleGroupRegistry registry) {
        if (!ConfigHolder.client.collapseGTItems) return;

        buildPrefixGroups(registry);
        buildCableGroup(registry);
        buildHeatConductorGroup(registry);
        buildItemPipeGroup(registry);
        buildFluidPipeGroup(registry);
        buildOreGroup(registry);
        buildStoneVariantGroup(registry);
        buildWarningSignGroup(registry);
        buildMetalSheetGroup(registry);
        buildPanellingGroup(registry);
        buildFrameGroup(registry);
        buildLampGroup(registry);
        buildStorageBlockGroup(registry);
        buildFluidCellGroup(registry);
        buildMoldGroup(registry);
        buildExtruderShapeGroup(registry);
        buildGlassLensGroup(registry);
        buildChemicalDyesGroup(registry);
        buildCastingMoldGroup(registry);
        buildDisposableToolGroup(registry);
        buildWirelessCoverGroup(registry);
        buildFluidBucketGroup(registry);
        buildMachineTierGroups(registry);
        buildToolGroups(registry);
    }

    /** One group per {@link OrePrefix} (dusts, plates, ingots, etc.). */
    private static void buildPrefixGroups(ICollapsibleGroupRegistry registry) {
        Map<OrePrefix, List<ItemStack>> buckets = new Object2ObjectOpenHashMap<>();
        for (MetaItem<?> metaItem : MetaItems.ITEMS) {
            if (!(metaItem instanceof MetaPrefixItem prefixItem)) continue;
            OrePrefix prefix = prefixItem.getOrePrefix();
            for (MetaValueItem valueItem : metaItem.getAllItems()) {
                //noinspection ConstantValue
                if (valueItem == null) continue;
                buckets.computeIfAbsent(prefix, k -> new ArrayList<>()).add(valueItem.getStackForm());
            }
        }
        boolean client = FMLCommonHandler.instance().getSide().isClient();
        for (Map.Entry<OrePrefix, List<ItemStack>> entry : buckets.entrySet()) {
            String prefixName = entry.getKey().name();
            String displayName = client
                    ? resolvePrefixNameClient(prefixName)
                    : GROUP_LANG_PREFIX + "oreprefix." + prefixName;
            addGroupResolved(registry, "oreprefix." + prefixName, displayName, GroupCategory.ORE_PREFIX,
                    entry.getValue());
        }
    }

    /** All GT cables and wires (every insulation × material). */
    private static void buildCableGroup(ICollapsibleGroupRegistry registry) {
        List<ItemStack> stacks = new ArrayList<>();
        for (BlockCable[] blocks : MetaBlocks.CABLES.values()) {
            for (BlockCable block : blocks) {
                addSubBlocks(stacks, block);
            }
        }
        addGroup(registry, "cables", GroupCategory.CABLES_AND_PIPES, stacks);
    }

    /** All GT item pipes (every type × material). */
    private static void buildItemPipeGroup(ICollapsibleGroupRegistry registry) {
        List<ItemStack> stacks = new ArrayList<>();
        for (BlockItemPipe[] blocks : MetaBlocks.ITEM_PIPES.values()) {
            for (BlockItemPipe block : blocks) {
                addSubBlocks(stacks, block);
            }
        }
        addGroup(registry, "item_pipes", GroupCategory.CABLES_AND_PIPES, stacks);
    }

    /** All GT fluid pipes (every type × material). */
    private static void buildFluidPipeGroup(ICollapsibleGroupRegistry registry) {
        List<ItemStack> stacks = new ArrayList<>();
        for (BlockFluidPipe[] blocks : MetaBlocks.FLUID_PIPES.values()) {
            for (BlockFluidPipe block : blocks) {
                addSubBlocks(stacks, block);
            }
        }
        addGroup(registry, "fluid_pipes", GroupCategory.CABLES_AND_PIPES, stacks);
    }

    /** All GT ores and lean ores (material × stone type). */
    private static void buildOreGroup(ICollapsibleGroupRegistry registry) {
        List<ItemStack> stacks = new ArrayList<>();
        for (BlockOre block : MetaBlocks.ORES) {
            addSubBlocks(stacks, block);
        }
        for (BlockLeanOre block : MetaBlocks.LEAN_ORES) {
            addSubBlocks(stacks, block);
        }
        addGroup(registry, "ores", GroupCategory.ORES_AND_BLOCKS, stacks);
    }

    /** All GT frame boxes. */
    private static void buildFrameGroup(ICollapsibleGroupRegistry registry) {
        List<ItemStack> stacks = new ArrayList<>();
        for (BlockFrame block : MetaBlocks.FRAME_BLOCKS) {
            for (Material material : block.getVariantProperty().getAllowedValues()) {
                if (material == Materials.NULL) continue;
                stacks.add(block.getItem(material));
            }
        }
        addGroup(registry, "frames", GroupCategory.ORES_AND_BLOCKS, stacks);
    }

    /** All GT lamps, both normal and borderless. */
    private static void buildLampGroup(ICollapsibleGroupRegistry registry) {
        List<ItemStack> stacks = new ArrayList<>();
        for (BlockLamp block : MetaBlocks.LAMPS.values()) {
            addSubBlocks(stacks, block);
        }
        for (BlockLamp block : MetaBlocks.BORDERLESS_LAMPS.values()) {
            addSubBlocks(stacks, block);
        }
        addGroup(registry, "lamps", GroupCategory.ORES_AND_BLOCKS, stacks);
    }

    /** All GT compressed / material storage blocks. */
    private static void buildStorageBlockGroup(ICollapsibleGroupRegistry registry) {
        List<ItemStack> stacks = new ArrayList<>();
        for (BlockCompressed block : MetaBlocks.COMPRESSED_BLOCKS) {
            for (Material material : block.getVariantProperty().getAllowedValues()) {
                if (material == Materials.NULL) continue;
                stacks.add(block.getItem(material));
            }
        }
        addGroup(registry, "storage_blocks", GroupCategory.ORES_AND_BLOCKS, stacks);
    }

    /** Empty GT fluid cells. */
    private static void buildFluidCellGroup(ICollapsibleGroupRegistry registry) {
        addGroup(registry, "fluid_cells", GroupCategory.MOLDS_LENSES_CELLS, new MetaValueItem[] {
                MetaItems.FLUID_CELL,
                MetaItems.FLUID_CELL_UNIVERSAL,
                MetaItems.FLUID_CELL_LARGE_STEEL,
                MetaItems.FLUID_CELL_LARGE_ALUMINIUM,
                MetaItems.FLUID_CELL_LARGE_STAINLESS_STEEL,
                MetaItems.FLUID_CELL_LARGE_TITANIUM,
                MetaItems.FLUID_CELL_LARGE_TUNGSTEN_STEEL,
                MetaItems.FLUID_CELL_GLASS_VIAL,
        });
    }

    /** GT fluid-solidifier molds. */
    private static void buildMoldGroup(ICollapsibleGroupRegistry registry) {
        addGroup(registry, "molds", GroupCategory.MOLDS_LENSES_CELLS, MetaItems.SHAPE_MOLDS);
    }

    /** GT extruder shapes. */
    private static void buildExtruderShapeGroup(ICollapsibleGroupRegistry registry) {
        addGroup(registry, "extruder_shapes", GroupCategory.MOLDS_LENSES_CELLS, MetaItems.SHAPE_EXTRUDERS);
    }

    /** GT glass lenses. */
    private static void buildGlassLensGroup(ICollapsibleGroupRegistry registry) {
        addGroup(registry, "glass_lens", GroupCategory.MOLDS_LENSES_CELLS,
                MetaItems.GLASS_LENSES.values().toArray(new MetaValueItem[0]));
    }

    /** GT chemical dyes. */
    private static void buildChemicalDyesGroup(ICollapsibleGroupRegistry registry) {
        addGroup(registry, "chemical_dyes", GroupCategory.MOLDS_LENSES_CELLS, MetaItems.DYE_ONLY_ITEMS);
    }

    /** All Forge universal buckets ({@code forge:bucketfilled}) — NBT distinguishes the fluid. */
    private static void buildFluidBucketGroup(ICollapsibleGroupRegistry registry) {
        Item bucket = Item.getByNameOrId("forge:bucketfilled");
        if (bucket == null) return;
        List<ItemStack> stacks = new ArrayList<>();
        NonNullList<ItemStack> sub = NonNullList.create();
        bucket.getSubItems(CreativeTabs.SEARCH, sub);
        stacks.addAll(sub);
        addGroup(registry, "fluid_buckets", GroupCategory.MOLDS_LENSES_CELLS, stacks);
    }

    /** All GT heat conductors (every type × material). */
    private static void buildHeatConductorGroup(ICollapsibleGroupRegistry registry) {
        List<ItemStack> stacks = new ArrayList<>();
        for (BlockHeatConductor[] blocks : MetaBlocks.HEAT_CONDUCTOR.values()) {
            for (BlockHeatConductor block : blocks) {
                addSubBlocks(stacks, block);
            }
        }
        addGroup(registry, "heat_conductors", GroupCategory.CABLES_AND_PIPES, stacks);
    }

    /** All GT stone variant blocks (smooth, cobble, bricks, etc. × stone type). */
    private static void buildStoneVariantGroup(ICollapsibleGroupRegistry registry) {
        List<ItemStack> stacks = new ArrayList<>();
        for (StoneVariantBlock block : MetaBlocks.STONE_BLOCKS.values()) {
            addSubBlocks(stacks, block);
        }
        addGroup(registry, "stone_variants", GroupCategory.ORES_AND_BLOCKS, stacks);
    }

    /** GT warning signs (normal + variant 1). */
    private static void buildWarningSignGroup(ICollapsibleGroupRegistry registry) {
        List<ItemStack> stacks = new ArrayList<>();
        addSubBlocks(stacks, MetaBlocks.WARNING_SIGN);
        addSubBlocks(stacks, MetaBlocks.WARNING_SIGN_1);
        addGroup(registry, "warning_signs", GroupCategory.ORES_AND_BLOCKS, stacks);
    }

    /** GT metal sheets (colored, large colored, and material-based sheets). */
    private static void buildMetalSheetGroup(ICollapsibleGroupRegistry registry) {
        List<ItemStack> stacks = new ArrayList<>();
        addSubBlocks(stacks, MetaBlocks.METAL_SHEET);
        addSubBlocks(stacks, MetaBlocks.LARGE_METAL_SHEET);
        for (BlockSheet block : MetaBlocks.SHEET_BLOCKS) {
            addSubBlocks(stacks, block);
        }
        addGroup(registry, "metal_sheets", GroupCategory.ORES_AND_BLOCKS, stacks);
    }

    /** GT panelling variants. */
    private static void buildPanellingGroup(ICollapsibleGroupRegistry registry) {
        List<ItemStack> stacks = new ArrayList<>();
        addSubBlocks(stacks, MetaBlocks.PANELLING);
        addGroup(registry, "panelling", GroupCategory.ORES_AND_BLOCKS, stacks);
    }

    /** One group per tiered machine family — uses {@link ITieredMetaTileEntity#getTierlessTooltipKey()}. */
    private static void buildMachineTierGroups(ICollapsibleGroupRegistry registry) {
        Map<String, List<MetaTileEntity>> buckets = new Object2ObjectOpenHashMap<>();
        for (MTERegistry mteRegistry : GregTechAPI.mteManager.getRegistries()) {
            for (ResourceLocation id : mteRegistry.getKeys()) {
                MetaTileEntity mte = mteRegistry.getObject(id);
                if (!(mte instanceof ITieredMetaTileEntity tiered)) continue;
                String key = machineGroupKey(tiered);
                buckets.computeIfAbsent(key, k -> new ArrayList<>()).add(mte);
            }
        }
        boolean client = FMLCommonHandler.instance().getSide().isClient();
        for (Map.Entry<String, List<MetaTileEntity>> entry : buckets.entrySet()) {
            List<MetaTileEntity> members = entry.getValue();
            if (members.size() < 2) continue;
            List<ItemStack> stacks = new ArrayList<>(members.size());
            List<String> memberNameKeys = new ArrayList<>(members.size());
            for (MetaTileEntity member : members) {
                stacks.add(member.getStackForm());
                memberNameKeys.add(member.getMetaFullName());
            }
            String groupKey = entry.getKey();
            String displayName = client
                    ? resolveMachineNameClient(groupKey, memberNameKeys)
                    : GROUP_LANG_PREFIX + "machine." + groupKey;
            addGroupResolved(registry, "machine." + groupKey, displayName, GroupCategory.MACHINES, stacks);
        }
    }

    /**
     * Group key for a tiered machine. {@link ITieredMetaTileEntity#getTierlessTooltipKey()} only strips a trailing
     * voltage segment, so ids like {@code huge_item_bus.import.lv.4} (voltage followed by a slot count) keep their
     * slot count and every tier variant ends up with a unique key, which prevents the family from grouping. Strip the
     * slot count first, then the voltage.
     */
    private static String machineGroupKey(ITieredMetaTileEntity tiered) {
        String key = tiered.getTierlessTooltipKey();
        int dot = key.lastIndexOf('.');
        if (dot <= 0) return key;
        if (!isAllDigits(key.substring(dot + 1))) return key;
        String withoutCount = key.substring(0, dot);
        int voltageDot = withoutCount.lastIndexOf('.');
        if (voltageDot <= 0) return key;
        if (!ITieredMetaTileEntity.isVoltageName(withoutCount.substring(voltageDot + 1))) return key;
        return withoutCount.substring(0, voltageDot);
    }

    private static boolean isAllDigits(String string) {
        if (string.isEmpty()) return false;
        for (int i = 0; i < string.length(); i++) {
            if (!Character.isDigit(string.charAt(i))) return false;
        }
        return true;
    }

    /** GT casting molds (empty, saw, hammer, wrench, etc.). */
    private static void buildCastingMoldGroup(ICollapsibleGroupRegistry registry) {
        addGroup(registry, "casting_molds", GroupCategory.MOLDS_LENSES_CELLS, new MetaValueItem[] {
                MetaItems.CASTING_MOLD_EMPTY, MetaItems.CASTING_MOLD_SAW,
                MetaItems.CASTING_MOLD_HARD_HAMMER, MetaItems.CASTING_MOLD_SOFT_MALLET,
                MetaItems.CASTING_MOLD_WRENCH, MetaItems.CASTING_MOLD_FILE,
                MetaItems.CASTING_MOLD_CROWBAR, MetaItems.CASTING_MOLD_SCREWDRIVER,
                MetaItems.CASTING_MOLD_MORTAR, MetaItems.CASTING_MOLD_WIRE_CUTTER,
                MetaItems.CASTING_MOLD_KNIFE, MetaItems.CASTING_MOLD_BUTCHERY_KNIFE,
                MetaItems.CASTING_MOLD_ROLLING_PIN,
        });
    }

    /** GT disposable tools (saw, hammer, wrench, etc.). */
    private static void buildDisposableToolGroup(ICollapsibleGroupRegistry registry) {
        addGroup(registry, "disposable_tools", GroupCategory.TOOLS, new MetaValueItem[] {
                MetaItems.DISPOSABLE_SAW, MetaItems.DISPOSABLE_HARD_HAMMER,
                MetaItems.DISPOSABLE_SOFT_MALLET, MetaItems.DISPOSABLE_WRENCH,
                MetaItems.DISPOSABLE_FILE, MetaItems.DISPOSABLE_CROWBAR,
                MetaItems.DISPOSABLE_SCREWDRIVER, MetaItems.DISPOSABLE_MORTAR,
                MetaItems.DISPOSABLE_WIRE_CUTTER, MetaItems.DISPOSABLE_KNIFE,
                MetaItems.DISPOSABLE_BUTCHERY_KNIFE, MetaItems.DISPOSABLE_ROLLING_PIN,
        });
    }

    /** GT wireless energy covers (all voltage tiers, input + output). */
    private static void buildWirelessCoverGroup(ICollapsibleGroupRegistry registry) {
        addGroup(registry, "wireless_covers", GroupCategory.MACHINES, new MetaValueItem[] {
                MetaItems.WIRELESS_ENERGY_COVER_INPUT_ULV, MetaItems.WIRELESS_ENERGY_COVER_INPUT_LV,
                MetaItems.WIRELESS_ENERGY_COVER_INPUT_MV, MetaItems.WIRELESS_ENERGY_COVER_INPUT_HV,
                MetaItems.WIRELESS_ENERGY_COVER_INPUT_EV, MetaItems.WIRELESS_ENERGY_COVER_INPUT_IV,
                MetaItems.WIRELESS_ENERGY_COVER_INPUT_LUV, MetaItems.WIRELESS_ENERGY_COVER_INPUT_ZPM,
                MetaItems.WIRELESS_ENERGY_COVER_INPUT_UV, MetaItems.WIRELESS_ENERGY_COVER_INPUT_UHV,
                MetaItems.WIRELESS_ENERGY_COVER_INPUT_UEV, MetaItems.WIRELESS_ENERGY_COVER_INPUT_UIV,
                MetaItems.WIRELESS_ENERGY_COVER_INPUT_UXV, MetaItems.WIRELESS_ENERGY_COVER_INPUT_OPV,
                MetaItems.WIRELESS_ENERGY_COVER_INPUT_MAX,
                MetaItems.WIRELESS_ENERGY_COVER_OUTPUT_ULV, MetaItems.WIRELESS_ENERGY_COVER_OUTPUT_LV,
                MetaItems.WIRELESS_ENERGY_COVER_OUTPUT_MV, MetaItems.WIRELESS_ENERGY_COVER_OUTPUT_HV,
                MetaItems.WIRELESS_ENERGY_COVER_OUTPUT_EV, MetaItems.WIRELESS_ENERGY_COVER_OUTPUT_IV,
                MetaItems.WIRELESS_ENERGY_COVER_OUTPUT_LUV, MetaItems.WIRELESS_ENERGY_COVER_OUTPUT_ZPM,
                MetaItems.WIRELESS_ENERGY_COVER_OUTPUT_UV, MetaItems.WIRELESS_ENERGY_COVER_OUTPUT_UHV,
                MetaItems.WIRELESS_ENERGY_COVER_OUTPUT_UEV, MetaItems.WIRELESS_ENERGY_COVER_OUTPUT_UIV,
                MetaItems.WIRELESS_ENERGY_COVER_OUTPUT_UXV, MetaItems.WIRELESS_ENERGY_COVER_OUTPUT_OPV,
                MetaItems.WIRELESS_ENERGY_COVER_OUTPUT_MAX,
        });
    }

    /** One group per GT tool family (wrench, hammer, screwdriver, etc.) — each material variant folded together. */
    private static void buildToolGroups(ICollapsibleGroupRegistry registry) {
        boolean client = FMLCommonHandler.instance().getSide().isClient();
        for (IGTTool tool : ToolItems.getAllTools()) {
            if (tool instanceof ItemGTToolbelt) continue;
            List<ItemStack> stacks = tool.getSubItemVariants();
            if (stacks.size() < 2) continue;
            String toolId = tool.getToolId();
            String displayName = client
                    ? resolveToolNameClient(toolId, tool.get().getTranslationKey())
                    : GROUP_LANG_PREFIX + "tool." + toolId;
            addGroupResolved(registry, "tool." + toolId, displayName, GroupCategory.TOOLS, stacks);
        }
    }

    @SideOnly(Side.CLIENT)
    private static String resolvePrefixNameClient(String prefixName) {
        return resolvePrefixDisplayName(prefixName, I18n::hasKey, I18n::format);
    }

    @SideOnly(Side.CLIENT)
    private static String resolveToolNameClient(String toolId, String translationKey) {
        return resolveToolDisplayName(toolId, translationKey, I18n::hasKey, I18n::format);
    }

    @SideOnly(Side.CLIENT)
    private static String resolveMachineNameClient(String groupKey, List<String> memberNameKeys) {
        return resolveMachineDisplayName(groupKey, memberNameKeys, I18n::hasKey, I18n::format);
    }

    @NotNull
    static String resolvePrefixDisplayName(@NotNull String prefixName,
                                           @NotNull Predicate<String> hasKey,
                                           @NotNull BiFunction<String, Object[], String> format) {
        String explicitKey = GROUP_LANG_PREFIX + "oreprefix." + prefixName;
        if (hasKey.test(explicitKey)) {
            return explicitKey;
        }
        String templateKey = "item.material.oreprefix." + prefixName;
        if (hasKey.test(templateKey)) {
            String derived = cleanTemplateName(format.apply(templateKey, new Object[] { "" }));
            if (!derived.isEmpty()) {
                return derived;
            }
        }
        return humanizeIdentifier(prefixName);
    }

    @NotNull
    static String resolveToolDisplayName(@NotNull String toolId,
                                         @Nullable String translationKey,
                                         @NotNull Predicate<String> hasKey,
                                         @NotNull BiFunction<String, Object[], String> format) {
        String explicitKey = GROUP_LANG_PREFIX + "tool." + toolId;
        if (hasKey.test(explicitKey)) {
            return explicitKey;
        }
        if (translationKey != null && !translationKey.isEmpty()) {
            String keyToUse = null;
            if (hasKey.test(translationKey)) {
                keyToUse = translationKey;
            } else if (!translationKey.endsWith(".name") && hasKey.test(translationKey + ".name")) {
                keyToUse = translationKey + ".name";
            }
            if (keyToUse != null) {
                String derived = cleanTemplateName(format.apply(keyToUse, new Object[] { "" }));
                if (!derived.isEmpty()) {
                    return derived;
                }
            }
        }
        return humanizeIdentifier(toolId);
    }

    @NotNull
    static String resolveMachineDisplayName(@NotNull String groupKey,
                                            @NotNull List<String> memberNameKeys,
                                            @NotNull Predicate<String> hasKey,
                                            @NotNull BiFunction<String, Object[], String> format) {
        String explicitKey = GROUP_LANG_PREFIX + "machine." + groupKey;
        if (hasKey.test(explicitKey)) {
            return explicitKey;
        }
        String tierlessKey = groupKey + ".name";
        if (hasKey.test(tierlessKey)) {
            return tierlessKey;
        }
        List<String> cleanedNames = new ArrayList<>(memberNameKeys.size());
        for (String key : memberNameKeys) {
            if (!hasKey.test(key)) continue;
            String cleaned = stripMachineTierAffixes(format.apply(key, new Object[0]));
            if (!cleaned.isEmpty()) {
                cleanedNames.add(cleaned);
            }
        }
        if (!cleanedNames.isEmpty()) {
            String first = cleanedNames.get(0);
            boolean allEqual = true;
            for (int i = 1; i < cleanedNames.size(); i++) {
                if (!first.equals(cleanedNames.get(i))) {
                    allEqual = false;
                    break;
                }
            }
            if (allEqual) {
                return first;
            }
            String common = extractCommonAffix(cleanedNames);
            if (!common.isEmpty()) {
                return common;
            }
            return first;
        }
        String strippedKey = groupKey;
        int machineMarker = groupKey.indexOf(".machine.");
        if (machineMarker >= 0 && machineMarker + 9 < groupKey.length()) {
            strippedKey = groupKey.substring(machineMarker + 9);
        }
        return humanizeIdentifier(strippedKey);
    }

    @NotNull
    static String stripMachineTierAffixes(@NotNull String rawName) {
        String cleaned = FORMAT_CODE.matcher(rawName).replaceAll("").trim();
        cleaned = TRAILING_PAREN_VOLTAGE.matcher(cleaned).replaceAll("").trim();
        cleaned = TRAILING_MARK_OR_ROMAN.matcher(cleaned).replaceAll("").trim();
        cleaned = EMBEDDED_CJK_VOLTAGE.matcher(cleaned).replaceAll("").trim();
        cleaned = stripLeadingIfNonEmpty(cleaned, LEADING_FULL_VOLTAGE_EN);
        cleaned = stripLeadingIfNonEmpty(cleaned, LEADING_SHORT_VOLTAGE);
        cleaned = stripLeadingIfNonEmpty(cleaned, LEADING_TIER_EN);
        cleaned = stripLeadingIfNonEmpty(cleaned, LEADING_TIER_ZH);
        cleaned = trimDanglingSeparators(WHITESPACE.matcher(cleaned).replaceAll(" ").trim());
        return cleaned;
    }

    private static String stripLeadingIfNonEmpty(String text, Pattern pattern) {
        String stripped = pattern.matcher(text).replaceFirst("").trim();
        return stripped.isEmpty() ? text : stripped;
    }

    private static String cleanTemplateName(String formatted) {
        String cleaned = FORMAT_CODE.matcher(formatted).replaceAll("");
        cleaned = WHITESPACE.matcher(cleaned).replaceAll(" ").trim();
        if (cleaned.endsWith(" of")) {
            cleaned = cleaned.substring(0, cleaned.length() - 3).trim();
        }
        if (cleaned.startsWith("of ")) {
            cleaned = cleaned.substring(3).trim();
        }
        return cleaned;
    }

    private static String extractCommonAffix(List<String> names) {
        String prefix = longestCommonPrefix(names);
        String suffix = longestCommonSuffix(names);
        prefix = cleanPrefixAffix(prefix, names);
        suffix = cleanSuffixAffix(suffix, names);
        if (suffix.length() >= prefix.length()) {
            return isUsableAffix(suffix) ? suffix : (isUsableAffix(prefix) ? prefix : "");
        }
        return isUsableAffix(prefix) ? prefix : (isUsableAffix(suffix) ? suffix : "");
    }

    private static String longestCommonPrefix(List<String> names) {
        String prefix = names.get(0);
        for (int i = 1; i < names.size() && !prefix.isEmpty(); i++) {
            String next = names.get(i);
            int limit = Math.min(prefix.length(), next.length());
            int k = 0;
            while (k < limit && prefix.charAt(k) == next.charAt(k)) {
                k++;
            }
            prefix = prefix.substring(0, k);
        }
        return prefix;
    }

    private static String longestCommonSuffix(List<String> names) {
        String suffix = names.get(0);
        for (int i = 1; i < names.size() && !suffix.isEmpty(); i++) {
            String next = names.get(i);
            int sLen = suffix.length();
            int nLen = next.length();
            int limit = Math.min(sLen, nLen);
            int k = 0;
            while (k < limit && suffix.charAt(sLen - 1 - k) == next.charAt(nLen - 1 - k)) {
                k++;
            }
            suffix = suffix.substring(sLen - k);
        }
        return suffix;
    }

    private static String cleanPrefixAffix(String prefix, List<String> names) {
        if (prefix.isEmpty()) return "";
        if (!isAsciiLetterOrDigit(prefix.charAt(prefix.length() - 1))) {
            return trimDanglingSeparators(prefix);
        }
        boolean splitMidWord = false;
        for (String name : names) {
            if (name.length() > prefix.length() && isAsciiLetterOrDigit(name.charAt(prefix.length()))) {
                splitMidWord = true;
                break;
            }
        }
        if (splitMidWord) {
            int lastBreak = prefix.lastIndexOf(' ');
            prefix = lastBreak > 0 ? prefix.substring(0, lastBreak) : "";
        }
        return trimDanglingSeparators(prefix);
    }

    private static String cleanSuffixAffix(String suffix, List<String> names) {
        if (suffix.isEmpty()) return "";
        if (!isAsciiLetterOrDigit(suffix.charAt(0))) {
            return trimDanglingSeparators(suffix);
        }
        boolean splitMidWord = false;
        for (String name : names) {
            int startIndex = name.length() - suffix.length();
            if (startIndex > 0 && isAsciiLetterOrDigit(name.charAt(startIndex - 1))) {
                splitMidWord = true;
                break;
            }
        }
        if (splitMidWord) {
            int firstSpace = suffix.indexOf(' ');
            suffix = firstSpace >= 0 && firstSpace + 1 < suffix.length() ? suffix.substring(firstSpace + 1) : "";
        }
        return trimDanglingSeparators(suffix);
    }

    private static boolean isUsableAffix(String affix) {
        if (affix.isEmpty()) return false;
        boolean hasNonAscii = false;
        for (int i = 0; i < affix.length(); i++) {
            if (affix.charAt(i) > 0x7F) {
                hasNonAscii = true;
                break;
            }
        }
        return hasNonAscii ? affix.length() >= 2 : affix.length() >= 3;
    }

    private static String trimDanglingSeparators(String text) {
        String result = text.trim();
        while (!result.isEmpty()) {
            char last = result.charAt(result.length() - 1);
            if (last == '-' || last == '(' || last == '\uff08' || last == ':' || last == '/') {
                result = result.substring(0, result.length() - 1).trim();
            } else {
                break;
            }
        }
        while (!result.isEmpty()) {
            char first = result.charAt(0);
            if (first == '-' || first == ')' || first == '\uff09' || first == ':' || first == '/') {
                result = result.substring(1).trim();
            } else {
                break;
            }
        }
        return result;
    }

    private static boolean isAsciiLetterOrDigit(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9');
    }

    @NotNull
    static String humanizeIdentifier(@NotNull String rawId) {
        if (rawId.isEmpty()) return "";
        StringBuilder out = new StringBuilder(rawId.length() + 8);
        StringBuilder word = new StringBuilder();
        for (int i = 0; i < rawId.length(); i++) {
            char c = rawId.charAt(i);
            if (c == '_' || c == '.' || c == '-' || c == ':' || Character.isWhitespace(c)) {
                appendHumanizedWord(out, word);
            } else if (Character.isUpperCase(c) && word.length() > 0 &&
                    Character.isLowerCase(word.charAt(word.length() - 1))) {
                appendHumanizedWord(out, word);
                word.append(c);
            } else {
                word.append(c);
            }
        }
        appendHumanizedWord(out, word);
        return out.toString();
    }

    private static void appendHumanizedWord(StringBuilder out, StringBuilder word) {
        if (word.length() == 0) return;
        String token = word.toString();
        word.setLength(0);
        if (out.length() > 0) out.append(' ');
        for (String voltageName : GTValues.VN) {
            if (voltageName.equalsIgnoreCase(token)) {
                out.append(voltageName);
                return;
            }
        }
        out.append(Character.toUpperCase(token.charAt(0)));
        if (token.length() > 1) {
            out.append(token.substring(1).toLowerCase(Locale.ROOT));
        }
    }

    private static void addSubBlocks(List<ItemStack> out, Block block) {
        NonNullList<ItemStack> sub = NonNullList.create();
        block.getSubBlocks(CreativeTabs.SEARCH, sub);
        out.addAll(sub);
    }

    private static void addGroup(ICollapsibleGroupRegistry registry,
                                 String id,
                                 GroupCategory category,
                                 MetaValueItem... items) {
        List<ItemStack> stacks = new ArrayList<>(items.length);
        for (MetaValueItem item : items) {
            //noinspection ConstantValue
            if (item == null) continue;
            stacks.add(item.getStackForm());
        }
        addGroup(registry, id, category, stacks);
    }

    private static void addGroup(ICollapsibleGroupRegistry registry,
                                 String id,
                                 GroupCategory category,
                                 Collection<ItemStack> stacks) {
        addGroupResolved(registry, id, GROUP_LANG_PREFIX + id, category, stacks);
    }

    private static void addGroupResolved(ICollapsibleGroupRegistry registry,
                                         String id,
                                         String displayNameOrKey,
                                         GroupCategory category,
                                         Collection<ItemStack> stacks) {
        if (stacks.size() < 2) return;
        ICollapsibleGroupRegistry.Builder builder = registry.newGroup("gregtech:" + id, displayNameOrKey)
                .color(category.backgroundColor, category.borderColor);
        for (ItemStack stack : stacks) {
            builder.add(stack);
        }
        builder.build();
    }
}
