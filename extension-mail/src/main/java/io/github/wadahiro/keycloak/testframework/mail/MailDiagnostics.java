package io.github.wadahiro.keycloak.testframework.mail;

import java.util.List;

import io.github.wadahiro.keycloak.testframework.diagnostics.DiagnosticsBundle;
import io.github.wadahiro.keycloak.testframework.diagnostics.DiagnosticsContext;
import io.github.wadahiro.keycloak.testframework.diagnostics.DiagnosticsSource;

/** Adds the mails the inbox received to a failed test's diagnostics bundle (when the diagnostics module is present). */
public final class MailDiagnostics implements DiagnosticsSource {
    @Override public String id() { return "mail"; }

    @Override
    public void collect(DiagnosticsContext context, Object begun, DiagnosticsBundle bundle) {
        for (MailInbox inbox : context.instances(MailInbox.class)) {
            List<Mail> messages = inbox.messages();
            StringBuilder index = new StringBuilder();
            int number = 0;
            for (Mail mail : messages) {
                number++;
                String name = String.format("mail/%02d.txt", number);
                StringBuilder text = new StringBuilder()
                        .append("Subject: ").append(mail.subject()).append('\n')
                        .append("From: ").append(mail.from()).append('\n')
                        .append("To: ").append(mail.to()).append('\n')
                        .append("Links: ").append(mail.links()).append("\n\n")
                        .append(mail.text() == null ? "" : mail.text());
                if (mail.html() != null) text.append("\n\n---- HTML ----\n").append(mail.html());
                bundle.text(name, text.toString());
                index.append(name).append(": ").append(mail.subject()).append('\n');
            }
            bundle.text("mail/inbox.txt", messages.size() + " message(s)\n" + index);
        }
    }
}
