package org.cowjumping.FitsUtils;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

/** Expected values are those of jsky's HMS and DMS, which Sexagesimal replaces. */
public class SexagesimalTest {

    private static final double EPS = 1e-12;

    @Test
    public void rightAscension() {
        assertEquals(10.396021666666666, Sexagesimal.parseHours("10:23:45.678"), EPS);
        assertEquals(10.396021666666666, Sexagesimal.parseHours("10 23 45.678"), EPS);
        assertEquals(10.396021666666666, Sexagesimal.parseHours("  10:23:45.678 "), EPS);
        assertEquals(0, Sexagesimal.parseHours("00:00:00"), EPS);
        assertEquals(23.999997222222223, Sexagesimal.parseHours("23:59:59.99"), EPS);
        assertEquals(5.2, Sexagesimal.parseHours("05:12"), EPS);
        assertEquals(1.0341666666666667, Sexagesimal.parseHours("1:2:3"), EPS);
    }

    @Test
    public void rightAscensionAsSingleNumber() {
        // with a decimal point: degrees; without: hours
        assertEquals(10.033333333333333, Sexagesimal.parseHours("150.5"), EPS);
        assertEquals(10.0, Sexagesimal.parseHours("150."), EPS);
        assertEquals(0.3333333333333333, Sexagesimal.parseHours("5.0"), EPS);
        assertEquals(5.0, Sexagesimal.parseHours("5"), EPS);
    }

    @Test
    public void declination() {
        assertEquals(-5.2096, Sexagesimal.parseDegrees("-05:12:34.56"), EPS);
        assertEquals(5.2096, Sexagesimal.parseDegrees("+05:12:34.56"), EPS);
        assertEquals(-5.209444444444444, Sexagesimal.parseDegrees(" -05 12 34"), EPS);
        assertEquals(150.5, Sexagesimal.parseDegrees("150.5"), EPS);
        assertEquals(-12.25, Sexagesimal.parseDegrees("-12.25"), EPS);
    }

    @Test
    public void minusAppliesToTheWholeValue() {
        assertEquals(-0.5, Sexagesimal.parseDegrees("-00:30:00"), EPS);
        assertEquals(-2.777777777777778E-4, Sexagesimal.parseDegrees("-0:0:1"), EPS);
        assertEquals(-1.388888888888889E-4, Sexagesimal.parseDegrees("-00:00:00.5"), EPS);
    }

    @Test
    public void fractionalMinutesAreKept() {
        // jsky dropped the fraction here and returned 10:23
        assertEquals(10 + 23.5 / 60, Sexagesimal.parseHours("10:23.5"), EPS);
    }

    @Test(expected = NumberFormatException.class)
    public void emptyValue() {
        Sexagesimal.parseHours("  ");
    }

    @Test(expected = NumberFormatException.class)
    public void noValue() {
        Sexagesimal.parseDegrees(null);
    }

    @Test(expected = NumberFormatException.class)
    public void notANumber() {
        Sexagesimal.parseDegrees("10h23m45s");
    }

    @Test(expected = NumberFormatException.class)
    public void tooManyFields() {
        Sexagesimal.parseHours("10:23:45:12");
    }
}
