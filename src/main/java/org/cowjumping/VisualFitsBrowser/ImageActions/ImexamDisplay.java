package org.cowjumping.VisualFitsBrowser.ImageActions;

import org.cowjumping.FitsUtils.ImageContainer;
import org.cowjumping.FitsUtils.gaussImage;
import org.cowjumping.FitsUtils.CentroidSupport;
import org.cowjumping.FitsUtils.RadialProfile;
import org.cowjumping.guiUtils.GUIConsts;
import org.cowjumping.guiUtils.GuideStarDisplayComponent;
import org.cowjumping.guiUtils.RadialPlotComponent;
import org.cowjumping.guiUtils.RadialPlotComponent.OneDPlotModes;
import org.cowjumping.guiUtils.ZScaleSelectorComponent;

import javax.swing.*;
import java.awt.*;
import java.util.Vector;

public class ImexamDisplay extends ImageEvaluator {

    private RadialPlotComponent rp;
    private GuideStarDisplayComponent gd;
    private ImageBufferStatusDisplay sd;

    private OneDPlotModes OneDPlotMode = OneDPlotModes.LINE_X; // radial: radial plot"

    public OneDPlotModes getOneDPlotMode() {
        return OneDPlotMode;
    }

    /** The last plot mode that is not VECTOR, i.e., one that measures a star. */
    private OneDPlotModes lastStarPlotMode = OneDPlotMode;

    public void setOneDPlotMode(OneDPlotModes oneDPlotMode) {
        OneDPlotMode = oneDPlotMode;
        if (oneDPlotMode != OneDPlotModes.VECTOR)
            lastStarPlotMode = oneDPlotMode;
    }

    /**
     * For keys without a plot mode of their own: repeat the last star profile mode. A vector profile is not
     * repeated, as it needs two key presses.
     */
    public void repeatStarPlotMode() {
        OneDPlotMode = lastStarPlotMode;
    }

    /** Start and end of the vector for the VECTOR plot mode, in ds9 image coordinates. */
    private double vectorX1, vectorY1, vectorX2, vectorY2;

    /**
     * Set the vector along which a line profile is extracted in the VECTOR plot mode.
     * Coordinates are ds9 image coordinates, i.e., of the full image, not of the cutout.
     */
    public void setVector(double x1, double y1, double x2, double y2) {
        vectorX1 = x1;
        vectorY1 = y1;
        vectorX2 = x2;
        vectorY2 = y2;
    }

    /**
     * Fills the text area with the measurement shown last, in the units chosen in the plot; run again when that
     * choice changes. Null while a message is shown.
     */
    private Runnable lastStatus = null;

    /** The gain to convert the text area's values with: null to show ADU. */
    private Double statusGain(ImageContainer gs) {
        return rp.isElectronsSelected() ? RadialPlotComponent.usableGain(gs) : null;
    }

    private void showStatus(Runnable status) {
        lastStatus = status;
        status.run();
    }

    /** Show a message in the text area, e.g. why a key press could not be evaluated. */
    public void showMessage(String message) {
        lastStatus = null;
        sd.setText("\n " + message.replace("\n", "\n ") + "\n");
    }

    public ImexamDisplay() {
        super();
        setLayout(new BorderLayout());

        rp = new RadialPlotComponent(250, 250);
        // the text area follows the plot's choice of electrons or ADU
        rp.addPropertyChangeListener(RadialPlotComponent.SHOW_ELECTRONS_PROPERTY, e -> {
            if (lastStatus != null)
                lastStatus.run();
        });
        gd = new GuideStarDisplayComponent(250, 250, 0, 65000);
        sd = new ImageBufferStatusDisplay();

        Box h = Box.createVerticalBox();
        {
            Box b = Box.createHorizontalBox();

            b.add(Box.createHorizontalGlue());
            b.add(gd);
            b.add(Box.createHorizontalGlue());
            b.add(rp);
            b.add(Box.createHorizontalGlue());
            h.add(b);
        }

        ZScaleSelectorComponent zs = new ZScaleSelectorComponent(gd, 400, 100);
        h.add(zs);
        h.add(Box.createVerticalGlue());
        h.add(sd);
        h.add(Box.createVerticalGlue());

        this.add(h, BorderLayout.CENTER);
    }

