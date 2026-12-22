package gregtech.api.heat;

public final class HeatTrendBuffer {

    public static final int CAPACITY = 120;
    public static final int SAMPLE_INTERVAL_TICKS = 5;
    public static final int WINDOW_TICKS = CAPACITY * SAMPLE_INTERVAL_TICKS;
    public static final int DEFAULT_AMBIENT_K = 293;

    public enum MarginKind {
        OVERHEAT_REJECTED,
        PROCESS_HEADROOM,
        RATING_HEADROOM
    }

    private final long[] sampleTicks = new long[CAPACITY];
    private final int[] temperaturesK = new int[CAPACITY];
    private final int[] requiredTempsK = new int[CAPACITY];
    private final int[] maxTempsK = new int[CAPACITY];
    private final int[] overheatAttemptsK = new int[CAPACITY];
    private final int[] safetyMarginsK = new int[CAPACITY];
    private final long[] storedHus = new long[CAPACITY];
    private final long[] capacityHus = new long[CAPACITY];
    private final long[] inputHus = new long[CAPACITY];
    private final long[] outputHus = new long[CAPACITY];
    private final long[] netFluxHus = new long[CAPACITY];

    private long lastTick = Long.MIN_VALUE;
    private int next;
    private int size;
    private int minTempK;
    private int maxTempK;
    private int minSafetyMarginK;
    private int maxSafetyMarginK;
    private int maxAbsSafetyMarginK = 10;
    private long maxAbsFluxHu = 1L;
    private long maxSupplyDemandHu = 1L;

    public static double linearProgress(double value, double min, double max) {
        if (!Double.isFinite(value) || !Double.isFinite(min) || !Double.isFinite(max)) {
            return 0.0D;
        }
        if (max <= min) {
            return 0.5D;
        }
        double ratio = (value - min) / (max - min);
        return Math.max(0.0D, Math.min(1.0D, ratio));
    }

    public static int computeOverheatMarginK(int temperatureK, int maxTempK, int overheatAttemptK) {
        if (overheatAttemptK > maxTempK) {
            return maxTempK - overheatAttemptK;
        }
        int peakTempK = Math.max(temperatureK, overheatAttemptK);
        return maxTempK - peakTempK;
    }

    public static int computeOperatingMarginK(int temperatureK, int requiredTempK) {
        return temperatureK - requiredTempK;
    }

    public static MarginKind classifyMarginKind(int temperatureK, int requiredTempK, int maxTempK,
                                                int overheatAttemptK) {
        if (computeOverheatMarginK(temperatureK, maxTempK, overheatAttemptK) < 0) {
            return MarginKind.OVERHEAT_REJECTED;
        }
        return requiredTempK > 0 ? MarginKind.PROCESS_HEADROOM : MarginKind.RATING_HEADROOM;
    }

    public static int computeSafetyMarginK(int temperatureK, int requiredTempK, int maxTempK, int overheatAttemptK) {
        int overheatMargin = computeOverheatMarginK(temperatureK, maxTempK, overheatAttemptK);
        if (overheatMargin < 0) {
            return overheatMargin;
        }
        if (requiredTempK > 0) {
            return computeOperatingMarginK(temperatureK, requiredTempK);
        }
        return overheatMargin;
    }

    public void recordSample(long tick, int temperatureK, int requiredTempK, int maxTempK,
                             long storedHu, long capacityHu, long netFluxHuPerTick) {
        recordSample(tick, temperatureK, requiredTempK, maxTempK, 0, storedHu, capacityHu, netFluxHuPerTick);
    }

    public void recordSample(long tick, int temperatureK, int requiredTempK, int maxTempK, int overheatAttemptK,
                             long storedHu, long capacityHu, long netFluxHuPerTick) {
        long inHu = netFluxHuPerTick >= 0L ? netFluxHuPerTick : 0L;
        long outHu = netFluxHuPerTick < 0L ?
                (netFluxHuPerTick == Long.MIN_VALUE ? Long.MAX_VALUE : -netFluxHuPerTick) : 0L;
        recordSampleInternal(tick, temperatureK, requiredTempK, maxTempK, overheatAttemptK,
                storedHu, capacityHu, inHu, outHu, netFluxHuPerTick);
    }

