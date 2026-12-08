package org.cowjumping.guiUtils;

import org.cowjumping.FitsUtils.CentroidSupport;
import org.cowjumping.FitsUtils.ImageContainer;
import org.cowjumping.FitsUtils.RadialProfile;
import org.cowjumping.FitsUtils.gaussImage;
import org.jfree.chart.ChartPanel;
import org.jfree.chart.JFreeChart;
import org.jfree.chart.axis.NumberAxis;
import org.jfree.chart.labels.StandardXYToolTipGenerator;
import org.jfree.chart.plot.XYPlot;
import org.jfree.chart.renderer.xy.XYLineAndShapeRenderer;
import org.jfree.data.xy.XYSeries;
import org.jfree.data.xy.XYSeriesCollection;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageTypeSpecifier;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.metadata.IIOInvalidTreeException;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.metadata.IIOMetadataNode;
import javax.imageio.stream.ImageOutputStream;
import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.*;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.text.DecimalFormat;

/**
 * Plots the one-dimensional profile of an image cutout: a radial profile, a line profile along x or y, or a line
 * profile along a vector. Star profiles are plotted in counts above sky, with the Gaussian fit of the star as a
 * line; vector profiles in counts. If the image's gain is known, the user can choose to show counts in electrons
 * instead of ADU, from the plot's context menu.
 *
 * The plot is a JFreeChart chart, so it has labelled axes, and the user can zoom with the mouse, see a data
 * point's values by hovering over it, and save or copy the plot from its context menu.
 *
 * @author harbeck
 */
@SuppressWarnings("serial")
public class RadialPlotComponent extends JPanel {

    public static enum OneDPlotModes {
        RADIAL,
        LINE_X,
        LINE_Y,
        VECTOR
    }

    /** Default x range of the plot for star profiles, in pixels. */
    static final double DEFAULT_RANGE_X = 20;

    static final String LABEL_COUNTS_ABOVE_SKY = "Counts above sky [ADU]";
    static final String LABEL_COUNTS = "Counts [ADU]";
    static final String LABEL_ELECTRONS_ABOVE_SKY = "Electrons above sky [e\u207B]";
    static final String LABEL_ELECTRONS = "Electrons [e\u207B]";

    /** Name of the property change event fired when the user's choice of electrons or ADU changes. */
    public static final String SHOW_ELECTRONS_PROPERTY = "showElectrons";

    /** Preference: show counts in electrons when the gain is known. */
    static final String PROP_ELECTRONS = RadialPlotComponent.class.getCanonicalName() + ".ELECTRONS";

    static final Color PLOT_BACKGROUND = Color.black;
    static final Color DATA_COLOR = Color.yellow;
    static final Color FIT_COLOR = Color.green;

    private static final int DATA_SERIES = 0;
    private static final int FIT_SERIES = 1;

    private final XYSeries dataSeries = new XYSeries("data", false, true);
    private final XYSeries fitSeries = new XYSeries("fit", false, true);
    private final JFreeChart chart;
    private final XYPlot plot;
    private final XYLineAndShapeRenderer renderer;
    private final NumberAxis xAxis;
    private final NumberAxis yAxis;

    private boolean plotRadialFit = true;

    /** The user's choice: counts in electrons when the gain is known. */
    private boolean electrons = readElectronsPreference();

    private final JCheckBoxMenuItem electronsItem = new JCheckBoxMenuItem();

    /*
     * The data shown last, in ADU, so that the plot can be redrawn in other units. Accessed on the event thread
     * only.
     */
    private double[] lastX = new double[0];
    private double[] lastY = new double[0];
    private double[][] lastFit = null;
    private boolean lastAboveSky = true;
    /** Gain of the data shown last in e-/ADU, or null if not known. */
    private Double lastGain = null;

    public RadialPlotComponent() {
        this(150, 150);
    }

