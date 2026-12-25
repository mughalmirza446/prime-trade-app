package com.primetrade.official;

/** Quantity presets and safe line arithmetic for the native grocery / weighed-item POS. */
public final class PrimeInvoiceUnitMath {
    private PrimeInvoiceUnitMath() {}

    public static String normalizeUnit(String raw) {
        String unit = raw == null ? "" : raw.trim().toLowerCase(java.util.Locale.ROOT);
        if (unit.isEmpty()) return "piece";
        if ("liter".equals(unit) || "liters".equals(unit) || "litres".equals(unit) || "l".equals(unit)) return "litre";
        if ("gram".equals(unit) || "grams".equals(unit)) return "g";
        if ("milliliter".equals(unit) || "milliliters".equals(unit) || "millilitre".equals(unit) || "millilitres".equals(unit)) return "ml";
        return unit;
    }

    public static double[] quickQuantities(String rawUnit) {
        switch (normalizeUnit(rawUnit)) {
            case "kg":
            case "litre":
                return new double[]{0.25d, 0.5d, 0.75d, 1d};
            case "g":
            case "ml":
                return new double[]{250d, 500d, 750d, 1000d};
            default:
                return new double[]{1d, 2d, 3d, 5d};
        }
    }

    public static String[] quickLabels(String rawUnit) {
        switch (normalizeUnit(rawUnit)) {
            case "kg":
                return new String[]{"250 g", "500 g", "750 g", "1 kg"};
            case "g":
                return new String[]{"250 g", "500 g", "750 g", "1 kg"};
            case "litre":
                return new String[]{"250 ml", "500 ml", "750 ml", "1 litre"};
            case "ml":
                return new String[]{"250 ml", "500 ml", "750 ml", "1 litre"};
            default:
                return new String[]{"1", "2", "3", "5"};
        }
    }

    public static double lineTotal(double quantity, double ratePerUnit) {
        if (!Double.isFinite(quantity) || !Double.isFinite(ratePerUnit) || quantity < 0d || ratePerUnit < 0d) {
            throw new IllegalArgumentException("Quantity and rate must be finite, non-negative numbers.");
        }
        return Math.round(quantity * ratePerUnit * 100d) / 100d;
    }
}
