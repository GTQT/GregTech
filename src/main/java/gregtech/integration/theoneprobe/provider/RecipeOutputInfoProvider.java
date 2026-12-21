package gregtech.integration.theoneprobe.provider;

import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.IWorkable;
import gregtech.api.capability.impl.AccessorAbstractRecipeLogic;
import gregtech.api.gui.impl.FluidStyle;
import gregtech.api.util.ItemMeta;
import gregtech.api.util.TranslationUtils;
import gregtech.common.ConfigHolder;
import gregtech.integration.theoneprobe.element.ChancedFluidNameElement;
import gregtech.integration.theoneprobe.element.ChancedFluidStackElement;
import gregtech.integration.theoneprobe.element.ChancedItemStackElement;
import gregtech.integration.theoneprobe.element.FluidNameElement;
import gregtech.integration.theoneprobe.element.FluidStackElement;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import mcjty.theoneprobe.api.ElementAlignment;
import mcjty.theoneprobe.api.IElement;
import mcjty.theoneprobe.api.IItemStyle;
import mcjty.theoneprobe.api.IProbeHitData;
import mcjty.theoneprobe.api.IProbeInfo;
import mcjty.theoneprobe.api.TextStyleClass;
import mcjty.theoneprobe.apiimpl.elements.ElementItemStack;
import mcjty.theoneprobe.apiimpl.styles.ItemStyle;
import mcjty.theoneprobe.apiimpl.styles.LayoutStyle;
import mcjty.theoneprobe.rendering.RenderHelper;
import org.apache.commons.lang3.tuple.Pair;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * From <a href=
 * "https://github.com/Nomi-CEu/Nomi-/blob/main/src/main/java/com/nomiceu/nomi/integration/top/RecipeOutputsProvider.java">Nomi</a>.
 */
public class RecipeOutputInfoProvider extends CapabilityInfoProvider<IWorkable> {

    public RecipeOutputInfoProvider() {

    }
    @Override
    protected @NotNull Capability<IWorkable> getCapability() {
        return GregtechTileCapabilities.CAPABILITY_WORKABLE;
    }

    @Override
    protected void addProbeInfo(IWorkable capability, IProbeInfo probeInfo, EntityPlayer player, TileEntity tileEntity, IProbeHitData iProbeHitDat) {
        if (capability.getProgress() <= 0 || (!(capability instanceof AccessorAbstractRecipeLogic recipe))) return;

        // Invalid machines, ignore
        if (!recipe.isValidForOutputTOP()) return;

        var itemFluidLists = createItemFluidElementLists(recipe);
        var items = itemFluidLists.getLeft();
        var fluids = itemFluidLists.getRight();

        if (items.isEmpty() && fluids.isEmpty()) return;

        boolean showDetailed = RecipeOutputDisplayHelper.shouldShowDetailed(
                items.size(), fluids.size(), ConfigHolder.client.topConfig.itemFluidDetailLimit, player.isSneaking());
        IProbeInfo mainPanel = probeInfo.vertical()
                .text(TranslationUtils.topTranslate("gregtech.top.outputs"))
                .vertical(probeInfo.defaultLayoutStyle().spacing(2));


        if (showDetailed) {
            for (var entry : items) {
                mainPanel.horizontal(new LayoutStyle().spacing(10).alignment(ElementAlignment.ALIGN_CENTER))
                        .element(entry.getValue())
                        .text(TextStyleClass.INFO + entry.getKey());
            }

            for (var entry : fluids) {
                mainPanel.horizontal(new LayoutStyle().spacing(10).alignment(ElementAlignment.ALIGN_CENTER))
                        .element(entry.getValue())
                        .element(entry.getKey());
            }
            return;
        }

        boolean condense = RecipeOutputDisplayHelper.shouldCondense(items.size(), fluids.size());
        IProbeInfo sharedHorizontal = null;

        if (condense)
            sharedHorizontal = createHorizontalLayout(mainPanel);

        if (!items.isEmpty()) {
            IProbeInfo panel;
            if (condense)
                panel = sharedHorizontal;
            else
                panel = createHorizontalLayout(mainPanel);

            addOutputs(items, panel, Pair::getValue);
        }

        if (!fluids.isEmpty()) {
            IProbeInfo panel;
            if (condense)
                panel = sharedHorizontal;
            else
                panel = createHorizontalLayout(mainPanel);

            addOutputs(fluids, panel, Pair::getValue);
        }

    }

    public static String formatChance(int chance) {
        return RecipeOutputDisplayHelper.formatChance(chance);
    }

    private <T> void addOutputs(List<T> list, IProbeInfo panel, Function<T, IElement> getElement) {
        int limit = RecipeOutputDisplayHelper.rowDisplayLimit(
                list.size(), ConfigHolder.client.topConfig.maxEntriesToShowInRow);
        for (int idx = 0; idx < limit; idx++) {
            panel.element(getElement.apply(list.get(idx)));
        }
    }