    public RadialPlotComponent(int drawX, int drawY) {
        super(new BorderLayout());

        XYSeriesCollection dataset = new XYSeriesCollection();
        dataset.addSeries(dataSeries);
        dataset.addSeries(fitSeries);

        xAxis = new NumberAxis(xAxisLabel(OneDPlotModes.RADIAL));
        yAxis = new NumberAxis(LABEL_COUNTS_ABOVE_SKY);
        Font labelFont = new Font(Font.SANS_SERIF, Font.PLAIN, 11);
        Font tickFont = new Font(Font.SANS_SERIF, Font.PLAIN, 9);
        for (NumberAxis axis : new NumberAxis[] { xAxis, yAxis }) {
            axis.setLabelFont(labelFont);
            axis.setTickLabelFont(tickFont);
        }
        xAxis.setRange(0, DEFAULT_RANGE_X);
        yAxis.setAutoRangeIncludesZero(true);

        renderer = new XYLineAndShapeRenderer();
        renderer.setSeriesPaint(DATA_SERIES, DATA_COLOR);
        renderer.setSeriesShape(DATA_SERIES, new Rectangle2D.Double(-1, -1, 2, 2));
        renderer.setSeriesPaint(FIT_SERIES, FIT_COLOR);
        renderer.setSeriesShapesVisible(FIT_SERIES, false);
        renderer.setSeriesLinesVisible(FIT_SERIES, true);
        setStarStyle();

        plot = new XYPlot(dataset, xAxis, yAxis, renderer);
        plot.setBackgroundPaint(PLOT_BACKGROUND);
        plot.setDomainGridlinesVisible(false);
        plot.setRangeGridlinesVisible(false);
        plot.setAxisOffset(new org.jfree.chart.ui.RectangleInsets(2, 2, 2, 2));

        chart = new JFreeChart(null, JFreeChart.DEFAULT_TITLE_FONT, plot, false);
        chart.setBackgroundPaint(getBackground());

        ChartPanel chartPanel = new HighResolutionChartPanel(chart, drawX, drawY);
        add(chartPanel, BorderLayout.CENTER);

        electronsItem.setSelected(electrons);
        electronsItem.addActionListener(e -> setShowElectrons(electronsItem.isSelected()));
        JPopupMenu popup = chartPanel.getPopupMenu();
        if (popup != null) {
            popup.insert(electronsItem, 0);
            popup.insert(new JPopupMenu.Separator(), 1);
        }
        updateUnits();
        setPreferredSize(new Dimension(drawX, drawY));
    }

    /**
     * Factor by which a saved or copied plot has more pixels per side than the plot on screen. The layout, font
     * sizes and line widths are those of the screen, so the saved plot looks the same, only sharper.
     */
    static final int EXPORT_SCALE = 4;

    /** Resolution of the plot on screen; a saved plot records EXPORT_SCALE times this. */
    static final int SCREEN_DPI = 72;

    /**
     * Render the chart laid out at width x height, with scale times as many pixels per side.
     */
    static BufferedImage renderHighResolution(JFreeChart chart, int width, int height, int scale) {
        BufferedImage image = new BufferedImage(width * scale, height * scale, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = image.createGraphics();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g2.scale(scale, scale);
            chart.draw(g2, new Rectangle2D.Double(0, 0, width, height));
        } finally {
            g2.dispose();
        }
        return image;
    }

    /**
     * Write an image as PNG, recording its resolution so that it keeps its on-screen size when placed in a
     * document.
     */
    static void writePng(BufferedImage image, File file, int dpi) throws IOException {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("png").next();
        try (ImageOutputStream out = ImageIO.createImageOutputStream(file)) {
            if (out == null)
                throw new IOException("Cannot write " + file);
            ImageWriteParam param = writer.getDefaultWriteParam();
            IIOMetadata metadata = writer.getDefaultImageMetadata(ImageTypeSpecifier.createFromRenderedImage(image),
                    param);
            String pixelsPerMeter = Long.toString(Math.round(dpi / 0.0254));
            IIOMetadataNode phys = new IIOMetadataNode("pHYs");
            phys.setAttribute("pixelsPerUnitXAxis", pixelsPerMeter);
            phys.setAttribute("pixelsPerUnitYAxis", pixelsPerMeter);
            phys.setAttribute("unitSpecifier", "meter");
            IIOMetadataNode root = new IIOMetadataNode("javax_imageio_png_1.0");
            root.appendChild(phys);
            try {
                metadata.mergeTree("javax_imageio_png_1.0", root);
            } catch (IIOInvalidTreeException e) {
                throw new IOException("Cannot set the PNG resolution: " + e.getMessage(), e);
            }
            writer.setOutput(out);
            writer.write(null, new IIOImage(image, null, metadata), param);
        } finally {
            writer.dispose();
        }
    }

