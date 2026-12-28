package gregtech.common.items.behaviors;

import gregtech.api.capability.IDataStickIntractable;
import gregtech.api.items.metaitem.stats.IDataItem;
import gregtech.api.items.metaitem.stats.IItemBehaviour;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeMaps;
import gregtech.api.recipes.machines.IResearchRecipeMap;
import gregtech.api.util.AdvancedProspectionData;
import gregtech.api.util.AssemblyLineManager;
import gregtech.api.util.GTUtility;
import gregtech.api.util.ItemStackHashStrategy;
import gregtech.api.util.KeyUtil;
import gregtech.client.utils.ClientBookHelper;
import gregtech.common.items.MetaItems;

import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;

import codechicken.lib.raytracer.RayTracer;
import com.cleanroommc.modularui.api.drawable.IDrawable;
import it.unimi.dsi.fastutil.objects.ObjectOpenCustomHashSet;
import org.jetbrains.annotations.NotNull;

import java.util.Collection;
import java.util.List;

public class DataItemBehavior implements IItemBehaviour, IDataItem {

    private final boolean requireDataBank;

    public DataItemBehavior() {
        this.requireDataBank = false;
    }

    public DataItemBehavior(boolean requireDataBank) {
        this.requireDataBank = requireDataBank;
    }

    @Override
    public boolean requireDataBank() {
        return requireDataBank;
    }

    @Override
    public void addInformation(@NotNull ItemStack itemStack, List<String> lines) {
        String researchId = AssemblyLineManager.readResearchId(itemStack);
        if (researchId != null) {
            collectResearchItemsI18(researchId, lines);
        }
        String title = AdvancedProspectionData.getTitle(itemStack);
        if (!title.isEmpty()) {
            lines.add(localizeProspectionTitle(title));
            String position = AdvancedProspectionData.getPosition(itemStack, I18n::format);
            if (!position.isEmpty()) {
                lines.add(I18n.format("behavior.data_item.prospection.position", position));
            }
            if (AdvancedProspectionData.hasPages(itemStack)) {
                lines.add(I18n.format("behavior.data_item.prospection.open_hint"));
            } else {
                lines.add(I18n.format("behavior.data_item.prospection.raw"));
            }
        }
    }

    public static void collectResearchItems(String id, List<IDrawable> lines) {
        Collection<Recipe> recipes = ((IResearchRecipeMap) RecipeMaps.ASSEMBLY_LINE_RECIPES)
                .getDataStickEntry(id);
        if (recipes != null && !recipes.isEmpty()) {
            lines.add(KeyUtil.lang("behavior.data_item.assemblyline.title"));
            Collection<ItemStack> added = new ObjectOpenCustomHashSet<>(ItemStackHashStrategy.comparingAllButCount());
            for (Recipe recipe : recipes) {
                if (recipe.getOutputs().isEmpty()) {
                    continue;
                }
                ItemStack output = recipe.getOutputs().get(0);
                if (added.add(output)) {
                    lines.add(KeyUtil.lang("behavior.data_item.assemblyline.data", output.getDisplayName()));
                }
            }
        }
    }

    public static void collectResearchItemsI18(String id, List<String> lines) {
        Collection<Recipe> recipes = ((IResearchRecipeMap) RecipeMaps.ASSEMBLY_LINE_RECIPES)
                .getDataStickEntry(id);
        if (recipes != null && !recipes.isEmpty()) {
            lines.add(I18n.format("behavior.data_item.assemblyline.title"));
            Collection<ItemStack> added = new ObjectOpenCustomHashSet<>(ItemStackHashStrategy.comparingAllButCount());
            for (Recipe recipe : recipes) {
                if (recipe.getOutputs().isEmpty()) {
                    continue;
                }
                ItemStack output = recipe.getOutputs().get(0);
                if (added.add(output)) {
                    lines.add(I18n.format("behavior.data_item.assemblyline.data", output.getDisplayName()));
                }
            }
        }
    }


    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        ItemStack stack = player.getHeldItem(hand);
        if (world.isRemote && AdvancedProspectionData.hasPages(stack)) {
            RayTraceResult ray = RayTracer.retrace(player);
            if (ray == null || ray.typeOfHit == RayTraceResult.Type.MISS) {
                ClientBookHelper.openProspectionBook(stack);
                return success(stack);
            }
        }
        return pass(stack);
    }

    private static String localizeProspectionTitle(String title) {
        if (AdvancedProspectionData.RAW_TITLE.equals(title)) {
            return I18n.format("behavior.data_item.prospection.raw_title");
        }
        if (AdvancedProspectionData.ANALYZED_TITLE.equals(title)) {
            return I18n.format("behavior.data_item.prospection.analyzed_title");
        }
        return title;
    }

    @Override
    public EnumActionResult onItemUseFirst(EntityPlayer player, World world, BlockPos pos, EnumFacing side, float hitX,
                                           float hitY, float hitZ, EnumHand hand) {
        if (world.isRemote) {
            return EnumActionResult.PASS;
        }
        // 机器自己定义了数据棒语义时，不抢占这次右键：
        // 不写入无线接入点坐标、不弹提示，交给机器的 onDataStickRightClick 处理
        MetaTileEntity metaTileEntity = GTUtility.getMetaTileEntity(world, pos);
        if (metaTileEntity instanceof IDataStickIntractable) {
            return EnumActionResult.PASS;
        }
        ItemStack dataStick = player.getHeldItem(hand);
        if (MetaItems.TOOL_DATA_STICK.isItemEqual(dataStick)) {
            updateLocationData(dataStick, pos);
            player.sendStatusMessage(new TextComponentTranslation("无线接入点坐标已写入"), true);
        }
        return EnumActionResult.PASS;
    }

    private void updateLocationData(ItemStack stack, BlockPos pos) {
        if (!stack.hasTagCompound()) {
            stack.setTagCompound(new NBTTagCompound());
        }

        NBTTagCompound tag = stack.getTagCompound();
        tag.setTag("CommonPos", writeLocationToTag(pos));
    }

    private NBTTagCompound writeLocationToTag(BlockPos pos) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("MainX", pos.getX());
        tag.setInteger("MainY", pos.getY());
        tag.setInteger("MainZ", pos.getZ());
        return tag;
    }
}
