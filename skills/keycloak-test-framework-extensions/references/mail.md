# Testing mail flows

`keycloak-test-framework-mail` lets a test read what Keycloak sends: password reset, email verification, required-action mails, or a code from your own authenticator.
It uses the Framework's in-memory SMTP server (GreenMail, port 3025), and writes its SMTP settings into the injected realm, so mail arrives even when Keycloak runs as a separate process.

A complete test is [UpdatePasswordMailIT](../assets/UpdatePasswordMailIT.java); the POMs in [setup](setup.md) already include the artifact.

```java
@InjectMailInbox
MailInbox mail;

// ... trigger the mail, for example submit the "forgot password" form ...
Mail received = mail.awaitMail();                 // waits up to 10 seconds
browser.navigate(received.link("action-token"));  // a BrowserSession, see browser-login.md
```

## API

| `MailInbox` | |
| --- | --- |
| `awaitMail()`, `awaitMail(Duration)` | Waits and returns the latest mail |
| `awaitMails(count, Duration)` | Waits for that many and returns all |
| `messages()`, `assertNoMail(Duration)`, `clear()`, `server()` | What arrived; fail if anything arrives; empty it; the Framework's `MailServer` |

| `Mail` | |
| --- | --- |
| `subject()`, `from()`, `to()`, `text()`, `html()`, `message()` | Parts of the mail; `message()` is the raw `MimeMessage` |
| `links()` | Every http(s) link, `&amp;` decoded, without duplicates between text and HTML |
| `link()`, `link("action-token")` | The first link, or the first containing the text |

## Email verification

A realm with `verifyEmail(true)` sends a verification mail when a user registers or logs in with an unverified address.
Open `mail.awaitMail().link("action-token")` and check `emailVerified` through the admin API.

## Things that surprise

- A link from `sendVerifyEmail()` or `executeActionsEmail()` first shows a confirmation page: click the link in `#kc-info-message`. A link from self-registration verifies the address as soon as it is opened.
- Keycloak 26 refuses to resend a verification mail within 30 seconds, and the interval cannot be changed.
- Newer releases may not ask for a password on the registration form: check `browser.isVisible("#password")`.
- Assert on the mail and the admin API rather than on page ids, which exist only in newer login themes.
- Browser cookies keep a session between test methods. Call `realm.admin().logoutAll()` before a flow that must start at the login page.
- An `EmailSenderProvider` of your own reaches the inbox only if it sends over SMTP with the realm settings it is given.

## Isolation and snapshots

The Framework empties the mailbox between tests, and `snapshot.restore()` empties it too.
Mail received before the snapshot was captured is dropped, so send mail from tests, not from `@TestSetup`.
Restore only after Keycloak has finished the request that sent the mail: it sends before it commits.
An admin call such as `executeActionsEmail` answers after the commit; a browser flow may not have.

Without this artifact, the Framework's `@InjectMailServer` and `MailServer` work on their own.
