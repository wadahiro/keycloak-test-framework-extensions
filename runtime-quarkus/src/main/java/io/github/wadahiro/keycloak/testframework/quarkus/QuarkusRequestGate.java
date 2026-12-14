package io.github.wadahiro.keycloak.testframework.quarkus;

import io.github.wadahiro.keycloak.testframework.snapshot.control.GateOps;
import io.github.wadahiro.keycloak.testframework.snapshot.control.VertxHttpGate;
import io.quarkus.bootstrap.app.RunningQuarkusApplication;

/**
 * The snapshot gate of the child JVM. Its state is the static {@code RequestGate} that the application's class loader
 * also sees, so the HTTP route and Keycloak's gated timer provider share one barrier. Before Keycloak 23 there is no
 * gate and the snapshot runs without one.
 */
final class QuarkusRequestGate implements GateOps {
    private Class<?> sharedGate;

    void bind(RunningQuarkusApplication application) throws Exception {
        sharedGate = application.getClassLoader().loadClass("io.github.wadahiro.keycloak.testframework.snapshot.timer.RequestGate");
    }

    void install(RunningQuarkusApplication application) throws Exception {
        if (sharedGate == null) bind(application);
        VertxHttpGate.install(application, this);
    }

    @Override public void enter() { invokeGate("enter"); }
    @Override public void leave() { invokeGate("leave"); }
    @Override public void beginExclusive() { if (sharedGate != null) invokeGate("beginExclusive"); }
    @Override public void endExclusive() { if (sharedGate != null) invokeGate("endExclusive"); }

    private void invokeGate(String method) {
        try {
            sharedGate.getMethod(method).invoke(null);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Unable to access the Keycloak snapshot gate", failure);
        }
    }
}
