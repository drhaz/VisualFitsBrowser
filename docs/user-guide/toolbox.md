# The Toolbox

The Toolbox is a separate window with quick-look tools. Open it with
**File → Show ToolBox**; its position and visibility are remembered between
sessions.

The buttons on the left choose a tool; the area on the right shows its result.

## Image Header

Shows the FITS header of the image selected in the file table, read-only. For
files with extensions (including compressed `.fits.fz` files), the primary header
is followed by the header of the first extension.

![FITS header in the Toolbox](../images/VisualFitsBrowser-ToolboxFits.png)

- While the header view is active, selecting another image in the file table
  updates the header view right away. Move through the table with the arrow keys
  to step through headers.
- The scroll position is kept when you switch images, so a keyword you are looking
  at stays in view for the next file.
- Type into the **search field** below the header to highlight the first match
  (case-insensitive). Typing continues the search from the current match.

## Imexam

An interactive star and line profile tool that works together with ds9, similar to
IRAF's `imexam`.

1. Display an image in ds9.
2. Click **Imexam** in the Toolbox. ds9 now waits for a key press.
3. Point at a star or feature in the ds9 window and press a key:
    - **`r`** — radial profile: plots counts above sky against distance from
      the centroid, with a Gaussian fit.
    - **`x`** — line profile along x, using a band ±2 pixels around the centroid.
      Use this to measure the width of spectral lines.
    - **`y`** — line profile along y, using a band ±2 pixels around the centroid.
    - **`v`** — line profile along a vector: press `v` at the start position,
      then again at the end position. The plot shows pixel values in counts,
      interpolated once per pixel along the vector, against distance from the
      start. The cutout covers the
      whole vector (up to 2000 × 2000 pixels) with its end points marked, and
      the text shows start, end, length, angle, and the minimum, maximum and
      mean value along the vector. Both ends must be in the same image of a
      mosaic. Pressing any other key between the two `v` presses cancels the
      vector.
    - any other key repeats the last star profile mode (x-line at first).
    - **`q`** — stop imexam mode.
4. For `r`, `x` and `y`, VisualFitsBrowser reads a 50 × 50 pixel cutout around
   the cursor and shows:
    - the image it comes from, e.g. `file.fits[SCI2]`;
    - the cutout, with an adjustable intensity scale;
    - the profile plot, in counts above sky. Drag a rectangle in the plot to
      zoom in, and drag to the left to zoom out again; hover over a point to see
      its values; right-click to save the plot as PNG or copy it. Saved and copied
      plots have four times the screen resolution (e.g. 1000 × 1000 pixels for
      the 250 × 250 plot) and look the same as on screen. If the image header has
      a `GAIN` keyword (in the image's own header, or else in the primary
      header), **Show counts in electrons** in the same menu shows the y axis,
      and the peak, sky, noise, flux and vector values in the text below, in
      electrons instead of ADU; the text then also shows the gain used. The
      instrumental magnitude is always computed from ADU. The choice is
      remembered. Data whose `BUNIT` is
      electrons are already in electrons and are not converted again;
    - centroid and peak position (in image pixels), FWHM, peak above background,
      sky level and noise, aperture flux and instrumental magnitude.

After each measurement ds9 is armed again, so you can keep pressing keys on more
objects until you press `q`.

### Where the data come from

ds9 reports the file name, the position and the pixel value under the cursor.
VisualFitsBrowser reads the pixels from that file, plain or tile compressed
(`.fz`), and checks first that the file has ds9's value at that position.

- **Mosaics.** ds9 by itself names the first image of a mosaic wherever the key
  is pressed. A ds9 started by VisualFitsBrowser (double-click the greyed-out
  **DS9** label) loads a small extension that reports the image under the
  cursor. Without it, VisualFitsBrowser uses the image that has ds9's pixel
  value at that position. If several images have that value, which happens
  with raw integer data, the Imexam panel says so and shows no plot. To use the
  extension with a ds9 you start yourself, start it with
  `ds9 -samp connect -source ~/.VisualFitsBrowser-ds9.tcl`; VisualFitsBrowser
  writes that file each time it launches ds9.
- **Files that cannot be read**, e.g. an image ds9 loaded from a URL, or a file
  that changed since ds9 loaded it: the cutout is requested from ds9 instead.
  For a mosaic, ds9 sends it from the first image only.

## Adding your own tool

See [Adding a Toolbox tool](../developer/adding-a-tool.md).
