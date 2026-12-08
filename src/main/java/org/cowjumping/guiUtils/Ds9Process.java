package org.cowjumping.guiUtils;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Keeps track of the ds9 process that VisualFitsBrowser started, so that it is not started twice and can be
 * terminated when VisualFitsBrowser exits. A ds9 that the user started some other way is not known here and is
 * never touched.
 */
public final class Ds9Process {

    private static final Logger log = LogManager.getLogger(Ds9Process.class);

    /** How long to wait for ds9 to end after asking it to, before killing it. */
    static final long TERMINATE_TIMEOUT_MILLIS = 3000;

    private static Process process = null;

    private Ds9Process() {
    }

    /**
     * Start ds9 unless the one started earlier is still running.
     *
     * @return true if ds9 was started.
     */
    public static synchronized boolean launch(List<String> command) {
        if (isRunning()) {
            log.info("ds9 started earlier (pid " + process.pid() + ") is still running; not starting another.");
            return false;
        }
        final Process p = ProcessRunner.launchProcess(command, null, log);
        if (p == null)
            return false;
        process = p;
        log.info("Started ds9, pid " + p.pid());
        p.onExit().thenAccept(ended -> {
            log.info("ds9 (pid " + ended.pid() + ") ended with exit code " + ended.exitValue());
            synchronized (Ds9Process.class) {
                if (process == ended)
                    process = null;
            }
        });
        return true;
    }

    /** True if a ds9 started by VisualFitsBrowser is running. */
    public static synchronized boolean isRunning() {
        return process != null && process.isAlive();
    }

    /** The process id of the running ds9 started by VisualFitsBrowser, or -1. */
    public static synchronized long getPid() {
        return isRunning() ? process.pid() : -1;
    }

    /**
     * Terminate the ds9 started by VisualFitsBrowser, if it is running: ask it to end, and kill it if it has not
     * ended after {@link #TERMINATE_TIMEOUT_MILLIS}. Child processes of ds9 are ended too.
     *
     * @return true if no ds9 started by VisualFitsBrowser is running any more.
     */
    public static boolean terminate() {
        Process p;
        synchronized (Ds9Process.class) {
            p = process;
        }
        if (p == null || !p.isAlive())
            return true;

        log.info("Terminating ds9, pid " + p.pid());
        p.descendants().forEach(ProcessHandle::destroy);
        p.destroy();
        try {
            if (!p.waitFor(TERMINATE_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)) {
                log.warn("ds9 (pid " + p.pid() + ") did not end; killing it.");
                p.descendants().forEach(ProcessHandle::destroyForcibly);
                p.destroyForcibly();
                p.waitFor(TERMINATE_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return !p.isAlive();
    }
}
