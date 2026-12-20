package gregtech.api.pattern;

import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.Style;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;

/**
 * Player-facing, localized description of why a controller's structure is not formed.
 *
 * <p>The report combines the immutable {@link StructureFailureTrace} snapshot of the controller
 * with a live read of the failing position, and every line is a translation component, so the
 * client resolves the language and the text appears in the receiving player's own language. That
 * also avoids invoking client-only helpers such as {@link PatternError#getErrorInfo()} on the
 * server thread.</p>
 *
 * <p>The live {@link PatternError} is consulted only for the expected-block preview, and only
 * while it still points at the reported cell: the block-state buffer behind it is recycled by the
 * next pattern check, so a report built after another structure operation would otherwise
 * describe a different place. Position, failure kind and the recorded detail always come from the
 * failure trace and stay accurate.</p>
 */
public final class StructureFailureReport {

    private static final String SEPARATOR = "============================";
    /** Maximum number of expected-block candidate groups listed individually. */
    private static final int MAX_EXPECTED_BLOCK_GROUPS = 6;
    /** Maximum number of missing-ability entries listed individually. */
    private static final int MAX_MISSING_ABILITY_ROWS = 4;

    private StructureFailureReport() {}

    /**
     * Send the complete failure report to {@code player}'s chat, framed by separators.
     *
     * <p>Call this while the controller's structure is not formed. Build the report before any
     * further structure operation of the same controller for the freshest candidate preview.</p>
     *
     * @param extraAdviceLangKey optional tool-specific hint appended after the generic advice
     */
    public static void sendTo(@NotNull EntityPlayer player,
                              @NotNull MultiblockControllerBase controller,
                              @Nullable World world,
                              @Nullable String extraAdviceLangKey) {
        player.sendMessage(separator());
        for (ITextComponent line : build(controller, world)) {
            player.sendMessage(line);
        }
        if (extraAdviceLangKey != null) {
            player.sendMessage(translation(TextFormatting.GRAY, extraAdviceLangKey));
        }
        player.sendMessage(separator());
    }

    /** Send the complete failure report without a tool-specific hint. */
    public static void sendTo(@NotNull EntityPlayer player,
                              @NotNull MultiblockControllerBase controller,
                              @Nullable World world) {
        sendTo(player, controller, world, null);
    }

    /**
     * Build the report body, one line per fact, in reading order. The controller name, failure
     * kind, problem position, current block, expected blocks, missing abilities, reason and advice
     * are each omitted when unknown, so a caller can also reuse the lines outside chat.
     */
    @NotNull
    public static List<ITextComponent> build(@NotNull MultiblockControllerBase controller,
                                             @Nullable World world) {
        StructureFailureTrace failure = getLastFailure(controller);
        PatternError error = failure == null ? controller.getLastStructureError() : failure.getError();
        BlockPos errorPos = resolveErrorPos(failure, error);

        BlockPos controllerPos = controller.getPos() == null ? null : controller.getPos().toImmutable();
        List<ITextComponent> lines = new ArrayList<>();
        lines.add(translation(TextFormatting.RED, "gregtech.multiblock.pattern.failure.header",
                new TextComponentTranslation(controller.getMetaFullName()),
                new TextComponentString(controllerPos == null ? "unknown" : formatPos(controllerPos))));
        if (failure != null) {
            lines.add(translation(TextFormatting.RED, "gregtech.multiblock.pattern.failure.kind_label",
                    new TextComponentTranslation(kindLangKey(failure.getKind()))));
        }
        if (errorPos != null) {
            lines.add(translation(TextFormatting.GRAY, "gregtech.multiblock.pattern.failure.location",
                    new TextComponentString(formatPos(errorPos)),
                    new TextComponentString(controllerPos == null ? "unknown" : formatOffset(controllerPos, errorPos))));
        }
        String actualBlock = errorPos == null || world == null ? null : describeBlockAt(world, errorPos);
        if (actualBlock != null) {
            lines.add(translation(TextFormatting.GRAY, "gregtech.multiblock.pattern.failure.actual",
                    actualBlock));
        }
        if (StructureFailureReportHelper.shouldIncludeTraceDetail(
                actualBlock != null,
                failure == null ? null : failure.getKind(),
                failure == null ? null : failure.getActual())) {
            lines.add(translation(TextFormatting.GRAY, "gregtech.multiblock.pattern.failure.detail",
                    failure.getActual()));
        }
        appendExpectedBlocks(lines, failure, error, errorPos);
        appendMissingAbilities(lines, controller);
        ITextComponent reason = describePatternError(error);
        if (reason != null) {
            lines.add(translation(TextFormatting.YELLOW, "gregtech.multiblock.pattern.failure.reason", reason));
        }
        if (failure == null && error == null) {
            lines.add(translation(TextFormatting.GRAY, "gregtech.multiblock.pattern.failure.no_trace"));
        }
        lines.add(translation(TextFormatting.GRAY, "gregtech.multiblock.pattern.failure.advice"));
        return lines;
    }

