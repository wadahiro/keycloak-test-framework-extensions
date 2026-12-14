package io.github.wadahiro.keycloak.testframework.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.keycloak.representations.idm.AuthenticationExecutionInfoRepresentation;
import org.keycloak.representations.idm.UserRepresentation;

class FieldCompatibilityTest {
    private static AuthenticationExecutionInfoRepresentation execution() {
        var e = new AuthenticationExecutionInfoRepresentation();
        e.setId("e1");
        e.setRequirement("REQUIRED");
        e.setProviderId("webauthn-authenticator");
        e.setPriority(30);
        return e;
    }

    @Test
    @SuppressWarnings("unchecked")
    void dropsTheFieldForAServerThatDoesNotKnowIt() {
        Map<String, Object> sent = (Map<String, Object>) FieldCompatibility.forServer(execution(), 24);
        assertFalse(sent.containsKey("priority"));
        assertEquals("REQUIRED", sent.get("requirement"));
        assertEquals("e1", sent.get("id"));
    }

    @Test
    void keepsTheEntityForAServerThatKnowsTheField() {
        var e = execution();
        assertSame(e, FieldCompatibility.forServer(e, 25));
        assertSame(e, FieldCompatibility.forServer(e, 26));
    }

    @Test
    void leavesOtherRepresentationsAlone() {
        var user = new UserRepresentation();
        assertSame(user, FieldCompatibility.forServer(user, 15));
    }

    @Test
    @SuppressWarnings("unchecked")
    void adaptsEachItemOfACollection() {
        List<Object> sent = (List<Object>) FieldCompatibility.forServer(List.of(execution(), execution()), 19);
        assertEquals(2, sent.size());
        sent.forEach(item -> assertFalse(((Map<String, Object>) item).containsKey("priority")));
        assertTrue(FieldCompatibility.mentions(AuthenticationExecutionInfoRepresentation.class.getName()));
    }
}