    public void recordSample(long tick, int temperatureK, int requiredTempK, int maxTempK, int overheatAttemptK,
                             long storedHu, long capacityHu, long inputHuPerTick, long outputHuPerTick) {
        long safeIn = Math.max(0L, inputHuPerTick);
        long safeOut = Math.max(0L, outputHuPerTick);
        recordSampleInternal(tick, temperatureK, requiredTempK, maxTempK, overheatAttemptK,
                storedHu, capacityHu, safeIn, safeOut, safeIn - safeOut);
    }

    private void recordSampleInternal(long tick, int temperatureK, int requiredTempK, int maxTempK,
                                      int overheatAttemptK, long storedHu, long capacityHu,
                                      long inHu, long outHu, long netHu) {
        if (tick < 0L || tick % SAMPLE_INTERVAL_TICKS != 0L || tick == lastTick) {
            return;
        }
        if (lastTick != Long.MIN_VALUE && tick < lastTick) {
            clear();
        }
        lastTick = tick;

        int safeMaxTemp = Math.max(0, maxTempK);
        int safeReqTemp = Math.max(0, requiredTempK);
        int safeAttempt = Math.max(0, overheatAttemptK);
        int margin = computeSafetyMarginK(temperatureK, safeReqTemp, safeMaxTemp, safeAttempt);

        sampleTicks[next] = tick;
        temperaturesK[next] = temperatureK;
        requiredTempsK[next] = safeReqTemp;
        maxTempsK[next] = safeMaxTemp;
        overheatAttemptsK[next] = safeAttempt;
        safetyMarginsK[next] = margin;
        storedHus[next] = Math.max(0L, storedHu);
        capacityHus[next] = Math.max(0L, capacityHu);
        inputHus[next] = inHu;
        outputHus[next] = outHu;
        netFluxHus[next] = netHu;

        next = (next + 1) % CAPACITY;
        if (size < CAPACITY) {
            size++;
        }
        recomputeBounds();
    }

    private void recomputeBounds() {
        minTempK = Integer.MAX_VALUE;
        maxTempK = Integer.MIN_VALUE;
        minSafetyMarginK = Integer.MAX_VALUE;
        maxSafetyMarginK = Integer.MIN_VALUE;
        maxAbsSafetyMarginK = 10;
        maxAbsFluxHu = 1L;
        maxSupplyDemandHu = 1L;

        for (int i = 0; i < size; i++) {
            int t = temperaturesK[i];
            int req = requiredTempsK[i];
            int lim = maxTempsK[i];
            int att = overheatAttemptsK[i];
            int margin = safetyMarginsK[i];
            minTempK = Math.min(minTempK, t);
            maxTempK = Math.max(maxTempK, Math.max(t, Math.max(req, Math.max(lim, att))));
            minSafetyMarginK = Math.min(minSafetyMarginK, margin);
            maxSafetyMarginK = Math.max(maxSafetyMarginK, margin);
            int absMargin = margin == Integer.MIN_VALUE ? Integer.MAX_VALUE : Math.abs(margin);
            maxAbsSafetyMarginK = Math.max(maxAbsSafetyMarginK, absMargin);
            long absFlux = netFluxHus[i] == Long.MIN_VALUE ? Long.MAX_VALUE : Math.abs(netFluxHus[i]);
            maxAbsFluxHu = Math.max(maxAbsFluxHu, absFlux);
            maxSupplyDemandHu = Math.max(maxSupplyDemandHu, Math.max(inputHus[i], outputHus[i]));
        }
    }

    private int ringSlot(int index) {
        if (index < 0 || index >= size) {
            throw new IndexOutOfBoundsException("Index " + index + " out of bounds for size " + size);
        }
        return (next + CAPACITY - size + index) % CAPACITY;
    }

    public int size() {
        return size;
    }

    public long tickAt(int index) {
        return sampleTicks[ringSlot(index)];
    }

    public int temperatureK(int index) {
        return temperaturesK[ringSlot(index)];
    }

    public int requiredTemperatureK(int index) {
        return requiredTempsK[ringSlot(index)];
    }

    public int maxTemperatureK(int index) {
        return maxTempsK[ringSlot(index)];
    }

    public int overheatAttemptK(int index) {
        return overheatAttemptsK[ringSlot(index)];
    }

    public MarginKind marginKind(int index) {
        int slot = ringSlot(index);
        return classifyMarginKind(temperaturesK[slot], requiredTempsK[slot], maxTempsK[slot], overheatAttemptsK[slot]);
    }