    /**
     * List the blocks the failing cell accepts, one line per candidate group; alternatives within
     * a group are separated by {@code " / "}.
     */
    private static void appendExpectedBlocks(@NotNull List<ITextComponent> lines,
                                             @Nullable StructureFailureTrace failure,
                                             @Nullable PatternError error,
                                             @Nullable BlockPos errorPos) {
        List<List<ItemStack>> groups = candidateGroups(error, errorPos);
        if (!groups.isEmpty()) {
            int listed = Math.min(groups.size(), MAX_EXPECTED_BLOCK_GROUPS);
            for (int i = 0; i < listed; i++) {
                lines.add(translation(TextFormatting.YELLOW,
                        "gregtech.multiblock.pattern.failure.expected_group",
                        joinCandidateNames(groups.get(i))));
            }
            int overflow = StructureFailureReportHelper.computeOverflowCount(groups.size(), listed);
            if (overflow > 0) {
                lines.add(translation(TextFormatting.YELLOW,
                        "gregtech.multiblock.pattern.failure.expected_more",
                        Integer.toString(overflow)));
            }
            return;
        }
        String expected = failure == null ? null : failure.getExpected();
        if (expected != null && !expected.isEmpty()) {
            lines.add(translation(TextFormatting.YELLOW,
                    "gregtech.multiblock.pattern.failure.expected_group", expected));
        }
    }

    /** List the hatch/part abilities the controller is still missing. */
    private static void appendMissingAbilities(@NotNull List<ITextComponent> lines,
                                               @NotNull MultiblockControllerBase controller) {
        Map<String, Integer> missing = controller.getMissingStructureAbilities();
        if (missing.isEmpty()) return;
        int listed = 0;
        for (Map.Entry<String, Integer> entry : missing.entrySet()) {
            Integer count = entry.getValue();
            if (entry.getKey() == null || count == null || count <= 0) {
                continue;
            }
            if (listed >= MAX_MISSING_ABILITY_ROWS) {
                int overflow = StructureFailureReportHelper.computeOverflowCount(missing.size(), listed);
                if (overflow > 0) {
                    lines.add(translation(TextFormatting.RED,
                            "gregtech.multiblock.pattern.failure.missing_more",
                            Integer.toString(overflow)));
                }
                break;
            }
            lines.add(translation(TextFormatting.RED,
                    "gregtech.multiblock.pattern.failure.missing_ability",
                    Integer.toString(count),
                    new TextComponentTranslation("gregtech.multiblock.ability." + entry.getKey())));
            listed++;
        }
    }

    /**
     * Read the expected-block alternatives from the snapshotted pattern error.
     */
    @NotNull
    private static List<List<ItemStack>> candidateGroups(@Nullable PatternError error,
                                                         @Nullable BlockPos errorPos) {
        if (error == null) {
            return Collections.emptyList();
        }
        if (!StructureFailureReportHelper.areCandidatesMatchingPosition(errorPos, error.getPos())) {
            return Collections.emptyList();
        }
        return error.getCandidates();
    }

    @NotNull
    private static String joinCandidateNames(@NotNull List<ItemStack> candidates) {
        StringJoiner joiner = new StringJoiner(" / ");
        for (ItemStack stack : candidates) {
            if (stack != null && !stack.isEmpty()) {
                joiner.add(stack.getDisplayName());
            }
        }
        return joiner.toString();
    }

