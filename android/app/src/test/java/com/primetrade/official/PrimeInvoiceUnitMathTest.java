package com.primetrade.official;

import org.junit.Test;
import static org.junit.Assert.*;

public final class PrimeInvoiceUnitMathTest {
    @Test public void kilogramQuickPicksUseFractionalKilograms() {
        assertArrayEquals(new double[]{0.25d,0.5d,0.75d,1d},PrimeInvoiceUnitMath.quickQuantities("kg"),0.000001d);
        assertEquals("250 g",PrimeInvoiceUnitMath.quickLabels("kg")[0]);
    }

    @Test public void gramQuickPicksUseWholeGrams() {
        assertArrayEquals(new double[]{250d,500d,750d,1000d},PrimeInvoiceUnitMath.quickQuantities("g"),0.000001d);
    }

    @Test public void litreAndMillilitreAreConvertedToTheirStockBaseUnit() {
        assertArrayEquals(new double[]{0.25d,0.5d,0.75d,1d},PrimeInvoiceUnitMath.quickQuantities("liter"),0.000001d);
        assertArrayEquals(new double[]{250d,500d,750d,1000d},PrimeInvoiceUnitMath.quickQuantities("ml"),0.000001d);
    }

    @Test public void quarterKilogramAtTwoHundredPerKilogramIsFiftyRupees() {
        assertEquals(50d,PrimeInvoiceUnitMath.lineTotal(0.25d,200d),0.000001d);
        assertEquals(100d,PrimeInvoiceUnitMath.lineTotal(0.5d,200d),0.000001d);
    }

    @Test public void lineTotalRoundsToTwoCurrencyDecimals() {
        assertEquals(10.01d,PrimeInvoiceUnitMath.lineTotal(0.333d,30.06d),0.000001d);
    }

    @Test(expected=IllegalArgumentException.class)
    public void negativeQuantitiesAreRejected() {
        PrimeInvoiceUnitMath.lineTotal(-0.25d,200d);
    }
}
