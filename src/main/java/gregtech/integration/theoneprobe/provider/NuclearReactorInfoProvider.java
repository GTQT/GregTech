package gregtech.integration.theoneprobe.provider;

import gregtech.api.GTValues;
import gregtech.api.items.itemhandlers.GTItemStackHandler;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.nuclear.ic.NuclearReactorSimulator;
import gregtech.common.items.behaviors.nuclear.NuclearComponentBehavior;
import gregtech.common.metatileentities.multi.electric.generator.nuclearReactor.MetaTileEntityNuclearReactor;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;

import mcjty.theoneprobe.api.ElementAlignment;
import mcjty.theoneprobe.api.IProbeHitData;
import mcjty.theoneprobe.api.IProbeInfo;
import mcjty.theoneprobe.api.IProbeInfoProvider;
import mcjty.theoneprobe.api.IProgressStyle;
import mcjty.theoneprobe.api.NumberFormat;
import mcjty.theoneprobe.api.ProbeMode;

public class NuclearReactorInfoProvider implements IProbeInfoProvider {

    private static IProbeInfo newVertical(final IProbeInfo probeInfo) {
        return probeInfo.vertical(probeInfo.defaultLayoutStyle().spacing(0));
    }

    @Override
    public String getID() {
        return GTValues.MODID + ":nuclear_reactor_provider";
    }

    @Override
    public void addProbeInfo(ProbeMode probeMode, IProbeInfo iProbeInfo, EntityPlayer entityPlayer,
                             World world, IBlockState iBlockState, IProbeHitData iProbeHitData) {
        if (iBlockState.getBlock().hasTileEntity(iBlockState)) {
            TileEntity te = world.getTileEntity(iProbeHitData.getPos());

            if (te instanceof IGregTechTileEntity igtte) {
                MetaTileEntity mte = igtte.getMetaTileEntity();

                if (mte instanceof MetaTileEntityNuclearReactor reactor) {
                    IProbeInfo horizontalPane = iProbeInfo.horizontal(
                            iProbeInfo.defaultLayoutStyle().alignment(ElementAlignment.ALIGN_CENTER));
                    IProbeInfo verticalPane = newVertical(horizontalPane);

                    // 1. 反应堆状态
                    addReactorStatusInfo(verticalPane, reactor);

                    // 2. 热量信息
                    addHeatInfo(verticalPane, reactor, entityPlayer);

                    // 3. 能量输出
                    addEnergyInfo(verticalPane, reactor, entityPlayer);

                    // 4. 组件统计
                    addComponentStats(verticalPane, reactor);

                    // 5. 大小详细
                    addSizeInfo(verticalPane, reactor);
                }
            }
        }
    }

    private void addSizeInfo(IProbeInfo verticalPane, MetaTileEntityNuclearReactor reactor) {
        IProbeInfo sizeLine = verticalPane.horizontal(verticalPane.defaultLayoutStyle().spacing(2));
        sizeLine.text(TextFormatting.GRAY + "大小: " + TextFormatting.WHITE + reactor.getReactorWidth() + "×" + reactor.getReactorHeight());

        IProbeInfo extendLine = verticalPane.horizontal(verticalPane.defaultLayoutStyle().spacing(2));
        extendLine.text(TextFormatting.GRAY + "扩展仓: " + TextFormatting.WHITE + reactor.getExtendCount());
    }

    private void addReactorStatusInfo(IProbeInfo pane, MetaTileEntityNuclearReactor controller) {
        pane.text(NuclearReactorDisplayHelper.formatReactorStatus(
                controller.hasMeltdown(), controller.isReactorActive()));
    }