    private Pair<List<Pair<String, ElementItemStack>>, List<Pair<FluidNameElement, FluidStackElement>>> createItemFluidElementLists(AccessorAbstractRecipeLogic recipe) {
        // Items
        List<ItemStack> rawItems = recipe.getItemOutputs();
        List<ItemStack> nonChancedItems = rawItems == null ? Collections.emptyList()
                : rawItems.subList(0, RecipeOutputDisplayHelper.safeNonChancedCount(
                        rawItems.size(), recipe.getNonChancedItemAmt()));
        Map<ItemMeta, Integer> outputs = RecipeOutputDisplayHelper.aggregateUnique(nonChancedItems,
                ItemStack::isEmpty, ItemMeta::new, ItemStack::getCount);

        Map<Pair<ItemMeta, Integer>, Integer> chancedOutputs = RecipeOutputDisplayHelper.aggregateUnique(
                recipe.getChancedItemOutputs(),
                chanced -> chanced.getKey() == null || chanced.getKey().isEmpty() || chanced.getValue() == null ||
                        chanced.getValue() <= 0,
                chanced -> Pair.of(new ItemMeta(chanced.getKey()), chanced.getValue()),
                chanced -> chanced.getKey().getCount());

        IItemStyle style = new ItemStyle().width(16).height(16);
        List<Pair<String, ElementItemStack>> items = new ArrayList<>();

        for (var output : outputs.entrySet()) {
            ItemStack stack = output.getKey().toStack(output.getValue());
            items.add(Pair.of(stack.getDisplayName(), new ElementItemStack(stack, style)));
        }

        for (var chanced : chancedOutputs.entrySet()) {
            ItemStack stack = chanced.getKey().getKey().toStack(chanced.getValue());
            String display = stack.getDisplayName() + " (" + formatChance(chanced.getKey().getValue()) + ")";
            items.add(Pair.of(display, new ChancedItemStackElement(stack, chanced.getKey().getValue(), style)));
        }

        // Fluids
        List<FluidStack> rawFluids = recipe.getFluidOutputs();
        List<FluidStack> nonChancedFluids = rawFluids == null ? Collections.emptyList()
                : rawFluids.subList(0, RecipeOutputDisplayHelper.safeNonChancedCount(
                        rawFluids.size(), recipe.getNonChancedFluidAmt()));
        var fluidOutputs = RecipeOutputDisplayHelper.aggregateUnique(nonChancedFluids,
                stack -> stack.getFluid() == null || stack.amount <= 0,
                FluidStack::getFluid, stack -> stack.amount);

        var chancedFluidOutputs = RecipeOutputDisplayHelper.aggregateUnique(recipe.getChancedFluidOutputs(),
                chanced -> chanced.getKey() == null || chanced.getKey().getFluid() == null ||
                        chanced.getKey().amount <= 0 || chanced.getValue() == null || chanced.getValue() <= 0,
                chanced -> Pair.of(chanced.getKey().getFluid(), chanced.getValue()),
                chanced -> chanced.getKey().amount);

        List<Pair<FluidNameElement, FluidStackElement>> fluids = new ArrayList<>();

        for (var output : fluidOutputs.entrySet()) {
            FluidStack stack = new FluidStack(output.getKey(), output.getValue());
            fluids.add(Pair.of(new FluidNameElement(stack, false), new FluidStackElement(stack, new FluidStyle())));
        }

        for (var chanced : chancedFluidOutputs.entrySet()) {
            FluidStack stack = new FluidStack(chanced.getKey().getKey(), chanced.getValue());
            fluids.add(Pair.of(new ChancedFluidNameElement(stack, chanced.getKey().getValue(), false),
                    new ChancedFluidStackElement(stack, chanced.getKey().getValue())));
        }
        return Pair.of(items, fluids);
    }

    @SideOnly(Side.CLIENT)
    public static void renderChance(int chance, int x, int y) {
        GlStateManager.pushMatrix();
        GlStateManager.scale(0.5f, 0.5f, 1);
        Minecraft mc = Minecraft.getMinecraft();

        String chanceTxt = formatChance(chance);
        RenderHelper.renderText(mc, (x + 17) * 2 - 1 - mc.fontRenderer.getStringWidth(chanceTxt),
                y * 2, chanceTxt);

        GlStateManager.popMatrix();
    }


    private IProbeInfo createHorizontalLayout(IProbeInfo mainPanel) {
        return mainPanel.horizontal(new LayoutStyle().spacing(ConfigHolder.client.topConfig.rowDistanceSeperation));
    }

    @Override
    public String getID() {
        return "gtqt:recipe";
    }
}
