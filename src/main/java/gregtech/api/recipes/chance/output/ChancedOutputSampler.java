package gregtech.api.recipes.chance.output;

import gregtech.api.GTValues;

/**
 * Draws the number of successes of many independent chance rolls in one go.
 * <p>
 * GT rolls a chance with a 1/10000 granularity: {@link ChancedOutputLogic#passesChance(int)} accepts when
 * {@code nextInt(10000) <= chance}, so the effective probability is {@code (chance + 1) / 10000}.
 */
final class ChancedOutputSampler {

    private static final int MAX_CHANCE = 10_000;
    /**
     * Below this expected amount, jumping from success to success is cheaper than the beta split.
     */
    private static final double SPARSE_EXPECTED_SUCCESSES = 16.0;

    private ChancedOutputSampler() {}

    /**
     * Draws {@code Binomial(trials, (chance + 1) / 10000)} exactly, without a cap.
     */
    static int binomialSuccesses(int trials, int chance) {
        if (trials <= 0 || chance <= 0) {
            return 0;
        }
        if (chance >= MAX_CHANCE - 1) {
            return trials;
        }
        return sampleBinomial(trials, (chance + 1) / (double) MAX_CHANCE);
    }

    private static int sampleBinomial(int trials, double probability) {
        if (trials <= 0 || probability <= 0.0) {
            return 0;
        }
        if (probability >= 1.0) {
            return trials;
        }
        // Mirror the distribution for probabilities above one half to keep the beta split fast.
        if (probability > 0.5) {
            return trials - sampleBinomial(trials, 1.0 - probability);
        }

        if (trials * probability < SPARSE_EXPECTED_SUCCESSES) {
            return sparseBinomial(trials, probability);
        }

        // Split at the kth order statistic of "trials" uniform draws. Conditional on U_(k), either fewer than k
        // draws are <= p, or exactly k are and the remaining draws are uniformly rescaled.
        int k = trials / 2 + 1;
        double x = beta(k, trials - k + 1);
        if (x > probability) {
            return sampleBinomial(k - 1, probability / x);
        }
        return k + sampleBinomial(trials - k, (probability - x) / (1.0 - x));
    }

    private static int sparseBinomial(int trials, double probability) {
        double logFailure = Math.log1p(-probability);
        double consumed = 0.0;
        int successes = 0;
        while (true) {
            double uniform = GTValues.RNG.nextDouble();
            consumed += Math.floor(Math.log1p(-uniform) / logFailure) + 1.0;
            if (consumed > trials) {
                return successes;
            }
            successes++;
        }
    }

    private static double beta(double alpha, double beta) {
        double first = gammaUnitShape(alpha);
        double second = gammaUnitShape(beta);
        return first / (first + second);
    }

    /**
     * Marsaglia-Tsang Gamma(shape, 1) rejection sampler; all call sites have shape >= 1.
     */
    private static double gammaUnitShape(double shape) {
        double d = shape - 1.0 / 3.0;
        double c = 1.0 / Math.sqrt(9.0 * d);
        while (true) {
            double normal = GTValues.RNG.nextGaussian();
            double base = 1.0 + c * normal;
            if (base <= 0.0) {
                continue;
            }
            double v = base * base * base;
            double uniform = GTValues.RNG.nextDouble();
            double normal2 = normal * normal;
            if (uniform < 1.0 - 0.0331 * normal2 * normal2
                    || Math.log(uniform) < 0.5 * normal2 + d * (1.0 - v + Math.log(v))) {
                return d * v;
            }
        }
    }
}
