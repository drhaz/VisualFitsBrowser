package org.cowjumping.VisualFitsBrowser.ImageActions;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.cowjumping.FitsUtils.ImageContainer;
import org.cowjumping.VisualFitsBrowser.ImageActions.ImexamDataLocator.ImexamException;
import org.cowjumping.VisualFitsBrowser.ImageActions.ImexamDataLocator.Location;
import org.cowjumping.guiUtils.SAMPUtilities;

import java.util.Vector;

/**
 * Handles ds9 imexam key presses: reads the image data around the cursor from the displayed FITS file and pushes
 * them to the Imexam display.
 * <p>
 * If the file cannot be used (e.g. ds9 loaded the image from a URL), the data are requested from ds9 as a cutout
 * instead, as SAMP tag "imagecutout"; then imexam is armed again when the cutout arrives. Otherwise imexam is armed
 * again right after each key press, until the key q is pressed.
 */
public class ImexamController {

    private final static Logger log = LogManager.getLogger(ImexamController.class);

    /** Side length of the cutout around a star, in pixels. */
    static final int STAR_CUTOUT = 50;

    /** Margin around the end points of a vector in its cutout, in pixels. */
    static final int VECTOR_MARGIN = 5;

    /** Largest side length of a cutout for a vector profile read from a file, in pixels. */
    static final int MAX_VECTOR_CUTOUT = 2000;

    /**
     * Largest side length of a cutout for a vector profile requested from ds9, in pixels. ds9 sends cutouts as text,
     * one line per pixel, which is slow for large cutouts.
     */
    static final int MAX_DS9_VECTOR_CUTOUT = 400;

    private final ImageToolBoxPanel panel;

    private volatile String lastKey = null;
    private volatile double[] lastVector = null;

    /** The first end of a vector, after a first 'v' key press; null if none is pending. */
    private VectorEnd vectorStart = null;

    private static class VectorEnd {
        final double x;
        final double y;
        /** null if the key press could not be located in a file, and the data have to come from ds9. */
        final Location location;

        VectorEnd(double x, double y, Location location) {
            this.x = x;
            this.y = y;
            this.location = location;
        }
    }

    public ImexamController(ImageToolBoxPanel panel) {
        this.panel = panel;
    }

    /** The last key that produced a plot: it selects the plot mode. */
    public String getLastKey() {
        return lastKey;
    }

    /** Start and end (x1, y1, x2, y2), in ds9 image coordinates, of the vector for the last 'v' profile. */
    public double[] getLastVector() {
        return lastVector;
    }

    /** Start imexam in ds9: ds9 waits for a key press. */
    public static void requestKeyPress() {
        SAMPUtilities.getDS9imexam("imexam", Ds9ImexamEvent.IEXAM_MACRO);
    }

    /**
     * Handle ds9's reply to an imexam request ({@link Ds9ImexamEvent#IEXAM_MACRO}).
     */
    public synchronized void handleReply(String reply) {
        boolean armAgain = true;
        try {
            Ds9ImexamEvent event = Ds9ImexamEvent.parse(reply);
            log.info("imexam: " + event);

            if (event.getKey().equalsIgnoreCase("q")) {
                vectorStart = null;
                armAgain = false;
            } else if (event.getKey().equalsIgnoreCase("v")) {
                armAgain = handleVectorKey(event);
            } else {
                vectorStart = null; // any other key cancels a pending vector
                armAgain = handleStarKey(event);
            }
        } catch (IllegalArgumentException e) {
            log.error(e.getMessage());
            panel.pushImexamMessage(e.getMessage());
        } catch (Exception e) {
            log.error("While processing imexam reply " + reply, e);
            panel.pushImexamMessage("Error: " + e.getMessage());
        } finally {
            if (armAgain)
                requestKeyPress();
        }
    }

