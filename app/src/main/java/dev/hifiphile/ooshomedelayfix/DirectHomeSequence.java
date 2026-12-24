package dev.hifiphile.ooshomedelayfix;

import java.util.concurrent.atomic.AtomicBoolean;

/** One claimed gesture: native finish acknowledgement precedes reset and plain HOME. */
final class DirectHomeSequence {
    interface Host {
        void cancel() throws Exception;
        void finish(Runnable callback) throws Exception;
        void finishController(Runnable callback) throws Exception;
        void post(Runnable action);
        boolean current();
        void reset() throws Exception;
        void home() throws Exception;
        void event(String message);
        void fault(String stage, Throwable error);
    }
    private final Host host;
    private final AtomicBoolean delivered = new AtomicBoolean();
    DirectHomeSequence(Host host) { this.host = host; }
    void start() {
        host.event("DIRECT_HOME_REQUESTED");
        // Once claimed, never resume the original gesture animation after partial cleanup.
        try { host.cancel(); }
        catch (Exception error) { host.fault("direct-cancel", error); }
        Runnable done = () -> {
            if (delivered.compareAndSet(false, true)) host.post(this::complete);
        };
        try { host.finish(done); }
        catch (Exception error) {
            host.fault("direct-finish", error);
            // The native wrapper may fail before reaching the captured controller.
            try { host.finishController(done); }
            catch (Exception failure) {
                host.fault("direct-controller", failure);
                // Best-effort HOME recovery, explicitly not a successful finish acknowledgement.
                if (delivered.compareAndSet(false, true)) host.post(() -> {
                    host.event("DIRECT_HOME_RECOVERY finish_unconfirmed");
                    cleanupAndHome();
                });
            }
        }
    }
    private void complete() {
        host.event("DIRECT_HOME_FINISH_CALLBACK");
        cleanupAndHome();
    }
    private void cleanupAndHome() {
        if (!host.current()) { host.event("DIRECT_HOME_STALE skipped"); return; }
        try { host.reset(); }
        catch (Exception error) { host.fault("direct-reset", error); }
        if (!host.current()) { host.event("DIRECT_HOME_STALE skipped"); return; }
        try { host.home(); host.event("DIRECT_HOME_LAUNCH_REQUESTED"); }
        catch (Exception error) { host.fault("direct-home-intent", error); }
    }
}
