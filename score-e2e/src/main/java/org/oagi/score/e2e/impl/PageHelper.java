package org.oagi.score.e2e.impl;

import org.apache.commons.io.FileUtils;
import org.apache.commons.lang3.StringUtils;
import org.oagi.score.e2e.impl.page.MultiActionSnackBarImpl;
import org.oagi.score.e2e.page.MultiActionSnackBar;
import org.openqa.selenium.*;
import org.openqa.selenium.interactions.Actions;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.FluentWait;
import org.openqa.selenium.support.ui.Wait;

import java.io.File;
import java.io.IOException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import static java.time.Duration.ofMillis;
import static org.apache.commons.lang3.StringUtils.isEmpty;
import static org.apache.commons.lang3.StringUtils.trim;

public abstract class PageHelper {

    private static final int DEFAULT_RETRY_COUNT = 2;
    private static final long DEFAULT_SLEEP_TIMEOUT = 500;
    private static final Duration DEFAULT_WAIT_DURATION = ofMillis(DEFAULT_SLEEP_TIMEOUT);

    private PageHelper() {
    }

    public static void retry(Runnable runnable) {
        retry(runnable, DEFAULT_RETRY_COUNT);
    }

    public static void retry(Runnable runnable, int retry) {
        retry(() -> {
            runnable.run();
            return null;
        }, null, retry);
    }

    public static <T> T retry(Supplier<T> supplier) {
        return retry(supplier, null, DEFAULT_RETRY_COUNT);
    }

    public static <T> T retry(Supplier<T> supplier, T failureValue) {
        return retry(supplier, failureValue, DEFAULT_RETRY_COUNT);
    }

    public static <T> T retry(Supplier<T> supplier, T failureValue, int retry) {
        WebDriverException ex = null;
        while (retry > 0) {
            try {
                return supplier.get();
            } catch (WebDriverException e) {
                ex = e;
                retry--;
                waitFor(DEFAULT_WAIT_DURATION);
            }
        }
        if (failureValue != null) {
            return failureValue;
        }
        throw ex;
    }

    public static WebElement findElement(WebDriver driver, By locator) {
        return driver.findElement(locator);
    }

    public static Wait<WebDriver> defaultWait(WebDriver driver) {
        // 12s (was 5s): the unoptimized `ng serve` dev server renders/serves noticeably slower than a
        // production build, so 5s FluentWaits flake on multi-step async flows (e.g. a create that runs a
        // check-uniqueness GET then a create POST before its snackbar, or a dialog button that only
        // becomes clickable once the dialog finishes rendering). A longer ceiling is env-robust and does
        // not slow the happy path (found elements return immediately).
        return wait(driver, Duration.ofSeconds(12L), ofMillis(100L));
    }

    public static Wait<WebDriver> shortWait(WebDriver driver) {
        return wait(driver, Duration.ofSeconds(1L), ofMillis(100L));
    }

    public static Wait<WebDriver> longWait(WebDriver driver) {
        return wait(driver, Duration.ofSeconds(10L), ofMillis(100L));
    }

    public static Wait<WebDriver> wait(WebDriver driver, Duration timeout, Duration interval) {
        return new FluentWait<>(driver).withTimeout(timeout).pollingEvery(interval);
    }

    public static WebElement visibilityOfElementLocated(WebDriver driver, By locator) {
        return visibilityOfElementLocated(defaultWait(driver), locator);
    }

    public static WebElement visibilityOfElementLocated(Wait<WebDriver> wait, By locator) {
        return wait.until(ExpectedConditions.visibilityOfElementLocated(locator));
    }

    public static WebElement presenceOfElementLocated(WebDriver driver, By locator) {
        return presenceOfElementLocated(defaultWait(driver), locator);
    }

    public static WebElement presenceOfElementLocated(Wait<WebDriver> wait, By locator) {
        return wait.until(ExpectedConditions.presenceOfElementLocated(locator));
    }

    public static List<WebElement> visibilityOfAllElementsLocatedBy(WebDriver driver, By locator) {
        return visibilityOfAllElementsLocatedBy(defaultWait(driver), locator);
    }

    public static List<WebElement> visibilityOfAllElementsLocatedBy(Wait<WebDriver> wait, By locator) {
        return wait.until(ExpectedConditions.visibilityOfAllElementsLocatedBy(locator));
    }

    public static WebElement elementToBeClickable(WebDriver driver, By locator) {
        return elementToBeClickable(defaultWait(driver), locator);
    }

