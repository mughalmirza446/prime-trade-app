package com.primetrade.official;

/** Pure calculations used by the shared Daily Goal Command UI. */
final class PrimeDailyGoalMath {
    private PrimeDailyGoalMath() { }

    static int percentage(double actual, double target) {
        if (!Double.isFinite(actual) || !Double.isFinite(target) || target <= 0d) return 0;
        double ratio = Math.max(0d, actual) / target;
        return (int)Math.max(0d, Math.min(100d, Math.round(ratio * 100d)));
    }

    static double remaining(double actual, double target) {
        if (!Double.isFinite(actual) || !Double.isFinite(target) || target <= 0d) return 0d;
        return Math.max(0d, target - Math.max(0d, actual));
    }

    static boolean achieved(double actual, double target) {
        return Double.isFinite(actual) && Double.isFinite(target) && target > 0d && actual >= target;
    }
}
