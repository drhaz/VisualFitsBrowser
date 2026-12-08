package org.cowjumping.FitsUtils;

import java.awt.Rectangle;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.cowjumping.guiUtils.RadialPlotComponent;
import org.cowjumping.guiUtils.RadialPlotComponent.OneDPlotModes;


public class RadialProfile {

  private final static Logger myLogger = LogManager.getLogger(RadialProfile.class);
  public float[] radius = null;
  public float[] value = null;
  public float[] error = null;

  double xcenter = 0;
  double ycenter = 0;

  int minx;
  int maxx;
  int miny;
  int maxy;

  public RadialProfile(double xcenter, double ycenter) {
    updateCenter(xcenter, ycenter);

  }

  private void updateCenter(double xcenter, double ycenter) {
    if (xcenter == Double.NaN || ycenter == Double.NaN) {
      System.err.println("Invalid center given!");
      this.xcenter = 0;
      this.ycenter = 0;

    } else {
      this.xcenter = xcenter;
      this.ycenter = ycenter;
    }
  }

  public RadialProfile() {
    this(0, 0);
  }

  public RadialProfile(ImageContainer gs) {
    this(0, 0);
    update(gs);

  }

  /**
   * Generate a radial plot of an entire image
   */
  public void update(ImageContainer gs) {
    this.update(gs, OneDPlotModes.RADIAL);
  }

  public void update(ImageContainer gs, OneDPlotModes plotMode) {

    updateCenter(gs.getCenterX(), gs.getCenterY());

    Rectangle boundary = null;
    if (plotMode == OneDPlotModes.RADIAL) {
      boundary = new Rectangle(1, 1, gs.getImageDimX() - 2, gs.getImageDimY() - 2);
    } else if (plotMode == OneDPlotModes.LINE_X) {
      int y = (int) Math.round(this.ycenter);
      boundary = new Rectangle(1, y - 2, gs.getImageDimX() - 2, 5);
    } else if (plotMode == OneDPlotModes.LINE_Y) {
      int x = (int) Math.round(this.xcenter);
      boundary = new Rectangle(x - 2, 1, 5, gs.getImageDimY() - 2);
    } else {
      myLogger.error("update: Unsupported plot mode: " + plotMode);
      return;
    }

    Rectangle imageFrame = new Rectangle(0, 0, gs.imageDimX, gs.imageDimY);
    Rectangle safePixelArea = boundary.intersection(imageFrame);
    loadFromImage(gs, safePixelArea, Double.NEGATIVE_INFINITY, plotMode);
  }

  /**
   * Generate a radial plto of a sub-window only
   * 
   * @param xcenter
   * @param ycenter
   * 
   * @param boundary
   */
  public void update(double xcenter, double ycenter, ImageContainer gs,
      Rectangle boundary) {
    update(xcenter, ycenter, gs, boundary, Double.NEGATIVE_INFINITY, OneDPlotModes.RADIAL);
  }

  public void update(double xcenter, double ycenter, ImageContainer gs,
      Rectangle boundary, double thres, OneDPlotModes plotMode) {

    updateCenter(xcenter, ycenter);
    loadFromImage(gs, boundary, thres, plotMode);

  }

  /**
   * Generate a line profile along the vector from (x1,y1) to (x2,y2), given in
   * pixel coordinates of the image buffer. The image is sampled once per pixel
   * length along the vector using bilinear interpolation. The radius of each
   * sample is its distance from the start point (in binned pixels); samples
   * that fall outside the image are skipped.
   */
  public void updateVector(ImageContainer gs, double x1, double y1, double x2, double y2) {

    int dimX = gs.getImageDimX();
    int dimY = gs.getImageDimY();
    double dx = x2 - x1;
    double dy = y2 - y1;
    double length = Math.sqrt(dx * dx + dy * dy);
    int nSamples = (int) Math.ceil(length) + 1;

    float[] mradius = new float[nSamples];
    float[] mvalue = new float[nSamples];
    int count = 0;

    for (int ii = 0; ii < nSamples; ii++) {
      double f = nSamples > 1 ? (double) ii / (nSamples - 1) : 0;
      double x = x1 + f * dx;
      double y = y1 + f * dy;

      int ix = (int) Math.floor(x);
      int iy = (int) Math.floor(y);
      if (ix < 0 || iy < 0 || ix >= dimX || iy >= dimY)
        continue;
      // At the last row / column there is no neighbour to interpolate with.
      int ix1 = Math.min(ix + 1, dimX - 1);
      int iy1 = Math.min(iy + 1, dimY - 1);
      double fx = x - ix;
      double fy = y - iy;

      float[] b = gs.rawImageBuffer;
      double v = (1 - fx) * (1 - fy) * b[iy * dimX + ix] + fx * (1 - fy) * b[iy * dimX + ix1]
          + (1 - fx) * fy * b[iy1 * dimX + ix] + fx * fy * b[iy1 * dimX + ix1];

      double t1 = f * dx * gs.getBinningX();
      double t2 = f * dy * gs.getBinningY();
      mradius[count] = (float) Math.sqrt(t1 * t1 + t2 * t2);
      mvalue[count] = (float) v;
      count++;
    }

    this.radius = new float[count];
    System.arraycopy(mradius, 0, this.radius, 0, count);
    this.value = new float[count];
    System.arraycopy(mvalue, 0, this.value, 0, count);
    this.error = null;
  }

