package io.github.wadahiro.keycloak.testframework.mail;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.keycloak.testframework.mail.MailServer;

import io.github.wadahiro.keycloak.testframework.snapshot.SnapshotParticipant;

import jakarta.mail.internet.MimeMessage;

/**
 * A mailbox over the Framework's in-memory SMTP server. Keycloak delivers to it through the SMTP settings the
 * Framework writes into the injected realm, even when the server runs as a separate process.
 *
 * <p>The Framework already empties the mailbox between tests. This class also joins the snapshot lifecycle, so an
 * explicit {@code snapshot.restore()} inside a test empties it too. Mail that arrived before the snapshot was
 * captured is dropped as well, so send mail from the tests rather than from {@code @TestSetup}.
 */
public final class MailInbox implements SnapshotParticipant {
    public static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(10);

    private final MailServer server;

    MailInbox(MailServer server) {
        this.server = server;
    }

    /** The underlying Framework server, for anything this class does not cover. */
    public MailServer server() { return server; }

    /** All mail received so far, oldest first. */
    public List<Mail> messages() {
        List<Mail> mails = new ArrayList<>();
        for (MimeMessage message : server.getReceivedMessages()) mails.add(Mail.of(message));
        return mails;
    }

    /** Waits up to {@link #DEFAULT_TIMEOUT} for one mail and returns the latest. */
    public Mail awaitMail() { return awaitMail(DEFAULT_TIMEOUT); }

    public Mail awaitMail(Duration timeout) {
        List<Mail> mails = awaitMails(1, timeout);
        return mails.get(mails.size() - 1);
    }

    /** Waits until at least {@code count} mails have arrived and returns all of them. */
    public List<Mail> awaitMails(int count, Duration timeout) {
        if (!server.waitForIncomingEmail(timeout.toMillis(), count)) {
            throw new AssertionError("Expected " + count + " mail(s) within " + timeout + " but received "
                    + server.getReceivedMessages().length);
        }
        return messages();
    }

    /** Fails unless the mailbox stays empty for {@code wait}. */
    public void assertNoMail(Duration wait) {
        if (server.waitForIncomingEmail(wait.toMillis(), 1)) {
            throw new AssertionError("Expected no mail but received " + server.getReceivedMessages().length);
        }
    }

    public void clear() { server.runCleanup(); }

    @Override
    public void capture() {
        // Nothing to record: the baseline is an empty mailbox.
    }

    @Override
    public void restore() { clear(); }
}