    /**
     * Plot a star profile around the key press.
     *
     * @return true if imexam is to be armed again now, false if a cutout was requested from ds9.
     */
    private boolean handleStarKey(Ds9ImexamEvent event) throws Exception {
        Location loc;
        try {
            loc = ImexamDataLocator.locate(event);
        } catch (ImexamException e) {
            if (!e.isUseDs9Cutout()) {
                panel.pushImexamMessage(e.getMessage());
                return true;
            }
            log.info(e.getMessage() + " Requesting the data from ds9.");
            lastKey = event.getKey();
            SAMPUtilities.getDS9ImageCutout("imagecutout", (int) Math.round(event.getX()),
                    (int) Math.round(event.getY()), STAR_CUTOUT);
            return false;
        }

        ImageContainer cutout = ImexamDataLocator.cutoutAround(loc, STAR_CUTOUT);
        lastKey = event.getKey();
        push(cutout);
        return true;
    }

    /**
     * The first 'v' records the start of a vector, the second its end; then the line profile along the vector is
     * plotted.
     *
     * @return true if imexam is to be armed again now, false if a cutout was requested from ds9.
     */
    private boolean handleVectorKey(Ds9ImexamEvent event) throws Exception {
        Location loc = null;
        try {
            loc = ImexamDataLocator.locate(event);
        } catch (ImexamException e) {
            if (!e.isUseDs9Cutout()) {
                vectorStart = null;
                panel.pushImexamMessage(e.getMessage());
                return true;
            }
            log.info(e.getMessage() + " The vector profile will use data from ds9.");
        }

        if (vectorStart == null) {
            vectorStart = new VectorEnd(event.getX(), event.getY(), loc);
            log.info(String.format("imexam vector start recorded at %.2f %.2f", event.getX(), event.getY()));
            panel.pushImexamMessage(String.format("Vector start recorded at  %7.2f %7.2f [pix]%s%n%n"
                            + "Press 'v' again in ds9 at the end position%nto plot a line profile along the vector.",
                    event.getX(), event.getY(), loc == null ? "" : "\nin " + loc.getPlane().getLabel()));
            return true;
        }

        VectorEnd start = vectorStart;
        vectorStart = null;
        double[] vector = new double[]{start.x, start.y, event.getX(), event.getY()};

        if (start.location != null && loc != null) {
            if (!start.location.isSameImage(loc)) {
                panel.pushImexamMessage(String.format("The vector starts in %s and ends in %s.%n"
                                + "Both ends of a vector have to be in the same image.",
                        start.location.getPlane().getLabel(), loc.getPlane().getLabel()));
                return true;
            }
            ImageContainer cutout = ImexamDataLocator.cutoutAround(start.location, loc, VECTOR_MARGIN,
                    MAX_VECTOR_CUTOUT);
            if (cutout.getImageDimX() == MAX_VECTOR_CUTOUT || cutout.getImageDimY() == MAX_VECTOR_CUTOUT)
                log.warn("The imexam vector may be clipped to a " + MAX_VECTOR_CUTOUT + " pixel cutout.");
            lastVector = vector;
            lastKey = "v";
            push(cutout);
            return true;
        }

        if (start.location == null && loc == null) {
            // Neither end is in a readable file: a square ds9 cutout around the middle of the vector.
            int width = (int) Math.ceil(Math.max(Math.abs(vector[2] - vector[0]), Math.abs(vector[3] - vector[1])))
                    + 2 * VECTOR_MARGIN;
            if (width > MAX_DS9_VECTOR_CUTOUT) {
                log.warn(String.format("imexam vector is longer than %d pixels; the profile is clipped to a "
                        + "%d pixel cutout around its middle.", MAX_DS9_VECTOR_CUTOUT, MAX_DS9_VECTOR_CUTOUT));
                width = MAX_DS9_VECTOR_CUTOUT;
            }
            lastVector = vector;
            lastKey = "v";
            SAMPUtilities.getDS9ImageCutout("imagecutout", (int) Math.round((vector[0] + vector[2]) / 2),
                    (int) Math.round((vector[1] + vector[3]) / 2), width);
            return false;
        }

        panel.pushImexamMessage("Only one end of the vector is in a readable file.\n"
                + "Both ends of a vector have to be in the same image.");
        return true;
    }

    private void push(ImageContainer cutout) {
        Vector<ImageContainer> v = new Vector<ImageContainer>();
        v.add(cutout);
        panel.pushImageBufferSelection(v);
    }
}
