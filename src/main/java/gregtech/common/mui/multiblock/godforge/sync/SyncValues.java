package gregtech.common.mui.multiblock.godforge.sync;

import gregtech.common.metatileentities.multi.electric.godforge.color.ForgeOfGodsStarColor;
import gregtech.common.metatileentities.multi.electric.godforge.data.Formatters;
import gregtech.common.metatileentities.multi.electric.godforge.data.Fuels;
import gregtech.common.metatileentities.multi.electric.godforge.data.Milestones;
import gregtech.common.metatileentities.multi.electric.godforge.data.UpgradeColor;
import gregtech.common.metatileentities.multi.electric.godforge.data.UpgradeType;
import gregtech.common.metatileentities.multi.electric.godforge.module.MTEBaseModule;
import gregtech.common.metatileentities.multi.electric.godforge.module.MTEExoticModule;
import gregtech.common.metatileentities.multi.electric.godforge.module.MTEPlasmaModule;
import gregtech.common.metatileentities.multi.electric.godforge.module.MTESmeltingModule;
import gregtech.common.metatileentities.multi.electric.godforge.upgrade.ForgeOfGodsUpgrade;
import gregtech.common.metatileentities.multi.electric.godforge.util.ForgeOfGodsData;
import gregtech.common.metatileentities.multi.electric.godforge.util.GodforgeMath;
import gregtech.common.mui.multiblock.godforge.sync.SyncValue.ForgeOfGodsSyncValue;
import gregtech.common.mui.multiblock.godforge.sync.SyncValue.HybridSyncValue;
import gregtech.common.mui.multiblock.godforge.sync.SyncValue.ModuleSyncValue;

import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;

import com.cleanroommc.modularui.value.sync.BigIntSyncValue;
import com.cleanroommc.modularui.value.sync.BooleanSyncValue;
import com.cleanroommc.modularui.value.sync.EnumSyncValue;
import com.cleanroommc.modularui.value.sync.FloatSyncValue;
import com.cleanroommc.modularui.value.sync.GenericListSyncHandler;
import com.cleanroommc.modularui.value.sync.GenericSyncValue;
import com.cleanroommc.modularui.value.sync.IntSyncValue;
import com.cleanroommc.modularui.value.sync.LongSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.value.sync.StringSyncValue;
import org.apache.commons.lang3.mutable.MutableInt;
import org.apache.commons.lang3.mutable.MutableObject;

import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.LongConsumer;
import java.util.function.LongSupplier;
import java.util.function.ObjIntConsumer;
import java.util.function.ObjLongConsumer;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import java.util.function.ToLongFunction;

public class SyncValues {

    static final int MAX_STAR_ROTATION_SPEED = 100;
    static final int MAX_STAR_SIZE = 40;
    static final long MIN_MODULE_PROCESSING_VOLTAGE = 2_000_000_000L;

    static boolean isClientHypervisor(SyncHypervisor hypervisor) {
        if (hypervisor == null) return false;
        PanelSyncManager syncManager = hypervisor.getSyncManager(hypervisor.getMainModule(), hypervisor.getMainPanel());
        return syncManager != null && syncManager.isClient();
    }

    static boolean isClientModule(MTEBaseModule module) {
        return module != null && module.getWorld() != null && module.getWorld().isRemote;
    }

    static int clampFuelFactor(ForgeOfGodsData data, int factor) {
        return MathHelper.clamp(factor, 1, Math.max(1, GodforgeMath.calculateMaxFuelFactor(data)));
    }

    static int clampStarRotationSpeed(int speed) {
        return MathHelper.clamp(speed, 0, MAX_STAR_ROTATION_SPEED);
    }

    static int clampStarSize(int size) {
        return MathHelper.clamp(size, 0, MAX_STAR_SIZE);
    }

    static boolean isValidStarColor(ForgeOfGodsData data, String colorName) {
        return colorName != null && data != null && data.getStarColors().getByName(colorName) != null;
    }

    static int clampModuleParallel(int requested, int calculatedMaxParallel, boolean alwaysMaxParallel) {
        int upper = Math.max(0, calculatedMaxParallel);
        if (upper == 0) return 0;
        if (alwaysMaxParallel) return upper;
        return MathHelper.clamp(requested, 1, upper);
    }

    static long clampModuleProcessingVoltage(long requested) {
        return Math.max(MIN_MODULE_PROCESSING_VOLTAGE, requested);
    }

    static IntSyncValue createS2CIntSync(boolean clientSide, IntSupplier getter, IntConsumer clientSetter) {
        return clientSide ? new IntSyncValue(getter, clientSetter) : new IntSyncValue(getter);
    }