    public static WebElement elementToBeClickable(Wait<WebDriver> wait, By locator) {
        return wait.until(ExpectedConditions.elementToBeClickable(locator));
    }

    public static boolean invisibilityOfElementLocated(WebDriver driver, By locator) {
        return invisibilityOfElementLocated(defaultWait(driver), locator);
    }

    public static boolean invisibilityOfElementLocated(Wait<WebDriver> wait, By locator) {
        return wait.until(ExpectedConditions.invisibilityOfElementLocated(locator));
    }

    public static void invisibilityOfLoadingContainerElement(WebDriver driver) {
        invisibilityOfLoadingContainerElement(wait(driver, Duration.ofSeconds(10L), ofMillis(100L)));
    }

    public static void invisibilityOfLoadingContainerElement(Wait<WebDriver> wait) {
        // add try-catch statement in case the loading icon won't be caught by the xpath in the given time
        try {
            invisibilityOfElementLocated(wait, By.xpath("//*[contains(@class, 'loading-container')]"));
        } catch (WebDriverException ex) {
        }
    }

    public static String getText(WebElement element) {
        if (element == null) {
            return null;
        }
        String s;
        switch (element.getTagName()) {
            case "input":
            case "textarea":
                s = trim(element.getAttribute("value"));
                break;
            case "score-mat-select": {
                // Exclude the clear button's mat-icon ligature ("cancel") from the selected value text.
                java.util.List<WebElement> labels = element.findElements(By.cssSelector(".score-select-label"));
                s = trim(labels.isEmpty() ? element.getText() : labels.get(0).getText());
                if (isEmpty(s)) {
                    s = trim(element.getText());
                }
                break;
            }
            default:
                s = trim(element.getText());
                if (isEmpty(s)) {
                    s = trim(element.getAttribute("value"));
                    if (isEmpty(s)) {
                        s = trim(element.getAttribute("innerText"));
                    }
                }
        }
        return (s.length() > 0) ? s : null;
    }

    public static WebElement clear(WebElement element) {
        if (element != null) {
            // A tree search box is disabled while it searches.
            new FluentWait<>(element)
                    .withTimeout(Duration.ofSeconds(60L))
                    .pollingEvery(Duration.ofMillis(100L))
                    .until(WebElement::isEnabled);
            element.clear();
            // ng-reflect-model attribute in some elements couldn't reflect this clear text.
            element.sendKeys(" ");
            element.sendKeys(Keys.BACK_SPACE);
            element.clear();
        }
        return element;
    }

    public static WebElement sendKeys(WebElement element, LocalDateTime localDateTime) {
        return sendKeys(element, localDateTime.format(DateTimeFormatter.ofPattern("MM/dd/yyyy")));
    }

    public static WebElement sendKeys(WebElement element, CharSequence... keysToSend) {
        if (element != null) {
            if (!StringUtils.isEmpty(getText(element))) {
                clear(element);
            }
            for (CharSequence cs : keysToSend) {
                if (cs == null) {
                    return element;
                }
            }
            element.sendKeys(keysToSend);
        }
        return element;
    }

    public static WebElement click(WebElement element) {
        // Derive the owning driver from the element so scrollIntoView, the JS-click fallback,
        // and snackbar/backdrop waits stay enabled for 1-arg callers (instead of passing null).
        WebDriver driver = (element instanceof WrapsDriver) ? ((WrapsDriver) element).getWrappedDriver() : null;
        return click(driver, element);
    }

    public static WebElement click(WebDriver driver, WebElement element) {
        if (element != null) {
            waitForSnackBarToDisappear(driver);
            String tagName = element.getTagName();
            try {
                if (driver != null) {
                    ((JavascriptExecutor) driver).executeScript(
                            "arguments[0].scrollIntoView({block: 'center', inline: 'nearest'});", element);
                }
                element.click();
            } catch (ElementClickInterceptedException e) {
                if ("mat-select".equals(tagName) || "score-mat-select".equals(tagName)) {
                    WebElement arrowWrapper = element.findElement(By.cssSelector("div > div.mat-mdc-select-arrow-wrapper"));
                    click(driver, arrowWrapper);
                } else {
                    if (driver != null) {
                        waitForSnackBarToDisappear(driver);
                        JavascriptExecutor executor = (JavascriptExecutor) driver;
                        try {
                            element.click();
                        } catch (ElementClickInterceptedException ignored) {
                            // A click on the host of a checkbox does not toggle it: the native input inside it does.
                            WebElement target = "mat-checkbox".equals(tagName)
                                    ? element.findElement(By.cssSelector("input[type='checkbox']"))
                                    : element;
                            executor.executeScript("arguments[0].click();", target);
                        }
                    } else {
                        throw e;
                    }
                }
            }
            waitFor(DEFAULT_WAIT_DURATION);
        }
        return element;
    }

