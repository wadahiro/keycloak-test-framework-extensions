package io.github.wadahiro.keycloak.testframework.visual;

import org.keycloak.testframework.injection.InstanceContext;
import org.keycloak.testframework.injection.RequestedInstance;
import org.keycloak.testframework.injection.Supplier;

public final class VisualSupplier implements Supplier<Visual, InjectVisual> {
    @Override
    public Visual getValue(InstanceContext<Visual, InjectVisual> context) {
        return new Visual();
    }

    @Override
    public boolean compatible(InstanceContext<Visual, InjectVisual> a, RequestedInstance<Visual, InjectVisual> b) {
        return true;
    }
}
