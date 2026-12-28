package com.ahuamiao.adprotection;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import static org.junit.Assert.*;

public final class LiveControllerTest {
    private final LiveController gate = new LiveController(false);
    private final AtomicInteger queries = new AtomicInteger();
    private final AtomicInteger clicks = new AtomicInteger();

    @Test public void nonOpeningCoalescesBurstsWithoutPostponingTheTrailingEvent() {
        assertEquals(0L, LiveController.nonOpeningScheduleDelay(100, 0, 0));
        assertEquals(450L, LiveController.nonOpeningScheduleDelay(1000, 1000, 0));
        assertEquals(350L, LiveController.nonOpeningScheduleDelay(1100, 1000, 200));
        assertEquals(1L, LiveController.nonOpeningScheduleDelay(1449, 1000, 0));
        assertEquals(0L, LiveController.nonOpeningScheduleDelay(1450, 1000, 0));
        assertEquals(600L, LiveController.nonOpeningScheduleDelay(1200, 1000, 600));
    }

    @Test public void nonOpeningRetriesOnlyOneMissingRootWithinABoundedWake() {
        assertEquals(LiveController.PollAction.CONTINUE_WAKE,
                LiveController.nextNonOpeningPoll(LiveController.RootState.PRESENT, 3, false));
        assertEquals(LiveController.PollAction.RESET_SOURCE,
                LiveController.nextNonOpeningPoll(LiveController.RootState.OTHER_APP, 0, true));
        assertEquals(LiveController.PollAction.PAUSE_POLLING,
                LiveController.nextNonOpeningPoll(LiveController.RootState.UNAVAILABLE, 1, false));
        assertEquals(LiveController.PollAction.CONTINUE_WAKE,
                LiveController.nextNonOpeningPoll(LiveController.RootState.UNAVAILABLE, 1, true));
        assertEquals(LiveController.PollAction.PAUSE_POLLING,
                LiveController.nextNonOpeningPoll(LiveController.RootState.UNAVAILABLE, 2, true));
    }

    private long start() {
        gate.permission(true);
        long connection = gate.connect(true);
        assertEquals(LiveController.Phase.PAUSED, gate.status().phase());
        gate.choose(true);
        assertEquals(LiveController.Phase.STARTING, gate.status().phase());
        gate.acknowledge(gate.pending());
        assertEquals(LiveController.Phase.RUNNING, gate.status().phase());
        return connection;
    }

    private void tryWork(LiveController.Work work) {
        gate.query(work, queries::incrementAndGet);
        gate.submit(work, () -> clicks.incrementAndGet() > 0);
    }

    @Test public void pauseTimeoutClosesBothEntrypointsAndRejectsLateAcknowledgement() {
        long connection = start();
        var old = gate.work(connection);
        tryWork(old);
        gate.choose(false);
        var pause = gate.pending();
        assertEquals(LiveController.Phase.PAUSING, gate.status().phase());
        tryWork(old);
        gate.timeout(pause);
        gate.acknowledge(pause);
        tryWork(old);
        tryWork(gate.work(connection));
        assertEquals(1, queries.get());
        assertEquals(1, clicks.get());
        assertEquals(LiveController.Failure.TIMEOUT, gate.status().failure());
        gate.choose(true);
        gate.acknowledge(gate.pending());
        tryWork(gate.work(connection));
        assertEquals(2, clicks.get());
    }

    @Test public void staleStartCannotLightTileAfterPauseOrReconnect() {
        gate.permission(true);
        long original = gate.connect(true);
        gate.choose(true);
        var start = gate.pending();
        gate.choose(false);
        gate.acknowledge(start);
        assertNull(gate.work(original));
        gate.disconnect(original);
        long newConnection = gate.connect(true);
        gate.choose(true);
        gate.acknowledge(start);
        tryWork(gate.work(newConnection));
        assertEquals(0, clicks.get());
        gate.acknowledge(gate.pending());
        assertEquals(LiveController.Phase.RUNNING, gate.status().phase());
    }

    @Test public void switchingWindowInvalidatesAlreadyQueuedQueryAndClick() {
        long connection = start();
        var oldWindow = gate.work(connection);
        gate.windowChanged(connection);
        tryWork(oldWindow);
        assertEquals(0, queries.get());
        assertEquals(0, clicks.get());
        tryWork(gate.work(connection));
        assertEquals(1, clicks.get());
    }

    @Test public void submittedResultCanBeReadAfterFocusRefreshButNotAcrossRuns() {
        long connection = start();
        var submitted = gate.work(connection);
        assertTrue(gate.submit(submitted, () -> true));
        gate.windowChanged(connection);
        assertNull(gate.query(submitted, queries::incrementAndGet));
        assertFalse(gate.submit(submitted, () -> clicks.incrementAndGet() > 0));
        assertEquals(Integer.valueOf(1), gate.observeResult(submitted, queries::incrementAndGet));

        gate.choose(false);
        assertNull(gate.observeResult(submitted, queries::incrementAndGet));
        gate.choose(true);
        gate.acknowledge(gate.pending());
        assertNull(gate.observeResult(submitted, queries::incrementAndGet));
        assertEquals(1, queries.get());
        assertEquals(0, clicks.get());
    }