    /** A chart panel whose Save as PNG and Copy produce a high resolution image, see EXPORT_SCALE. */
    static class HighResolutionChartPanel extends ChartPanel {

        HighResolutionChartPanel(JFreeChart chart, int width, int height) {
            super(chart, width, height, 50, 50, 4000, 4000, true, true, true, true, true, true);
        }

        private BufferedImage render() {
            return renderHighResolution(getChart(), Math.max(1, getWidth()), Math.max(1, getHeight()),
                    EXPORT_SCALE);
        }

        @Override
        public void doSaveAs() throws IOException {
            JFileChooser chooser = new JFileChooser(getDefaultDirectoryForSaveAs());
            chooser.setFileFilter(new FileNameExtensionFilter("PNG image files", "png"));
            if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION)
                return;
            File file = chooser.getSelectedFile();
            if (!file.getName().toLowerCase().endsWith(".png"))
                file = new File(file.getPath() + ".png");
            if (file.exists() && JOptionPane.showConfirmDialog(this, file.getName() + " exists. Replace it?",
                    "Save as PNG", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION)
                return;
            writePng(render(), file, SCREEN_DPI * EXPORT_SCALE);
        }

        @Override
        public void doCopy() {
            final BufferedImage image = render();
            Transferable transferable = new Transferable() {
                public DataFlavor[] getTransferDataFlavors() {
                    return new DataFlavor[] { DataFlavor.imageFlavor };
                }

                public boolean isDataFlavorSupported(DataFlavor flavor) {
                    return DataFlavor.imageFlavor.equals(flavor);
                }

                public Object getTransferData(DataFlavor flavor) throws UnsupportedFlavorException {
                    if (!isDataFlavorSupported(flavor))
                        throw new UnsupportedFlavorException(flavor);
                    return image;
                }
            };
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(transferable, null);
        }
    }

    /** The x axis label for a plot mode. */
    static String xAxisLabel(OneDPlotModes mode) {
        if (mode == null)
            return "Radius [pixel]";
        switch (mode) {
        case LINE_X:
            return "Distance in x [pixel]";
        case LINE_Y:
            return "Distance in y [pixel]";
        case VECTOR:
            return "Distance along vector [pixel]";
        default:
            return "Radius [pixel]";
        }
    }

    public void updateData(ImageContainer gs) {
        updateData(gs, OneDPlotModes.RADIAL);
    }

    /**
     * Show the profile of the star in gs. gs must have been analysed already (peak, sky, FWHM, centre).
     */
    public void updateData(ImageContainer gs, OneDPlotModes plotMode) {

        RadialProfile profile = new RadialProfile();
        profile.update(gs, plotMode);

        final Double gain = usableGain(gs);
        double sky = gs.getBackground();
        double amplitude = gs.getPeak() - sky;
        double fwhm = 0.5 * (gs.getFWHM_X() + gs.getFWHM_Y());

        final double[] x = new double[profile.getNElements()];
        final double[] y = new double[x.length];
        for (int ii = 0; ii < x.length; ii++) {
            x[ii] = profile.getRadius(ii);
            y[ii] = profile.getValue(ii) - sky;
        }

        double[][] fit = null;
        if (fwhm > 0 && plotRadialFit) {
            double c = fwhm / 2.35482;
            c = 2 * c * c;
            int n = (int) (DEFAULT_RANGE_X * 4) + 1;
            fit = new double[2][n];
            for (int ii = 0; ii < n; ii++) {
                double r = ii * DEFAULT_RANGE_X / (n - 1);
                fit[0][ii] = r;
                fit[1][ii] = amplitude * Math.exp(-r * r / c);
            }
        }
        final double[][] fitCurve = fit;

        onEventThread(() -> {
            setStarStyle();
            xAxis.setLabel(xAxisLabel(plotMode));
            yAxis.setAutoRangeIncludesZero(true);
            show(x, y, fitCurve, true, gain);
            xAxis.setRange(0, DEFAULT_RANGE_X);
        });
    }