    /**
     * Opens a Material select and waits for its panel to be usable. The panel is rendered as a
     * child of the select by newer Angular Material versions, or is linked through
     * {@code aria-controls}. An expanded select without a visible owned panel is reopened on retry.
     */
    public static WebElement openMatSelect(WebDriver driver, By selectLocator) {
        WebElement select = elementToBeClickable(driver, selectLocator);
        boolean expanded = "true".equals(select.getAttribute("aria-expanded"));
        boolean panelVisible = isMatSelectPanelVisible(driver, select);
        if (expanded && !panelVisible) {
            escape(driver);
            defaultWait(driver).until(ExpectedConditions.attributeToBe(selectLocator, "aria-expanded", "false"));
            select = elementToBeClickable(driver, selectLocator);
            expanded = false;
        }
        if (!expanded) {
            try {
                click(driver, select.findElement(By.cssSelector(".mat-mdc-select-trigger")));
            } catch (NoSuchElementException e) {
                click(driver, select);
            }
        }
        defaultWait(driver).until(ExpectedConditions.attributeToBe(selectLocator, "aria-expanded", "true"));
        return select;
    }

    /**
     * Returns the search field owned by the supplied Material select. Newer Material versions
     * render it under the select or its controlled panel.
     */
    public static WebElement matSelectSearchField(WebDriver driver, WebElement select) {
        return matSelectSearchField(defaultWait(driver), driver, select);
    }

    public static WebElement matSelectSearchField(Wait<WebDriver> wait, WebDriver driver, WebElement select) {
        return wait.until(d -> {
            WebElement localSearch = findVisibleElement(
                    select.findElements(By.cssSelector("input[aria-label='dropdown search']")));
            if (localSearch != null) {
                return localSearch;
            }
            WebElement controlledSearch = findVisibleElement(findElementsInControlledPanel(d, select,
                    By.cssSelector("input[aria-label='dropdown search']")));
            if (controlledSearch != null) {
                return controlledSearch;
            }
            return null;
        });
    }

    /** Returns an option with the exact visible text from the supplied Material select's panel. */
    public static WebElement matSelectOption(WebDriver driver, WebElement select, String optionText) {
        return defaultWait(driver).until(d -> {
            WebElement localOption = findMatchingOption(select.findElements(By.cssSelector("mat-option")), optionText);
            if (localOption != null) {
                return localOption;
            }
            WebElement controlledOption = findMatchingOption(
                    findElementsInControlledPanel(d, select, By.cssSelector("mat-option")), optionText);
            if (controlledOption != null) {
                return controlledOption;
            }
            return null;
        });
    }

    /** Returns an option whose visible text contains the supplied text from the select's panel. */
    public static WebElement matSelectOptionContaining(WebDriver driver, WebElement select, String optionText) {
        return defaultWait(driver).until(d -> {
            WebElement localOption = findMatchingOption(select.findElements(By.cssSelector("mat-option")), optionText, false);
            if (localOption != null) {
                return localOption;
            }
            WebElement controlledOption = findMatchingOption(
                    findElementsInControlledPanel(d, select, By.cssSelector("mat-option")), optionText, false);
            if (controlledOption != null) {
                return controlledOption;
            }
            return null;
        });
    }

    private static boolean isMatSelectPanelVisible(WebDriver driver, WebElement select) {
        if (hasControlledPanel(select)) {
            return findControlledPanels(driver, select).stream().anyMatch(WebElement::isDisplayed);
        }
        return select.findElements(By.cssSelector(".cdk-overlay-pane")).stream().anyMatch(WebElement::isDisplayed);
    }

    private static List<WebElement> findElementsInControlledPanel(WebDriver driver, WebElement select, By locator) {
        List<WebElement> elements = new ArrayList<>();
        for (WebElement panel : findControlledPanels(driver, select)) {
            elements.addAll(panel.findElements(locator));
        }
        return elements;
    }

