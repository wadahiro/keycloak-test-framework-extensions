package io.github.wadahiro.keycloak.testframework.mail;

import java.util.List;

import org.keycloak.testframework.injection.Dependency;
import org.keycloak.testframework.injection.DependenciesBuilder;
import org.keycloak.testframework.injection.InstanceContext;
import org.keycloak.testframework.injection.RequestedInstance;
import org.keycloak.testframework.injection.Supplier;
import org.keycloak.testframework.injection.SupplierOrder;
import org.keycloak.testframework.mail.MailServer;

public final class MailInboxSupplier implements Supplier<MailInbox, InjectMailInbox> {
    /** Same order as the Framework's mail server, so the SMTP settings are in place before the realm is created. */
    @Override
    public int order() { return SupplierOrder.BEFORE_REALM; }

    @Override
    public List<Dependency> getDependencies(RequestedInstance<MailInbox, InjectMailInbox> instance) {
        return DependenciesBuilder.create(MailServer.class, null).build();
    }

    @Override
    public MailInbox getValue(InstanceContext<MailInbox, InjectMailInbox> context) {
        return new MailInbox(context.getDependency(MailServer.class));
    }

    @Override
    public boolean compatible(InstanceContext<MailInbox, InjectMailInbox> a,
            RequestedInstance<MailInbox, InjectMailInbox> b) {
        return true;
    }

    @Override
    public void close(InstanceContext<MailInbox, InjectMailInbox> context) {
        context.getValue().clear();
    }
}