    /**
     * Show a line profile along a vector from (x1,y1) to (x2,y2), in pixel coordinates of the image buffer of gs.
     * The x axis is the distance from the start point.
     */
    public void updateVectorData(ImageContainer gs, double x1, double y1, double x2, double y2) {

        RadialProfile profile = new RadialProfile();
        profile.updateVector(gs, x1, y1, x2, y2);
        final Double gain = usableGain(gs);

        final double[] x = new double[profile.getNElements()];
        final double[] y = new double[x.length];
        double length = 0;
        for (int ii = 0; ii < x.length; ii++) {
            x[ii] = profile.getRadius(ii);
            y[ii] = profile.getValue(ii);
            length = Math.max(length, x[ii]);
        }
        final double xMax = Math.max(length, 1);

        onEventThread(() -> {
            setVectorStyle();
            xAxis.setLabel(xAxisLabel(OneDPlotModes.VECTOR));
            yAxis.setAutoRangeIncludesZero(false);
            show(x, y, null, false, gain);
            xAxis.setRange(0, xMax);
        });
    }

    /** The gain of gs in e-/ADU, or null if it is not known. */
    public static Double usableGain(ImageContainer gs) {
        if (!gs.hasGain())
            return null;
        double g = gs.getGain();
        return g > 0 && !Double.isInfinite(g) ? g : null;
    }

    /** Show data given in ADU, in the units the user chose. On the event thread. */
    private void show(double[] x, double[] y, double[][] fit, boolean aboveSky, Double gain) {
        lastX = x;
        lastY = y;
        lastFit = fit;
        lastAboveSky = aboveSky;
        lastGain = gain;
        redraw();
    }

    /** Draw the data shown last in the current units. On the event thread. */
    private void redraw() {
        double factor = isShowingElectrons() ? lastGain : 1;
        double[] y = new double[lastY.length];
        for (int ii = 0; ii < y.length; ii++)
            y[ii] = lastY[ii] * factor;
        double[][] fit = null;
        if (lastFit != null) {
            fit = new double[2][];
            fit[0] = lastFit[0];
            fit[1] = new double[lastFit[1].length];
            for (int ii = 0; ii < fit[1].length; ii++)
                fit[1][ii] = lastFit[1][ii] * factor;
        }
        updateUnits();
        setData(lastX, y, fit);
        yAxis.setAutoRange(true);
    }

    /** True if counts are shown in electrons: the user chose so, and the gain of the data is known. */
    public boolean isShowingElectrons() {
        return electrons && lastGain != null;
    }

    /**
     * The user's choice to show counts in electrons, whether or not the gain of the current data is known; see
     * {@link #isShowingElectrons()}.
     */
    public boolean isElectronsSelected() {
        return electrons;
    }

    /**
     * Choose whether to show counts in electrons when the gain is known. The choice is remembered, and a
     * {@link #SHOW_ELECTRONS_PROPERTY} property change event is fired, so that other displays can follow it.
     */
    public void setShowElectrons(boolean show) {
        onEventThread(() -> {
            boolean old = electrons;
            electrons = show;
            electronsItem.setSelected(show);
            writeElectronsPreference(show);
            redraw();
            firePropertyChange(SHOW_ELECTRONS_PROPERTY, old, show);
        });
    }

    /** Set the axis label, tool tips and menu item for the current units. On the event thread. */
    private void updateUnits() {
        boolean e = isShowingElectrons();
        yAxis.setLabel(e ? (lastAboveSky ? LABEL_ELECTRONS_ABOVE_SKY : LABEL_ELECTRONS)
                : (lastAboveSky ? LABEL_COUNTS_ABOVE_SKY : LABEL_COUNTS));
        renderer.setDefaultToolTipGenerator(new StandardXYToolTipGenerator(e ? "{1} pix, {2} e\u207B" : "{1} pix, {2} ADU",
                new DecimalFormat("0.0"), new DecimalFormat("0.#")));
        electronsItem.setEnabled(lastGain != null);
        electronsItem.setText(lastGain != null
                ? String.format("Show counts in electrons (GAIN %.3g e\u207B/ADU)", lastGain)
                : "Show counts in electrons (no GAIN in header)");
    }