    private void addHeatInfo(IProbeInfo pane, MetaTileEntityNuclearReactor controller, EntityPlayer player) {
        int currentHeat = controller.getCurrentHeat();
        int maxHeat = controller.getMaxHeatCapacity();
        if (!ProbeNumberFormatHelper.hasValidCapacity(maxHeat)) return;

        int heatPercent = NuclearReactorDisplayHelper.computeHeatPercent(currentHeat, maxHeat);
        int barColor = NuclearReactorDisplayHelper.heatBarColor(heatPercent);

        // 创建热量信息行
        IProbeInfo heatLine = pane.horizontal(pane.defaultLayoutStyle().spacing(2));
        heatLine.text(TextFormatting.GRAY + "热量: ");

        String suffix = NuclearReactorDisplayHelper.formatHeatSuffix(currentHeat, maxHeat, player.isSneaking());
        IProgressStyle progressStyle = pane.defaultProgressStyle()
                .backgroundColor(0xFF555555)
                .filledColor(barColor)
                .borderColor(0xFF888888)
                .width(90)
                .height(12)
                .numberFormat(NumberFormat.NONE)
                .suffix(TextFormatting.GRAY + suffix);

        // 添加进度条
        heatLine.progress(currentHeat, maxHeat, progressStyle);

        // 过热警告
        if (NuclearReactorDisplayHelper.isOverheatWarning(heatPercent)) {
            pane.text(TextFormatting.RED + "⚠ 警告: 接近熔毁阈值!");
        }
    }

    private void addEnergyInfo(IProbeInfo pane, MetaTileEntityNuclearReactor controller, EntityPlayer player) {
        long currentOutput = controller.getCurrentOutput();

        // 创建能量信息行
        IProbeInfo energyLine = pane.horizontal(pane.defaultLayoutStyle().spacing(2));
        energyLine.text(TextFormatting.GRAY + "输出: ");

        if (currentOutput > 0) {
            energyLine.text(TextFormatting.AQUA +
                    NuclearReactorDisplayHelper.formatEnergyOutput(currentOutput, player.isSneaking()) + " EU/t");
        } else {
            energyLine.text(TextFormatting.GRAY + "0 EU/t");
        }
    }

    private void addComponentStats(IProbeInfo pane, MetaTileEntityNuclearReactor controller) {
        NuclearReactorSimulator simulator = controller.getReactorSimulator();
        if (simulator == null) return;
        int fuelRods = simulator.getTotalFuelRods();
        int heatVents = simulator.getTotalHeatVents();
        int coolantCells = simulator.getTotalCoolantCells();
        int reflectors = simulator.getTotalReflectors();

        if (!NuclearReactorDisplayHelper.hasAnyComponents(fuelRods, heatVents, coolantCells, reflectors)) return;

        // 创建组件统计行
        IProbeInfo compLine = pane.horizontal(pane.defaultLayoutStyle().spacing(2));
        compLine.text(TextFormatting.GRAY + "组件: ");

        boolean first = true;
        if (fuelRods > 0) {
            compLine.text((first ? "" : " ") + TextFormatting.RED + "燃料:" + TextFormatting.WHITE + fuelRods);
            first = false;
        }
        if (heatVents > 0) {
            compLine.text((first ? "" : " ") + TextFormatting.YELLOW + "散热:" + TextFormatting.WHITE + heatVents);
            first = false;
        }
        if (coolantCells > 0) {
            compLine.text((first ? "" : " ") + TextFormatting.BLUE + "冷却:" + TextFormatting.WHITE + coolantCells);
            first = false;
        }
        if (reflectors > 0) {
            compLine.text((first ? "" : " ") + TextFormatting.AQUA + "反射:" + TextFormatting.WHITE + reflectors);
        }

        // 检查耗尽组件
        int depleted = countDepletedComponents(controller);
        if (depleted > 0) {
            pane.text(TextFormatting.YELLOW + "⚠ " + depleted + "个组件已耗尽");
        }
    }

    private int countDepletedComponents(MetaTileEntityNuclearReactor controller) {
        int count = 0;
        GTItemStackHandler handler = controller.getComponentHandler();
        if (handler == null) return 0;

        for (int slot = 0; slot < handler.getSlots(); slot++) {
            net.minecraft.item.ItemStack stack = handler.getStackInSlot(slot);
            if (!stack.isEmpty()) {
                NuclearComponentBehavior behavior =
                        NuclearComponentBehavior.getInstanceFor(stack);
                if (behavior != null) {
                    int damage = gregtech.common.items.behaviors.AbstractMaterialPartBehavior.getPartDamage(stack);
                    int maxDurability = behavior.getPartMaxDurability(stack);
                    if (NuclearReactorDisplayHelper.isComponentDepleted(damage, maxDurability)) {
                        count++;
                    }
                }
            }
        }
        return count;
    }
}
