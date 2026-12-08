package org.cowjumping.VisualFitsBrowser.ImageActions;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A key press in ds9's imexam mode, as reported for the request {@link #IEXAM_MACRO}.
 * <p>
 * ds9 replies with the key, the image coordinates of the cursor, the pixel value under the cursor between bars, and
 * the file name, e.g. {@code r 29.75 30.33 |2500| /data/file.fits[SCI2]}. The value is empty when the cursor is not
 * on the image; ds9 then reports the position as 0 0.
 * <p>
 * {@code $filename(cursor)} is a macro that VisualFitsBrowser's ds9 patch adds (see SAMPUtilities.launchds9): it
 * names the image under the cursor, which matters for mosaics, where plain {@code $filename} always names the
 * first image. A ds9 without the patch replaces just the {@code $filename} part and leaves {@code (cursor)} behind,
 * so that the reply shows whether the file name is the one under the cursor.
 */
public class Ds9ImexamEvent {

    /** The ds9 iexam request (for a ds9.get SAMP call) whose reply this class parses. */
    public static final String IEXAM_MACRO = "iexam key {$x(image) $y(image) |$value| $filename(cursor)}";

    private static final String CURSOR_SUFFIX = "(cursor)";

    private static final Pattern REPLY = Pattern.compile("^\\s*(\\S+)\\s+(\\S+)\\s+(\\S+)\\s+\\|([^|]*)\\|\\s*(.*?)\\s*$");

    /** A file name followed by one or more bracketed specifications, e.g. file.fits[SCI] or file.fits[1][*,1:100]. */
    private static final Pattern FILE_SPEC = Pattern.compile("^(.*?)((\\[[^\\[\\]]*\\])+)$");

    private final String key;
    private final double x;
    private final double y;
    private final String valueText;
    private final String fileName;
    private final String extSpec;
    private final boolean cursorFileName;

    private Ds9ImexamEvent(String key, double x, double y, String valueText, String fileName, String extSpec,
                           boolean cursorFileName) {
        this.key = key;
        this.x = x;
        this.y = y;
        this.valueText = valueText;
        this.fileName = fileName;
        this.extSpec = extSpec;
        this.cursorFileName = cursorFileName;
    }

    /**
     * Parse ds9's reply to {@link #IEXAM_MACRO}.
     *
     * @throws IllegalArgumentException if the reply does not have the expected form.
     */
    public static Ds9ImexamEvent parse(String reply) {
        if (reply == null)
            throw new IllegalArgumentException("No reply from ds9");
        Matcher m = REPLY.matcher(reply);
        if (!m.matches())
            throw new IllegalArgumentException("Unexpected imexam reply from ds9: " + reply);

        double x;
        double y;
        try {
            x = Double.parseDouble(m.group(2));
            y = Double.parseDouble(m.group(3));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Unexpected coordinates in imexam reply from ds9: " + reply);
        }

        String file = m.group(5);
        boolean cursorFileName = true;
        if (file.endsWith(CURSOR_SUFFIX)) {
            // ds9 without the patch
            cursorFileName = false;
            file = file.substring(0, file.length() - CURSOR_SUFFIX.length()).trim();
        }

        String path = file;
        String extSpec = null;
        Matcher f = FILE_SPEC.matcher(file);
        if (f.matches()) {
            path = f.group(1);
            String brackets = f.group(2);
            extSpec = brackets.substring(1, brackets.indexOf(']'));
        }

        return new Ds9ImexamEvent(m.group(1), x, y, m.group(4).trim(), path, extSpec, cursorFileName);
    }

    /** The key pressed, as ds9 names it, e.g. "r". */
    public String getKey() {
        return key;
    }

    /** x position of the cursor in ds9 image coordinates: 1-based, pixel centers at integer values. */
    public double getX() {
        return x;
    }

    /** y position of the cursor in ds9 image coordinates. */
    public double getY() {
        return y;
    }

    /** true if the cursor was on the image, i.e., ds9 reported a pixel value. */
    public boolean isOnImage() {
        return !valueText.isEmpty();
    }

    /**
     * The pixel value ds9 displays under the cursor: NaN for a NaN pixel, null if the cursor was not on the image
     * or the value cannot be read. ds9 rounds it to its display precision, by default 6 significant digits.
     */
    public Double getValue() {
        if (valueText.isEmpty())
            return null;
        try {
            return Double.valueOf(valueText);
        } catch (NumberFormatException e) {
            // ds9 writes "nan"
            return valueText.equalsIgnoreCase("nan") ? Double.valueOf(Double.NaN) : null;
        }
    }

    /** The file name of the displayed image, without the extension specification; empty if ds9 shows no file. */
    public String getFileName() {
        return fileName;
    }

    /** The text between the brackets after the file name, e.g. "SCI" or "2"; null if there are none. */
    public String getExtSpec() {
        return extSpec;
    }

    /**
     * true if ds9 named the file and extension under the cursor ($filename(cursor) of the patched ds9). false if
     * ds9 named the frame's first file and extension, which is wrong for any but the first image of a mosaic.
     */
    public boolean isCursorFileName() {
        return cursorFileName;
    }

    @Override
    public String toString() {
        return String.format("key %s at %.2f %.2f value '%s' in %s[%s]%s", key, x, y, valueText, fileName,
                extSpec == null ? "" : extSpec, cursorFileName ? "" : " (first image of frame)");
    }
}