    static LongSyncValue createS2CLongSync(boolean clientSide, LongSupplier getter, LongConsumer clientSetter) {
        return clientSide ? new LongSyncValue(getter, clientSetter) : new LongSyncValue(getter);
    }

    static BooleanSyncValue createS2CBooleanSync(boolean clientSide, BooleanSupplier getter,
                                                 com.cleanroommc.modularui.utils.BooleanConsumer clientSetter) {
        return clientSide ? new BooleanSyncValue(getter, clientSetter) : new BooleanSyncValue(getter);
    }

    static BigIntSyncValue createTotalPowerSync(ForgeOfGodsData data, boolean clientSide) {
        return clientSide ?
                new BigIntSyncValue(data::getTotalPowerConsumed, data::setTotalPowerConsumed) :
                new BigIntSyncValue(data::getTotalPowerConsumed, null);
    }

    static GenericListSyncHandler<?> createUpgradesListSync(ForgeOfGodsData data, boolean clientSide) {
        return data.getUpgrades().getFullSyncer(clientSide);
    }

    static IntSyncValue createFuelFactorSync(ForgeOfGodsData data, boolean clientSide) {
        if (clientSide) {
            return new IntSyncValue(data::getFuelConsumptionFactor, data::setFuelConsumptionFactor);
        }
        return new IntSyncValue(data::getFuelConsumptionFactor,
                val -> data.setFuelConsumptionFactor(clampFuelFactor(data, val)));
    }

    static IntSyncValue createMaxBatteryChargeSync(ForgeOfGodsData data, boolean clientSide) {
        if (clientSide) {
            return new IntSyncValue(data::getMaxBatteryCharge, data::setMaxBatteryCharge);
        }
        return new IntSyncValue(data::getMaxBatteryCharge, val -> {
            if (data.isUpgradeActive(ForgeOfGodsUpgrade.REC)) {
                data.setMaxBatteryCharge(Math.max(1, val));
            }
        });
    }

    static BooleanSyncValue createShardEjectionSync(ForgeOfGodsData data, boolean clientSide) {
        if (clientSide) {
            return new BooleanSyncValue(data::isGravitonShardEjection, data::setGravitonShardEjection);
        }
        return new BooleanSyncValue(data::isGravitonShardEjection, val -> {
            if (data.isUpgradeActive(ForgeOfGodsUpgrade.END)) {
                data.setGravitonShardEjection(val);
            }
        });
    }

    static StringSyncValue createSelectedStarColorSync(ForgeOfGodsData data, boolean clientSide) {
        if (clientSide) {
            return new StringSyncValue(data::getSelectedStarColor, data::setSelectedStarColor);
        }
        return new StringSyncValue(data::getSelectedStarColor, val -> {
            if (isValidStarColor(data, val)) {
                data.setSelectedStarColor(val);
            }
        });
    }

    static IntSyncValue createStarRotationSpeedSync(ForgeOfGodsData data, boolean clientSide) {
        if (clientSide) {
            return new IntSyncValue(data::getRotationSpeed, data::setRotationSpeed);
        }
        return new IntSyncValue(data::getRotationSpeed, val -> data.setRotationSpeed(clampStarRotationSpeed(val)));
    }

    static IntSyncValue createStarSizeSync(ForgeOfGodsData data, boolean clientSide) {
        if (clientSide) {
            return new IntSyncValue(data::getStarSize, data::setStarSize);
        }
        return new IntSyncValue(data::getStarSize, val -> data.setStarSize(clampStarSize(val)));
    }

    private static ForgeOfGodsSyncValue<IntSyncValue> s2cInt(String syncId, ToIntFunction<ForgeOfGodsData> getter,
                                                             ObjIntConsumer<ForgeOfGodsData> clientSetter) {
        return new ForgeOfGodsSyncValue<>(syncId, hypervisor -> {
            ForgeOfGodsData data = hypervisor.getData();
            return createS2CIntSync(isClientHypervisor(hypervisor),
                    () -> getter.applyAsInt(data), val -> clientSetter.accept(data, val));
        }, true);
    }

    private static ForgeOfGodsSyncValue<LongSyncValue> s2cLong(String syncId, ToLongFunction<ForgeOfGodsData> getter,
                                                               ObjLongConsumer<ForgeOfGodsData> clientSetter) {
        return new ForgeOfGodsSyncValue<>(syncId, hypervisor -> {
            ForgeOfGodsData data = hypervisor.getData();
            return createS2CLongSync(isClientHypervisor(hypervisor),
                    () -> getter.applyAsLong(data), val -> clientSetter.accept(data, val));
        }, true);
    }

