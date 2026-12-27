package io.github.wadahiro.keycloak.testframework.embedded;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.keycloak.testframework.annotations.KeycloakIntegrationTest;

import io.github.wadahiro.keycloak.testframework.playwright.InjectPlaywright;
import io.github.wadahiro.keycloak.testframework.playwright.KeycloakPages;
import io.github.wadahiro.keycloak.testframework.playwright.ManagedPlaywright;

/** Which controls the login helpers pick on pages a custom theme could serve. */
@KeycloakIntegrationTest
public class LoginSelectorsIT {
    @InjectPlaywright
    ManagedPlaywright pw;

    @Test
    void aFormNamedLoginIsNotMistakenForTheButton() {
        assertEquals("username=alice,password=secret", submit("""
                <form name="login">
                  <input name="username"><input name="password" type="password"><button name="login">Sign in</button>
                </form>"""));
    }

    @Test
    void anotherSubmitButtonIsNotPressed() {
        assertEquals("username=alice,password=secret,by=login", submit("""
                <form>
                  <input name="username"><input name="password" type="password">
                  <button name="resend">Send again</button><input type="submit" name="login" value="Sign in">
                </form>""", true));
    }

    @Test
    void theStockIdWinsOverAHiddenFieldOfTheSameName() {
        assertEquals("username=,username=alice,password=secret", submit("""
                <form>
                  <input name="username" style="display:none">
                  <input id="username" name="username"><input id="password" name="password" type="password">
                  <input id="kc-login" type="submit" value="Sign in">
                </form>"""));
    }

    @Test
    void aPageWithOtherNamesSaysHowToDriveIt() {
        pw.page().setContent("<form><input name='loginName'></form>");
        var e = assertThrows(AssertionError.class, () -> KeycloakPages.login(pw.page(), "alice", "secret"));
        assertTrue(e.getMessage().contains("flow.browser()"), e.getMessage());
    }

    private String submit(String form) {
        return submit(form, false);
    }

    /** Serves the form, signs in with the helper and returns what would have been sent, in the title. */
    private String submit(String form, boolean withButton) {
        var page = pw.page();
        page.setContent(form);
        page.evaluate("withButton => document.forms[0].addEventListener('submit', event => {"
                + " event.preventDefault();"
                + " const sent = [...new FormData(event.target)].map(([k, v]) => k + '=' + v);"
                + " if (withButton) sent.push('by=' + event.submitter.name);"
                + " document.title = sent.join(','); })", withButton);
        KeycloakPages.login(page, "alice", "secret");
        return page.title();
    }
}
