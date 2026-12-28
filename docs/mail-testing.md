# Testing mail flows

`keycloak-test-framework-mail` adds a small API on top of the Keycloak Test Framework's own in-memory SMTP server (`keycloak-test-framework-email-server`, backed by GreenMail). The Framework server stays the single SMTP server, so the extension adds no second mail path to keep in step with it.

Setup, the `MailInbox` and `Mail` API, email verification and the things that surprise are in [the mail reference](../skills/keycloak-test-framework-extensions/references/mail.md), with [a complete test](../skills/keycloak-test-framework-extensions/assets/UpdatePasswordMailIT.java).

In this repository, `MailPasswordResetIT`, `MailVerifyEmailIT` and `MailSnapshotIT` run on every supported runtime: Undertow (Keycloak 15) and Quarkus (Keycloak 19 through 26).
