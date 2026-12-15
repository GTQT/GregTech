package gregtech.testutil;

import gregtech.api.GTValues;
import gregtech.api.capability.IHPCAComputationProvider;
import gregtech.api.capability.IOpticalComputationHatch;
import gregtech.api.capability.IOpticalComputationProvider;
import gregtech.api.capability.IQCComponentHatch;
import gregtech.api.capability.IQCUncertaintyHatch;
import gregtech.api.capability.QCComponentStats;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;
import gregtech.api.pattern.FormedStructureView;
import gregtech.api.pattern.StructureCheckResult;
import gregtech.common.metatileentities.multi.electric.MetaTileEntityHPCA;
import gregtech.common.metatileentities.multi.electric.MetaTileEntityNetworkSwitch;
import gregtech.common.metatileentities.multi.electric.MetaTileEntityOpticalRepeater;
import gregtech.common.metatileentities.multi.electric.MetaTileEntityQuantumComputer;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityCloudComputationHatch;

import net.minecraft.util.ResourceLocation;

import org.jetbrains.annotations.NotNull;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public final class ComputationGraphTestSupport {

    private ComputationGraphTestSupport() {}

    public static FormedStructureView emptyView() {
        return FormedStructureView.fromCheckResult(StructureCheckResult.fromActiveGraphDefinition(
                true, null, null, null, Collections.emptyMap(), Collections.emptyMap(), false, null, null, null));
    }

    public static MetaTileEntityHPCA hpca(int cwut, boolean bridge) {
        return new TestHpca(cwut, bridge);
    }

    public static MetaTileEntityQuantumComputer quantumComputer(int cwut) {
        return new TestQc(cwut);
    }

    public static MetaTileEntityNetworkSwitch netSwitch(List<IOpticalComputationHatch> rx) {
        return new TestSwitch(rx);
    }

    public static MetaTileEntityOpticalRepeater repeater(List<IOpticalComputationHatch> rx) {
        return new TestRepeater(rx);
    }

    public static IOpticalComputationHatch opticalRx(IOpticalComputationProvider target, int hash) {
        return new OpticalRx(target, hash);
    }

    public static final class TestCloudHatch extends MetaTileEntityCloudComputationHatch {
        private final UUID owner;
        private final MultiblockControllerBase ctrl;
        private final int hash;

        public TestCloudHatch(UUID owner, int tier, boolean up, MultiblockControllerBase ctrl, int ch, int hash) {
            super(new ResourceLocation("gregtech", "test_g_cloud_" + up + "_" + tier), tier, up);
            setChannelId(ch);
            this.owner = owner;
            this.ctrl = ctrl;
            this.hash = hash;
        }

        @Override public UUID getOwnerGT() { return owner; }
        @Override public MultiblockControllerBase getController() { return ctrl; }
        @Override public void markDirty() {}
        @Override public int hashCode() { return hash; }
    }

    private static final class OpticalRx implements IOpticalComputationHatch {
        private final IOpticalComputationProvider target;
        private final int hash;
        OpticalRx(IOpticalComputationProvider target, int hash) { this.target = target; this.hash = hash; }
        @Override public boolean isTransmitter() { return false; }
        @Override public int hashCode() { return hash; }
        @Override public int requestCWUt(int cwut, boolean sim, @NotNull Collection<IOpticalComputationProvider> seen) {
            seen.add(this);
            return seen.contains(target) ? 0 : target.requestCWUt(cwut, sim, seen);
        }
        @Override public int getMaxCWUt(@NotNull Collection<IOpticalComputationProvider> seen) {
            seen.add(this);
            return seen.contains(target) ? 0 : target.getMaxCWUt(seen);
        }
        @Override public boolean canBridge(@NotNull Collection<IOpticalComputationProvider> seen) {
            seen.add(this);
            return !seen.contains(target) && target.canBridge(seen);
        }
    }

    private static final class TestHpca extends MetaTileEntityHPCA {
        private final List<IHPCAComputationProvider> comps;
        TestHpca(int cwut, boolean bridge) {
            super(new ResourceLocation("gregtech", "test_hpca"));
            IHPCAComputationProvider c = mock(IHPCAComputationProvider.class);
            when(c.getCWUPerTick()).thenReturn(cwut);
            when(c.isBridge()).thenReturn(bridge);
            this.comps = Collections.singletonList(c);
            formStructure(emptyView());
        }
        @Override public boolean isStructureFormed() { return true; }
        @Override public boolean isActive() { return true; }
        @Override public boolean isWorkingEnabled() { return true; }
        @Override public boolean hasMaintenanceMechanics() { return false; }
        @SuppressWarnings("unchecked")
        @Override public <T> List<T> getAbilities(MultiblockAbility<T> a) {
            return a == MultiblockAbility.HPCA_COMPONENT ? (List<T>) comps : Collections.emptyList();
        }
    }

    private static final class TestQc extends MetaTileEntityQuantumComputer {
        private final List<IQCComponentHatch> racks;
        private final List<IQCUncertaintyHatch> unc;
        TestQc(int cwut) {
            super(new ResourceLocation("gregtech", "test_qc"));
            IQCComponentHatch r = mock(IQCComponentHatch.class);
            when(r.getComputingStats()).thenReturn(Collections.singletonList(new QCComponentStats(cwut, 0)));
            IQCUncertaintyHatch u = mock(IQCUncertaintyHatch.class);
            when(u.isResolved()).thenReturn(true);
            this.racks = Collections.singletonList(r);
            this.unc = Collections.singletonList(u);
            formStructure(emptyView());
        }
        @Override public boolean isStructureFormed() { return true; }
        @Override public boolean isActive() { return true; }
        @Override public boolean isWorkingEnabled() { return true; }
        @Override public boolean hasMaintenanceMechanics() { return false; }
        @SuppressWarnings("unchecked")
        @Override public <T> List<T> getAbilities(MultiblockAbility<T> a) {
            if (a == MultiblockAbility.QC_COMPONENT) return (List<T>) racks;
            return a == MultiblockAbility.QC_UNCERTAINTY ? (List<T>) unc : Collections.emptyList();
        }
    }

    private static final class TestSwitch extends MetaTileEntityNetworkSwitch {
        private final List<IOpticalComputationHatch> rx;
        TestSwitch(List<IOpticalComputationHatch> rx) {
            super(new ResourceLocation("gregtech", "test_sw"));
            this.rx = rx;
            formStructure(emptyView());
        }
        @Override public boolean isStructureFormed() { return true; }
        @Override public boolean isActive() { return true; }
        @Override public boolean hasMaintenanceMechanics() { return false; }
        @SuppressWarnings("unchecked")
        @Override public <T> List<T> getAbilities(MultiblockAbility<T> a) {
            return a == MultiblockAbility.COMPUTATION_DATA_RECEPTION ? (List<T>) rx : Collections.emptyList();
        }
    }

    private static final class TestRepeater extends MetaTileEntityOpticalRepeater {
        private final List<IOpticalComputationHatch> rx;
        TestRepeater(List<IOpticalComputationHatch> rx) {
            super(new ResourceLocation("gregtech", "test_rep"));
            this.rx = rx;
            formStructure(emptyView());
        }
        @Override public boolean isStructureFormed() { return true; }
        @SuppressWarnings("unchecked")
        @Override public <T> List<T> getAbilities(MultiblockAbility<T> a) {
            return a == MultiblockAbility.COMPUTATION_DATA_RECEPTION ? (List<T>) rx : Collections.emptyList();
        }
    }
}