    private static List<WebElement> findControlledPanels(WebDriver driver, WebElement select) {
        String controls = select.getAttribute("aria-controls");
        if (controls == null || controls.isBlank()) {
            return List.of();
        }
        return driver.findElements(By.id(controls));
    }

    private static boolean hasControlledPanel(WebElement select) {
        String controls = select.getAttribute("aria-controls");
        return controls != null && !controls.isBlank();
    }

    private static WebElement findVisibleElement(List<WebElement>... candidates) {
        for (List<WebElement> elements : candidates) {
            WebElement visibleElement = findVisibleElement(elements);
            if (visibleElement != null) {
                return visibleElement;
            }
        }
        return null;
    }

    private static WebElement findVisibleElement(List<WebElement> elements) {
        for (WebElement element : elements) {
            if (element.isDisplayed()) {
                return element;
            }
        }
        return null;
    }

    private static WebElement findMatchingOption(List<WebElement> options, String optionText) {
        return findMatchingOption(options, optionText, true);
    }

    private static WebElement findMatchingOption(List<WebElement> options, String optionText, boolean exactMatch) {
        return options.stream()
                .filter(WebElement::isDisplayed)
                .filter(option -> exactMatch
                        ? normalizeVisibleText(option.getText()).equals(optionText)
                        : normalizeVisibleText(option.getText()).contains(optionText))
                .findFirst()
                .orElse(null);
    }

    private static String normalizeVisibleText(String value) {
        return value == null ? "" : value.trim().replaceAll("\\s+", " ");
    }

    public static WebElement checkElement(WebDriver driver, WebElement element) {
        if (element != null) {
            waitFor(ofMillis(500L));
            Actions action = new Actions(driver);
            action.moveToElement(element).perform();
            element.sendKeys(Keys.SPACE);
        }
        return element;
    }

    public static MultiActionSnackBar getMultiActionSnackBar(WebDriver driver) {
        return new MultiActionSnackBarImpl(driver);
    }

    /**
     * Return the text message from the snackbar.
     *
     * @param driver web driver
     * @return the text message from the snackbar
     */
    public static String getSnackBarMessage(WebDriver driver) {
        String xpathExpr = "//simple-snack-bar/div";
        WebElement snackBar = retry(() -> visibilityOfElementLocated(longWait(driver), By.xpath(xpathExpr)));
        return getText(snackBar);
    }