    private static ForgeOfGodsSyncValue<BooleanSyncValue> s2cBoolean(String syncId, Predicate<ForgeOfGodsData> getter,
                                                                     ObjBooleanSetter<ForgeOfGodsData> clientSetter) {
        return new ForgeOfGodsSyncValue<>(syncId, hypervisor -> {
            ForgeOfGodsData data = hypervisor.getData();
            return createS2CBooleanSync(isClientHypervisor(hypervisor),
                    () -> getter.test(data), val -> clientSetter.accept(data, val));
        }, true);
    }

    private static <U extends MTEBaseModule> ModuleSyncValue<IntSyncValue, U> s2cModuleInt(
            String syncId, ToIntFunction<U> getter, ObjIntConsumer<U> clientSetter) {
        return new ModuleSyncValue<>(syncId, module -> isClientModule(module) ?
                new IntSyncValue(() -> getter.applyAsInt(module), val -> clientSetter.accept(module, val)) :
                new IntSyncValue(() -> getter.applyAsInt(module)));
    }

    private static <U extends MTEBaseModule> ModuleSyncValue<LongSyncValue, U> s2cModuleLong(
            String syncId, ToLongFunction<U> getter, ObjLongConsumer<U> clientSetter) {
        return new ModuleSyncValue<>(syncId, module -> isClientModule(module) ?
                new LongSyncValue(() -> getter.applyAsLong(module), val -> clientSetter.accept(module, val)) :
                new LongSyncValue(() -> getter.applyAsLong(module)));
    }

    private static <U extends MTEBaseModule> ModuleSyncValue<BooleanSyncValue, U> s2cModuleBoolean(
            String syncId, Predicate<U> getter, ObjBooleanSetter<U> clientSetter) {
        return new ModuleSyncValue<>(syncId, module -> isClientModule(module) ?
                new BooleanSyncValue(() -> getter.test(module), val -> clientSetter.accept(module, val)) :
                new BooleanSyncValue(() -> getter.test(module)));
    }

    @FunctionalInterface
    private interface ObjBooleanSetter<T> {

        void accept(T target, boolean value);
    }

    public static final ForgeOfGodsSyncValue<BooleanSyncValue> STRUCTURE_UPDATE = new ForgeOfGodsSyncValue<>(
        "structureUpdateButton",
        hypervisor -> {
            MutableObject<Boolean> value = new MutableObject<>(false);
            return new BooleanSyncValue(value::getValue, val -> {
                value.setValue(val);
                if (!isClientHypervisor(hypervisor)) {
                    if (hypervisor.getMultiblock() != null) {
                        hypervisor.getMultiblock().refreshStructureFromGui();
                    } else {
                        MTEBaseModule module = hypervisor.getModule(Modules.ANY);
                        if (module != null) {
                            module.refreshStructureFromGui();
                        }
                    }
                }
            });
        },
        true);

    public static final ForgeOfGodsSyncValue<EnumSyncValue<Formatters>> FORMATTER = new ForgeOfGodsSyncValue<>(
        "fog.sync.formatter",
        data -> new EnumSyncValue<>(Formatters.class, data::getFormatter, formatter -> {
            if (formatter != null) {
                data.setFormatter(formatter);
            }
        }));

    public static final HybridSyncValue<BooleanSyncValue> INVERSION = new HybridSyncValue<>(
        "fog.sync.inversion",
        data -> new BooleanSyncValue(data::isInversion),
        module -> new BooleanSyncValue(module::getInversionConfig));

    public static final ForgeOfGodsSyncValue<IntSyncValue> RING_AMOUNT = s2cInt(
        "fog.sync.ring_amount",
        ForgeOfGodsData::getRingAmount,
        ForgeOfGodsData::setRingAmount);

    public static final ForgeOfGodsSyncValue<EnumSyncValue<Fuels>> SELECTED_FUEL = new ForgeOfGodsSyncValue<>(
        "fog.sync.selected_fuel",
        data -> new EnumSyncValue<>(Fuels.class, () -> Fuels.getFromData(data), fuel -> {
            if (fuel != null) {
                fuel.select(data);
            }
        }));

    public static final ForgeOfGodsSyncValue<LongSyncValue> FUEL_CONSUMPTION = s2cLong(
        "fog.sync.fuel_consumption",
        ForgeOfGodsData::getFuelConsumption,
        ForgeOfGodsData::setFuelConsumption);

