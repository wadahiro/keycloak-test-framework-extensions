package io.github.wadahiro.keycloak.testframework.embedded;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Base64;

import org.junit.jupiter.api.Test;
import org.keycloak.testframework.annotations.KeycloakIntegrationTest;
import org.keycloak.testframework.ui.annotations.InjectWebDriver;
import org.keycloak.testframework.ui.webdriver.ManagedWebDriver;

import io.github.wadahiro.keycloak.testframework.browser.BrowserSession;
import io.github.wadahiro.keycloak.testframework.browser.KeycloakLogin;
import io.github.wadahiro.keycloak.testframework.browser.SeleniumBrowserSession;
import io.github.wadahiro.keycloak.testframework.playwright.InjectPlaywright;
import io.github.wadahiro.keycloak.testframework.playwright.KeycloakPages;
import io.github.wadahiro.keycloak.testframework.playwright.ManagedPlaywright;

/** Which controls the login helpers pick on pages a custom theme could serve. */
@KeycloakIntegrationTest
public class LoginSelectorsIT {
    @InjectPlaywright
    ManagedPlaywright pw;

    @InjectWebDriver
    ManagedWebDriver selenium;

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
    void anUnnamedSubmitButtonOfTheSameFormIsPressed() {
        assertEquals("username=alice,password=secret,by=", submit("""
                <form>
                  <input name="username"><input name="password" type="password">
                  <button type="button">Show</button><button type="submit">Sign in</button>
                </form>
                <form><button type="submit">Another form</button></form>""", true));
        assertEquals("username=alice,password=secret,by=", submit("""
                <form><button type="submit">Another form</button></form>
                <form>
                  <input name="username"><input name="password" type="password"><button>Sign in</button>
                </form>""", true, 1));
    }

    @Test
    void aNamedButtonBeforeThePlainOneIsNotPressed() {
        assertEquals("username=alice,password=secret,by=", submit("""
                <form>
                  <input name="username"><input name="password" type="password">
                  <button name="resend">Send again</button><button formaction="other">Back</button>
                  <input type="submit" value="Sign in">
                </form>""", true));
    }

    /** The same selectors on the other engine; {@code :has()} has to work there too. */
    @Test
    void seleniumPressesTheSameButton() {
        var session = SeleniumBrowserSession.of(selenium);
        String form = "<form onsubmit=\"document.title = event.submitter.textContent; return false\">"
                + "<input name=username><input name=password type=password>"
                + "<button name=resend>Send again</button><button>Sign in</button></form>";
        session.navigate(dataUrl(form));
        KeycloakLogin.submit(session, "alice", "secret");
        assertEquals("Sign in", session.title());
    }

    @Test
    void aButtonThatTheInputEventEnablesIsPressed() {
        assertEquals("username=alice,password=secret", submit("""
                <form oninput="this.querySelector('button').disabled = !this.password.value">
                  <input name="username"><input name="password" type="password"><button disabled>Sign in</button>
                </form>"""));
    }

    /**
     * Playwright waits for a disabled button and so never leaves the field; a test drives such a page itself.
     * Selenium's click on the still disabled button takes the focus off the field, which enables it. Waiting for the
     * button before the click would break this.
     */
    @Test
    void seleniumStillClicksAButtonThatItsClickEnables() {
        var session = SeleniumBrowserSession.of(selenium);
        for (String event : new String[] {"blur", "change"}) {
            session.navigate(dataUrl("""
                    <form onsubmit="document.title = 'sent'; return false">
                      <input name=username><input type=password name=password><button name=login disabled>Sign in</button>
                    </form>
                    <script>
                      const form = document.forms[0];
                      form.password.addEventListener('EVENT', () => form.querySelector('button').disabled = false);
                    </script>""".replace("EVENT", event)));
            KeycloakLogin.submit(session, "alice", "secret");
            assertEquals("sent", session.title(), event);
        }
    }

    private static String dataUrl(String html) {
        return "data:text/html;base64," + Base64.getEncoder().encodeToString(html.getBytes());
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

    private String submit(String form, boolean withButton) {
        return submit(form, withButton, 0);
    }

    /** Serves the form, signs in with the helper and returns what would have been sent, in the title. */
    private String submit(String form, boolean withButton, int loginForm) {
        var page = pw.page();
        page.setContent(form);
        page.evaluate("([withButton, loginForm]) => document.forms[loginForm].addEventListener('submit', event => {"
                + " event.preventDefault();"
                + " const sent = [...new FormData(event.target)].map(([k, v]) => k + '=' + v);"
                + " if (withButton) sent.push('by=' + event.submitter.name);"
                + " document.title = sent.join(','); })", java.util.List.of(withButton, loginForm));
        KeycloakPages.login(page, "alice", "secret");
        return page.title();
    }
}
