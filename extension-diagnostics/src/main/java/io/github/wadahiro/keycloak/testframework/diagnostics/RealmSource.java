package io.github.wadahiro.keycloak.testframework.diagnostics;

import java.lang.reflect.AnnotatedElement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;

import org.junit.platform.commons.support.AnnotationSupport;
import org.keycloak.admin.client.resource.RealmResource;
import org.keycloak.admin.client.resource.UserResource;
import org.keycloak.representations.idm.ClientRepresentation;
import org.keycloak.representations.idm.EventRepresentation;
import org.keycloak.representations.idm.GroupRepresentation;
import org.keycloak.representations.idm.RealmRepresentation;
import org.keycloak.representations.idm.RoleRepresentation;
import org.keycloak.representations.idm.UserRepresentation;
import org.keycloak.testframework.realm.ManagedClient;
import org.keycloak.testframework.realm.ManagedRealm;
import org.keycloak.testframework.realm.ManagedUser;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * The state of the realms the test uses, read through the admin API, narrowed to the clients, users and groups the test
 * is concerned with. It is off unless {@code kctf.diagnostics.realm=true}, because it asks the server for a lot and the
 * server may be what is broken.
 *
 * <p>An item is related to the test when it is
 * <ul>
 * <li>declared by the test's realm configuration, or injected as a {@code ManagedClient} or {@code ManagedUser},</li>
 * <li>named in {@link KeycloakDiagnostics} or in {@code kctf.diagnostics.realm.users|clients|groups},</li>
 * <li>seen in a realm event while the test ran (needs events to be enabled in the realm), or</li>
 * <li>there although the realm configuration does not declare it, so something created it after the realm was set up
 * (Keycloak's own clients and service-account users are not counted).</li>
 * </ul>
 * Every entry says why it is there. {@code kctf.diagnostics.realm.scope=all} dumps everything instead.
 *
 * <p>Files per realm: {@code realm.json} (the partial export without clients and groups: settings, roles, identity
 * providers, flows, components such as LDAP federation), {@code clients.json}, {@code groups.json} (with members),
 * {@code users.json} (attributes, groups, realm roles, federated identities, sessions), {@code events.json},
 * {@code client-session-stats.json} and {@code scope.txt}, which counts what was left out.
 */
final class RealmSource implements DiagnosticsSource {
    private static final int LIMIT = 50;
    private static final int GROUP_MEMBERS = 100;
    private static final int EVENTS = 200;
    private static final Set<String> KEYCLOAK_CLIENTS = Set.of("account", "account-console", "admin-cli", "broker",
            "realm-management", "security-admin-console");
    private static final ObjectMapper JSON = new ObjectMapper();

    @Override public String id() { return "realm"; }

    @Override
    public Object begin(DiagnosticsContext context) {
        return Instant.now();
    }

    @Override
    public void collect(DiagnosticsContext context, Object begun, DiagnosticsBundle bundle) {
        if (!context.settings().realm()) return;
        Instant started = begun instanceof Instant instant ? instant : Instant.EPOCH;
        List<ManagedClient> injectedClients = context.instances(ManagedClient.class);
        List<ManagedUser> injectedUsers = context.instances(ManagedUser.class);
        for (ManagedRealm realm : context.instances(ManagedRealm.class)) {
            String folder = "realm/" + FileNames.sanitize(realm.getName()) + "/";
            RealmResource admin = realm.admin();
            Related related = new Related(context.settings().realmAll());
            declare(related, realm.getCreatedRepresentation());
            injectedClients.forEach(client -> related.client(client.getClientId(), "injected as a ManagedClient"));
            injectedUsers.forEach(user -> related.user(user.getUsername(), "injected as a ManagedUser"));
            named(related, context);

            List<EventRepresentation> events = new ArrayList<>();
            section(bundle, folder + "events.json", () -> {
                List<EventRepresentation> read = admin.getEvents(null, null, null, null, null, null, 0, EVENTS);
                for (EventRepresentation event : read) if (event.getTime() >= started.toEpochMilli()) events.add(event);
                return events;
            });
            Map<String, String> usernamesById = new LinkedHashMap<>();
            for (EventRepresentation event : events) {
                if (event.getClientId() != null) related.client(event.getClientId(), "seen in an event during the test");
                if (event.getUserId() != null) usernamesById.put(event.getUserId(), null);
            }

            List<UserRepresentation> allUsers = attempt(bundle, "users", () -> admin.users().list(0, 200), List.of());
            List<ClientRepresentation> allClients = attempt(bundle, "clients", () -> admin.clients().findAll(), List.of());
            List<GroupRepresentation> allGroups = attempt(bundle, "groups", () -> flatten(admin.groups().groups()), List.of());
            for (UserRepresentation user : allUsers) {
                if (usernamesById.containsKey(user.getId())) related.user(user.getUsername(), "seen in an event during the test");
                else if (!related.hasUser(user.getUsername()) && !user.getUsername().startsWith("service-account-")) related.user(user.getUsername(), "not in the realm configuration: created after the realm was set up");
            }
            for (ClientRepresentation client : allClients) {
                if (!related.hasClient(client.getClientId()) && !KEYCLOAK_CLIENTS.contains(client.getClientId()) && !client.getClientId().endsWith("-realm")) {
                    related.client(client.getClientId(), "not in the realm configuration: created after the realm was set up");
                }
            }
            for (GroupRepresentation group : allGroups) {
                if (!related.hasGroup(group.getPath())) related.group(group.getPath(), "not in the realm configuration: created after the realm was set up");
            }

            section(bundle, folder + "realm.json", () -> {
                ObjectNode export = JSON.valueToTree(admin.partialExport(true, true));
                export.remove(List.of("clients", "groups", "users"));
                if (!related.all) narrow(export, related);
                return export;
            });
            List<Map<String, Object>> clients = new ArrayList<>();
            for (ClientRepresentation client : allClients) {
                if (related.hasClient(client.getClientId())) clients.add(entry("client", client, related.clientReasons(client.getClientId())));
            }
            section(bundle, folder + "clients.json", () -> clients);
            List<Map<String, Object>> groups = new ArrayList<>();
            for (GroupRepresentation group : allGroups) {
                if (related.hasGroup(group.getPath())) groups.add(group(admin, group, related.groupReasons(group.getPath())));
            }
            section(bundle, folder + "groups.json", () -> groups);
            List<Map<String, Object>> users = new ArrayList<>();
            for (UserRepresentation user : allUsers) {
                if (related.hasUser(user.getUsername()) && users.size() < LIMIT) users.add(user(admin, user, related.userReasons(user.getUsername())));
            }
            section(bundle, folder + "users.json", () -> users);
            section(bundle, folder + "client-session-stats.json", () -> admin.getClientSessionStats());
            bundle.text(folder + "scope.txt", String.join("\n",
                    "users: " + users.size() + " of " + allUsers.size() + " shown",
                    "clients: " + clients.size() + " of " + allClients.size() + " shown",
                    "groups: " + groups.size() + " of " + allGroups.size() + " shown",
                    related.all ? "scope: all (kctf.diagnostics.realm.scope=all)" : "scope: related to the test; set kctf.diagnostics.realm.scope=all for everything, "
                            + "or name more with @KeycloakDiagnostics(users, clients, groups)") + "\n");
        }
    }

    private static final Set<String> BUILT_IN_SCOPES = Set.of("acr", "address", "basic", "email", "microprofile-jwt",
            "offline_access", "organization", "phone", "profile", "role_list", "roles", "saml_organization", "service_account", "web-origins");

    /**
     * Leaves out what every realm has: built-in authentication flows, client scopes and roles. What a test changed or
     * added stays, so the file is about the test's realm and not about Keycloak's defaults.
     */
    private static void narrow(ObjectNode export, Related related) {
        if (export.get("authenticationFlows") instanceof com.fasterxml.jackson.databind.node.ArrayNode flows) {
            flows.removeIf(flow -> flow.path("builtIn").asBoolean(false));
        }
        if (export.get("clientScopes") instanceof com.fasterxml.jackson.databind.node.ArrayNode scopes) {
            scopes.removeIf(scope -> BUILT_IN_SCOPES.contains(scope.path("name").asText()));
        }
        if (export.get("roles") instanceof ObjectNode roles) {
            if (roles.get("realm") instanceof com.fasterxml.jackson.databind.node.ArrayNode realmRoles) {
                realmRoles.removeIf(role -> {
                    String name = role.path("name").asText();
                    return name.equals("offline_access") || name.equals("uma_authorization") || name.startsWith("default-roles-");
                });
            }
            if (roles.get("client") instanceof ObjectNode clientRoles) {
                clientRoles.retain(clientRoles.properties().stream().map(Map.Entry::getKey).filter(related::hasClient).toList());
            }
        }
        export.put("_diagnostics", "Narrowed: built-in flows, client scopes and roles are left out. "
                + "kctf.diagnostics.realm.scope=all keeps them.");
    }

    private static void declare(Related related, RealmRepresentation created) {
        if (created == null) return;
        String why = "declared by the realm configuration";
        if (created.getUsers() != null) created.getUsers().forEach(user -> related.user(user.getUsername(), why));
        if (created.getClients() != null) created.getClients().forEach(client -> related.client(client.getClientId(), why));
        if (created.getGroups() != null) flatten(created.getGroups()).forEach(group -> related.group(group.getPath() != null ? group.getPath() : "/" + group.getName(), why));
    }

    private static void named(Related related, DiagnosticsContext context) {
        DiagnosticsSettings settings = context.settings();
        settings.focusUsers().forEach(name -> related.user(name, "named in kctf.diagnostics.realm.users"));
        settings.focusClients().forEach(name -> related.client(name, "named in kctf.diagnostics.realm.clients"));
        settings.focusGroups().forEach(path -> related.group(path, "named in kctf.diagnostics.realm.groups"));
        for (AnnotatedElement element : new AnnotatedElement[] {context.extension().getRequiredTestMethod(), context.extension().getRequiredTestClass()}) {
            AnnotationSupport.findAnnotation(element, KeycloakDiagnostics.class).ifPresent(annotation -> {
                for (String name : annotation.users()) related.user(name, "named in @KeycloakDiagnostics");
                for (String name : annotation.clients()) related.client(name, "named in @KeycloakDiagnostics");
                for (String path : annotation.groups()) related.group(path, "named in @KeycloakDiagnostics");
            });
        }
    }

    private static List<GroupRepresentation> flatten(List<GroupRepresentation> tree) {
        List<GroupRepresentation> out = new ArrayList<>();
        for (GroupRepresentation group : tree) {
            out.add(group);
            if (group.getSubGroups() != null) out.addAll(flatten(group.getSubGroups()));
        }
        return out;
    }

    private static Map<String, Object> entry(String key, Object value, Set<String> reasons) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("relatedBecause", reasons);
        entry.put(key, value);
        return entry;
    }

    private static Map<String, Object> group(RealmResource admin, GroupRepresentation group, Set<String> reasons) {
        Map<String, Object> entry = entry("path", group.getPath(), reasons);
        entry.put("id", group.getId());
        entry.put("attributes", group.getAttributes());
        entry.put("realmRoles", group.getRealmRoles());
        entry.put("clientRoles", group.getClientRoles());
        part(entry, "members", () -> admin.groups().group(group.getId()).members(0, GROUP_MEMBERS).stream().map(UserRepresentation::getUsername).toList());
        return entry;
    }

    private static Map<String, Object> user(RealmResource admin, UserRepresentation listed, Set<String> reasons) {
        Map<String, Object> entry = entry("user", listed, reasons);
        UserResource user = admin.users().get(listed.getId());
        part(entry, "groups", () -> user.groups().stream().map(GroupRepresentation::getPath).toList());
        part(entry, "realmRoles", () -> user.roles().realmLevel().listAll().stream().map(RoleRepresentation::getName).toList());
        part(entry, "federatedIdentities", () -> user.getFederatedIdentity());
        part(entry, "sessions", () -> user.getUserSessions());
        return entry;
    }

    private static void part(Map<String, Object> entry, String name, Callable<Object> read) {
        try {
            entry.put(name, read.call());
        } catch (Exception failure) {
            entry.put(name, "unreadable: " + failure);
        }
    }

    private static <T> T attempt(DiagnosticsBundle bundle, String what, Callable<T> read, T fallback) {
        try {
            return read.call();
        } catch (Exception failure) {
            bundle.note("realm: could not list " + what + ": " + failure);
            return fallback;
        }
    }

    private static void section(DiagnosticsBundle bundle, String file, Callable<Object> read) {
        try {
            bundle.json(file, read.call());
        } catch (Exception failure) {
            bundle.note("realm: could not read " + file + ": " + failure);
        }
    }

    /** The users, clients and groups that concern the test, each with the reasons. With {@code all}, everything does. */
    private static final class Related {
        final boolean all;
        private final Map<String, Set<String>> users = new LinkedHashMap<>();
        private final Map<String, Set<String>> clients = new LinkedHashMap<>();
        private final Map<String, Set<String>> groups = new LinkedHashMap<>();

        Related(boolean all) { this.all = all; }

        void user(String name, String why) { add(users, name, why); }
        void client(String id, String why) { add(clients, id, why); }
        void group(String path, String why) { add(groups, path, why); }
        boolean hasUser(String name) { return all || users.containsKey(name); }
        boolean hasClient(String id) { return all || clients.containsKey(id); }
        boolean hasGroup(String path) { return all || groups.containsKey(path); }
        Set<String> userReasons(String name) { return users.getOrDefault(name, Set.of("scope=all")); }
        Set<String> clientReasons(String id) { return clients.getOrDefault(id, Set.of("scope=all")); }
        Set<String> groupReasons(String path) { return groups.getOrDefault(path, Set.of("scope=all")); }

        private static void add(Map<String, Set<String>> into, String key, String why) {
            if (key != null) into.computeIfAbsent(key, k -> new LinkedHashSet<>()).add(why);
        }
    }
}