    public static final ForgeOfGodsSyncValue<IntSyncValue> FUEL_FACTOR = new ForgeOfGodsSyncValue<>(
        "fog.sync.fuel_factor",
        hypervisor -> createFuelFactorSync(hypervisor.getData(), isClientHypervisor(hypervisor)),
        true);

    public static final ForgeOfGodsSyncValue<IntSyncValue> NEEDED_STARTUP_FUEL = s2cInt(
        "fog.sync.needed_startup_fuel",
        ForgeOfGodsData::getNeededStartupFuel,
        ForgeOfGodsData::setNeededStartupFuel);

    public static final ForgeOfGodsSyncValue<IntSyncValue> FUEL_AMOUNT = s2cInt(
        "fog.sync.fuel_amount",
        ForgeOfGodsData::getStellarFuelAmount,
        ForgeOfGodsData::setStellarFuelAmount);

    public static final ForgeOfGodsSyncValue<BooleanSyncValue> BATTERY_CHARGING = new ForgeOfGodsSyncValue<>(
        "fog.sync.battery_charging",
        data -> new BooleanSyncValue(data::isBatteryCharging, data::setBatteryCharging));

    public static final ForgeOfGodsSyncValue<IntSyncValue> INTERNAL_BATTERY = s2cInt(
        "fog.sync.internal_battery",
        ForgeOfGodsData::getInternalBattery,
        ForgeOfGodsData::setInternalBattery);

    public static final ForgeOfGodsSyncValue<IntSyncValue> MAX_BATTERY_CHARGE = new ForgeOfGodsSyncValue<>(
        "fog.sync.max_battery_charge",
        hypervisor -> createMaxBatteryChargeSync(hypervisor.getData(), isClientHypervisor(hypervisor)),
        true);

    public static final ForgeOfGodsSyncValue<BooleanSyncValue> SHARD_EJECTION = new ForgeOfGodsSyncValue<>(
        "fog.sync.shard_ejection",
        hypervisor -> createShardEjectionSync(hypervisor.getData(), isClientHypervisor(hypervisor)),
        true);

    public static final ForgeOfGodsSyncValue<IntSyncValue> AVAILABLE_GRAVITON_SHARDS = s2cInt(
        "fog.sync.available_graviton_shards",
        ForgeOfGodsData::getGravitonShardsAvailable,
        ForgeOfGodsData::setGravitonShardsAvailable);

    public static final ForgeOfGodsSyncValue<EnumSyncValue<ForgeOfGodsUpgrade>> UPGRADE_CLICKED = new ForgeOfGodsSyncValue<>(
        "fog.sync.upgrade_clicked",
        data -> {
            MutableInt i = new MutableInt();
            return new EnumSyncValue<>(
                ForgeOfGodsUpgrade.class,
                () -> ForgeOfGodsUpgrade.VALUES[i.intValue()],
                val -> {
                    if (val != null) {
                        i.setValue(val.ordinal());
                    }
                });
        });

    public static final ForgeOfGodsSyncValue<GenericListSyncHandler<?>> UPGRADES_LIST = new ForgeOfGodsSyncValue<>(
        "fog.sync.upgrades_list",
        hypervisor -> createUpgradesListSync(hypervisor.getData(), isClientHypervisor(hypervisor)),
        true);

    public static final ForgeOfGodsSyncValue<BooleanSyncValue> SECRET_UPGRADE = new ForgeOfGodsSyncValue<>(
        "fog.sync.secret_upgrade",
        data -> new BooleanSyncValue(data::isSecretUpgrade, data::setSecretUpgrade));

    public static final ForgeOfGodsSyncValue<EnumSyncValue<Milestones>> MILESTONE_CLICKED = new ForgeOfGodsSyncValue<>(
        "fog.sync.milestone_clicked",
        data -> {
            MutableInt i = new MutableInt();
            return new EnumSyncValue<>(
                Milestones.class,
                () -> Milestones.VALUES[i.intValue()],
                val -> {
                    if (val != null) {
                        i.setValue(val.ordinal());
                    }
                });
        });

    public static final ForgeOfGodsSyncValue<BigIntSyncValue> TOTAL_POWER_CONSUMED = new ForgeOfGodsSyncValue<>(
        "fog.sync.total_power_consumed",
        hypervisor -> createTotalPowerSync(hypervisor.getData(), isClientHypervisor(hypervisor)),
        true);

    public static final ForgeOfGodsSyncValue<LongSyncValue> TOTAL_RECIPES_PROCESSED = s2cLong(
        "fog.sync.total_recipes_processed",
        ForgeOfGodsData::getTotalRecipesProcessed,
        ForgeOfGodsData::setTotalRecipesProcessed);