    /**
     * Wait, up to fifteen seconds, until what was added to an OpenAPI Document in a dialog has settled: the page saves it by itself
     * when the server says that it can be saved (a snackbar says "Added"), or it says that it cannot (a snackbar that it cannot be
     * saved as it is, or the list of what is wrong above the table).
     */
    public static void waitForAddToSettle(WebDriver driver) {
        By settled = By.xpath("//simple-snack-bar//*[contains(., \"Added\") or contains(., \"cannot be saved\")]"
                + " | //*[contains(@class, \"oas-change-violations\")]");
        for (int attempt = 0; attempt < 60; attempt++) {
            if (!driver.findElements(settled).isEmpty()) {
                // the page reads the document again after it saved: let the rows be drawn again before they are used
                try {
                    Thread.sleep(1500L);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return;
            }
            try {
                Thread.sleep(250L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    /**
     * Return the UI element of the snackbar with the given text message that contains in the snackbar.
     *
     * @param driver  web driver
     * @param message text message that the snack bar contains
     * @return the UI element of the snackbar
     */
    public static WebElement getSnackBar(WebDriver driver, String message) {
        String xpathExpr = "//mat-snack-bar-container//*[contains(text(), \"" + message + "\") or contains(., \"" + message + "\")] | " +
                "//simple-snack-bar//*[contains(text(), \"" + message + "\") or contains(., \"" + message + "\")]";
        return visibilityOfElementLocated(driver, By.xpath(xpathExpr));
    }

    public static String getDialogTitle(WebDriver driver) {
        String xpathExpr = "//mat-dialog-container//div[contains(@class, \"header\")]//span";
        WebElement snackBar = retry(() -> visibilityOfElementLocated(driver, By.xpath(xpathExpr)));
        return getText(snackBar);
    }

    public static void waitForSnackBarToDisappear(WebDriver driver) {
        if (driver == null) {
            return;
        }
        try {
            invisibilityOfElementLocated(longWait(driver),
                    By.cssSelector("simple-snack-bar, snack-bar-container, .mat-mdc-snack-bar-container"));
        } catch (WebDriverException ignore) {
        }
    }

    public static WebElement getDialogButtonByName(WebDriver driver, String buttonName) {
        String xpathExpr = "//score-confirm-dialog//button[contains(., \"" + buttonName + "\")]";
        return retry(() -> elementToBeClickable(driver, By.xpath(xpathExpr)));
    }

    /**
     * The Validation Results panel asks "Cancel or Proceed anyway" when a refactor, an append or a base ACC would
     * break something. Its buttons are not in a score-confirm-dialog.
     */
    private static final By VALIDATION_PANEL_LOCATOR = By.xpath("//score-validation-panel//div[contains(@class, \"validation-panel\")]");

    public static WebElement getValidationProceedButton(WebDriver driver) {
        return retry(() -> elementToBeClickable(driver, By.id("validation-proceed")));
    }

    public static WebElement getValidationCancelButton(WebDriver driver) {
        return retry(() -> elementToBeClickable(driver, By.id("validation-cancel")));
    }

    /** Waits for the panel to ask, and returns the messages of the problems it lists. */
    public static List<String> getValidationPanelMessages(WebDriver driver) {
        retry(() -> visibilityOfElementLocated(driver, VALIDATION_PANEL_LOCATOR));
        List<String> messages = new ArrayList<>();
        for (WebElement message : driver.findElements(By.xpath(
                "//score-validation-panel//div[contains(@class, \"violation\")]//span[contains(@class, \"message\")]"))) {
            messages.add(getText(message));
        }
        return messages;
    }

    /** The subjects (the ACCs the problems are about) the panel lists, in the order of the problems. */
    public static List<String> getValidationPanelSubjects(WebDriver driver) {
        retry(() -> visibilityOfElementLocated(driver, VALIDATION_PANEL_LOCATOR));
        List<String> subjects = new ArrayList<>();
        for (WebElement subject : driver.findElements(By.xpath(
                "//score-validation-panel//div[contains(@class, \"violation\")]//div[contains(@class, \"subject\")]"))) {
            subjects.add(getText(subject));
        }
        return subjects;
    }

    /** Whether the panel asks to proceed with a change; false once nothing is asked, within a short wait. */
    public static boolean isValidationDecisionDisplayed(WebDriver driver) {
        return !driver.findElements(By.id("validation-proceed")).isEmpty();
    }

    public static void switchToNextTab(WebDriver driver) {
        List<String> tabs = new ArrayList<>(driver.getWindowHandles());
        driver.switchTo().window(tabs.get(1));
    }

    public static void switchToMainTab(WebDriver driver) {
        List<String> tabs = new ArrayList<>(driver.getWindowHandles());
        driver.switchTo().window(tabs.get(0));
    }

    public static boolean isElementPresent(WebDriver driver, By by) {
        try {
            driver.findElement(by);
            return true;
        } catch (NoSuchElementException e) {
            return false;
        }
    }

    public static String xpathLiteral(String value) {
        if (!value.contains("\"")) {
            return "\"" + value + "\"";
        }

        String[] parts = value.split("\"", -1);
        StringBuilder builder = new StringBuilder("concat(");
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) {
                builder.append(", '\"', ");
            }
            builder.append("\"").append(parts[i]).append("\"");
        }
        builder.append(")");
        return builder.toString();
    }

    public static void waitFor(Duration duration) {
        try {
            Thread.sleep(duration.toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new WebDriverException(e);
        }
    }

    public static void escape(WebDriver driver) {
        new Actions(driver).sendKeys(Keys.ESCAPE).perform();
    }

    public static boolean isChecked(WebElement element) {
        String klass = element.getAttribute("class");
        return "true".equals(element.getAttribute("aria-checked")) ||
                "true".equals(element.getAttribute("ng-reflect-checked")) ||
                "checked".equals(element.getAttribute("ng-reflect-state")) ||
                "true".equals(element.getAttribute("aria-checked")) ||
                (!StringUtils.isEmpty(klass) && klass.contains("mat-mdc-checkbox-checked"));
    }

    public static void takeScreenshot(WebDriver driver) {
        TakesScreenshot screenshot = ((TakesScreenshot) driver);
        File screenshotFile = screenshot.getScreenshotAs(OutputType.FILE);
        try {
            FileUtils.moveFileToDirectory(screenshotFile, new File("/Users/hno2/Desktop"), false);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }
}
