package gregtech.common.metatileentities.multi.electric;

import gregtech.api.capability.IOpticalComputationProvider;

import java.util.ArrayList;
import java.util.Collection;

/**
 * Pure, stateless routing and energy helpers for {@link MetaTileEntityNetworkSwitch},
 * {@link MetaTileEntityOpticalRepeater}, and {@link MetaTileEntityDataBank}.
 */
public final class OpticalComputationRoutingHelper {

    private OpticalComputationRoutingHelper() {}

    public static int calculateDataBankEUt(int receivers, int transmitters, int regulars,
                                           int eutPerHatch, int eutPerHatchChained) {
        int safeReceivers = Math.max(0, receivers);
        int safeTransmitters = Math.max(0, transmitters);
        int safeRegulars = Math.max(0, regulars);
        int eutPerHatchToUse = safeReceivers > 0 ? eutPerHatchChained : eutPerHatch;
        if (eutPerHatchToUse <= 0) {
            return 0;
        }
        long totalHatches = (long) safeReceivers + safeTransmitters + safeRegulars;
        return (int) Math.min(Integer.MAX_VALUE, totalHatches * eutPerHatchToUse);
    }

    public static int calculateSwitchEUt(int receivers, int transmitters, int eutPerHatch) {
        if (eutPerHatch <= 0) {
            return 0;
        }
        long totalHatches = (long) Math.max(0, receivers) + Math.max(0, transmitters);
        return (int) Math.min(Integer.MAX_VALUE, totalHatches * eutPerHatch);
    }

    public static int routeRequestCWUt(int cwut, boolean simulate,
                                       Collection<? extends IOpticalComputationProvider> providers,
                                       Collection<IOpticalComputationProvider> seen,
                                       boolean requireBridge) {
        if (cwut <= 0 || providers.isEmpty()) {
            return 0;
        }
        Collection<IOpticalComputationProvider> bridgeSeen = requireBridge ? new ArrayList<>(seen) : null;
        int remaining = cwut;
        long allocatedTotal = 0L;
        for (IOpticalComputationProvider provider : providers) {
            if (remaining <= 0) {
                break;
            }
            if (requireBridge) {
                if (!provider.canBridge(bridgeSeen)) {
                    continue;
                }
            } else if (seen.contains(provider)) {
                continue;
            }
            int provided = provider.requestCWUt(remaining, simulate, seen);
            if (provided <= 0) {
                continue;
            }
            int accepted = Math.min(provided, remaining);
            allocatedTotal += accepted;
            remaining -= accepted;
        }
        return (int) Math.min(Integer.MAX_VALUE, allocatedTotal);
    }

    public static int aggregateMaxCWUt(Collection<? extends IOpticalComputationProvider> providers,
                                       Collection<IOpticalComputationProvider> seen,
                                       boolean requireBridge) {
        if (providers.isEmpty()) {
            return 0;
        }
        Collection<IOpticalComputationProvider> bridgeSeen = requireBridge ? new ArrayList<>(seen) : null;
        long total = 0L;
        for (IOpticalComputationProvider provider : providers) {
            if (requireBridge) {
                if (!provider.canBridge(bridgeSeen)) {
                    continue;
                }
            } else if (seen.contains(provider)) {
                continue;
            }
            int max = provider.getMaxCWUt(seen);
            if (max > 0) {
                total += max;
            }
        }
        return (int) Math.min(Integer.MAX_VALUE, total);
    }

    public static boolean canAnyBridge(Collection<? extends IOpticalComputationProvider> providers,
                                       Collection<IOpticalComputationProvider> seen,
                                       boolean emptyResult, boolean skipSeenProvider) {
        if (providers.isEmpty()) {
            return emptyResult;
        }
        for (IOpticalComputationProvider provider : providers) {
            if (skipSeenProvider && seen.contains(provider)) {
                continue;
            }
            if (provider.canBridge(seen)) {
                return true;
            }
        }
        return false;
    }

    public static boolean hasNonBridgingProvider(Collection<? extends IOpticalComputationProvider> providers) {
        if (providers.isEmpty()) {
            return false;
        }
        Collection<IOpticalComputationProvider> seen = new ArrayList<>();
        for (IOpticalComputationProvider provider : providers) {
            if (!provider.canBridge(seen)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isRepeaterForwarding(int computationInputs, int computationOutputs,
                                               int dataInputs, int dataOutputs) {
        return (computationInputs > 0 && computationOutputs > 0) || (dataInputs > 0 && dataOutputs > 0);
    }
}
