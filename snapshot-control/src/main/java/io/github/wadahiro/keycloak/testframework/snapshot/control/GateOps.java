package io.github.wadahiro.keycloak.testframework.snapshot.control;

/** The barrier that quiesces the server while a snapshot is captured or restored. */
public interface GateOps {
    void enter();
    void leave();
    void beginExclusive();
    void endExclusive();

    /** Runs the action with no request or timer task in flight and none admitted. */
    default <T> T exclusive(CheckedSupplier<T> action) throws Exception {
        beginExclusive();
        try {
            return action.get();
        } finally {
            endExclusive();
        }
    }

    @FunctionalInterface
    interface CheckedSupplier<T> {
        T get() throws Exception;
    }
}
