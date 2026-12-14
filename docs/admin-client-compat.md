# Admin client and older Keycloak versions

The Keycloak Test Framework creates its admin client itself (`realm.admin()`, `@InjectAdminClient`) and pins it to a 26.x release. A test against Keycloak 15 to 25 therefore talks to an older server with a newer client. Nearly everything works unchanged; the exception is a request body that carries a field the older server does not know and refuses, for example `priority` in an authentication execution (new in Keycloak 25):

```
HTTP 400 {"error":"Unrecognized field \"priority\" (class ...AuthenticationExecutionInfoRepresentation) ..."}
```

`keycloak-test-framework-admin-compat` removes such fields before the request is sent, so the test code stays the same on every version:

```java
var execution = flows.getExecutions("browser forms").get(0);
execution.setRequirement("REQUIRED");
flows.updateExecutions("browser forms", execution);   // works on Keycloak 19 to 26
```

The `keycloak-test-framework-quarkus` and `keycloak-test-framework-undertow` artifacts depend on it, so nothing needs to be configured. It installs an HTTP filter on the admin client when the Framework loads its extensions. The filter reads the server version once from `/admin/serverinfo` with the request's own client and token. If that fails it logs a warning, sends the request unchanged and tries again with the next one. A project's own HTTP client provider is wrapped, not replaced; a client built with its own HTTP client is not covered.

What it does not do: it does not swap the admin client for the release that matches the server. The Framework is built against the 26.x client API, and clients before Keycloak 22 use `javax.ws.rs` instead of `jakarta.ws.rs`, so they cannot be loaded next to it. Instead it keeps a short table of known differences (`FieldCompatibility`): a representation, a field and the first server version that knows it. If a call fails with `Unrecognized field`, add a row there.

Limits: a rule matches the representation that is sent directly (or in a list), not one nested inside another. A refused field that has no rule is not repaired, but the response is logged with a hint to add one.