    public static final ForgeOfGodsSyncValue<LongSyncValue> TOTAL_FUEL_CONSUMED = s2cLong(
        "fog.sync.total_fuel_consumed",
        ForgeOfGodsData::getTotalFuelConsumed,
        ForgeOfGodsData::setTotalFuelConsumed);

    public static final ForgeOfGodsSyncValue<IntSyncValue> MILESTONE_CHARGE_LEVEL = s2cInt(
        "fog.sync.milestone_charge_level",
        data -> data.getMilestoneProgress(0),
        (data, val) -> data.setMilestoneProgress(0, val));
    public static final ForgeOfGodsSyncValue<FloatSyncValue> MILESTONE_CHARGE_PROGRESS = new ForgeOfGodsSyncValue<>(
        "fog.sync.milestone_charge_progress",
        hypervisor -> {
            ForgeOfGodsData data = hypervisor.getData();
            return isClientHypervisor(hypervisor) ?
                    new FloatSyncValue(data::getPowerMilestonePercentage, data::setPowerMilestonePercentage) :
                    new FloatSyncValue(data::getPowerMilestonePercentage);
        },
        true);
    public static final ForgeOfGodsSyncValue<FloatSyncValue> MILESTONE_CHARGE_PROGRESS_INVERTED = new ForgeOfGodsSyncValue<>(
        "fog.sync.milestone_charge_progress_inverted",
        hypervisor -> {
            ForgeOfGodsData data = hypervisor.getData();
            return isClientHypervisor(hypervisor) ?
                    new FloatSyncValue(data::getInvertedPowerMilestonePercentage,
                            data::setInvertedPowerMilestonePercentage) :
                    new FloatSyncValue(data::getInvertedPowerMilestonePercentage);
        },
        true);

    public static final ForgeOfGodsSyncValue<IntSyncValue> MILESTONE_CONVERSION_LEVEL = s2cInt(
        "fog.sync.milestone_conversion_level",
        data -> data.getMilestoneProgress(1),
        (data, val) -> data.setMilestoneProgress(1, val));
    public static final ForgeOfGodsSyncValue<FloatSyncValue> MILESTONE_CONVERSION_PROGRESS = new ForgeOfGodsSyncValue<>(
        "fog.sync.milestone_conversion_progress",
        hypervisor -> {
            ForgeOfGodsData data = hypervisor.getData();
            return isClientHypervisor(hypervisor) ?
                    new FloatSyncValue(data::getRecipeMilestonePercentage, data::setRecipeMilestonePercentage) :
                    new FloatSyncValue(data::getRecipeMilestonePercentage);
        },
        true);
    public static final ForgeOfGodsSyncValue<FloatSyncValue> MILESTONE_CONVERSION_PROGRESS_INVERTED = new ForgeOfGodsSyncValue<>(
        "fog.sync.milestone_conversion_progress_inverted",
        hypervisor -> {
            ForgeOfGodsData data = hypervisor.getData();
            return isClientHypervisor(hypervisor) ?
                    new FloatSyncValue(data::getInvertedRecipeMilestonePercentage,
                            data::setInvertedRecipeMilestonePercentage) :
                    new FloatSyncValue(data::getInvertedRecipeMilestonePercentage);
        },
        true);

    public static final ForgeOfGodsSyncValue<IntSyncValue> MILESTONE_CATALYST_LEVEL = s2cInt(
        "fog.sync.milestone_catalyst_level",
        data -> data.getMilestoneProgress(2),
        (data, val) -> data.setMilestoneProgress(2, val));
    public static final ForgeOfGodsSyncValue<FloatSyncValue> MILESTONE_CATALYST_PROGRESS = new ForgeOfGodsSyncValue<>(
        "fog.sync.milestone_catalyst_progress",
        hypervisor -> {
            ForgeOfGodsData data = hypervisor.getData();
            return isClientHypervisor(hypervisor) ?
                    new FloatSyncValue(data::getFuelMilestonePercentage, data::setFuelMilestonePercentage) :
                    new FloatSyncValue(data::getFuelMilestonePercentage);
        },
        true);
    public static final ForgeOfGodsSyncValue<FloatSyncValue> MILESTONE_CATALYST_PROGRESS_INVERTED = new ForgeOfGodsSyncValue<>(
        "fog.sync.milestone_catalyst_progress_inverted",
        hypervisor -> {
            ForgeOfGodsData data = hypervisor.getData();
            return isClientHypervisor(hypervisor) ?
                    new FloatSyncValue(data::getInvertedFuelMilestonePercentage,
                            data::setInvertedFuelMilestonePercentage) :
                    new FloatSyncValue(data::getInvertedFuelMilestonePercentage);
        },
        true);

