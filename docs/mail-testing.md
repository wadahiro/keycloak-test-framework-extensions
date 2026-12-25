# Testing mail flows

The `keycloak-test-framework-mail` artifact adds a small API on top of the Keycloak Test Framework's own in-memory SMTP server
(`keycloak-test-framework-email-server`, backed by GreenMail). The Framework server stays the single SMTP server:
it starts on `localhost:3025` and writes the SMTP settings into the injected realm, so reset-password, verify-email,
and execute-actions-email flows deliver to it, even when Keycloak runs as a separate process.

```xml
<dependency>
    <groupId>io.github.wadahiro.keycloak.testframework</groupId>
    <artifactId>keycloak-test-framework-mail</artifactId>
    <scope>test</scope>
</dependency>
```

```java
@InjectRealm(config = MyRealm.class)   // a user with an e-mail address; resetPasswordAllowed(true)
ManagedRealm realm;

@InjectMailInbox
MailInbox mail;

@InjectPlaywright
ManagedPlaywright pw;

@Test
void resetLinkWorks() {
    // ... submit the "forgot password" form ...
    Mail reset = mail.awaitMail();                 // waits up to 10 seconds
    pw.session().navigate(reset.link("action-token"));
}
```

The inbox receives only what is sent over SMTP to that server.
An `EmailSenderProvider` of your own reaches it only if it sends over SMTP with the realm's SMTP settings it is given; one that calls another service, or reads its settings elsewhere, leaves the inbox empty.

## API

`MailInbox`:

- `awaitMail()` / `awaitMail(Duration)` waits for a mail and returns the latest one.
- `awaitMails(int, Duration)` waits until that many mails have arrived and returns them all.
- `messages()` returns the mail received so far; `assertNoMail(Duration)` fails if any arrives.
- `clear()` empties the mailbox. `server()` returns the Framework's `MailServer`.

`Mail`:

- `subject()`, `from()`, `to()`, `text()`, `html()`, and `message()` for the raw `MimeMessage`.
- `links()` returns every http(s) link, with `&amp;` in HTML decoded and duplicates between the text and HTML bodies removed.
- `link()` returns the first link; `link("action-token")` returns the first link containing that text.

## Email verification

A realm with `verifyEmail(true)` sends a verification mail when a user registers or logs in with an unverified address.
Open the link with `mail.awaitMail().link("action-token")` and check `emailVerified` through the admin API.
`MailVerifyEmailIT` covers self-registration, resending, and a mail sent by `sendVerifyEmail()`.

- A link from `sendVerifyEmail()` or `executeActionsEmail()` first shows a confirmation page; click the link in `#kc-info-message`.
  A link from self-registration verifies the address as soon as it is opened.
- Keycloak 26 refuses to resend the verification mail within 30 seconds, and the interval is not configurable.
  The resend test is skipped there.
- Newer Keycloak releases may not ask for a password on the registration form; check `browser.isVisible("#password")`.
- Assert on the mail and the admin API rather than on page ids, which only exist in the newer login themes.
- Sessions survive between test methods through the browser cookies. Call `realm.admin().logoutAll()` before a flow
  that must start at the login or registration page.

## Isolation and snapshots

The Framework empties the mailbox between tests. `MailInbox` also joins the snapshot lifecycle:
an explicit `snapshot.restore()` empties it along with the database baseline. Mail received before the snapshot
was captured is dropped too, so send mail from the tests, not from `@TestSetup`.

When a test restores the snapshot itself, make sure Keycloak has finished the request that sent the mail. Keycloak
sends mail before it commits, and a restore during that window is rejected because a database transaction is still
open. A browser flow can hit this; an admin API call such as `executeActionsEmail` answers after the commit.

## Notes

- The Framework supplier uses the fixed port 3025.
- Without this artifact, `@InjectMailServer` from the Framework works on its own, with the Framework's `MailServer` API.
- `MailPasswordResetIT`, `MailVerifyEmailIT`, and `MailSnapshotIT` run on every supported runtime:
  Undertow (Keycloak 15) and Quarkus (Keycloak 19 through 26).
