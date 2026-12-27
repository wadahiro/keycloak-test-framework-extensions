package io.github.wadahiro.keycloak.testframework.browser;

import java.time.Duration;
import java.util.function.Predicate;

import org.keycloak.testframework.ui.webdriver.ManagedWebDriver;
import org.openqa.selenium.By;
import org.openqa.selenium.OutputType;
import org.openqa.selenium.TakesScreenshot;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebDriverException;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

/** A {@link BrowserSession} over the Framework's Selenium driver. */
public final class SeleniumBrowserSession implements BrowserSession {
    private static final Duration POLL = Duration.ofMillis(25);

    private final ManagedWebDriver managed;

    private SeleniumBrowserSession(ManagedWebDriver managed) {
        this.managed = managed;
    }

    public static SeleniumBrowserSession of(ManagedWebDriver driver) {
        return new SeleniumBrowserSession(driver);
    }

    @Override
    public void navigate(String url) {
        managed.open(url);
    }

    @Override
    public String currentUrl() {
        return managed.driver().getCurrentUrl();
    }

    @Override
    public void waitForUrl(Predicate<String> condition, Duration timeout) {
        WebDriver driver = managed.driver();
        try {
            new WebDriverWait(driver, timeout, POLL).until(d -> condition.test(d.getCurrentUrl()));
        } catch (TimeoutException e) {
            throw new AssertionError("The browser URL did not meet the condition within " + timeout + ". Last URL: " + driver.getCurrentUrl(), e);
        }
    }

    @Override
    public void fill(String cssSelector, String value) {
        try {
            WebElement element = visible(cssSelector);
            element.clear();
            element.sendKeys(value);
        } catch (WebDriverException e) {
            throw new AssertionError("Could not fill '" + cssSelector + "' on " + currentUrl(), e);
        }
    }

    @Override
    public String value(String cssSelector) {
        return visible(cssSelector).getAttribute("value");
    }

    @Override
    public void click(String cssSelector) {
        try {
            visible(cssSelector).click();
        } catch (WebDriverException e) {
            throw new AssertionError("Could not click '" + cssSelector + "' on " + currentUrl(), e);
        }
    }

    private WebElement visible(String cssSelector) {
        return new WebDriverWait(managed.driver(), DEFAULT_TIMEOUT, POLL)
                .until(ExpectedConditions.visibilityOfElementLocated(By.cssSelector(cssSelector)));
    }

    @Override
    public String title() {
        return managed.driver().getTitle();
    }

    @Override
    public String text(String cssSelector) {
        return visible(cssSelector).getText();
    }

    @Override
    public String visibleText() {
        return managed.driver().findElement(By.tagName("body")).getText();
    }

    @Override
    public boolean isVisible(String cssSelector) {
        var elements = managed.driver().findElements(By.cssSelector(cssSelector));
        return !elements.isEmpty() && elements.get(0).isDisplayed();
    }

    @Override
    public void waitForVisible(String cssSelector, Duration timeout) {
        try {
            new WebDriverWait(managed.driver(), timeout, POLL)
                    .until(ExpectedConditions.visibilityOfElementLocated(By.cssSelector(cssSelector)));
        } catch (TimeoutException e) {
            throw new AssertionError("'" + cssSelector + "' was not visible within " + timeout + " on " + currentUrl(), e);
        }
    }

    @Override
    public void clearCookies() {
        managed.driver().manage().deleteAllCookies();
    }

    @Override
    public byte[] screenshot() {
        if (managed.driver() instanceof TakesScreenshot) {
            return ((TakesScreenshot) managed.driver()).getScreenshotAs(OutputType.BYTES);
        }
        throw new UnsupportedOperationException("The " + managed.driver().getClass().getSimpleName() + " cannot take screenshots; use a rendering browser such as kc.test.browser=chrome-headless");
    }

    @Override
    public String engine() { return "selenium"; }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T unwrap(Class<T> type) {
        if (type.isInstance(managed)) return (T) managed;
        if (type.isInstance(managed.driver())) return (T) managed.driver();
        throw new IllegalStateException("A Selenium session unwraps to ManagedWebDriver or WebDriver, not " + type.getName());
    }
}
