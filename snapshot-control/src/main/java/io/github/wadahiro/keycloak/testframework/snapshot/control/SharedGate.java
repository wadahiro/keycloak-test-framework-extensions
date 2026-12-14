package io.github.wadahiro.keycloak.testframework.snapshot.control;

/**
 * A {@link GateOps} whose state is the static barrier of a {@code RequestGate} class that the server's class loader
 * also sees, so the HTTP route and a gated timer provider inside the server share one barrier.
 */
public final class SharedGate implements GateOps {
    private final Class<?> gate;

    public SharedGate(Class<?> gate) { this.gate = gate; }

    @Override public void enter() { call("enter"); }
    @Override public void leave() { call("leave"); }
    @Override public void beginExclusive() { call("beginExclusive"); }
    @Override public void endExclusive() { call("endExclusive"); }

    private void call(String method) {
        try {
            gate.getMethod(method).invoke(null);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Unable to access the Keycloak snapshot gate", failure);
        }
    }
}