    public static final ForgeOfGodsSyncValue<IntSyncValue> MILESTONE_COMPOSITION_LEVEL = s2cInt(
        "fog.sync.milestone_composition_level",
        data -> data.getMilestoneProgress(3),
        (data, val) -> data.setMilestoneProgress(3, val));
    public static final ForgeOfGodsSyncValue<FloatSyncValue> MILESTONE_COMPOSITION_PROGRESS = new ForgeOfGodsSyncValue<>(
        "fog.sync.milestone_composition_progress",
        hypervisor -> {
            ForgeOfGodsData data = hypervisor.getData();
            return isClientHypervisor(hypervisor) ?
                    new FloatSyncValue(data::getStructureMilestonePercentage, data::setStructureMilestonePercentage) :
                    new FloatSyncValue(data::getStructureMilestonePercentage);
        },
        true);
    public static final ForgeOfGodsSyncValue<FloatSyncValue> MILESTONE_COMPOSITION_PROGRESS_INVERTED = new ForgeOfGodsSyncValue<>(
        "fog.sync.milestone_composition_progress_inverted",
        hypervisor -> {
            ForgeOfGodsData data = hypervisor.getData();
            return isClientHypervisor(hypervisor) ?
                    new FloatSyncValue(data::getInvertedStructureMilestonePercentage,
                            data::setInvertedStructureMilestonePercentage) :
                    new FloatSyncValue(data::getInvertedStructureMilestonePercentage);
        },
        true);

    public static final ForgeOfGodsSyncValue<GenericSyncValue<ForgeOfGodsStarColor>> STAR_COLOR_CLICKED = new ForgeOfGodsSyncValue<>(
        "fog.sync.star_color_clicked",
        data -> {
            MutableObject<ForgeOfGodsStarColor> mut = new MutableObject<>(data.getStarColors().newTemplateColor());

            return new GenericSyncValue<>(ForgeOfGodsStarColor.class,
                mut::getValue,
                mut::setValue,
                ForgeOfGodsStarColor::readFromBuffer,
                ForgeOfGodsStarColor::writeToBuffer, null, null, false) {

                @Override
                public void setValue(ForgeOfGodsStarColor value, boolean setSource, boolean sync) {
                    if (value == null) {
                        value = data.getStarColors().newTemplateColor();
                    }
                    super.setValue(value, setSource, sync);
                }
            };
        });

    public static final ForgeOfGodsSyncValue<IntSyncValue> STAR_COLOR_EDITING_INDEX = new ForgeOfGodsSyncValue<>(
        "fog.sync.star_color_editing_index",
        data -> {
            MutableInt i = new MutableInt(-1);
            return new IntSyncValue(i::intValue,
                    val -> i.setValue(MathHelper.clamp(val, -1, Math.max(-1, data.getStarColors().size() - 1))));
        });

    public static final ForgeOfGodsSyncValue<StringSyncValue> SELECTED_STAR_COLOR = new ForgeOfGodsSyncValue<>(
        "fog.sync.selected_star_color",
        hypervisor -> createSelectedStarColorSync(hypervisor.getData(), isClientHypervisor(hypervisor)),
        true);

    public static final ForgeOfGodsSyncValue<GenericListSyncHandler<ForgeOfGodsStarColor>> STAR_COLORS = new ForgeOfGodsSyncValue<>(
        "fog.sync.star_colors",
        data -> data.getStarColors().getSyncer());

    public static final ForgeOfGodsSyncValue<IntSyncValue> STAR_ROTATION_SPEED = new ForgeOfGodsSyncValue<>(
        "fog.sync.star_rotation_speed",
        hypervisor -> createStarRotationSpeedSync(hypervisor.getData(), isClientHypervisor(hypervisor)),
        true);

    public static final ForgeOfGodsSyncValue<IntSyncValue> STAR_SIZE = new ForgeOfGodsSyncValue<>(
        "fog.sync.star_size",
        hypervisor -> createStarSizeSync(hypervisor.getData(), isClientHypervisor(hypervisor)),
        true);

    public static final ForgeOfGodsSyncValue<BooleanSyncValue> RENDERER_DISABLED = s2cBoolean(
        "fog.sync.renderer_disabled",
        ForgeOfGodsData::isRendererDisabled,
        ForgeOfGodsData::setRendererDisabled);

