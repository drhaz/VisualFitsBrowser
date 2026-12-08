package org.cowjumping.FitsUtils;

/**
 * Parses sexagesimal coordinates as they appear in FITS headers, e.g. RA = '10:23:45.678' and
 * DEC = '-05:12:34.56'. Fields may be separated by colons or blanks; seconds, and minutes and seconds, may be
 * left out. A leading minus applies to the whole value, also when the first field is zero ('-00:30:00' is -0.5).
 */
public final class Sexagesimal {

    private Sexagesimal() {
    }

    /**
     * Parse a right ascension in hours, e.g. '10:23:45.678'. A single number with a decimal point, e.g.
     * '150.5', is taken as degrees and converted to hours, as headers often give RA in decimal degrees; a single
     * integer is taken as hours.
     *
     * @return the right ascension in hours.
     * @throws NumberFormatException if the value cannot be parsed.
     */
    public static double parseHours(String value) {
        String[] fields = fields(value);
        if (fields.length == 1 && fields[0].contains("."))
            return Double.parseDouble(fields[0]) / 15.;
        return combine(fields);
    }

    /**
     * Parse an angle in degrees, e.g. a declination '-05:12:34.56' or '-5.2096'.
     *
     * @return the angle in degrees.
     * @throws NumberFormatException if the value cannot be parsed.
     */
    public static double parseDegrees(String value) {
        return combine(fields(value));
    }

    private static String[] fields(String value) {
        if (value == null)
            throw new NumberFormatException("No value");
        String v = value.trim();
        if (v.isEmpty())
            throw new NumberFormatException("Empty value");
        String[] fields = v.split("[:\\s]+");
        if (fields.length > 3)
            throw new NumberFormatException("Too many fields in '" + value + "'");
        return fields;
    }

    private static double combine(String[] fields) {
        if (fields.length == 1)
            return Double.parseDouble(fields[0]);

        String first = fields[0];
        boolean negative = first.startsWith("-");
        double result = Math.abs(Double.parseDouble(first));
        double unit = 1;
        for (int i = 1; i < fields.length; i++) {
            unit /= 60.;
            double part = Double.parseDouble(fields[i]);
            if (part < 0)
                throw new NumberFormatException("Negative minutes or seconds in '" + String.join(":", fields) + "'");
            result += part * unit;
        }
        return negative ? -result : result;
    }
}