  public int getNElements() {

    int retval = 0;
    if (radius != null)
      retval = radius.length;
    return retval;
  }

  public float getRadius(int n) {
    if (n < getNElements())
      return radius[n];
    else
      return 0;

  }

  public float getValue(int n) {
    if (n < getNElements())
      return value[n];
    else
      return 0;

  }

  public void swap(int a, int b) {
    float temp;

    if (a >= 0 && b >= 0 && a < this.getNElements() && b < this.getNElements()) {
      temp = value[a];
      value[a] = value[b];
      value[b] = temp;

      temp = radius[a];
      radius[a] = radius[b];
      radius[b] = temp;

      if (error != null) {

        temp = error[a];
        error[a] = error[b];
        error[b] = temp;
      }

    }

  }

  public double getMean(int maxGood) {
    double mean = 0;
    for (int ii = 0; ii < Math.min(maxGood, this.getNElements()); ii++) {
      mean += value[ii];

    }
    return mean;
  }

  public double getSigma(int maxGood) {
    double s = 0;
    double m = getMean(maxGood);
    for (int ii = 0; ii < Math.min(maxGood, this.getNElements()); ii++) {
      double v = value[ii] - m;
      s += v * v;

    }

    return Math.sqrt(s);

  }

  public float getError(int n) {
    if (error != null && n < error.length)
      return error[n];
    else
      return 1f;
  }

  private void loadFromImage(ImageContainer gs, Rectangle boundary,
      double thres) {
    this.loadFromImage(gs, boundary, thres, OneDPlotModes.RADIAL);
  }

  private void loadFromImage(ImageContainer gs, Rectangle boundary,
      double thres, OneDPlotModes plotMode) {

    float[] mradius = new float[boundary.width * boundary.height];
    float[] mvalue = new float[boundary.width * boundary.height];

    int n = extractRadialProfile(gs, mradius, mvalue, boundary, thres, plotMode);
    this.radius = new float[n];
    System.arraycopy(mradius, 0, this.radius, 0, n);
    this.value = new float[n];
    System.arraycopy(mvalue, 0, this.value, 0, n);

  }

  /**
   * From a given center in the image, extract the radial profile by calculating
   * distance from the center. The radius is extracted only for a window.
   * 
   *
   * center Y position
   * 
   * @param radius
   *                  return value: array of radius
   * @param value
   *                  return value: array of values
   * 
   * @param threshold
   *                  minimum image value
   * @return number of elements in the returned array.
   */

  private static int extractRadialProfile(ImageContainer gs, float[] radius, float[] value, Rectangle bounds,
      double threshold, OneDPlotModes plotMode) {

    int dimX = gs.getImageDimX();
    int dimY = gs.getImageDimY();
    double cX = gs.getCenterX();
    double cY = gs.getCenterY();

    // Ensure boundaries are safe!
    while (bounds.width > 0 && bounds.x + bounds.width >= dimX)
      bounds.width--;

    while (bounds.height > 0 && bounds.y + bounds.height >= dimY)
      bounds.height--;

    int count = 0;
    //

    for (int xx = bounds.x; xx < bounds.x + bounds.width; xx++) {
      for (int yy = bounds.y; yy < bounds.y + bounds.height; yy++) {
        float v = gs.rawImageBuffer[yy * dimX + xx];

        if (v >= threshold) {

          double t1 = (xx - cX) * gs.getBinningX();
          double t2 = (yy - cY) * gs.getBinningY();

          if (plotMode == OneDPlotModes.LINE_X) {

            radius[count] = (float) Math.abs(t1);
          } else if (plotMode == OneDPlotModes.LINE_Y) {
            radius[count] = (float) Math.abs(t2);
          } else if (plotMode == OneDPlotModes.RADIAL) {
            radius[count] = (float) Math.sqrt(t1 * t1 + t2 * t2);
          }

          value[count] = v;
          count++;
        }
      }
    }

    return count;
  }

}