    public static final ForgeOfGodsSyncValue<BooleanSyncValue> RENDER_ACTIVE = s2cBoolean(
        "fog.sync.render_active",
        ForgeOfGodsData::isRenderActive,
        ForgeOfGodsData::setRenderActive);

    public static final ModuleSyncValue<BooleanSyncValue, MTEBaseModule> CONNECTION_STATUS = s2cModuleBoolean(
        "fog.sync.connection_status",
        MTEBaseModule::isConnected,
        MTEBaseModule::setConnected);

    public static final ModuleSyncValue<BooleanSyncValue, MTESmeltingModule> SMELTING_MODE = new ModuleSyncValue<>(
        "fog.sync.smelting_mode",
        module -> new BooleanSyncValue(module::isFurnaceModeOn, module::setFurnaceMode));
    public static final ModuleSyncValue<BooleanSyncValue, MTESmeltingModule> SMELTING_RECIPE_MAP_ROUTING = new ModuleSyncValue<>(
        "fog.sync.smelting_recipe_map_routing",
        module -> new BooleanSyncValue(module::isRecipeMapPatternRoutingEnabled,
            module::setRecipeMapPatternRoutingEnabled));

    public static final ModuleSyncValue<IntSyncValue, MTEPlasmaModule> DEBUG_PLASMA_PARALLEL = s2cModuleInt(
        "fog.sync.debug_plasma_parallel",
        MTEPlasmaModule::getInputMaxParallel,
        MTEPlasmaModule::setInputMaxParallel);

    public static final ModuleSyncValue<IntSyncValue, MTEPlasmaModule> DEBUG_FUSION_TIER = s2cModuleInt(
        "fog.sync.debug_fusion_tier",
        MTEPlasmaModule::getPlasmaTier,
        MTEPlasmaModule::setPlasmaTier);

    public static final ModuleSyncValue<BooleanSyncValue, MTEPlasmaModule> DEBUG_MULTI_STEP = s2cModuleBoolean(
        "fog.sync.debug_multi_step",
        MTEPlasmaModule::isMultiStepPlasma,
        MTEPlasmaModule::setMultiStepPlasma);

    public static final ModuleSyncValue<BooleanSyncValue, MTEExoticModule> MAGMATTER_CAPABLE = s2cModuleBoolean(
        "fog.sync.magmatter_capable",
        MTEExoticModule::isMagmatterCapable,
        MTEExoticModule::setMagmatterCapable);

    public static final ModuleSyncValue<BooleanSyncValue, MTEExoticModule> MAGMATTER_MODE = new ModuleSyncValue<>(
        "fog.sync.magmatter_mode",
        module -> isClientModule(module) ?
                new BooleanSyncValue(module::isMagmatterModeOn, module::setMagmatterMode) :
                new BooleanSyncValue(module::isMagmatterModeOn, val -> {
                    if (module.isMagmatterCapable()) {
                        module.setMagmatterMode(val);
                    }
                }));

    public static final ModuleSyncValue<LongSyncValue, MTEExoticModule> EXOTIC_INPUTS_TICKER = s2cModuleLong(
        "fog.sync.exotic_inputs_ticker",
        MTEExoticModule::getTicker,
        MTEExoticModule::setTicker);

    public static final ModuleSyncValue<IntSyncValue, MTEBaseModule> MODULE_CALCULATED_MAX_PARALLEL = s2cModuleInt(
        "fog.sync.module_calculated_max_parallel",
        MTEBaseModule::getCalculatedMaxParallel,
        MTEBaseModule::setCalculatedMaxParallel);

    public static final ModuleSyncValue<IntSyncValue, MTEBaseModule> MODULE_SET_MAX_PARALLEL = new ModuleSyncValue<>(
        "fog.sync.module_set_max_parallel",
        module -> isClientModule(module) ?
                new IntSyncValue(module::getPowerPanelMaxParallel, module::setPowerPanelMaxParallel) :
                new IntSyncValue(module::getPowerPanelMaxParallel,
                        val -> module.setPowerPanelMaxParallel(clampModuleParallel(val,
                                module.getCalculatedMaxParallel(), module.isAlwaysMaxParallel()))));

    public static final ModuleSyncValue<BooleanSyncValue, MTEBaseModule> MODULE_ALWAYS_MAX_PARALLEL = new ModuleSyncValue<>(
        "fog.sync.module_always_max_parallel",
        module -> new BooleanSyncValue(module::isAlwaysMaxParallel, module::setAlwaysMaxParallel));