    @Test public void olderLaunchPlaceholderCannotDiscardFirstWindowAfterResume() {
        var app = "com.ahuamiao.adprotection.fixture";
        assertTrue(LiveController.staleStartingWindow(app, 14949, 894789786, app,
                "android.widget.FrameLayout", 14948, 894789679));
        assertFalse(LiveController.staleStartingWindow(app, 14949, 894789786, app,
                "android.widget.FrameLayout", 14950, 894789900));
    }

    @Test public void connectionAndPermissionLossDoNotReusePreviousRuntimeState() {
        long connection = start();
        var work = gate.work(connection);
        gate.disconnect(connection);
        assertEquals(LiveController.Failure.DISCONNECTED, gate.status().failure());
        tryWork(work);
        gate.permission(false);
        assertEquals(LiveController.Phase.PERMISSION, gate.status().phase());
        assertTrue(gate.status().desired());
        gate.permission(true);
        gate.connect(false);
        assertEquals(LiveController.Failure.RULES, gate.status().failure());
        tryWork(work);
        assertEquals(0, queries.get());
        assertEquals(0, clicks.get());
    }

    @Test public void enablingBeforeGrantStartsAutomaticallyWhenTheServiceIsBound() {
        gate.choose(true);
        assertEquals(LiveController.Phase.PERMISSION, gate.status().phase());
        assertNull(gate.pending());
        long connection = gate.connect(true);
        assertNull(gate.work(connection));
        gate.permission(true);
        assertEquals(LiveController.Phase.STARTING, gate.status().phase());
        gate.acknowledge(gate.pending());
        tryWork(gate.work(connection));
        assertEquals(1, clicks.get());
    }

    @Test public void reconnectRestoresRunningAndAnExplicitPauseSurvivesRegrant() {
        long original = start();
        var oldWork = gate.work(original);
        gate.disconnect(original);
        long rebound = gate.connect(true);
        gate.acknowledge(gate.pending());
        tryWork(oldWork);
        tryWork(gate.work(rebound));
        assertEquals(1, clicks.get());

        gate.choose(false);
        gate.acknowledge(gate.pending());
        gate.permission(false);
        gate.permission(true);
        gate.disconnect(rebound);
        long next = gate.connect(true);
        assertEquals(LiveController.Phase.PAUSED, gate.status().phase());
        assertNull(gate.pending());
        tryWork(gate.work(next));
        assertEquals(1, clicks.get());
    }

    @Test public void sourcePollingResetsOnOtherAppAndPausesAfterTransientUnavailableRoots() {
        assertEquals(LiveController.PollAction.CONTINUE_WAKE,
                LiveController.nextSourcePoll(LiveController.RootState.PRESENT, 0, false));
        assertEquals(LiveController.PollAction.RESET_SOURCE,
                LiveController.nextSourcePoll(LiveController.RootState.OTHER_APP, 1, true));
        assertEquals(LiveController.PollAction.RESET_SOURCE,
                LiveController.nextSourcePoll(LiveController.RootState.OTHER_APP, 1, false));
        assertEquals(LiveController.PollAction.CONTINUE_WAKE,
                LiveController.nextSourcePoll(LiveController.RootState.UNAVAILABLE, 1, true));
        assertEquals(LiveController.PollAction.CONTINUE_WAKE,
                LiveController.nextSourcePoll(LiveController.RootState.UNAVAILABLE, 2, true));
        assertEquals(LiveController.PollAction.PAUSE_POLLING,
                LiveController.nextSourcePoll(LiveController.RootState.UNAVAILABLE, 3, true));
        assertEquals(LiveController.PollAction.PAUSE_POLLING,
                LiveController.nextSourcePoll(LiveController.RootState.UNAVAILABLE, 1, false));
    }

    @Test public void mergesAccessibilityServicesWithoutDisturbingOtherEntries() {
        String own = "com.ahuamiao.adprotection/com.ahuamiao.adprotection.LiveAccessibility";
        assertEquals(own, LiveRuntime.mergeAccessibilityService(null, own, true));
        assertEquals("other.pkg/.Svc:" + own,
                LiveRuntime.mergeAccessibilityService("other.pkg/.Svc", own, true));
        assertEquals("other.pkg/.Svc:" + own,
                LiveRuntime.mergeAccessibilityService("other.pkg/.Svc:" + own, own, true));
        assertEquals("other.pkg/.Svc",
                LiveRuntime.mergeAccessibilityService("other.pkg/.Svc:" + own, own, false));
        assertEquals("", LiveRuntime.mergeAccessibilityService(own, own, false));
        String shortName = "com.ahuamiao.adprotection/.LiveAccessibility";
        String listed = "other.pkg/.Svc:" + shortName;
        assertEquals(listed, LiveRuntime.mergeAccessibilityService(listed, own, true));
        assertEquals("other.pkg/.Svc", LiveRuntime.mergeAccessibilityService(listed, own, false));
        assertEquals("other.pkg/.Svc", LiveRuntime.mergeAccessibilityService(listed + ":" + own, shortName, false));
    }
}
