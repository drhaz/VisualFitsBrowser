package org.cowjumping.VisualFitsBrowser.ImageActions;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.cowjumping.FitsUtils.FitsImageFile;
import org.cowjumping.FitsUtils.FitsImageFile.Plane;
import org.cowjumping.FitsUtils.ImageContainer;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Finds the image of an imexam key press in the FITS file that ds9 displays, and reads image data from that file.
 * <p>
 * ds9 reports the file name, the image coordinates, and the pixel value under the cursor. Before the file's data are
 * used, the pixel value at those coordinates in the file is compared with ds9's value. This catches a file that
 * changed on disk since ds9 loaded it, and, in a mosaic, a ds9 without VisualFitsBrowser's patch, which always names
 * the first image of the mosaic: the image that has ds9's value at those coordinates is used instead, if it is the
 * only one.
 */
public class ImexamDataLocator {

    private final static Logger log = LogManager.getLogger(ImexamDataLocator.class);

    /** Key in {@link ImageContainer#MetaInfo} for the name of the image a cutout comes from, e.g. file.fits[SCI2]. */
    public static final String SOURCE_LABEL = "imexam.source";

    /**
     * Relative tolerance for comparing ds9's pixel value with the file: ds9 shows 6 significant digits by default.
     */
    static final double VALUE_TOLERANCE = 1e-5;

    /** Tolerance for a second comparison, for a ds9 set to display fewer digits. */
    static final double LOOSE_VALUE_TOLERANCE = 1e-3;

    /** A key press that could not be located in a file. */
    public static class ImexamException extends Exception {
        private final boolean useDs9Cutout;

        ImexamException(String message, boolean useDs9Cutout) {
            super(message);
            this.useDs9Cutout = useDs9Cutout;
        }

        /**
         * true if the data should be requested from ds9 instead, e.g. because the file cannot be read. false if the
         * key press cannot be evaluated: the message says why.
         */
        public boolean isUseDs9Cutout() {
            return useDs9Cutout;
        }
    }

    /** The image and pixel of a key press. */
    public static class Location {
        private final Plane plane;
        private final double x;
        private final double y;

        Location(Plane plane, double x, double y) {
            this.plane = plane;
            this.x = x;
            this.y = y;
        }

        public Plane getPlane() {
            return plane;
        }

        /** x in ds9 image coordinates: 1-based, pixel centers at integer values. */
        public double getX() {
            return x;
        }

        public double getY() {
            return y;
        }

        /** 0-based index of the pixel column. */
        public int getPixelX() {
            return pixelIndex(x);
        }

        /** 0-based index of the pixel row. */
        public int getPixelY() {
            return pixelIndex(y);
        }

        /** true if this location is in the same image of the same file as the other. */
        public boolean isSameImage(Location other) {
            return other != null && plane.getFile() == other.plane.getFile()
                    && plane.getHduIndex() == other.plane.getHduIndex();
        }
    }

    /** 0-based pixel index of a ds9 image coordinate. */
    static int pixelIndex(double ds9Coordinate) {
        return (int) Math.floor(ds9Coordinate + 0.5) - 1;
    }

    /**
     * Find the image and pixel of a key press.
     *
     * @throws ImexamException if the key press cannot be located in a file.
     */
    public static Location locate(Ds9ImexamEvent event) throws ImexamException {

        if (!event.isOnImage())
            throw new ImexamException("The cursor was not on an image.", false);
        if (event.getFileName().isEmpty())
            throw new ImexamException("ds9 does not report a file name for this image.", true);

        File file = new File(event.getFileName());
        if (!file.canRead())
            throw new ImexamException("Cannot read the file " + file + ".", true);

        FitsImageFile fits;
        try {
            fits = FitsImageFile.open(file);
        } catch (Exception e) {
            log.warn("Cannot open " + file + " for imexam: " + e.getMessage());
            throw new ImexamException("Cannot read the file " + file + ": " + e.getMessage(), true);
        }

        Plane named = fits.resolve(event.getExtSpec());
        // ds9 without the patch names the first image of a mosaic, whichever image the cursor is on.
        boolean trustName = event.isCursorFileName() || !fits.isMosaic();
        int ix = pixelIndex(event.getX());
        int iy = pixelIndex(event.getY());
        Double value = event.getValue();

        try {
            if (value == null) {
                if (named != null && trustName && named.contains(ix, iy))
                    return new Location(named, event.getX(), event.getY());
                throw new ImexamException("ds9 did not report a pixel value, so the image cannot be checked.", true);
            }

            if (trustName && named != null && named.contains(ix, iy)
                    && matches(named.getPixel(ix, iy), value, VALUE_TOLERANCE))
                return new Location(named, event.getX(), event.getY());

            List<Plane> candidates = findByValue(fits, ix, iy, value, VALUE_TOLERANCE);
            if (candidates.isEmpty())
                candidates = findByValue(fits, ix, iy, value, LOOSE_VALUE_TOLERANCE);

            if (candidates.size() == 1) {
                Plane p = candidates.get(0);
                if (p != named)
                    log.info("ds9 named " + (named == null ? event.getExtSpec() : named.getLabel())
                            + ", but the value under the cursor is that of " + p.getLabel() + ": using that.");
                return new Location(p, event.getX(), event.getY());
            }

            if (candidates.isEmpty())
                throw new ImexamException(String.format("The pixel value ds9 shows at %.1f %.1f (%s) is not in %s: "
                                + "the file may have changed since ds9 loaded it.", event.getX(), event.getY(),
                        value, file.getName()), true);

            if (trustName && candidates.contains(named))
                return new Location(named, event.getX(), event.getY());

            StringBuilder names = new StringBuilder();
            for (Plane p : candidates)
                names.append(names.length() > 0 ? ", " : "").append(p.getLabel());
            throw new ImexamException(String.format("Cannot tell which image of the mosaic the key was pressed on: "
                    + "%s all have the value %s at %.1f %.1f.%nStart ds9 from VisualFitsBrowser (double click the "
                    + "ds9 indicator) so that ds9 reports the image under the cursor.", names, value, event.getX(),
                    event.getY()), false);

        } catch (IOException e) {
            log.warn("While reading " + file + " for imexam: " + e.getMessage());
            throw new ImexamException("Cannot read the file " + file + ": " + e.getMessage(), true);
        }
    }

