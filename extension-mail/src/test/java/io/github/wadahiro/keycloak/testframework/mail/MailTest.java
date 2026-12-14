package io.github.wadahiro.keycloak.testframework.mail;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.NoSuchElementException;

import org.junit.jupiter.api.Test;

import jakarta.mail.Message;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;

class MailTest {
    private static final String TEXT_LINK = "http://localhost:8080/realms/test/login-actions/action-token?key=abc&client_id=app";

    private MimeMessage multipart() throws Exception {
        MimeMessage message = new MimeMessage(Session.getInstance(new java.util.Properties()));
        message.setFrom(new InternetAddress("auto@keycloak.org"));
        message.setRecipient(Message.RecipientType.TO, new InternetAddress("alice@example.test"));
        message.setSubject("Reset password");
        MimeBodyPart text = new MimeBodyPart();
        text.setText("Click " + TEXT_LINK + "\nthen done", "UTF-8", "plain");
        MimeBodyPart html = new MimeBodyPart();
        html.setText("<a href=\"" + TEXT_LINK.replace("&", "&amp;") + "\">reset</a>"
                + "<a href=\"https://example.test/other\">other</a>", "UTF-8", "html");
        message.setContent(new MimeMultipart("alternative", text, html));
        message.saveChanges();
        return message;
    }

    @Test
    void readsHeadersAndBothBodies() throws Exception {
        Mail mail = Mail.of(multipart());
        assertEquals("Reset password", mail.subject());
        assertEquals(List.of("auto@keycloak.org"), mail.from());
        assertEquals(List.of("alice@example.test"), mail.to());
        assertEquals(true, mail.text().contains("then done"));
        assertEquals(true, mail.html().contains("&amp;client_id"));
    }

    @Test
    void linksAreDecodedAndDeduplicated() throws Exception {
        Mail mail = Mail.of(multipart());
        assertEquals(List.of(TEXT_LINK, "https://example.test/other"), mail.links());
        assertEquals(TEXT_LINK, mail.link());
        assertEquals(TEXT_LINK, mail.link("action-token"));
    }

    @Test
    void missingLinkExplainsWhatWasFound() throws Exception {
        NoSuchElementException failure = assertThrows(NoSuchElementException.class,
                () -> Mail.of(multipart()).link("verify-email"));
        assertEquals(true, failure.getMessage().contains("Reset password"));
    }
}