    @Override
    public int setImageContainer(Vector<ImageContainer> imageContainers) {

        if (imageContainers != null && imageContainers.size() > 0) {

            ImageContainer gs = imageContainers.elementAt(0);

            if (getOneDPlotMode() == OneDPlotModes.VECTOR) {
                showVectorProfile(gs);
                return -1;
            }
            gd.clearMarkers();

            CentroidSupport.findSkyandPeak(gs, 2, 3);

            double peakX = gs.getCenterX();
            double peakY = gs.getCenterY();

            CentroidSupport.MomentAnalysis(gs, 2, gs.getImageDimX() - 2, 2, gs.getImageDimY() - 2);

            double deltaX = Math.min(5, 2 * gs.getFWHM_X());
            double deltaY = Math.min(5, 2 * gs.getFWHM_Y());
            int minx = (int) (gs.getCenterX() - deltaX);
            int maxx = (int) (gs.getCenterX() + deltaX);
            int miny = (int) (gs.getCenterY() - deltaY);
            int maxy = (int) (gs.getCenterY() + deltaY);

            if (getOneDPlotMode() == OneDPlotModes.LINE_X) {
                miny = (int) (gs.getCenterY() - 2);
                maxy = (int) (gs.getCenterY() + 2);
            } else if (getOneDPlotMode() == OneDPlotModes.LINE_Y) {
                minx = (int) (gs.getCenterX() - 2);
                maxx = (int) (gs.getCenterX() + 2);
            }

            CentroidSupport.MomentAnalysis(gs, minx, maxx, miny, maxy);
            CentroidSupport.gaussianFitFWHM(gs, getOneDPlotMode());
            CentroidSupport.aperturePhotometry(gs);

            rp.updateData(gs, this.getOneDPlotMode());
            gd.updateImage(gs.rawImageBuffer, gs.getImageDimX(), gs.getImageDimY(), gs.getCenterX() + 0.5f,
                    gs.getCenterY() + 0.5f, 0);
            gd.setZScale(gs.getBackground() - 3 * gs.getBackNoise(), gs.getPeak());
            gd.setMeanCenter((float) (peakX + 0.5), (float) (peakY + 0.5));

            final ImageContainer measured = gs;
            showStatus(() -> sd.update(measured, statusGain(measured)));
        }
        return -1;
    }

    /**
     * Plot the line profile along the vector set by setVector, and show the image cutout with the vector's end
     * points marked.
     */
    private void showVectorProfile(ImageContainer gs) {

        // ds9 image coordinates to pixel coordinates of the cutout
        double x1 = vectorX1 - gs.getWindow_Offset_X();
        double y1 = vectorY1 - gs.getWindow_Offset_Y();
        double x2 = vectorX2 - gs.getWindow_Offset_X();
        double y2 = vectorY2 - gs.getWindow_Offset_Y();

        CentroidSupport.findSkyandPeak(gs, 2, 3);
        rp.updateVectorData(gs, x1, y1, x2, y2);

        // the display puts pixel centers at half-integer coordinates
        gd.clearMarkers();
        gd.addMarker((float) (x1 + 0.5), (float) (y1 + 0.5));
        gd.addMarker((float) (x2 + 0.5), (float) (y2 + 0.5));
        gd.setMeanCenter(-1, -1);
        gd.updateImage(gs.rawImageBuffer, gs.getImageDimX(), gs.getImageDimY(), 0, 0, 0);
        gd.setZScale(gs.getBackground() - 3 * gs.getBackNoise(), gs.getPeak());

        RadialProfile profile = new RadialProfile();
        profile.updateVector(gs, x1, y1, x2, y2);
        final double vx1 = vectorX1, vy1 = vectorY1, vx2 = vectorX2, vy2 = vectorY2;
        showStatus(() -> sd.updateVector(vx1, vy1, vx2, vy2, profile, ImageBufferStatusDisplay.sourceOf(gs),
                statusGain(gs)));
    }

    /** The text shown below the plot. */
    String getStatusText() {
        return sd.getText();
    }

    RadialPlotComponent getRadialPlot() {
        return rp;
    }

    public static void main(String args[]) {
        JFrame f = new JFrame();
        ImexamDisplay d = new ImexamDisplay();
        f.getContentPane().add(d);

        f.pack();
        f.setVisible(true);
        gaussImage gi = new gaussImage(50, 50);
        gi.create(20, 20, 1000, 5, 5, 10, 100);
        gi.add(20, 20, 20, 20, 20, 0, 0);

        Vector<ImageContainer> v = new Vector<ImageContainer>();
        v.add(gi);
        d.setImageContainer(v);

    }
}

class ImageBufferStatusDisplay extends JTextArea {

    JTextArea t;

    public ImageBufferStatusDisplay() {
        super(40, 12);

        setFont(GUIConsts.TTFont16);

    }