    public int safetyMarginK(int index) {
        return safetyMarginsK[ringSlot(index)];
    }

    public int operatingMarginK(int index) {
        int slot = ringSlot(index);
        return computeOperatingMarginK(temperaturesK[slot], requiredTempsK[slot]);
    }

    public int overheatMarginK(int index) {
        int slot = ringSlot(index);
        return computeOverheatMarginK(temperaturesK[slot], maxTempsK[slot], overheatAttemptsK[slot]);
    }

    public long storedHu(int index) {
        return storedHus[ringSlot(index)];
    }

    public long capacityHu(int index) {
        return capacityHus[ringSlot(index)];
    }

    public long inputHuPerTick(int index) {
        return inputHus[ringSlot(index)];
    }

    public long outputHuPerTick(int index) {
        return outputHus[ringSlot(index)];
    }

    public long netFluxHuPerTick(int index) {
        return netFluxHus[ringSlot(index)];
    }

    public int minTemperatureK() {
        return size == 0 ? DEFAULT_AMBIENT_K : minTempK;
    }

    public int maxTemperatureK() {
        return size == 0 ? DEFAULT_AMBIENT_K : maxTempK;
    }

    public int minSafetyMarginK() {
        return size == 0 ? 0 : minSafetyMarginK;
    }

    public int maxSafetyMarginK() {
        return size == 0 ? 0 : maxSafetyMarginK;
    }

    public int maxAbsSafetyMarginK() {
        return size == 0 ? 10 : maxAbsSafetyMarginK;
    }

    public int plotMinTemperatureK() {
        return size == 0 ? DEFAULT_AMBIENT_K : Math.min(DEFAULT_AMBIENT_K, minTempK);
    }

    public int plotMaxTemperatureK() {
        int low = plotMinTemperatureK();
        int high = size == 0 ? DEFAULT_AMBIENT_K + 100 : maxTempK;
        return Math.max(low + 10, high);
    }

    public long maxAbsNetFluxHuPerTick() {
        return size == 0 ? 1L : maxAbsFluxHu;
    }

    public long maxSupplyDemandHuPerTick() {
        return size == 0 ? 1L : Math.max(maxSupplyDemandHu, maxAbsFluxHu);
    }

    public double normalizedTemperature(int index) {
        return linearProgress(temperatureK(index), plotMinTemperatureK(), plotMaxTemperatureK());
    }

    public double normalizedStoredHu(int index) {
        long cap = capacityHu(index);
        return cap <= 0L ? 0.0D : linearProgress(storedHu(index), 0.0D, cap);
    }

    public double normalizedSupplyFlux(int index) {
        return linearProgress(inputHuPerTick(index), 0.0D, maxSupplyDemandHuPerTick());
    }

    public double normalizedDemandFlux(int index) {
        return linearProgress(outputHuPerTick(index), 0.0D, maxSupplyDemandHuPerTick());
    }

    public double normalizedNetFlux(int index) {
        double peak = maxAbsNetFluxHuPerTick();
        return linearProgress(netFluxHuPerTick(index), -peak, peak);
    }

    public double normalizedSafetyMargin(int index) {
        double peak = maxAbsSafetyMarginK();
        return linearProgress(safetyMarginK(index), -peak, peak);
    }

    public int indexAtFraction(double xFraction) {
        if (size == 0 || !Double.isFinite(xFraction)) {
            return -1;
        }
        double clamped = Math.max(0.0D, Math.min(1.0D, xFraction));
        int slotFromLeft = (int) Math.round(clamped * (CAPACITY - 1));
        int age = (CAPACITY - 1) - slotFromLeft;
        if (age >= size) {
            return 0;
        }
        return size - 1 - age;
    }

    public double ageSeconds(int index) {
        ringSlot(index);
        int ageSamples = size - 1 - index;
        return (ageSamples * SAMPLE_INTERVAL_TICKS) / 20.0D;
    }

    public void clear() {
        next = 0;
        size = 0;
        lastTick = Long.MIN_VALUE;
        minTempK = 0;
        maxTempK = 0;
        minSafetyMarginK = 0;
        maxSafetyMarginK = 0;
        maxAbsSafetyMarginK = 10;
        maxAbsFluxHu = 1L;
        maxSupplyDemandHu = 1L;
    }
}
