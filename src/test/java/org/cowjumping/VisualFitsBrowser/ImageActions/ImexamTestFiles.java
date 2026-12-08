package org.cowjumping.VisualFitsBrowser.ImageActions;

import nom.tam.fits.BasicHDU;
import nom.tam.fits.Fits;
import nom.tam.fits.ImageHDU;
import nom.tam.fits.NullDataHDU;
import nom.tam.fits.compression.algorithm.quant.QuantizeOption;
import nom.tam.fits.header.Compression;
import nom.tam.image.compression.hdu.CompressedImageHDU;

import java.io.File;

/** FITS files for imexam tests. */
public class ImexamTestFiles {

    static final int N = 64;

    /** Value of the float test image at 0-based pixel (x, y). */
    static float floatValue(int x, int y) {
        return 123456.789f * (x + 1) / 7 + (y + 1) * 0.0123f;
    }

    /** Value of image ext (1..4) of the mosaic at 0-based pixel (x, y): a background of 1000 * ext and a star. */
    static float mosaicValue(int ext, int x, int y) {
        int sx = 20 + 5 * ext - 1;
        int sy = 40 - 5 * ext - 1;
        return (float) (1000 * ext + 500 * Math.exp(-((x - sx) * (x - sx) + (y - sy) * (y - sy)) / 8.));
    }

    static File floatImage(File dir) throws Exception {
        float[][] d = new float[N][N];
        for (int y = 0; y < N; y++)
            for (int x = 0; x < N; x++)
                d[y][x] = floatValue(x, y);
        d[9][9] = Float.NaN;
        return write(new File(dir, "float.fits"), Fits.makeHDU(d));
    }

    /** 16 bit integers with BZERO 32768 and BLANK: physical values 60000 + 10 x + y (0-based). */
    static File int16Image(File dir) throws Exception {
        short[][] d = new short[N][N];
        for (int y = 0; y < N; y++)
            for (int x = 0; x < N; x++)
                d[y][x] = (short) (60000 + 10 * x + y - 32768);
        d[5][5] = -1;
        BasicHDU<?> hdu = Fits.makeHDU(d);
        hdu.addValue("BZERO", 32768, "");
        hdu.addValue("BSCALE", 1, "");
        hdu.addValue("BLANK", -1, "");
        return write(new File(dir, "int16.fits"), hdu);
    }

    /** Gain of mosaic image SCIe, from its GAIN keyword. */
    static double mosaicGain(int ext) {
        return 1.5 + 0.1 * ext;
    }

    /** A mosaic of 2x2 images SCI1..SCI4 with DETSEC and GAIN, as ds9 shows it with "mosaicimage iraf". */
    static File mosaic(File dir) throws Exception {
        Fits fits = new Fits();
        fits.addHDU(new NullDataHDU());
        int[][] pos = {{0, 0}, {1, 0}, {0, 1}, {1, 1}};
        for (int e = 1; e <= 4; e++) {
            float[][] d = new float[N][N];
            for (int y = 0; y < N; y++)
                for (int x = 0; x < N; x++)
                    d[y][x] = mosaicValue(e, x, y);
            BasicHDU<?> hdu = Fits.makeHDU(d);
            hdu.addValue("EXTNAME", "SCI" + e, "");
            int ox = pos[e - 1][0] * N;
            int oy = pos[e - 1][1] * N;
            hdu.addValue("DATASEC", String.format("[1:%d,1:%d]", N, N), "");
            hdu.addValue("DETSEC", String.format("[%d:%d,%d:%d]", ox + 1, ox + N, oy + 1, oy + N), "");
            hdu.addValue("GAIN", mosaicGain(e), "e-/ADU");
            fits.addHDU(hdu);
        }
        File f = new File(dir, "mosaic.fits");
        fits.write(f);
        fits.close();
        return f;
    }

    /**
     * A tile compressed file like LCO's .fz files: float data quantized with subtractive dithering, in an extension
     * SCI, followed by an uncompressed copy in extension REF.
     */
    static File compressedFloatImage(File dir) throws Exception {
        float[][] d = new float[N][N];
        java.util.Random r = new java.util.Random(1);
        for (int y = 0; y < N; y++)
            for (int x = 0; x < N; x++)
                d[y][x] = (float) (100 + 10 * r.nextGaussian());

        ImageHDU image = (ImageHDU) Fits.makeHDU(d);
        CompressedImageHDU c = CompressedImageHDU.fromImageHDU(image, N, 1);
        c.setCompressAlgorithm(Compression.ZCMPTYPE_RICE_1);
        c.setQuantAlgorithm(Compression.ZQUANTIZ_SUBTRACTIVE_DITHER_1);
        c.getCompressOption(QuantizeOption.class).setQlevel(4);
        c.compress();
        c.addValue("EXTNAME", "SCI", "");

        Fits fits = new Fits();
        fits.addHDU(new NullDataHDU());
        fits.addHDU(c);
        File f = new File(dir, "compressed.fits.fz");
        fits.write(f);
        fits.close();
        return f;
    }

    private static File write(File f, BasicHDU<?> hdu) throws Exception {
        Fits fits = new Fits();
        fits.addHDU(hdu);
        fits.write(f);
        fits.close();
        return f;
    }
}
