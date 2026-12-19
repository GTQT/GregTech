package gregtech.api.metatileentity.multiblock.nuclear.fission;

import gregtech.api.metatileentity.multiblock.nuclear.fission.components.ControlRod;
import gregtech.api.metatileentity.multiblock.nuclear.fission.components.CoolantChannel;
import gregtech.api.metatileentity.multiblock.nuclear.fission.components.FuelRod;
import gregtech.api.metatileentity.multiblock.nuclear.fission.components.ReactorComponent;
import gregtech.common.ConfigHolder;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class FissionReactor {

    /**
     * The gas constant in J * K^-1 * mol^-1 if you want to use a different set of units prepare thy life to become the
     * worst of nightmares
     */
    public static final double R = 8.31446261815324;
    /**
     * Standard pressure in Pascal, corresponds to one standard atmosphere
     */
    public static final double standardPressure = 101325;

    /**
     * The starting temperature of the reactor in Kelvin
     */
    public static final double roomTemperature = 273;

    /**
     * Boiling point of air at standard pressure in Kelvin
     */
    public static final double airBoilingPoint = 78.8;
    public static final double MIN_CONTROL_ROD_INSERTION = 0.001;
    public static final double MAX_CONTROL_ROD_INSERTION = 1.0;
    public static final double DEFAULT_MAX_TEMPERATURE = 2000;

    private final ReactorComponent[][] reactorLayout;
    private final List<FuelRod> fuelRods;
    private final List<ControlRod> controlRods;
    private final List<CoolantChannel> coolantChannels;
    private final List<ControlRod> effectiveControlRods;

    private double k;

    private double controlRodFactor;

    public double kEff; // criticality value, based on k

    /**
     * Integers used on variables with direct player control for easier adjustments (normalize this to 0,1)
     */
    public double controlRodInsertion;
    private final int reactorDepth;
    private final double reactorRadius;

    private boolean moderatorTipped; // set by the type of control rod in the reactor(prepInitialConditions)

    /**
     * Megawatts
     */
    public double power;

    /**
     * Temperature of the reactor
     */
    public double temperature = roomTemperature;
    public double pressure = standardPressure;
    private final double exteriorPressure = standardPressure;
    /**
     * Temperature of boiling point in kelvin at standard pressure Determined by a weighted sum of the individual
     * coolant boiling points in {@link FissionReactor#prepareInitialConditions()}
     */
    private double coolantBoilingPointStandardPressure;

    /**
     * Average temperature of the coolant in kelvin as coolant exits the reactor.
     */
    private double coolantExitTemperature;

    private double prevTemperature;

    /**
     * Latent heat of vaporization in J/mol Determined by a weighted sum of the individual heats of vaporization in
     * {@link FissionReactor#prepareInitialConditions()}
     */
    private double coolantHeatOfVaporization;
    /**
     * Equilibrium temperature in kelvin Determined by a weighted sum of the individual coolant temperatures in
     * {@link FissionReactor#prepareInitialConditions()}
     */
    private double coolantBaseTemperature;
    public double fuelDepletion = -1;
    private double neutronPoisonAmount; // can kill reactor if power is lowered and this value is high
    private double decayProductsAmount;
    private final double envTemperature = roomTemperature; // maybe gotten from config per dim
    public double accumulatedHydrogen;
    private double weightedGenerationTime = 2; // The mean generation time in seconds, accounting for delayed neutrons

    public double maxTemperature = DEFAULT_MAX_TEMPERATURE;
    // Pascals
    public double maxPressure = 15000000;
    // In MW apparently
    public double maxPower = 3; // determined by the amount of fuel in reactor and neutron matrices
    public static double zircaloyHydrogenReactionTemperature = 1500;

    private final double surfaceArea;
    public static double thermalConductivity = 45; // 45 W/(m K), for steel
    public static double wallThickness = 0.1;
    // 0.06m is ideal for a 1-m diameter steel pipe with the given maximum, and was the original value
    // This was then / 3 for balance
    public static double coolantWallThickness = 0.02;
    // pressure
    public static double specificHeatCapacity = 420; // 420 J/(kg K), for steel
    public static double convectiveHeatTransferCoefficient = 10; // 10 W/(m^2 K), for slow-moving air

    public static double powerDefectCoefficient = 0.016; // In units of reactivity
    public static double decayProductRate = 0.997; // Based on the half-life of xenon-135, using real-life days as
    // Minecraft days, and yes, I am using this for plutonium too
    public static double poisonFraction = 0.063; // Xenon-135 yield from fission
    public static double crossSectionRatio = 4; // The ratio between the cross section for typical fuels and xenon-135;

    // very much changed here for balance purposes

    private double decayNeutrons;
    private double neutronFlux;
    private double neutronToPowerConversion;

    private double coolantMass;
    public double fuelMass;
    private double structuralMass;
    public boolean controlRodRegulationOn = true;
    protected boolean isOn = false;

    protected static double responseFunction(double target, double current, double criticalRate) {
        if (current < 0) {
            if (criticalRate < 1) {
                return 0;
            } else {
                current = 0.1;
            }
        }
        double expDecay = Math.exp(-criticalRate);
        return current * expDecay + target * (1 - expDecay);
    }

    protected double responseFunctionTemperature(double envTemperature, double currentTemperature, double heatAdded,
                                                 double heatAbsorbed) {
        currentTemperature = Math.max(0.1, currentTemperature);
        heatAbsorbed = Math.max(0, heatAbsorbed);
        /*
         * Simplifies what is the following:
         * heatTransferCoefficient = 1 / (1 / convectiveHeatTransferCoefficient + wallThickness / thermalConductivity);
         * (https://en.wikipedia.org/wiki/Newton%27s_law_of_cooling#First-order_transient_response_of_lumped-
         * capacitance_objects)
         * This assumes that we're extracting heat from the reactor through the wall into slowly moving air, removing
         * the second convective heat.
         * timeConstant = heatTransferCoefficient * this.surfaceArea / specificHeatCapacity;
         */
        // Technically the inverse.
        double timeConstant = specificHeatCapacity *
                (1 / convectiveHeatTransferCoefficient + wallThickness / thermalConductivity) / this.surfaceArea;

        // Solves the following differential equation:
        // dT/dt = h_added_tot / m_tot - k(T - T_env) at t = 1s with T(0) = T_0
        double expDecay = Math.exp(-timeConstant);

        double effectiveEnvTemperature = envTemperature +
                (heatAdded - heatAbsorbed) / (timeConstant * (this.coolantMass + this.structuralMass + this.fuelMass));
        return currentTemperature * expDecay + effectiveEnvTemperature * (1 - expDecay);
    }

    public FissionReactor(int size, int depth, double controlRodInsertion) {
        reactorLayout = new ReactorComponent[size][size];
        reactorDepth = depth;
        reactorRadius = (double) size / 2 + 1.5; // Includes the extra block plus the distance from the center of a
        // block to its edge
        // Maps (0, 15) -> (0.01, 1)
        this.controlRodInsertion = clampControlRodInsertion(controlRodInsertion);
        fuelRods = new ArrayList<>();
        controlRods = new ArrayList<>();
        coolantChannels = new ArrayList<>();
        effectiveControlRods = new ArrayList<>();
        // 2pi * r^2 + 2pi * r * l
        surfaceArea = (reactorRadius * reactorRadius) * Math.PI * 2 + reactorDepth * reactorRadius * Math.PI * 2;

        // Apparently we do need to initialize it here as well.
        structuralMass = reactorDepth * reactorRadius * reactorRadius * Math.PI * 300;
    }

    public static double clampControlRodInsertion(double controlRodInsertion) {
        if (Double.isNaN(controlRodInsertion)) {
            return MIN_CONTROL_ROD_INSERTION;
        }
        return Math.max(MIN_CONTROL_ROD_INSERTION, Math.min(MAX_CONTROL_ROD_INSERTION, controlRodInsertion));
    }

    /**
     * Should be called before computeGeometry()
     */
    public void prepareThermalProperties() {
        fuelRods.clear();
        controlRods.clear();
        coolantChannels.clear();
        maxTemperature = DEFAULT_MAX_TEMPERATURE;
        structuralMass = reactorDepth * reactorRadius * reactorRadius * Math.PI *
                300; // Assuming 300 kg/m^3 when it's basically empty, does not have to be precise

        int idRod = 0, idControl = 0, idChannel = 0;

        for (int i = 0; i < reactorLayout.length; i++) {
            for (int j = 0; j < reactorLayout[i].length; j++) {
                /*
                 * Check for null because the layout
                 * is in general not a square
                 */
                ReactorComponent comp = reactorLayout[i][j];
                if (comp != null && comp.isValid()) {
                    comp.setPos(i, j);
                    maxTemperature = Double.min(maxTemperature, comp.getMaxTemperature());
                    structuralMass += comp.getMass();
                    if (comp instanceof FuelRod fuelRod) {
                        comp.setIndex(idRod);
                        fuelRods.add(fuelRod);
                        idRod++;
                    } else if (comp instanceof ControlRod controlRod) {
                        comp.setIndex(idControl);
                        controlRods.add(controlRod);
                        idControl++;
                    } else if (comp instanceof CoolantChannel coolantChannel) {
                        comp.setIndex(idChannel);
                        coolantChannels.add(coolantChannel);
                        coolantChannel.setWeight(0);
                        idChannel++;
                    }
                }
            }
        }
    }

    public static double getMagnitude(double[] vector) {
        double magnitude = 0;
        for (double component : vector) {
            magnitude += component * component;
        }
        return Math.sqrt(magnitude);
    }

    public static void normalize(double[] vector) {
        double magnitude = getMagnitude(vector);
        if (magnitude == 0) {
            return;
        }
        for (int i = 0; i < vector.length; i++) {
            vector[i] /= magnitude;
        }
    }

    public static void linearNormalize(double[] vector) {
        double sum = 0;
        for (double component : vector) {
            sum += component;
        }
        if (sum == 0) {
            return;
        }
        for (int i = 0; i < vector.length; i++) {
            vector[i] /= sum;
        }
    }

    public static void multiply(double[][] matrix, double[] vector) {
        double[] result = new double[vector.length];
        for (int i = 0; i < matrix.length; i++) {
            for (int j = 0; j < matrix[i].length; j++) {
                result[i] += matrix[i][j] * vector[j];
            }
        }
        System.arraycopy(result, 0, vector, 0, result.length);
    }

    public double computeK(boolean addToEffectiveLists, boolean controlRodsInserted) {
        double[][] geometricMatrixNeutrons = new double[fuelRods.size()][fuelRods.size()];
        double[][] geometricMatrixFastNeutrons = new double[fuelRods.size()][fuelRods.size()];
        double[][] geometricMatrixSlowNeutrons = new double[fuelRods.size()][fuelRods.size()];
        /*
         * We calculate geometric factor matrices to determine how many neutrons go from the i-th to the j-th fuel rod
         * This factor is different for slow and fast neutrons because they interact differently with the materials and
         * fuel
         */
        for (int i = 0; i < fuelRods.size(); i++) {
            for (int j = 0; j < i; j++) {
                double mij = 0; // Integrates over the moderation factor; read "moderation from I to J"
                double saij = 0; // Integrates over slow neutron fission, scattering and capture; read "slow absorption
                // from I to J"
                double faij = 0; // Integrates over fast neutron fission, scattering and capture; read "fast absorption
                // from I to J"
                FuelRod rodOne = fuelRods.get(i);
                FuelRod rodTwo = fuelRods.get(j);

                /*
                 * Geometric factor calculation is done by (rough) numerical integration along a straight path between
                 * the two cells
                 */
                int prevX = fuelRods.get(i).getX();
                int prevY = fuelRods.get(i).getY();
                double resolution = ConfigHolder.nuclear.fissionReactorResolution;
                for (int t = 0; t < resolution; t++) {
                    int x = (int) Math.round((rodTwo.getX() - rodOne.getX()) *
                            ((float) t / resolution) + fuelRods.get(i).getX());
                    int y = (int) Math.round((rodTwo.getY() - rodOne.getY()) *
                            ((float) t / resolution) + fuelRods.get(i).getY());
                    if (x < 0 || x > reactorLayout.length - 1 || y < 0 || y > reactorLayout.length - 1) {
                        continue;
                    }
                    ReactorComponent component = reactorLayout[x][y];

                    if (component == null) {
                        continue;
                    }

                    if (!component.samePositionAs(fuelRods.get(i)) &&
                            !component.samePositionAs(fuelRods.get(j))) {
                        saij += component.getAbsorptionFactor(controlRodsInserted, true);
                        faij += component.getAbsorptionFactor(controlRodsInserted, false);
                    }

                    // Doing this second so that water's absorption is not overbearing compared to its moderation.
                    if (component.getModerationFactor() > 0) {
                        mij += component.getModerationFactor();
                        saij = (faij + saij) / 2; // This is an approximation!
                    }

                    if (!addToEffectiveLists || (x == prevX && y == prevY)) {
                        continue;
                    }
                    prevX = x;
                    prevY = y;

                    /*
                     * We keep track of which active elements we hit, so we can determine how important they are
                     * relative to the others later
                     */
                    if (component instanceof ControlRod controlRod) {
                        controlRod.addFuelRodPair();
                    }
                }

                /*
                 * The actual calculation of the geometric factors, fast neutrons are randomly converted into slow
                 * neutrons along the path, we pretend that fuel rods are infinitely tall and thin for simplicity
                 * This means the fraction of slow neutrons will go as (1-exp(-m * x))/x where x is the distance between
                 * the cells
                 * The fraction of fast neutrons is simply one minus the fraction of slow neutrons.
                 * We do want to account for the macroscopic cross sections of the fuel rods and the neutrons released
                 * in that fission, though.
                 */
                mij /= resolution;
                faij /= resolution;
                saij /= resolution;
                // Basic calculations approximating the numbers of neutrons that go from I to J
                double dist = rodOne.getDistance(rodTwo);
                double unabsorbedFast = Math.exp(-faij * dist) / dist;
                double unabsorbedSlow = Math.exp(-saij * dist) / dist;
                double fast = Math.exp(-mij * dist) / dist;
                double slow = (1 / dist - fast) * unabsorbedSlow;
                fast = fast * unabsorbedFast;
                // First use the parameters for the second rod; I to J
                double slowNeutronFissionMultiplier = rodTwo.getFuel().getSlowFissionMultiplier();
                double fastNeutronFissionMultiplier = rodTwo.getFuel().getFastFissionMultiplier();
                geometricMatrixNeutrons[i][j] = slow * slowNeutronFissionMultiplier +
                        fast * fastNeutronFissionMultiplier;
                // Then use the parameters for the first rod; J to I
                slowNeutronFissionMultiplier = rodOne.getFuel().getSlowFissionMultiplier();
                fastNeutronFissionMultiplier = rodOne.getFuel().getFastFissionMultiplier();
                geometricMatrixNeutrons[j][i] = slow * slowNeutronFissionMultiplier +
                        fast * fastNeutronFissionMultiplier;

                if (addToEffectiveLists) {
                    geometricMatrixFastNeutrons[i][j] = fast * rodTwo.getFuel().getFastNeutronCaptureCrossSection();
                    geometricMatrixSlowNeutrons[i][j] = slow * rodTwo.getFuel().getSlowNeutronCaptureCrossSection();

                    geometricMatrixFastNeutrons[j][i] = fast * rodOne.getFuel().getFastNeutronCaptureCrossSection();
                    geometricMatrixSlowNeutrons[j][i] = slow * rodOne.getFuel().getSlowNeutronCaptureCrossSection();
                }
            }
        }

        /*
         * We now perform the power iteration algorithm to approximate kEff.
         * We create a guess of a vector with all elements set to 1, which we then normalize.
         * We then calculate the resulting vector by multiplying it with the geometric matrix, and normalize it again.
         * This repeats a few times, and the resulting magnitude of the vector is the approximate kEff (the largest
         * eigenvalue).
         */

        double[] vector = new double[fuelRods.size()];
        for (int i = 0; i < fuelRods.size(); i++) {
            vector[i] = 1;
        }
        for (int i = 0; i < ConfigHolder.nuclear.fissionReactorPowerIterations; i++) {
            normalize(vector);
            multiply(geometricMatrixNeutrons, vector);
        }
        double kCalc = getMagnitude(vector);
        if (addToEffectiveLists) {
            linearNormalize(vector);
            for (int i = 0; i < fuelRods.size(); i++) {
                fuelRods.get(i).setWeight(vector[i]);
            }
            double[] fastVector = Arrays.copyOf(vector, vector.length);
            double[] slowVector = Arrays.copyOf(vector, vector.length);
            multiply(geometricMatrixFastNeutrons, fastVector);
            multiply(geometricMatrixSlowNeutrons, slowVector);
            for (int i = 0; i < fuelRods.size(); i++) {
                double total = slowVector[i] + fastVector[i];
                if (total == 0) {
                    fuelRods.get(i).setThermalProportion(0);
                } else {
                    fuelRods.get(i).setThermalProportion(slowVector[i] / total);
                }
            }
        }

        // We must still correct for the reactor depth.
        kCalc *= reactorDepth / (1. + reactorDepth);
        return kCalc;
    }

    public void computeGeometry() {
        effectiveControlRods.clear();
        moderatorTipped = false;

        // We compute K twice to see the effectiveness of the control rods.
        k = computeK(true, false);
        double kExperimental = computeK(false, true);

        // Note the control rod weights must be positive, hence the order below.
        double totalWorth = (k > 0 && kExperimental > 0) ? ((k - 1) / k) - ((kExperimental - 1) / kExperimental) : 0.0;
        this.computeControlRodWeights(totalWorth);

        /*
         * We now use the data we have on the geometry to calculate the reactor's stats
         */
        neutronToPowerConversion = 0;
        decayNeutrons = 0;

        for (int iIdx = 0; iIdx < fuelRods.size(); iIdx++) {
            FuelRod i = fuelRods.get(iIdx);
            neutronToPowerConversion += i.getFuel().getReleasedHeatEnergy() / i.getFuel().getRequiredNeutrons();
            decayNeutrons += i.getFuel().getDecayRate();
        }
        computeCoolantWeights();

        if (fuelRods.size() > 1) {
            neutronToPowerConversion /= fuelRods.size();
            maxPower = calculateMaxPower();
        } else {
            // The calculations break down for the geometry, so we just do this instead.
            k = 0.00001;
            maxPower = 0.1 * ConfigHolder.nuclear.nuclearPowerMultiplier;
        }
        /*
         * We give each control rod a weight depending on how many fuel rods they affect
         */

        controlRodFactor = ControlRod.controlRodFactor(effectiveControlRods, this.controlRodInsertion);

        this.prepareInitialConditions();
    }

    /**
     * Loops over all the coolant channels and determine which ones are adjacent to fuel rods
     */
    private final int[] dx = { 0, 1, 0, -1 };
    private final int[] dy = { 1, 0, -1, 0 };

    protected void computeCoolantWeights() {
        for (FuelRod rod : fuelRods) {
            // Loop over all four directions
            for (int i = 0; i < 4; i++) {
                int x = rod.getX() + dx[i];
                int y = rod.getY() + dy[i];
                if (x < 0 || x >= this.reactorLayout.length || y < 0 || y >= this.reactorLayout[x].length)
                    continue;
                ReactorComponent comp = this.reactorLayout[x][y];
                if (comp instanceof CoolantChannel coolantChannel) {
                    coolantChannel.addWeight(rod.getWeight());
                }
            }
        }
    }

    /**
     * Loops over all the control rods, determines which ones actually affect reactivity, and gives them a weight
     * depending on how many fuel rods they affect
     */
    protected void computeControlRodWeights(double totalWorth) {
        double totalWeight = 0;
        for (ControlRod rod : controlRods) {
            rod.computeWeightFromFuelRodMap();
            if (rod.getWeight() > 0) {
                effectiveControlRods.add(rod);
                totalWeight += rod.getWeight();
            }
        }
        ControlRod.normalizeWeights(effectiveControlRods, totalWeight, totalWorth);
    }

    public int getFuelRodCount() {
        return fuelRods.size();
    }

    public int getControlRodCount() {
        return controlRods.size();
    }

    public int getCoolantChannelCount() {
        return coolantChannels.size();
    }

    public int getEffectiveControlRodCount() {
        return effectiveControlRods.size();
    }

    public int getModeratorTippedControlRodCount() {
        int count = 0;
        for (ControlRod rod : effectiveControlRods) {
            if (rod.hasModeratorTip()) {
                count++;
            }
        }
        return count;
    }

    public double getBaseK() {
        return k;
    }

    public double getControlRodFactor() {
        return controlRodFactor;
    }

    public double getStructuralMass() {
        return structuralMass;
    }

    public boolean isReactorOn() {
        return isOn;
    }

    public void turnOn() {
        this.isOn = true;
    }

    public void resetFuelDepletion() {
        this.fuelDepletion = 0;
    }

    public void prepareInitialConditions() {
        coolantBaseTemperature = 0;
        coolantBoilingPointStandardPressure = 0;
        coolantExitTemperature = 0;
        coolantHeatOfVaporization = 0;
        if (!fuelRods.isEmpty()) {
            weightedGenerationTime = 0;
            for (FuelRod rod : fuelRods) {
                weightedGenerationTime += rod.getNeutronGenerationTime();
            }
            weightedGenerationTime /= fuelRods.size();
        } else {
            weightedGenerationTime = 2;
        }

        for (CoolantChannel channel : coolantChannels) {
            ICoolantStats prop = channel.getCoolant();
            Fluid fluid = CoolantRegistry.originalFluid(prop);

            if (fluid != null) {
                coolantBaseTemperature += fluid.getTemperature();
            }
            coolantBoilingPointStandardPressure += prop.getBoilingPoint();
            coolantExitTemperature += prop.getHotCoolant().getTemperature();
            coolantHeatOfVaporization += prop.getHeatOfVaporization();
        }

        if (!coolantChannels.isEmpty()) {
            coolantBaseTemperature /= coolantChannels.size();
            coolantBoilingPointStandardPressure /= coolantChannels.size();
            coolantExitTemperature /= coolantChannels.size();
            coolantHeatOfVaporization /= coolantChannels.size();

            if (coolantBaseTemperature == 0) {
                coolantBaseTemperature = envTemperature;
            }
            if (coolantBoilingPointStandardPressure == 0) {
                coolantBoilingPointStandardPressure = airBoilingPoint;
            }
        }
        isOn = true;
    }

    /**
     * Consumes the coolant. Calculates the heat removed by the coolant based on an amalgamation of different equations.
     * It is not particularly realistic, but allows for some fine-tuning to happen. Heat removed is proportional to the
     * surface area of the coolant channel (which is equivalent to the reactor's depth), as well as the flow rate of
     * coolant and the difference in temperature between the reactor and the coolant
     */
    public double makeCoolantFlow() {
        double heatRemoved = 0;
        coolantMass = 0;
        for (CoolantChannel channel : coolantChannels) {
            var inputTank = channel.getInputHandler().getFluidTank();
            var outputTank = channel.getOutputHandler().getFluidTank();
            FluidStack tryFluidDrain = inputTank.drain(1_024_000, false);
            if (tryFluidDrain != null) {
                int drained = tryFluidDrain.amount;

                ICoolantStats prop = channel.getCoolant();
                Fluid coolantFluid = CoolantRegistry.originalFluid(prop);
                if (coolantFluid == null) continue;
                int coolantTemp = coolantFluid.getTemperature();

                double cooledTemperature = prop.getHotCoolant().getTemperature();
                if (cooledTemperature > this.temperature || cooledTemperature <= coolantTemp) continue;

                double heatRemovedPerLiter = prop.getSpecificHeatCapacity() /
                        ConfigHolder.nuclear.fissionCoolantDivisor * (cooledTemperature - coolantTemp);
                double idealHeatFlux = coolantHeatFlux(prop.getCoolingFactor(), channel.getWeight(),
                        this.temperature - cooledTemperature);
                double idealFluidUsed = idealHeatFlux / heatRemovedPerLiter;
                double idealOutputFluidUsed = idealFluidUsed * ConfigHolder.nuclear.fissionPowerMultiplier;
                double requestedFlow = coolantFlowRequest(idealOutputFluidUsed, drained, channel.partialCoolant);
                int wholeFlow = (int) requestedFlow;
                channel.partialCoolant = requestedFlow - wholeFlow;

                FluidStack hotCoolant = new FluidStack(prop.getHotCoolant(), wholeFlow);
                int remainingSpace = outputTank.getCapacity() - outputTank.getFluidAmount();
                int actualFlowRate = wholeFlow == 0 ? 0 : outputTank.fill(hotCoolant, false);
                if (actualFlowRate > 0) {
                    inputTank.drain(actualFlowRate, true);
                    hotCoolant.amount = actualFlowRate;
                    outputTank.fill(hotCoolant, true);
                }
                if (prop.accumulatesHydrogen() &&
                        this.temperature > zircaloyHydrogenReactionTemperature) {
                    double boilingPoint = coolantBoilingPoint(prop);
                    if (this.temperature > boilingPoint) {
                        this.accumulatedHydrogen += (this.temperature - boilingPoint) / boilingPoint;
                    } else if (actualFlowRate < Math.min(remainingSpace, idealFluidUsed)) {
                        this.accumulatedHydrogen += (this.temperature - zircaloyHydrogenReactionTemperature) /
                                zircaloyHydrogenReactionTemperature;
                    }
                }

                double thermalFluidUsed = actualFlowRate / ConfigHolder.nuclear.fissionPowerMultiplier;
                this.coolantMass += thermalFluidUsed * prop.getMass();
                heatRemoved += thermalFluidUsed * heatRemovedPerLiter;
            }
        }
        this.coolantMass /= 1000;
        this.accumulatedHydrogen *= 0.98;
        return heatRemoved;
    }

    /**
     * Finds the maximum power that could be generated by the reactor with the current coolant, capped at either the max
     * temperature or the zircaloy hydrogen reaction temperature.
     */
    public double calculateMaxPower() {
        double hypotheticalTemperature = Math.min(maxTemperature, zircaloyHydrogenReactionTemperature);
        double heatRemoved = 0;
        for (CoolantChannel channel : coolantChannels) {
            ICoolantStats prop = channel.getCoolant();
            Fluid coolantFluid = CoolantRegistry.originalFluid(prop);
            if (coolantFluid == null) continue;
            int coolantTemp = coolantFluid.getTemperature();

            double cooledTemperature = prop.getHotCoolant().getTemperature();
            if (cooledTemperature > hypotheticalTemperature || cooledTemperature <= coolantTemp) continue;
            heatRemoved += coolantHeatFlux(prop.getCoolingFactor(), channel.getWeight(),
                    hypotheticalTemperature - cooledTemperature);
        }
        double timeConstant = specificHeatCapacity *
                (1 / convectiveHeatTransferCoefficient + wallThickness / thermalConductivity) / this.surfaceArea;
        /*
         * Solving for x below:
         * hypotheticalTemperature = envTemperature +
         * (x - heatRemoved) / (timeConstant * (this.coolantMass + this.structuralMass + this.fuelMass));
         */
        return ((hypotheticalTemperature - envTemperature) * (timeConstant * (this.coolantMass +
                this.structuralMass + this.fuelMass)) + heatRemoved) / 1e6;
    }

    private double coolantHeatFlux(double coolingFactor, double channelWeight, double temperatureDifference) {
        double transferCoefficient = 1 / (1 / coolingFactor + coolantWallThickness / thermalConductivity);
        return transferCoefficient * channelWeight * reactorDepth * temperatureDifference;
    }

    static double coolantFlowRequest(double demand, int available, double partialCoolant) {
        if (!(demand > 0) || available <= 0) return 0;
        return Math.min(available, demand + partialCoolant);
    }

    /**
     * Unrealistic in terms of the pressure effects, but it allows for a consistent power output.
     */
    protected double coolantBoilingPoint() {
        return this.coolantBoilingPointStandardPressure;
        // return 1. / (1. / this.coolantBoilingPointStandardPressure -
        // R * Math.log(this.pressure / standardPressure) / this.coolantHeatOfVaporization);
    }

    protected double coolantBoilingPoint(ICoolantStats coolant) {
        if (coolant.getBoilingPoint() == 0) {
            return coolantBoilingPoint();
        }
        return coolant.getBoilingPoint();
        /*
         * return 1. / (1. / coolant.getBoilingPoint() -
         * R * Math.log(this.pressure / standardPressure) /
         * coolant.getHeatOfVaporization());
         */
    }

    public void updateTemperature() {
        this.prevTemperature = this.temperature;
        // simulate heat based only on the reactor power
        this.temperature = responseFunctionTemperature(envTemperature, this.temperature, this.power * 1e6, 0);
        // prevent temperature from going above meltdown temp, to stop coolant from absorbing more heat than it should
        this.temperature = Math.min(maxTemperature, temperature);
        double heatRemoved = this.makeCoolantFlow();
        // calculate the actual temperature based on the reactor power and the heat removed
        this.temperature = responseFunctionTemperature(envTemperature, prevTemperature, this.power * 1e6, heatRemoved);
        this.temperature = Math.max(this.temperature, this.coolantBaseTemperature);
    }

    public void updatePressure() {
        this.pressure = responseFunction(
                !(this.temperature <= this.coolantBoilingPoint()) && this.isOn ? 1000. * R * this.temperature :
                        this.exteriorPressure,
                this.pressure, 0.2);
    }

    public void updateNeutronPoisoning() {
        this.decayProductsAmount *= decayProductRate;
        this.neutronPoisonAmount += this.decayProductsAmount * (1 - decayProductRate) * poisonFraction;
        this.neutronPoisonAmount *= decayProductRate * Math.exp(-crossSectionRatio * power / surfaceArea);
    }

    public double getTotalDecayNeutrons() {
        return this.neutronPoisonAmount * 0.05 + this.decayProductsAmount * 0.1 + this.decayNeutrons;
    }

    public void updatePower() {
        if (this.isOn) {
            this.neutronFlux += getTotalDecayNeutrons();
            // Since the power defect is a change in the reactivity rho (1 - 1 / kEff), we have to do this thing.
            // (1 - 1 / k) = rho(k) => rho^-1(rho) = 1 / (1 - rho)
            // rho^-1(rho(k) - defect) is thus 1 / (1 - (1 - 1/k - defect)) = 1 / (1/k + defect)
            this.kEff = effectiveK(this.k, this.power, this.maxPower, powerDefectCoefficient,
                    neutronPoisonAmount * crossSectionRatio / surfaceArea + controlRodFactor);

            double inverseReactorPeriod = (this.kEff - 1) / weightedGenerationTime;

            this.neutronFlux *= Math.exp(inverseReactorPeriod);

            this.fuelDepletion += this.neutronFlux * reactorDepth;
            // Should be about 0.001x of the value of the variable "power".
            this.decayProductsAmount += Math.max(neutronFlux, 0.) / 250000;

            this.power = this.neutronFlux * this.neutronToPowerConversion;
        } else {
            this.neutronFlux *= 0.5;
            this.power *= 0.5;
        }
    }

    static double effectiveK(double baseK, double power, double maxPower,
                             double powerDefectCoefficient, double otherDefects) {
        if (baseK <= 0) return 0;
        double powerDefect = maxPower > 0 ? powerDefectCoefficient * (power / maxPower) : 0;
        double denom = 1 / baseK + powerDefect + otherDefects;
        return !(denom > 0) ? 0 : 1 / denom;
    }

    public boolean checkForMeltdown() {
        return this.temperature > this.maxTemperature;
    }

    public boolean checkForExplosion() {
        return this.pressure > this.maxPressure;
    }

    public void addComponent(ReactorComponent component, int x, int y) {
        reactorLayout[x][y] = component;
    }

    public NBTTagCompound serializeNBT() {
        NBTTagCompound tagCompound = new NBTTagCompound();
        tagCompound.setDouble("Temperature", this.temperature);
        tagCompound.setDouble("PrevTemperature", this.prevTemperature);
        tagCompound.setDouble("Pressure", this.pressure);
        tagCompound.setDouble("Power", this.power);
        tagCompound.setDouble("NeutronFlux", this.neutronFlux);
        tagCompound.setDouble("FuelDepletion", this.fuelDepletion);
        tagCompound.setDouble("AccumulatedHydrogen", this.accumulatedHydrogen);
        tagCompound.setDouble("NeutronPoisonAmount", this.neutronPoisonAmount);
        tagCompound.setDouble("DecayProductsAmount", this.decayProductsAmount);
        tagCompound.setDouble("ControlRodInsertion", this.controlRodInsertion);
        tagCompound.setBoolean("IsOn", this.isOn);
        tagCompound.setBoolean("ControlRodRegulationOn", this.controlRodRegulationOn);

        return tagCompound;
    }

    public void deserializeNBT(NBTTagCompound tagCompound) {
        this.temperature = tagCompound.getDouble("Temperature");
        this.prevTemperature = tagCompound.getDouble("PrevTemperature");
        this.pressure = tagCompound.getDouble("Pressure");
        this.power = tagCompound.getDouble("Power");
        this.neutronFlux = tagCompound.getDouble("NeutronFlux");
        this.fuelDepletion = tagCompound.getDouble("FuelDepletion");
        this.accumulatedHydrogen = tagCompound.getDouble("AccumulatedHydrogen");
        this.neutronPoisonAmount = tagCompound.getDouble("NeutronPoisonAmount");
        this.decayProductsAmount = tagCompound.getDouble("DecayProductsAmount");
        this.isOn = tagCompound.getBoolean("IsOn");
        this.controlRodRegulationOn = tagCompound.getBoolean("ControlRodRegulationOn");
        updateControlRodInsertion(tagCompound.getDouble("ControlRodInsertion"));
    }

    public void updateControlRodInsertion(double controlRodInsertion) {
        this.controlRodInsertion = clampControlRodInsertion(controlRodInsertion);
        this.controlRodFactor = ControlRod.controlRodFactor(effectiveControlRods, this.controlRodInsertion);
    }

    public void regulateControlRods() {
        if (!this.isOn || !this.controlRodRegulationOn)
            return;

        boolean adjustFactor = false;
        if (pressure > maxPressure * 0.8 || temperature > (coolantExitTemperature + maxTemperature) / 2 ||
                temperature > maxTemperature - 150 || temperature - prevTemperature > 30) {
            if (kEff > 0.99) {
                adjustFactor = adjustControlRodReactivity(false, 0.004);
            }
        } else if (temperature > coolantExitTemperature * 0.3 + coolantBaseTemperature * 0.7) {
            if (kEff > 1.01) {
                adjustFactor = adjustControlRodReactivity(false, 0.008);
            } else if (kEff < 1.005) {
                adjustFactor = adjustControlRodReactivity(true, 0.001);
            }
        } else if (temperature > coolantExitTemperature * 0.1 + coolantBaseTemperature * 0.9) {
            if (kEff > 1.025) {
                adjustFactor = adjustControlRodReactivity(false, 0.012);
            } else if (kEff < 1.015) {
                adjustFactor = adjustControlRodReactivity(true, 0.004);
            }
        } else {
            if (kEff > 1.1) {
                adjustFactor = adjustControlRodReactivity(false, 0.02);
            } else if (kEff < 1.05) {
                adjustFactor = adjustControlRodReactivity(true, 0.006);
            }
        }

        if (adjustFactor) {
            this.controlRodFactor = ControlRod.controlRodFactor(effectiveControlRods, this.controlRodInsertion);
        }
    }

    /**
     * Chooses the insertion direction from the actual reactivity curve. Normal rods absorb more as they are
     * inserted, whereas moderator-tipped rods initially increase reactivity when inserted.
     */
    private boolean adjustControlRodReactivity(boolean increaseReactivity, double step) {
        double current = Math.max(0.0, Math.min(1.0, controlRodInsertion));
        double lower = Math.max(0.0, current - step);
        double higher = Math.min(1.0, current + step);
        double currentFactor = ControlRod.controlRodFactor(effectiveControlRods, current);
        double lowerFactor = ControlRod.controlRodFactor(effectiveControlRods, lower);
        double higherFactor = ControlRod.controlRodFactor(effectiveControlRods, higher);

        double target = current;
        if (increaseReactivity) {
            if (lowerFactor < currentFactor && lowerFactor <= higherFactor) {
                target = lower;
            } else if (higherFactor < currentFactor) {
                target = higher;
            }
        } else {
            if (lowerFactor > currentFactor && lowerFactor >= higherFactor) {
                target = lower;
            } else if (higherFactor > currentFactor) {
                target = higher;
            }
        }

        if (target == current) {
            return false;
        }
        this.controlRodInsertion = target;
        return true;
    }

    public void turnOff() {
        this.isOn = false;
        this.maxPower = 0;
        this.k = 0;
        this.kEff = 0;
        this.coolantMass = 0;
        this.fuelMass = 0;
        for (ReactorComponent[] components : reactorLayout) {
            Arrays.fill(components, null);
        }
        fuelRods.clear();
        controlRods.clear();
        coolantChannels.clear();
        effectiveControlRods.clear();
    }
}