    private static boolean readElectronsPreference() {
        Preferences p = Preferences.thePreferences;
        return p != null && Boolean.parseBoolean(p.getProperty(PROP_ELECTRONS, "false"));
    }

    private static void writeElectronsPreference(boolean show) {
        Preferences p = Preferences.thePreferences;
        if (p != null)
            p.setProperty(PROP_ELECTRONS, Boolean.toString(show));
    }

    /** Star profiles: unconnected points. */
    private void setStarStyle() {
        renderer.setSeriesLinesVisible(DATA_SERIES, false);
        renderer.setSeriesShapesVisible(DATA_SERIES, true);
    }

    /** Vector profiles are ordered by distance: connect the points. */
    private void setVectorStyle() {
        renderer.setSeriesLinesVisible(DATA_SERIES, true);
        renderer.setSeriesShapesVisible(DATA_SERIES, true);
    }

    private void setData(double[] x, double[] y, double[][] fit) {
        dataSeries.clear();
        fitSeries.clear();
        for (int ii = 0; ii < x.length; ii++)
            if (!Double.isNaN(y[ii]))
                dataSeries.add(x[ii], y[ii], false);
        if (fit != null)
            for (int ii = 0; ii < fit[0].length; ii++)
                fitSeries.add(fit[0][ii], fit[1][ii], false);
        dataSeries.fireSeriesChanged();
        fitSeries.fireSeriesChanged();
    }

    private static void onEventThread(Runnable r) {
        if (SwingUtilities.isEventDispatchThread())
            r.run();
        else
            SwingUtilities.invokeLater(r);
    }

    public boolean isPlotRadialFit() {
        return plotRadialFit;
    }

    public void setPlotRadialFit(boolean plotRadialFit) {
        this.plotRadialFit = plotRadialFit;
    }

    public void clear() {
        onEventThread(() -> show(new double[0], new double[0], null, lastAboveSky, null));
    }

    /** The chart, e.g. to save it as an image. */
    public JFreeChart getChart() {
        return chart;
    }

    /** The axis labels as shown, x first. */
    String[] getAxisLabels() {
        return new String[] { xAxis.getLabel(), yAxis.getLabel() };
    }

    /** The context menu item to show counts in electrons. */
    JCheckBoxMenuItem getElectronsMenuItem() {
        return electronsItem;
    }

    /** The largest plotted fit value. */
    double getMaxFitValue() {
        return fitSeries.getMaxY();
    }

    /** Number of data points and of fit points shown. */
    int[] getSeriesSizes() {
        return new int[] { dataSeries.getItemCount(), fitSeries.getItemCount() };
    }

    /** The largest plotted data value. */
    double getMaxDataValue() {
        return dataSeries.getMaxY();
    }

    private static JFrame theFrame;
    private static RadialPlotComponent rp;
    private static GuideStarDisplayComponent gd;

    synchronized public static JFrame getRadialPlotFrame() {

        if (theFrame == null) {
            JFrame f = new JFrame("Radial Profile");
            rp = new RadialPlotComponent();
            gd = new GuideStarDisplayComponent();
            Box b = Box.createHorizontalBox();
            f.getContentPane().add(b);
            b.add(gd);
            b.add(rp);
            f.pack();
            f.setVisible(true);
            theFrame = f;
        }

        return theFrame;
    }

    public static void updateImage(ImageContainer gs) {
        getRadialPlotFrame();
        CentroidSupport.findSkyandPeak(gs, 2, 2);
        CentroidSupport.MomentAnalysis(gs, 1, gs.getImageDimX() - 1, 1, gs.getImageDimY() - 1);
        rp.updateData(gs);
        gd.updateImage(gs.rawImageBuffer, gs.getImageDimX(), gs.getImageDimY(), gs.getCenterX(), gs.getCenterY(), 0);
        gd.setZScale(gs.getBackground() - gs.getBackNoise(), gs.getPeak());
    }

    public static void main(String args[]) {
        gaussImage g = new gaussImage(128, 128);
        g.setBinningY((short) 1);
        g.create(64, 64, 1000, 5, 5, 5, 100);

        updateImage(g);
    }
}
