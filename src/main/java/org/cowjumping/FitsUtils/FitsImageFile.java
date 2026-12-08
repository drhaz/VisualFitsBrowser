package org.cowjumping.FitsUtils;

import nom.tam.fits.BasicHDU;
import nom.tam.fits.Fits;
import nom.tam.fits.FitsException;
import nom.tam.fits.Header;
import nom.tam.fits.ImageHDU;
import nom.tam.image.StandardImageTiler;
import nom.tam.image.compression.hdu.CompressedImageHDU;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Read access to the images in a FITS file, for reading small regions of an image without loading all of it.
 * <p>
 * Every image HDU of the file, plain or tile compressed, is a {@link Plane}. Pixel values are returned as physical
 * values, i.e., with BSCALE and BZERO applied, and with BLANK integer pixels as NaN. For an image with more than two
 * axes, the first plane is read, as ds9 displays by default.
 * <p>
 * {@link #open(File)} keeps the file last opened open, so that repeated reads from the same file, e.g., during
 * imexam, do not parse the file again. It is opened again when it changed on disk.
 */
public class FitsImageFile implements Closeable {

    private final static Logger log = LogManager.getLogger(FitsImageFile.class);

    private static FitsImageFile cached = null;

    private final File file;
    private final long lastModified;
    private final long length;
    private final Fits fits;
    private final List<Plane> planes;

    /**
     * One image HDU of the file.
     */
    public static class Plane {
        private final FitsImageFile owner;
        private final BasicHDU<?> hdu;
        private StandardImageTiler tiler = null;
        /** The decompressed image of a compressed HDU, once read. */
        private Object decompressed = null;
        private final int hduIndex;
        private final String extName;
        private final int extVer;
        private final int nx;
        private final int ny;
        private final int nAxes;
        private final boolean hasDetsec;
        private final double bzero;
        private final double bscale;
        private final Long blank;
        private final Double gain;

        Plane(FitsImageFile owner, BasicHDU<?> hdu, int hduIndex, int[] axes, Header imageHeader,
              Header primaryHeader) {
            this.owner = owner;
            this.hdu = hdu;
            this.hduIndex = hduIndex;
            this.nAxes = axes.length;
            this.ny = axes[axes.length - 2];
            this.nx = axes[axes.length - 1];
            Header h = hdu.getHeader();
            String name = h.getStringValue("EXTNAME");
            this.extName = name == null ? null : name.trim();
            this.extVer = h.getIntValue("EXTVER", 1);
            this.hasDetsec = h.containsKey("DETSEC");
            this.bzero = imageHeader.getDoubleValue("BZERO", 0.);
            this.bscale = imageHeader.getDoubleValue("BSCALE", 1.);
            this.blank = imageHeader.containsKey("BLANK") ? Long.valueOf(imageHeader.getLongValue("BLANK")) : null;
            this.gain = gainOf(imageHeader, primaryHeader);
        }

        /**
         * The gain in electrons per ADU: GAIN of the image's header, or else of the primary header. If BUNIT says
         * the data are in electrons already, the gain is 1.
         *
         * @return the gain, or null if it is not known.
         */
        static Double gainOf(Header imageHeader, Header primaryHeader) {
            for (Header h : new Header[] { imageHeader, primaryHeader }) {
                if (h != null && isInElectrons(h.getStringValue("BUNIT")))
                    return 1.0;
            }
            for (Header h : new Header[] { imageHeader, primaryHeader }) {
                if (h != null && h.containsKey("GAIN")) {
                    double g = h.getDoubleValue("GAIN", Double.NaN);
                    if (g > 0 && !Double.isInfinite(g))
                        return g;
                    log.warn("Ignoring invalid GAIN " + h.getStringValue("GAIN"));
                    return null;
                }
            }
            return null;
        }

        /** True for a BUNIT that means electrons, like "electron", "electrons" or "e-". */
        static boolean isInElectrons(String bunit) {
            if (bunit == null)
                return false;
            String u = bunit.trim().toLowerCase();
            return u.equals("electron") || u.equals("electrons") || u.equals("e-") || u.equals("e");
        }

        /** Gain in electrons per ADU, or null if the header does not give it; see {@link #gainOf}. */
        public Double getGain() {
            return gain;
        }

        /** Index of the HDU in the file; 0 is the primary HDU. */
        public int getHduIndex() {
            return hduIndex;
        }

        /** EXTNAME of the HDU, or null if it has none. */
        public String getExtName() {
            return extName;
        }

        public int getExtVer() {
            return extVer;
        }

        /** Image size along x (NAXIS1). */
        public int getNx() {
            return nx;
        }

        /** Image size along y (NAXIS2). */
        public int getNy() {
            return ny;
        }

        public boolean hasDetsec() {
            return hasDetsec;
        }

        public FitsImageFile getFile() {
            return owner;
        }

        /** A name for display, like ds9 uses: file.fits[EXTNAME] or file.fits[n]; just file.fits for the primary. */
        public String getLabel() {
            String fn = owner.file.getName();
            if (extName != null && !extName.isEmpty())
                return fn + "[" + extName + (extVer != 1 ? "," + extVer : "") + "]";
            if (hduIndex > 0)
                return fn + "[" + hduIndex + "]";
            return fn;
        }

        /** true if the 0-based pixel (ix, iy) is inside the image. */
        public boolean contains(int ix, int iy) {
            return ix >= 0 && iy >= 0 && ix < nx && iy < ny;
        }

        /** The physical value of the 0-based pixel (ix, iy). */
        public float getPixel(int ix, int iy) throws IOException {
            return read(ix, iy, 1, 1)[0];
        }

        /**
         * Read a region of the image, starting at the 0-based pixel (x0, y0), with width w and height h. The region
         * must lie inside the image. The result is in row order: index (y - y0) * w + (x - x0).
         */
        public float[] read(int x0, int y0, int w, int h) throws IOException {
            if (x0 < 0 || y0 < 0 || w < 1 || h < 1 || x0 + w > nx || y0 + h > ny)
                throw new IllegalArgumentException(String.format("Region %d,%d %dx%d is not inside the %dx%d image %s",
                        x0, y0, w, h, nx, ny, getLabel()));

            int[] corners = new int[nAxes];
            int[] lengths = new int[nAxes];
            for (int ii = 0; ii < nAxes; ii++)
                lengths[ii] = 1;
            corners[nAxes - 2] = y0;
            corners[nAxes - 1] = x0;
            lengths[nAxes - 2] = h;
            lengths[nAxes - 1] = w;

            Object tile;
            synchronized (owner) {
                if (hdu instanceof CompressedImageHDU) {
                    tile = readCompressed(corners, lengths, w * h);
                } else {
                    if (tiler == null)
                        tiler = ((ImageHDU) hdu).getTiler();
                    tile = tiler.getTile(corners, lengths);
                }
            }
            return toPhysical(tile, w * h);
        }

        /**
         * Read a region of a tile compressed image. The image is decompressed completely the first time, and kept
         * in memory while this file is open.
         * <p>
         * nom.tam's CompressedImageTiler can decompress just the tiles needed, but restores quantized floating
         * point data with subtractive dithering (as in LCO .fz files) to wrong values (seen in nom.tam 1.21.1 and
         * 1.23.1), so it is not used.
         */
        private Object readCompressed(int[] corners, int[] lengths, int n) throws IOException {
            if (decompressed == null) {
                long start = System.currentTimeMillis();
                try {
                    decompressed = ((CompressedImageHDU) hdu).asImageHDU().getKernel();
                } catch (FitsException e) {
                    throw new IOException("Cannot decompress " + getLabel() + ": " + e.getMessage(), e);
                }
                log.info("Decompressed " + getLabel() + " in " + (System.currentTimeMillis() - start) + " ms");
            }

            // descend to the first plane of the leading axes, then copy row by row
            Object rows = decompressed;
            for (int ii = 0; ii < corners.length - 2; ii++)
                rows = Array.get(rows, corners[ii]);
            int y0 = corners[corners.length - 2];
            int x0 = corners[corners.length - 1];
            int h = lengths[lengths.length - 2];
            int w = lengths[lengths.length - 1];
            Object out = Array.newInstance(Array.get(rows, 0).getClass().getComponentType(), n);
            for (int yy = 0; yy < h; yy++)
                System.arraycopy(Array.get(rows, y0 + yy), x0, out, yy * w, w);
            return out;
        }

        private float[] toPhysical(Object tile, int n) {
            float[] out = new float[n];
            if (tile instanceof float[]) {
                // floating point data: BSCALE / BZERO are rare, but allowed
                float[] t = (float[]) tile;
                for (int ii = 0; ii < n; ii++)
                    out[ii] = (float) (bzero + bscale * t[ii]);
            } else if (tile instanceof double[]) {
                double[] t = (double[]) tile;
                for (int ii = 0; ii < n; ii++)
                    out[ii] = (float) (bzero + bscale * t[ii]);
            } else if (tile instanceof byte[]) {
                byte[] t = (byte[]) tile;
                for (int ii = 0; ii < n; ii++)
                    out[ii] = scaleInteger(t[ii] & 0xFF);
            } else if (tile instanceof short[]) {
                short[] t = (short[]) tile;
                for (int ii = 0; ii < n; ii++)
                    out[ii] = scaleInteger(t[ii]);
            } else if (tile instanceof int[]) {
                int[] t = (int[]) tile;
                for (int ii = 0; ii < n; ii++)
                    out[ii] = scaleInteger(t[ii]);
            } else if (tile instanceof long[]) {
                long[] t = (long[]) tile;
                for (int ii = 0; ii < n; ii++)
                    out[ii] = scaleInteger(t[ii]);
            } else {
                throw new IllegalStateException("Unsupported image data type " + tile.getClass().getSimpleName());
            }
            return out;
        }

        private float scaleInteger(long raw) {
            if (blank != null && raw == blank)
                return Float.NaN;
            return (float) (bzero + bscale * raw);
        }

        @Override
        public String toString() {
            return getLabel() + " (" + nx + "x" + ny + ")";
        }
    }

    private FitsImageFile(File file) throws IOException, FitsException {
        this.file = file;
        this.lastModified = file.lastModified();
        this.length = file.length();
        // Reading a file, nom.tam defers reading the data until they are needed.
        this.fits = new Fits(file);
        List<Plane> list = new ArrayList<Plane>();
        try {
            BasicHDU<?>[] hdus = fits.read();
            for (int ii = 0; ii < hdus.length; ii++) {
                BasicHDU<?> hdu = hdus[ii];
                if (hdu instanceof CompressedImageHDU) {
                    CompressedImageHDU c = (CompressedImageHDU) hdu;
                    int[] axes = c.getImageAxes();
                    if (axes != null && axes.length >= 2)
                        list.add(new Plane(this, hdu, ii, axes, c.getImageHeader(), primaryHeader(hdus, ii)));
                } else if (hdu instanceof ImageHDU) {
                    int[] axes = hdu.getAxes();
                    if (axes != null && axes.length >= 2)
                        list.add(new Plane(this, hdu, ii, axes, hdu.getHeader(), primaryHeader(hdus, ii)));
                }
            }
        } catch (RuntimeException e) {
            // FitsException is a RuntimeException
            fits.close();
            throw e;
        }
        this.planes = Collections.unmodifiableList(list);
    }

    /** The primary header, as a fallback for keywords of extension ii; null for the primary HDU itself. */
    private static Header primaryHeader(BasicHDU<?>[] hdus, int ii) {
        return ii > 0 && hdus.length > 0 ? hdus[0].getHeader() : null;
    }

    /**
     * Open a FITS file for reading images, or return the instance opened last if it is for the same file and the
     * file did not change since. Opening a different file closes the one opened last.
     */
    public static synchronized FitsImageFile open(File file) throws IOException, FitsException {
        File f = file.getCanonicalFile();
        if (cached != null && cached.file.equals(f) && cached.lastModified == f.lastModified()
                && cached.length == f.length()) {
            return cached;
        }
        if (cached != null) {
            cached.close();
            cached = null;
        }
        long start = System.currentTimeMillis();
        cached = new FitsImageFile(f);
        log.debug("Opened " + f + " with image HDUs " + cached.planes + " in "
                + (System.currentTimeMillis() - start) + " ms");
        return cached;
    }

    public File getFile() {
        return file;
    }

    /** All image HDUs of the file, in file order. */
    public List<Plane> getPlanes() {
        return planes;
    }

    /**
     * true if the file is a mosaic as VisualFitsBrowser displays it: more than one image HDU, and all of them have
     * a DETSEC keyword (see SAMPUtilities.isMEF).
     */
    public boolean isMosaic() {
        if (planes.size() < 2)
            return false;
        for (Plane p : planes)
            if (!p.hasDetsec())
                return false;
        return true;
    }

    /**
     * Find the image named by a ds9 extension specification, the text between the brackets of file.fits[...]:
     * an HDU number (e.g. "2"), an EXTNAME ("SCI") or an EXTNAME and EXTVER ("SCI,2"). An empty or null
     * specification means the first image in the file, which ds9 displays in that case.
     *
     * @return the image, or null if there is no such image in the file.
     */
    public Plane resolve(String extSpec) {
        if (planes.isEmpty())
            return null;
        if (extSpec == null || extSpec.trim().isEmpty())
            return planes.get(0);

        String spec = extSpec.trim();
        try {
            int index = Integer.parseInt(spec);
            for (Plane p : planes)
                if (p.getHduIndex() == index)
                    return p;
            return null;
        } catch (NumberFormatException e) {
            // not a number: an extension name
        }

        String name = spec;
        Integer ver = null;
        int comma = spec.indexOf(',');
        if (comma >= 0) {
            name = spec.substring(0, comma).trim();
            try {
                ver = Integer.parseInt(spec.substring(comma + 1).trim());
            } catch (NumberFormatException e) {
                // ignore the version
            }
        }
        for (Plane p : planes) {
            if (name.equalsIgnoreCase(p.getExtName()) && (ver == null || ver == p.getExtVer()))
                return p;
        }
        return null;
    }

    @Override
    public synchronized void close() {
        try {
            fits.close();
        } catch (IOException e) {
            log.warn("While closing " + file + ": " + e.getMessage());
        }
    }
}
