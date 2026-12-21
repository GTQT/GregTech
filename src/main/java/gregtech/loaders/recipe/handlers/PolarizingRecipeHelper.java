package gregtech.loaders.recipe.handlers;

final class PolarizingRecipeHelper {

    static final int MATERIAL_OTHER = 0;
    static final int MATERIAL_IRON_OR_STEEL = 1;
    static final int MATERIAL_NEODYMIUM = 2;
    static final int MATERIAL_SAMARIUM = 3;

    static final int BLAST_TEMP_LV_THRESHOLD = 1200;

    private PolarizingRecipeHelper() {}

    static int computeDuration(long mass, long materialAmount, long unitM) {
        if (mass <= 0L || materialAmount <= 0L || unitM <= 0L) {
            return 1;
        }
        long whole = materialAmount / unitM;
        long rem = materialAmount % unitM;
        if (whole > 0L && mass > Integer.MAX_VALUE / whole) {
            return Integer.MAX_VALUE;
        }
        long partWhole = whole * mass;
        long partRem = rem <= Long.MAX_VALUE / mass ? (rem * mass) / unitM :
                (long) ((double) rem * (double) mass / (double) unitM);
        long total = partWhole + partRem;
        if (total >= Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        return Math.max(1, (int) total);
    }

    static int computeEUt(int materialCategory, int blastTemp, int vhLv, int vhHv, int vhIv, int vaLv) {
        if (materialCategory == MATERIAL_IRON_OR_STEEL) {
            return vhLv;
        }
        if (materialCategory == MATERIAL_NEODYMIUM) {
            return vhHv;
        }
        if (materialCategory == MATERIAL_SAMARIUM) {
            return vhIv;
        }
        return blastTemp >= BLAST_TEMP_LV_THRESHOLD ? vaLv : 2;
    }
}