    /** Units of counts in the text: electrons if a gain is given, else ADU. */
    private static String unit(Double gain) {
        return gain != null ? "e-" : "ADU";
    }

    /** The line that shows the gain used, or nothing. */
    private static String gainLine(Double gain) {
        return gain != null ? String.format(" gain         % 6.3f [e-/ADU]%n", gain) : "";
    }

    public void update(ImageContainer gs) {
        update(gs, null);
    }

    /**
     * Show the measurement of a star.
     *
     * @param gain gain in e-/ADU to show counts in electrons, or null to show ADU.
     */
    public void update(ImageContainer gs, Double gain) {
        double f = gain != null ? gain : 1;
        String u = unit(gain);

        StringBuilder sb = new StringBuilder();
        sb.append("\n");
        sb.append(String.format(" image        %s%n", sourceOf(gs)));
        sb.append(String.format(" center x     % 6.2f [pix]   ", gs.getWindow_Offset_X() + gs.getCenterX() + 0.5));
        sb.append(String.format(" center y     % 6.2f [pix]\n", gs.getWindow_Offset_Y() + gs.getCenterY() + 0.5));
        sb.append(String.format(" peak   x     % 6.2f [pix]   ", gs.getWindow_Offset_X() + gs.getPeakX() + 0.5));
        sb.append(String.format(" peak   y     % 6.2f [pix]\n", gs.getWindow_Offset_Y() + gs.getPeakY() + 0.5));
        sb.append(String.format(" FWHM         % 6.2f [pix]\n\n", (gs.getFWHM_X() + gs.getFWHM_Y()) / 2.));

        sb.append(gainLine(gain));
        sb.append(String.format(" Peak         % 10.2f [%s] above background\n", f * (gs.getPeak() - gs.getBackground()), u));
        sb.append(String.format(" Sky          % 6.2f \\pm % 4.2f [%s]\n\n", f * gs.getBackground(), f * gs.getBackNoise(), u));

        sb.append(String.format(" Flux:      % 10.2f [%s]\n", f * gs.getFlux(), u));
        sb.append(String.format(" Inst mag       % 5.2f [mag]\n\n", gs.getInstMag()));

        setText(sb.toString());

    }

    /** The name of the image a cutout comes from, as far as known. */
    static String sourceOf(ImageContainer gs) {
        Object label = gs.MetaInfo.get(ImexamDataLocator.SOURCE_LABEL);
        return label != null ? label.toString() : "(cutout from ds9)";
    }

    /** Show the end points of a vector and statistics of the line profile along it. */
    public void updateVector(double x1, double y1, double x2, double y2, RadialProfile profile, String source) {
        updateVector(x1, y1, x2, y2, profile, source, null);
    }

    /**
     * Show the end points of a vector and statistics of the line profile along it.
     *
     * @param gain gain in e-/ADU to show counts in electrons, or null to show ADU.
     */
    public void updateVector(double x1, double y1, double x2, double y2, RadialProfile profile, String source,
                             Double gain) {
        double f = gain != null ? gain : 1;
        String u = unit(gain);

        double dx = x2 - x1;
        double dy = y2 - y1;

        StringBuilder sb = new StringBuilder();
        sb.append("\n");
        sb.append(String.format(" image        %s%n", source));
        sb.append(String.format(" start        % 7.2f % 7.2f [pix]\n", x1, y1));
        sb.append(String.format(" end          % 7.2f % 7.2f [pix]\n", x2, y2));
        sb.append(String.format(" length       % 7.2f [pix]\n", Math.sqrt(dx * dx + dy * dy)));
        sb.append(String.format(" angle        % 7.2f [deg] from +x\n\n", Math.toDegrees(Math.atan2(dy, dx))));

        int n = profile.getNElements();
        if (n > 0) {
            double min = Double.POSITIVE_INFINITY;
            double max = Double.NEGATIVE_INFINITY;
            double sum = 0;
            for (int ii = 0; ii < n; ii++) {
                min = Math.min(min, profile.value[ii]);
                max = Math.max(max, profile.value[ii]);
                sum += profile.value[ii];
            }
            sb.append(gainLine(gain));
            sb.append(String.format(" min          % 10.2f [%s]\n", f * min, u));
            sb.append(String.format(" max          % 10.2f [%s]\n", f * max, u));
            sb.append(String.format(" mean         % 10.2f [%s]\n", f * sum / n, u));
        } else {
            sb.append(" The vector lies outside the image cutout.\n");
        }

        setText(sb.toString());
    }

}
