package io.github.wadahiro.keycloak.testframework.mail;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import jakarta.mail.Address;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;

/** A received mail, with the text and HTML bodies already decoded. */
public final class Mail {
    private static final Pattern URL = Pattern.compile("https?://[^\\s\"'<>]+");

    private final MimeMessage message;
    private final String subject;
    private final List<String> from;
    private final List<String> to;
    private final String text;
    private final String html;

    private Mail(MimeMessage message, String subject, List<String> from, List<String> to, String text, String html) {
        this.message = message;
        this.subject = subject;
        this.from = from;
        this.to = to;
        this.text = text;
        this.html = html;
    }

    static Mail of(MimeMessage message) {
        try {
            StringBuilder text = new StringBuilder();
            StringBuilder html = new StringBuilder();
            collect(message, text, html);
            return new Mail(message, message.getSubject(), addresses(message.getFrom()),
                    addresses(message.getRecipients(Message.RecipientType.TO)), text.toString(), html.toString());
        } catch (MessagingException | java.io.IOException e) {
            throw new IllegalStateException("Unable to read the received mail", e);
        }
    }

    private static void collect(Part part, StringBuilder text, StringBuilder html)
            throws MessagingException, java.io.IOException {
        if (part.isMimeType("multipart/*")) {
            Multipart multipart = (Multipart) part.getContent();
            for (int i = 0; i < multipart.getCount(); i++) collect(multipart.getBodyPart(i), text, html);
        } else if (part.isMimeType("text/plain")) {
            text.append(part.getContent());
        } else if (part.isMimeType("text/html")) {
            html.append(part.getContent());
        }
    }

    private static List<String> addresses(Address[] addresses) {
        List<String> result = new ArrayList<>();
        if (addresses != null) {
            for (Address address : addresses) {
                result.add(address instanceof InternetAddress internet ? internet.getAddress() : address.toString());
            }
        }
        return result;
    }

    public String subject() { return subject; }

    public List<String> from() { return from; }

    public List<String> to() { return to; }

    /** The {@code text/plain} body, or an empty string when the mail has none. */
    public String text() { return text; }

    /** The {@code text/html} body, or an empty string when the mail has none. */
    public String html() { return html; }

    /** The raw message, for headers and attachments. */
    public MimeMessage message() { return message; }

    /**
     * Every http(s) link in the mail, in order and without duplicates. The text body is searched first,
     * then the HTML body (with {@code &amp;} decoded), so a link is returned once even if both contain it.
     */
    public List<String> links() {
        LinkedHashSet<String> links = new LinkedHashSet<>();
        addLinks(links, text);
        addLinks(links, html.replace("&amp;", "&"));
        return new ArrayList<>(links);
    }

    private static void addLinks(LinkedHashSet<String> links, String body) {
        Matcher matcher = URL.matcher(body);
        while (matcher.find()) links.add(matcher.group());
    }

    /** The first link containing {@code fragment}, for example {@code "action-token"}. */
    public String link(String fragment) {
        return links().stream().filter(link -> link.contains(fragment)).findFirst()
                .orElseThrow(() -> new NoSuchElementException(
                        "No link containing '" + fragment + "' in mail '" + subject + "': " + links()));
    }

    /** The first link in the mail. */
    public String link() {
        return links().stream().findFirst()
                .orElseThrow(() -> new NoSuchElementException("No link in mail '" + subject + "'"));
    }
}
