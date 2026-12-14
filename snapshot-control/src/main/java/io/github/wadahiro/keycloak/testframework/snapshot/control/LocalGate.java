package io.github.wadahiro.keycloak.testframework.snapshot.control;

/** A {@link GateOps} whose state lives in this object, for a server in the same JVM as its caller. */
public final class LocalGate implements GateOps {
    private final Object monitor = new Object();
    private int active;
    private boolean exclusive;

    @Override public void enter() {
        synchronized (monitor) {
            while (exclusive) waitForChange();
            active++;
        }
    }

    @Override public void leave() {
        synchronized (monitor) {
            if (--active < 0) throw new IllegalStateException("Snapshot gate count became negative");
            monitor.notifyAll();
        }
    }

    @Override public void beginExclusive() {
        synchronized (monitor) {
            while (exclusive) waitForChange();
            exclusive = true;
            try {
                while (active != 0) waitForChange();
            } catch (RuntimeException failure) {
                exclusive = false;
                monitor.notifyAll();
                throw failure;
            }
        }
    }

    @Override public void endExclusive() {
        synchronized (monitor) {
            exclusive = false;
            monitor.notifyAll();
        }
    }

    private void waitForChange() {
        try {
            monitor.wait();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for the snapshot gate", interrupted);
        }
    }
}
