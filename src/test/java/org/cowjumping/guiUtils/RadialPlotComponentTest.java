package org.cowjumping.guiUtils;

import org.cowjumping.FitsUtils.CentroidSupport;
import org.cowjumping.FitsUtils.ImageContainer;
import org.cowjumping.guiUtils.RadialPlotComponent.OneDPlotModes;
import org.junit.Test;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.metadata.IIOMetadataNode;
import javax.imageio.stream.ImageInputStream;
import javax.swing.SwingUtilities;
import java.awt.image.BufferedImage;
import java.io.File;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class RadialPlotComponentTest {

    private static ImageContainer star() {
        int n = 31;
        float[] img = new float[n * n];
        for (int y = 0; y < n; y++)
            for (int x = 0; x < n; x++) {
                double r2 = (x - 15) * (x - 15) + (y - 15) * (y - 15);
                img[y * n + x] = (float) (1000 + 200000 * Math.exp(-r2 / 8.0));
            }
        ImageContainer gs = new ImageContainer();
        gs.setImage(img, n, n);
        CentroidSupport.findSkyandPeak(gs, 2, 3);
        CentroidSupport.MomentAnalysis(gs, 2, n - 2, 2, n - 2);
        return gs;
    }

    @Test
    public void starProfileHasLabelsAndCountsAboveSky() throws Exception {
        RadialPlotComponent rp = new RadialPlotComponent(250, 250);
        ImageContainer gs = star();
        SwingUtilities.invokeAndWait(() -> rp.updateData(gs, OneDPlotModes.LINE_Y));
        assertArrayEquals(new String[] { "Distance in y [pixel]", RadialPlotComponent.LABEL_COUNTS_ABOVE_SKY },
                rp.getAxisLabels());
        assertTrue(rp.getSeriesSizes()[0] > 0);
        assertTrue(rp.getSeriesSizes()[1] > 0);
        assertEquals(200000, rp.getMaxDataValue(), 100);
    }

    @Test
    public void vectorProfileIsInCounts() throws Exception {
        RadialPlotComponent rp = new RadialPlotComponent(250, 250);
        ImageContainer gs = star();
        SwingUtilities.invokeAndWait(() -> rp.updateVectorData(gs, 5, 15, 25, 15));
        assertArrayEquals(new String[] { "Distance along vector [pixel]", RadialPlotComponent.LABEL_COUNTS },
                rp.getAxisLabels());
        assertEquals(21, rp.getSeriesSizes()[0]);
        assertEquals(0, rp.getSeriesSizes()[1]);
        assertEquals(201000, rp.getMaxDataValue(), 1);
    }

    @Test
    public void labelForEachMode() {
        assertEquals("Radius [pixel]", RadialPlotComponent.xAxisLabel(OneDPlotModes.RADIAL));
        assertEquals("Distance in x [pixel]", RadialPlotComponent.xAxisLabel(OneDPlotModes.LINE_X));
    }

    @Test
    public void savedPlotHasHighResolution() throws Exception {
        RadialPlotComponent rp = new RadialPlotComponent(250, 250);
        ImageContainer gs = star();
        SwingUtilities.invokeAndWait(() -> rp.updateData(gs, OneDPlotModes.RADIAL));

        BufferedImage image = RadialPlotComponent.renderHighResolution(rp.getChart(), 250, 200,
                RadialPlotComponent.EXPORT_SCALE);
        assertEquals(1000, image.getWidth());
        assertEquals(800, image.getHeight());

        File file = File.createTempFile("radialplot", ".png");
        file.deleteOnExit();
        RadialPlotComponent.writePng(image, file, 288);

        ImageReader reader = ImageIO.getImageReadersByFormatName("png").next();
        try (ImageInputStream in = ImageIO.createImageInputStream(file)) {
            reader.setInput(in);
            assertEquals(1000, reader.getWidth(0));
            IIOMetadataNode root = (IIOMetadataNode) reader.getImageMetadata(0).getAsTree("javax_imageio_png_1.0");
            IIOMetadataNode phys = (IIOMetadataNode) root.getElementsByTagName("pHYs").item(0);
            double dpi = Integer.parseInt(phys.getAttribute("pixelsPerUnitXAxis")) * 0.0254;
            assertEquals(288, dpi, 0.1);
        } finally {
            reader.dispose();
        }
    }

    @Test
    public void countsInElectronsWhenGainIsKnown() throws Exception {
        RadialPlotComponent rp = new RadialPlotComponent(250, 250);
        ImageContainer gs = star();
        gs.setGain(2.0f);
        SwingUtilities.invokeAndWait(() -> rp.setShowElectrons(false)); // the choice is remembered across tests
        SwingUtilities.invokeAndWait(() -> rp.updateData(gs, OneDPlotModes.RADIAL));
        assertTrue(rp.getElectronsMenuItem().isEnabled());
        assertEquals(200000, rp.getMaxDataValue(), 100);
        double fitAdu = rp.getMaxFitValue();

        SwingUtilities.invokeAndWait(() -> rp.setShowElectrons(true));
        assertTrue(rp.isShowingElectrons());
        assertEquals(RadialPlotComponent.LABEL_ELECTRONS_ABOVE_SKY, rp.getAxisLabels()[1]);
        assertEquals(400000, rp.getMaxDataValue(), 200);
        assertEquals(2 * fitAdu, rp.getMaxFitValue(), 1e-6);

        // the vector profile follows the choice
        SwingUtilities.invokeAndWait(() -> rp.updateVectorData(gs, 5, 15, 25, 15));
        assertEquals(RadialPlotComponent.LABEL_ELECTRONS, rp.getAxisLabels()[1]);
        assertEquals(2 * 201000, rp.getMaxDataValue(), 2);

        // back to ADU
        SwingUtilities.invokeAndWait(() -> rp.setShowElectrons(false));
        assertEquals(RadialPlotComponent.LABEL_COUNTS, rp.getAxisLabels()[1]);
        assertEquals(201000, rp.getMaxDataValue(), 1);
    }

    @Test
    public void staysInAduWithoutGain() throws Exception {
        RadialPlotComponent rp = new RadialPlotComponent(250, 250);
        SwingUtilities.invokeAndWait(() -> rp.setShowElectrons(true));
        ImageContainer gs = star(); // no GAIN
        SwingUtilities.invokeAndWait(() -> rp.updateData(gs, OneDPlotModes.RADIAL));
        assertFalse(rp.isShowingElectrons());
        assertFalse(rp.getElectronsMenuItem().isEnabled());
        assertEquals(RadialPlotComponent.LABEL_COUNTS_ABOVE_SKY, rp.getAxisLabels()[1]);
        assertEquals(200000, rp.getMaxDataValue(), 100);
    }
}
