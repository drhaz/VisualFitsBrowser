# VisualFitsBrowser extension for SAOImage ds9, loaded with: ds9 -source <this file>
#
# Adds the macro $filename(cursor) to ds9's iexam command. It is replaced by the
# file name of the image under the cursor at the key press, e.g. file.fits[SCI2]
# in a mosaic. ds9's own $filename always names the first image of a mosaic, so
# that VisualFitsBrowser's imexam cannot tell which image a key was pressed on.
#
# Nothing else in ds9 changes. If this ds9 version lacks what the extension
# needs, it is not installed, or it leaves the macro to ds9, which replaces it by
# the first image's name followed by "(cursor)": VisualFitsBrowser then checks
# the pixel value to find the image.
#
# Written for ds9 8.7; ParseFilenameMacro and the iexam variables are ds9
# internals.

catch {
    if {[info procs ParseFilenameMacro] ne {} && [info procs VFB_ParseFilenameMacro] eq {}} {
        rename ParseFilenameMacro VFB_ParseFilenameMacro

        proc ParseFilenameMacro {cmdname frame} {
            upvar $cmdname cmd
            global iexam

            # iexam(x) and iexam(y) hold the canvas position of the key press
            # while ds9 answers an iexam request.
            if {$frame ne {} && [string first {$filename(cursor)} $cmd] >= 0
                && [info exists iexam(x)] && $iexam(x) ne {}} {
                if {![catch {$frame get fits file name full canvas $iexam(x) $iexam(y)} fn]} {
                    CleanFileName fn
                    set cmd [string map [list {$filename(cursor)} $fn] $cmd]
                }
            }
            VFB_ParseFilenameMacro cmd $frame
        }
    }
}
