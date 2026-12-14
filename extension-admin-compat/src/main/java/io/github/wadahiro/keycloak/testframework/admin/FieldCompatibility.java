package io.github.wadahiro.keycloak.testframework.admin;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Fields that the Framework's admin client sends but that older Keycloak servers reject, because their request
 * classes do not know them and refuse unknown JSON properties.
 *
 * <p>The admin client is pinned by the Framework to a 26.x release, so a test against Keycloak 15 to 24 still sends
 * what a 26.x server accepts. Each rule names a representation, a field and the first server version that knows it.
 * Add a rule when a call fails with {@code Unrecognized field "x"}; the rest of the client stays untouched.
 */
public final class FieldCompatibility {
    private record Rule(String representation, String field, int sinceMajor) {}

    private static final List<Rule> RULES = List.of(
            // Execution priorities arrived in Keycloak 25 (authentication flows are ordered by them since then).
            new Rule("org.keycloak.representations.idm.AuthenticationExecutionInfoRepresentation", "priority", 25));

    private static final ObjectMapper MAPPER = new ObjectMapper().setSerializationInclusion(JsonInclude.Include.NON_NULL);

    private FieldCompatibility() {}

    /**
     * {@code entity} as it should be sent to a server of {@code serverMajor}: the same object if nothing needs to be
     * removed, otherwise a map of its properties without the fields that server does not know.
     */
    public static Object forServer(Object entity, int serverMajor) {
        if (entity instanceof Collection<?> items) {
            boolean changed = false;
            List<Object> converted = new ArrayList<>(items.size());
            for (Object item : items) {
                Object adapted = forServer(item, serverMajor);
                changed |= adapted != item;
                converted.add(adapted);
            }
            return changed ? converted : entity;
        }
        if (entity == null) return null;
        Set<String> unknown = unknownFields(entity.getClass().getName(), serverMajor);
        if (unknown.isEmpty()) return entity;
        Map<String, Object> properties = new LinkedHashMap<>(MAPPER.convertValue(entity, new TypeReference<Map<String, Object>>() { }));
        properties.keySet().removeAll(unknown);
        return properties;
    }

    static Set<String> unknownFields(String representation, int serverMajor) {
        return RULES.stream()
                .filter(r -> r.representation.equals(representation) && serverMajor < r.sinceMajor)
                .map(r -> r.field)
                .collect(java.util.stream.Collectors.toSet());
    }

    /** True if any rule names {@code representation}, so the filter knows when the server version is worth asking for. */
    static boolean mentions(String representation) {
        return RULES.stream().anyMatch(r -> r.representation.equals(representation));
    }
}
