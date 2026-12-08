package org.cowjumping.VisualFitsBrowser.ImageActions;

import org.cowjumping.FitsUtils.ImageContainer;
import org.cowjumping.guiUtils.RadialPlotComponent.OneDPlotModes;
import org.junit.Test;

import javax.swing.SwingUtilities;
import java.util.Vector;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** The text below the Imexam plot follows the plot's choice of electrons or ADU. */
public class ImexamDisplayElectronsTest {

    private static ImageContainer star(Float gain) {
        int n = 50;
        float[] img = new float[n * n];
        for (int y = 0; y < n; y++)
            for (int x = 0; x < n; x++) {
                double r2 = (x - 25) * (x - 25) + (y - 25) * (y - 25);
                img[y * n + x] = (float) (1000 + 50000 * Math.exp(-r2 / 12.5));
            }
        ImageContainer gs = new ImageContainer();
        gs.setImage(img, n, n);
        if (gain != null)
            gs.setGain(gain);
        return gs;
    }

    private static double number(String text, String label) {
        Matcher m = Pattern.compile(label + "\\s+(-?[0-9.]+)").matcher(text);
        assertTrue(label + " in\n" + text, m.find());
        return Double.parseDouble(m.group(1));
    }

    private static void measure(ImexamDisplay d, ImageContainer gs) throws Exception {
        Vector<ImageContainer> v = new Vector<>();
        v.add(gs);
        SwingUtilities.invokeAndWait(() -> d.setImageContainer(v));
    }

    @Test
    public void starValuesFollowTheElectronsSetting() throws Exception {
        ImexamDisplay d = new ImexamDisplay();
        d.setOneDPlotMode(OneDPlotModes.RADIAL);
        SwingUtilities.invokeAndWait(() -> d.getRadialPlot().setShowElectrons(false));
        measure(d, star(2.0f));

        String adu = d.getStatusText();
        assertTrue(adu, adu.contains("[ADU] above background"));
        assertFalse(adu, adu.contains("gain"));
        double peakAdu = number(adu, "Peak");
        double skyAdu = number(adu, "Sky");
        double fluxAdu = number(adu, "Flux:");
        double mag = number(adu, "Inst mag");

        // switching the plot to electrons rewrites the text at once
        SwingUtilities.invokeAndWait(() -> d.getRadialPlot().setShowElectrons(true));
        String el = d.getStatusText();
        assertTrue(el, el.contains("[e-] above background"));
        assertEquals(2.0, number(el, "gain"), 1e-9);
        assertEquals(2 * peakAdu, number(el, "Peak"), 0.02);
        assertEquals(2 * skyAdu, number(el, "Sky"), 0.02);
        assertEquals(2 * fluxAdu, number(el, "Flux:"), 0.02);
        assertEquals("instrumental magnitude unchanged", mag, number(el, "Inst mag"), 0);

        SwingUtilities.invokeAndWait(() -> d.getRadialPlot().setShowElectrons(false));
        assertEquals(adu, d.getStatusText());
    }

    @Test
    public void staysInAduWithoutGain() throws Exception {
        ImexamDisplay d = new ImexamDisplay();
        SwingUtilities.invokeAndWait(() -> d.getRadialPlot().setShowElectrons(true));
        measure(d, star(null));
        assertTrue(d.getStatusText().contains("[ADU] above background"));
        SwingUtilities.invokeAndWait(() -> d.getRadialPlot().setShowElectrons(false));
    }

    @Test
    public void vectorValuesFollowTheElectronsSetting() throws Exception {
        ImexamDisplay d = new ImexamDisplay();
        SwingUtilities.invokeAndWait(() -> d.getRadialPlot().setShowElectrons(false));
        d.setOneDPlotMode(OneDPlotModes.VECTOR);
        d.setVector(6, 26, 46, 26); // ds9 coordinates; window offset 1
        ImageContainer gs = star(1.5f);
        gs.setWindow_Offset_X((short) 1);
        gs.setWindow_Offset_Y((short) 1);
        measure(d, gs);
        double maxAdu = number(d.getStatusText(), "max");

        SwingUtilities.invokeAndWait(() -> d.getRadialPlot().setShowElectrons(true));
        String el = d.getStatusText();
        assertEquals(1.5 * maxAdu, number(el, "max"), 0.02);
        assertTrue(el, el.contains("[e-]"));
        SwingUtilities.invokeAndWait(() -> d.getRadialPlot().setShowElectrons(false));
    }

    @Test
    public void messageIsNotOverwrittenBySwitchingUnits() throws Exception {
        ImexamDisplay d = new ImexamDisplay();
        SwingUtilities.invokeAndWait(() -> d.getRadialPlot().setShowElectrons(false));
        measure(d, star(2.0f));
        d.showMessage("Press the key on an image.");
        SwingUtilities.invokeAndWait(() -> d.getRadialPlot().setShowElectrons(true));
        assertTrue(d.getStatusText().contains("Press the key on an image."));
        SwingUtilities.invokeAndWait(() -> d.getRadialPlot().setShowElectrons(false));
    }
}
