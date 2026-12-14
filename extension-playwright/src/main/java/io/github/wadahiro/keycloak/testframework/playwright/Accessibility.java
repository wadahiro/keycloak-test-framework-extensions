package io.github.wadahiro.keycloak.testframework.playwright;

import java.util.List;
import java.util.stream.Collectors;

import com.deque.html.axecore.playwright.AxeBuilder;
import com.deque.html.axecore.results.Rule;
import com.microsoft.playwright.Page;

/**
 * Accessibility checks of the page that is open, with <a href="https://github.com/dequelabs/axe-core">axe-core</a>.
 * It finds what a script can find (missing labels, low contrast, invalid ARIA, duplicate ids), not everything a
 * person using a screen reader would meet.
 *
 * <p>axe is an optional dependency of this module. Add {@code com.deque.html.axe-core:playwright} to your test
 * dependencies to use this class.
 */
public final class Accessibility {
    /** WCAG 2.0 and 2.1 levels A and AA, the usual target. */
    public static final List<String> WCAG_AA = List.of("wcag2a", "wcag2aa", "wcag21a", "wcag21aa");

    private Accessibility() {}

    /** Violations of the WCAG A and AA rules on {@code page}. */
    public static List<Rule> violations(Page page) {
        return violations(page, WCAG_AA);
    }

    /** Violations of the rules that carry any of {@code tags} (for example {@code "best-practice"}). */
    public static List<Rule> violations(Page page, List<String> tags) {
        return new AxeBuilder(page).withTags(tags).analyze().getViolations();
    }

    /** Fails with a readable list of the broken rules if {@code page} violates WCAG A or AA. */
    public static void assertNoViolations(Page page) {
        assertNoViolations(page, WCAG_AA);
    }

    /**
     * Like {@link #assertNoViolations(Page)} for the given tags. To accept a known violation, filter {@link #violations}
     * yourself so that the exception stays visible in the test.
     */
    public static void assertNoViolations(Page page, List<String> tags) {
        List<Rule> found = violations(page, tags);
        if (!found.isEmpty()) throw new AssertionError(describe(page.url(), found));
    }

    static String describe(String url, List<Rule> rules) {
        return rules.size() + " accessibility violation(s) on " + url + ":\n" + rules.stream()
                .map(r -> "  - " + r.getId() + " [" + r.getImpact() + "] " + r.getHelp() + " (" + r.getNodes().size()
                        + " element(s)) " + r.getHelpUrl())
                .collect(Collectors.joining("\n"));
    }
}