    private static List<Plane> findByValue(FitsImageFile fits, int ix, int iy, double value, double tolerance)
            throws IOException {
        List<Plane> result = new ArrayList<Plane>();
        for (Plane p : fits.getPlanes()) {
            if (p.contains(ix, iy) && matches(p.getPixel(ix, iy), value, tolerance))
                result.add(p);
        }
        return result;
    }

    /** true if a pixel value from the file equals the value ds9 shows, within ds9's rounding. */
    static boolean matches(float fileValue, double ds9Value, double tolerance) {
        if (Double.isNaN(ds9Value) || Float.isNaN(fileValue))
            return Double.isNaN(ds9Value) && Float.isNaN(fileValue);
        return Math.abs(fileValue - ds9Value) <= tolerance * Math.abs(ds9Value) + 1e-30;
    }

    /**
     * Read a square cutout of the given side length centered on a key press, clipped to the image.
     */
    public static ImageContainer cutoutAround(Location loc, int size) throws IOException {
        int x0 = loc.getPixelX() - size / 2;
        int y0 = loc.getPixelY() - size / 2;
        return cutout(loc.getPlane(), x0, y0, x0 + size - 1, y0 + size - 1);
    }

    /**
     * Read a cutout that contains both locations with a margin, clipped to the image. It is square where the image
     * allows, so that the display shows it undistorted; its side length is at most maxSize, around the middle of
     * the two locations.
     */
    public static ImageContainer cutoutAround(Location a, Location b, int margin, int maxSize) throws IOException {
        int size = Math.max(Math.abs(a.getPixelX() - b.getPixelX()), Math.abs(a.getPixelY() - b.getPixelY()))
                + 2 * margin + 1;
        size = Math.min(size, maxSize);
        int xc = (a.getPixelX() + b.getPixelX()) / 2;
        int yc = (a.getPixelY() + b.getPixelY()) / 2;
        int x0 = xc - size / 2;
        int y0 = yc - size / 2;
        return cutout(a.getPlane(), x0, y0, x0 + size - 1, y0 + size - 1);
    }

    /**
     * Read the 0-based pixel region x0..x1, y0..y1 (inclusive), clipped to the image, into an ImageContainer. Its
     * window offset is the ds9 image coordinate of its first pixel, as for cutouts that ds9 sends.
     */
    static ImageContainer cutout(Plane plane, int x0, int y0, int x1, int y1) throws IOException {
        x0 = Math.max(0, x0);
        y0 = Math.max(0, y0);
        x1 = Math.min(plane.getNx() - 1, x1);
        y1 = Math.min(plane.getNy() - 1, y1);
        int w = x1 - x0 + 1;
        int h = y1 - y0 + 1;
        if (w < 1 || h < 1)
            throw new IllegalArgumentException("Cutout region is outside of " + plane);
        if (x0 + 1 > Short.MAX_VALUE || y0 + 1 > Short.MAX_VALUE)
            throw new IllegalArgumentException("Cutout region is beyond pixel " + Short.MAX_VALUE + " of " + plane);

        ImageContainer gs = new ImageContainer();
        gs.setImage(plane.read(x0, y0, w, h), w, h);
        gs.setWindow_Offset_X((short) (x0 + 1));
        gs.setWindow_Offset_Y((short) (y0 + 1));
        gs.MetaInfo.put(SOURCE_LABEL, plane.getLabel());
        if (plane.getGain() != null)
            gs.setGain(plane.getGain().floatValue());
        return gs;
    }
}