    public static final ModuleSyncValue<LongSyncValue, MTEBaseModule> MODULE_PROCESSING_VOLTAGE = new ModuleSyncValue<>(
        "fog.sync.module_processing_voltage",
        module -> isClientModule(module) ?
                new LongSyncValue(module::getProcessingVoltage, module::setProcessingVoltage) :
                new LongSyncValue(module::getProcessingVoltage, val -> {
                    if (module.isVoltageConfig()) {
                        module.setProcessingVoltage(clampModuleProcessingVoltage(val));
                    }
                }));

    public static final ModuleSyncValue<BooleanSyncValue, MTEBaseModule> MODULE_VOLTAGE_CONFIG = s2cModuleBoolean(
        "fog.sync.module_voltage_config",
        MTEBaseModule::getVoltageConfig,
        MTEBaseModule::setVoltageConfig);

    public static final ModuleSyncValue<GenericListSyncHandler<ItemStack>, MTEExoticModule> EXOTIC_INPUTS = new ModuleSyncValue<>(
        "fog.sync.exotic_inputs",
        module -> module.getInputsSyncer());

    public static final ModuleSyncValue<GenericListSyncHandler<ItemStack>, MTEExoticModule> EXOTIC_POSSIBLE_INPUTS = new ModuleSyncValue<>(
        "fog.sync.exotic_possible_inputs",
        module -> module.getPossibleInputsSyncer());

    public static final ForgeOfGodsSyncValue<StringSyncValue> MANUAL_INSERTION_MODULE = new ForgeOfGodsSyncValue<>(
        "fog.sync.manual_insertion_module",
        data -> {
            MutableObject<String> mut = new MutableObject<>(Modules.SMELTING.getModuleId());
            return new StringSyncValue(mut::getValue, mut::setValue);
        });

    public static final ForgeOfGodsSyncValue<EnumSyncValue<UpgradeType>> MANUAL_INSERTION_UPGRADE_TYPE = new ForgeOfGodsSyncValue<>(
        "fog.sync.manual_insertion_upgrade_type",
        data -> {
            MutableObject<UpgradeType> mut = new MutableObject<>(UpgradeType.VALUES[0]);
            return new EnumSyncValue<>(
                UpgradeType.class,
                mut::getValue,
                val -> {
                    if (val != null) {
                        mut.setValue(val);
                    }
                });
        });

    public static final ForgeOfGodsSyncValue<EnumSyncValue<UpgradeColor>> MANUAL_INSERTION_UPGRADE_COLOR = new ForgeOfGodsSyncValue<>(
        "fog.sync.manual_insertion_upgrade_color",
        data -> {
            MutableObject<UpgradeColor> mut = new MutableObject<>(UpgradeColor.VALUES[0]);
            return new EnumSyncValue<>(
                UpgradeColor.class,
                mut::getValue,
                val -> {
                    if (val != null) {
                        mut.setValue(val);
                    }
                });
        });

    public static final ForgeOfGodsSyncValue<IntSyncValue> MANUAL_INSERTION_AMOUNT = new ForgeOfGodsSyncValue<>(
        "fog.sync.manual_insertion_amount",
        data -> {
            MutableInt i = new MutableInt(1);
            return new IntSyncValue(i::intValue, val -> i.setValue(Math.max(1, val)));
        });

    public static final ForgeOfGodsSyncValue<StringSyncValue> UPGRADE_TREE_MODULE = new ForgeOfGodsSyncValue<>(
        "fog.sync.upgrade_tree_module",
        data -> {
            MutableObject<String> mut = new MutableObject<>(Modules.SMELTING.getModuleId());
            return new StringSyncValue(mut::getValue, mut::setValue);
        });

    public static final ForgeOfGodsSyncValue<EnumSyncValue<UpgradeType>> UPGRADE_TREE_CLICKED = new ForgeOfGodsSyncValue<>(
        "fog.sync.upgrade_tree_clicked",
        data -> {
            MutableObject<UpgradeType> mut = new MutableObject<>(UpgradeType.VALUES[0]);
            return new EnumSyncValue<>(
                UpgradeType.class,
                mut::getValue,
                val -> {
                    if (val != null) {
                        mut.setValue(val);
                    }
                });
        });

    public static final ForgeOfGodsSyncValue<EnumSyncValue<UpgradeColor>> INDIVIDUAL_UPGRADE_COLOR = new ForgeOfGodsSyncValue<>(
        "fog.sync.individual_upgrade_color",
        data -> {
            MutableObject<UpgradeColor> mut = new MutableObject<>(UpgradeColor.VALUES[0]);
            return new EnumSyncValue<>(
                UpgradeColor.class,
                mut::getValue,
                val -> {
                    if (val != null) {
                        mut.setValue(val);
                    }
                });
        });
}
