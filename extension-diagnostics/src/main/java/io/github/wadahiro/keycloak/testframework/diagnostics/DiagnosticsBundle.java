package io.github.wadahiro.keycloak.testframework.diagnostics;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;

/** The directory one failed test's evidence goes to. Sources add files; names are plain relative paths. */
public final class DiagnosticsBundle {
    private static final ObjectMapper JSON = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);

    private final Path directory;
    private final boolean redact;
    private final Map<String, Long> files = new TreeMap<>();
    private final List<String> notes = new ArrayList<>();

    DiagnosticsBundle(Path directory, boolean redact) {
        this.directory = directory;
        this.redact = redact;
    }

    /** Writes a text file, masking secrets unless that is switched off. */
    public void text(String name, String content) {
        write(name, (redact ? Redactor.redact(content) : content).getBytes(StandardCharsets.UTF_8));
    }

    /** Writes a value as pretty JSON; fields that hold secrets are dropped when masking is on. */
    public void json(String name, Object value) {
        try {
            JsonNode tree = JSON.valueToTree(value);
            if (redact) mask(tree);
            // The values are masked in the tree, so the text is not masked again: that would turn numbers into ***.
            write(name, JSON.writeValueAsString(tree).getBytes(StandardCharsets.UTF_8));
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    /** Records something a reader of the summary should know, such as a source that could not run. */
    public void note(String message) {
        notes.add(message);
    }

    public Path directory() { return directory; }

    Map<String, Long> files() { return files; }
    List<String> notes() { return notes; }

    private void write(String name, byte[] bytes) {
        Path target = directory.resolve(name).normalize();
        if (!target.startsWith(directory.normalize())) throw new IllegalArgumentException("Not a path inside the bundle: " + name);
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, bytes);
            files.put(directory.relativize(target).toString().replace('\\', '/'), (long) bytes.length);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    /** Masks text values: a field that holds a secret is replaced; any other string is scrubbed for tokens. Numbers and booleans stay. */
    private static void mask(JsonNode node) {
        if (node.isObject()) {
            ObjectNode object = (ObjectNode) node;
            for (Iterator<String> names = object.fieldNames(); names.hasNext();) {
                String name = names.next();
                JsonNode child = object.get(name);
                if (Redactor.secretKey(name) && (child.isTextual() || name.toLowerCase().contains("credential"))) {
                    object.put(name, Redactor.mask());
                } else if (child.isTextual()) {
                    object.put(name, Redactor.redact(child.asText()));
                } else {
                    mask(child);
                }
            }
        } else if (node.isArray()) {
            ArrayNode array = (ArrayNode) node;
            for (int i = 0; i < array.size(); i++) {
                JsonNode child = array.get(i);
                if (child.isTextual()) array.set(i, TextNode.valueOf(Redactor.redact(child.asText())));
                else mask(child);
            }
        }
    }
}
