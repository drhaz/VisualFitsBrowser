# Installation

## Requirements

| Component | Required? | Notes |
|---|---|---|
| Java runtime 11 or newer | yes | Any vendor (e.g. [Eclipse Temurin](https://adoptium.net/)). |
| [SAOImage ds9](https://sites.google.com/cfa.harvard.edu/saoimageds9) | recommended | Needed to display images and for the imexam tool. Version 8.6 or newer is recommended; with older versions the ds9 status indicator may stay greyed out even though display works. |
| `pdflatex` (TeX Live, MacTeX, ...) | optional | Only needed for [PDF log sheets](user-guide/logsheets.md). |
| `funpack` (CFITSIO) | optional | Only needed to uncompress `.fits.fz` files before display (shift + double-click). |

## Download

Pre-built releases are published on the
[GitHub Releases page](https://github.com/drhaz/VisualFitsBrowser/releases/latest).
Download the file named `VisualFitsBrowser-<version>-jar-with-dependencies.jar`;
it contains all required libraries.

## Start the program

```sh
java -jar VisualFitsBrowser-<version>-jar-with-dependencies.jar
```

Replace `<version>` with the version you downloaded. Add `-debug` for detailed
log output on the console, or `-h` to list the options. On start-up the program prints
its version and starts a SAMP hub. The window title also shows the version.

On first start the program opens the file system root `/`. Use
**File → Change Directory ...** to pick your data directory; the choice is
remembered for the next start.

To open a specific directory instead, give it as an argument:

```sh
java -jar VisualFitsBrowser-<version>-jar-with-dependencies.jar /data/raw/20240315
```

If that directory does not exist, the program opens the last directory instead.

### Connecting ds9

VisualFitsBrowser runs its own SAMP hub. Start ds9 after VisualFitsBrowser (or
start it with `ds9 -samp connect`) so that it registers with the hub.

The **DS9** label on the right side of the menu bar shows whether ds9 is
connected (it is greyed out when not). Double-clicking the greyed-out label
launches a new ds9 instance. The program looks for ds9 in `/usr/local/bin/ds9`,
`/usr/bin/ds9` and `~/bin/ds9`; set the `DS9EXEC` key described in
[Configuration](configuration.md) if your ds9 lives elsewhere.

A ds9 launched this way starts with zscale as the scale limits of every frame
(`-zscale`); you can change the scale in ds9 as usual. It also loads a small
extension, written to `~/.VisualFitsBrowser-ds9.tcl`, with which imexam reports
the image under the cursor in a mosaic (see [Imexam](user-guide/toolbox.md#imexam)).

VisualFitsBrowser keeps track of the ds9 it launched: while that ds9 is running,
double-clicking the label does not start a second one, and the label's tooltip
shows its process id. With **File → Terminate ds9 on exit** ticked, that ds9 is
closed when VisualFitsBrowser exits. A ds9 you started yourself, or one launched
by an earlier VisualFitsBrowser session, is never closed.

## Building from source

See [Building from source](developer/building.md).