    /**
     * Turn the error subtype into its player-facing reason, mirroring the wording used by
     * {@code MultiblockUIBuilder} so chat and the controller UI stay consistent. The text is
     * resolved client-side from the key, so the reason is localized and the client-only
     * {@link PatternError#getErrorInfo()} is never called on a dedicated server.
     */
    @Nullable
    private static ITextComponent describePatternError(@Nullable PatternError error) {
        if (error instanceof PatternStringError stringError) {
            String key = stringError.translateKey;
            if (key == null || key.isEmpty()) return null;
            // Some call sites store a raw diagnostic sentence in this field, which must not
            // be run through the language map.
            return isTranslationKey(key) ? new TextComponentTranslation(key)
                    : new TextComponentString(key);
        }
        if (error instanceof CountLimitError countError) {
            return new TextComponentTranslation(
                    "gregtech.multiblock.pattern.failure.reason.limited." + countError.getKind().getIndex(),
                    Integer.toString(countError.getLimit()));
        }
        return null;
    }

    /** True when the text looks like a translation key instead of a raw diagnostic sentence. */
    private static boolean isTranslationKey(@NotNull String text) {
        return StructureFailureReportHelper.isTranslationKey(text);
    }

    /**
     * Describe the block occupying the failing position right now, so the player sees what has to
     * be replaced. Returns {@code null} when the chunk is not loaded, letting the caller fall back
     * to the raw detail recorded by the check.
     */
    @Nullable
    private static String describeBlockAt(@NotNull World world, @NotNull BlockPos pos) {
        if (!world.isBlockLoaded(pos, false)) {
            return null;
        }
        IBlockState state = world.getBlockState(pos);
        TileEntity tileEntity = world.getTileEntity(pos);
        if (tileEntity instanceof IGregTechTileEntity) {
            MetaTileEntity metaTileEntity = ((IGregTechTileEntity) tileEntity).getMetaTileEntity();
            if (metaTileEntity != null) {
                ItemStack stackForm = metaTileEntity.getStackForm();
                if (!stackForm.isEmpty()) {
                    return describeStack(stackForm, state);
                }
            }
        }
        Item item = Item.getItemFromBlock(state.getBlock());
        ItemStack stack = item == Items.AIR ? ItemStack.EMPTY
                : new ItemStack(item, 1, state.getBlock().damageDropped(state));
        return describeStack(stack, state);
    }

    @NotNull
    private static String describeStack(@NotNull ItemStack stack, @NotNull IBlockState state) {
        ResourceLocation id = state.getBlock().getRegistryName();
        String registryName = id == null ? null : id.toString();
        return StructureFailureReportHelper.formatStackDescription(
                stack.isEmpty() ? null : stack.getDisplayName(), registryName);
    }

    @Nullable
    private static StructureFailureTrace getLastFailure(@NotNull MultiblockControllerBase controller) {
        StructureRuntime runtime = controller.getStructureRuntime();
        return runtime == null ? null : runtime.getLastFailure();
    }

    /**
     * Prefer the failure position captured when the check failed; only fall back to the live error
     * for addons that report a {@link PatternError} without a failure trace.
     */
    @Nullable
    private static BlockPos resolveErrorPos(@Nullable StructureFailureTrace failure,
                                            @Nullable PatternError error) {
        return StructureFailureReportHelper.resolveErrorPos(
                failure == null ? null : failure.getErrorPos(),
                error == null ? null : error.getPos());
    }

    @NotNull
    private static String kindLangKey(@NotNull StructureFailureTrace.Kind kind) {
        return StructureFailureReportHelper.kindLangKey(kind);
    }

    @NotNull
    private static ITextComponent translation(@NotNull TextFormatting color, @NotNull String langKey,
                                              Object... args) {
        return new TextComponentTranslation(langKey, args).setStyle(new Style().setColor(color));
    }

    @NotNull
    private static ITextComponent separator() {
        return new TextComponentString(SEPARATOR).setStyle(new Style().setColor(TextFormatting.DARK_GRAY));
    }

    @NotNull
    private static String formatPos(@NotNull BlockPos pos) {
        return StructureFailureReportHelper.formatPos(pos);
    }

    /** Format the offset from the controller as the language-neutral {@code X+n Y-n Z+n}. */
    @NotNull
    private static String formatOffset(@NotNull BlockPos origin, @NotNull BlockPos target) {
        return StructureFailureReportHelper.formatOffset(origin, target);
    }
}
