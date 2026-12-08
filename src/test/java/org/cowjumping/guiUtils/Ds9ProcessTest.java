package org.cowjumping.guiUtils;

import org.junit.After;
import org.junit.Test;

import java.util.Arrays;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Ds9Process with stand-in processes instead of ds9. */
public class Ds9ProcessTest {

    @After
    public void cleanUp() {
        Ds9Process.terminate();
    }

    @Test
    public void launchedProcessIsWatchedAndTerminated() {
        assertTrue(Ds9Process.launch(Arrays.asList("sleep", "60")));
        assertTrue(Ds9Process.isRunning());
        long pid = Ds9Process.getPid();
        assertTrue(pid > 0);

        // a second launch while the first is running is refused
        assertFalse(Ds9Process.launch(Arrays.asList("sleep", "60")));
        assertEquals(pid, Ds9Process.getPid());

        assertTrue(Ds9Process.terminate());
        assertFalse(Ds9Process.isRunning());
        assertFalse(ProcessHandle.of(pid).map(ProcessHandle::isAlive).orElse(false));
    }

    @Test
    public void processThatEndsByItselfIsNoticed() throws Exception {
        assertTrue(Ds9Process.launch(Arrays.asList("sleep", "0.2")));
        long deadline = System.currentTimeMillis() + 5000;
        while (Ds9Process.isRunning() && System.currentTimeMillis() < deadline)
            Thread.sleep(50);
        assertFalse(Ds9Process.isRunning());
        assertEquals(-1, Ds9Process.getPid());
        // and a new one can be started
        assertTrue(Ds9Process.launch(Arrays.asList("sleep", "60")));
    }

    @Test
    public void processIgnoringTerminateIsKilled() throws Exception {
        assertTrue(Ds9Process.launch(Arrays.asList("sh", "-c", "trap '' TERM; while true; do sleep 1; done")));
        Thread.sleep(300); // let the shell set up the trap
        long pid = Ds9Process.getPid();
        long start = System.currentTimeMillis();
        assertTrue(Ds9Process.terminate());
        assertTrue(System.currentTimeMillis() - start >= Ds9Process.TERMINATE_TIMEOUT_MILLIS);
        assertFalse(ProcessHandle.of(pid).map(ProcessHandle::isAlive).orElse(false));
    }

    @Test
    public void terminateWithoutProcessDoesNothing() {
        assertTrue(Ds9Process.terminate());
        assertFalse(Ds9Process.launch(Arrays.asList("/nonexistent/ds9")));
        assertFalse(Ds9Process.isRunning());
    }
}
