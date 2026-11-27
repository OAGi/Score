package org.oagi.score.e2e.impl.page;

import org.oagi.score.e2e.impl.menu.*;
import org.oagi.score.e2e.impl.page.bie.EditBIEPageImpl;
import org.oagi.score.e2e.impl.page.bie.ViewEditBIEPageImpl;
import org.oagi.score.e2e.impl.page.core_component.ViewEditCoreComponentPageImpl;
import org.oagi.score.e2e.impl.page.message.MessageListPageImpl;
import org.oagi.score.e2e.menu.*;
import org.oagi.score.e2e.obj.AppUserObject;
import org.oagi.score.e2e.obj.TopLevelASBIEPObject;
import org.oagi.score.e2e.page.BasePage;
import org.oagi.score.e2e.page.HomePage;
import org.oagi.score.e2e.page.LoginPage;
import org.oagi.score.e2e.page.bie.EditBIEPage;
import org.oagi.score.e2e.page.bie.ViewEditBIEPage;
import org.oagi.score.e2e.page.core_component.ViewEditCoreComponentPage;
import org.oagi.score.e2e.page.message.MessageListPage;
import org.openqa.selenium.*;

import java.math.BigInteger;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static java.time.Duration.ofMillis;
import static org.oagi.score.e2e.impl.PageHelper.*;

public class HomePageImpl extends BasePageImpl implements HomePage {

    private static final By LIBRARY_SELECT_FIELD_LOCATOR =
            By.xpath("//score-title-with-library-selector//button");

    private static final By BRANCH_SELECT_FIELD_LOCATOR =
            By.xpath("//*[contains(text(), \"Branch\")]//ancestor::mat-form-field[1]//mat-select");

    private static final By USER_SELECT_FIELD_LOCATOR =
            By.xpath("//*[contains(text(), \"User\")]//ancestor::mat-form-field[1]//mat-select");

    private static final By DROPDOWN_SEARCH_FIELD_LOCATOR =
            By.xpath("//input[@aria-label=\"dropdown search\"]");

    private static final By BROWSE_STANDARD_MENU_LOCATOR =
            By.xpath("//mat-toolbar-row//button[contains(., \"Browse Standard\")]");

    private static final By ADMIN_MENU_LOCATOR =
            By.xpath("//mat-toolbar-row//button[contains(., \"Admin\")]");

    private static final By CONTEXT_MENU_LOCATOR =
            By.xpath("//mat-toolbar-row//button[contains(., \"Context\")]");

    private static final By CORE_COMPONENT_MENU_LOCATOR =
            By.xpath("//mat-toolbar-row//button[contains(., \"Core Component\")]");

    private static final By MODULE_MENU_LOCATOR =
            By.xpath("//mat-toolbar-row//button[contains(., \"Module\")]");

    private static final By LIBRARY_MENU_LOCATOR =
            By.xpath("//mat-toolbar-row//button[contains(., \"Library\")]");

    private static final By NOTIFICATION_ICON_LOCATOR =
            By.xpath("//mat-toolbar-row//mat-icon[contains(@class, \"notIcon\")]");

    private final AppUserObject user;

    public HomePageImpl(BasePageImpl parent, AppUserObject user) {
        super(parent);
        this.user = user;
    }

    public String getLoginID() {
        return this.user.getLoginId();
    }

    @Override
    protected String getPageUrl() {
        return getConfig().getBaseUrl().resolve("/logout").toString();
    }

    @Override
    public void openPage() {
        List<String> windowHandles = new ArrayList<>(getDriver().getWindowHandles());
        if (windowHandles.size() > 1) {
            getDriver().switchTo().window(windowHandles.get(1)).close();
            getDriver().switchTo().window(windowHandles.get(0));
        }

        String loginUrl = getConfig().getBaseUrl().toString();
        getDriver().get(loginUrl);
        assert getConnectCenterLogo().isDisplayed();
    }

    @Override
    public WebElement getTitle() {
        return getConnectCenterLogo();
    }

    @Override
    public WebElement getConnectCenterLogo() {
        return visibilityOfElementLocated(defaultWait(getDriver()), By.id("logo"));
    }

    @Override
    public BIEMenu getBIEMenu() {
        return new BIEMenuImpl(this);
    }

    @Override
    public ContextMenu getContextMenu() {
        return new ContextMenuImpl(this);
    }

    @Override
    public CoreComponentMenu getCoreComponentMenu() {
        return new CoreComponentMenuImpl(this);
    }

    @Override
    public ModuleMenu getModuleMenu() {
        return new ModuleMenuImpl(this, user);
    }

    @Override
    public LibraryMenu getLibraryMenu() {
        return new LibraryMenuImpl(this);
    }

    @Override
    public AdminMenu getAdminMenu() {
        return new AdminMenuImpl(this);
    }

    @Override
    public HelpMenu getHelpMenu() {
        return new HelpMenuImpl(this);
    }

    @Override
    public LoginIDMenu getLoginIDMenu() {
        return new LoginIDMenuImpl(this);
    }

    @Override
    public WebElement getNISTOAGiLogo() {
        return visibilityOfElementLocated(defaultWait(getDriver()), By.xpath("//score-web/score-navbar/mat-toolbar/mat-toolbar-row/a[2]"));
    }

    @Override
    public WebElement getBrowseStandardMenu() {
        return elementToBeClickable(getDriver(), BROWSE_STANDARD_MENU_LOCATOR);
    }

    @Override
    public boolean hasBrowseStandardMenu() {
        return !getDriver().findElements(BROWSE_STANDARD_MENU_LOCATOR).isEmpty();
    }

    @Override
    public boolean hasAdminMenu() {
        return !getDriver().findElements(ADMIN_MENU_LOCATOR).isEmpty();
    }

    @Override
    public boolean hasContextMenu() {
        return !getDriver().findElements(CONTEXT_MENU_LOCATOR).isEmpty();
    }

    @Override
    public boolean hasCoreComponentMenu() {
        return !getDriver().findElements(CORE_COMPONENT_MENU_LOCATOR).isEmpty();
    }

    @Override
    public boolean hasModuleMenu() {
        return !getDriver().findElements(MODULE_MENU_LOCATOR).isEmpty();
    }

    @Override
    public boolean hasLibraryMenu() {
        return !getDriver().findElements(LIBRARY_MENU_LOCATOR).isEmpty();
    }

    @Override
    public ViewEditCoreComponentPage openBrowseStandardMenu() {
        retry(() -> click(getBrowseStandardMenu()));
        invisibilityOfLoadingContainerElement(getDriver());
        ViewEditCoreComponentPage viewEditCoreComponentPage = new ViewEditCoreComponentPageImpl(this);
        assert viewEditCoreComponentPage.isOpened();
        return viewEditCoreComponentPage;
    }

    @Override
    public WebElement getNotificationIcon() {
        return elementToBeClickable(getDriver(), NOTIFICATION_ICON_LOCATOR);
    }

    @Override
    public MessageListPage openMessageListPage() {
        retry(() -> click(getDriver(), getNotificationIcon()));
        invisibilityOfLoadingContainerElement(getDriver());
        MessageListPage messageListPage = new MessageListPageImpl(this);
        assert messageListPage.isOpened();
        return messageListPage;
    }


    @Override
    public LoginPage logout() {
        String logoutUrl = getPageUrl();
        getDriver().get(logoutUrl);
        return new LoginPageImpl(this);
    }

    @Override
    public WebElement getLibrarySelectorField() {
        return elementToBeClickable(getDriver(), LIBRARY_SELECT_FIELD_LOCATOR);
    }

    @Override
    public void setLibrary(String library) {
        retry(() -> {
            click(getDriver(), getLibrarySelectorField());
            WebElement optionField = visibilityOfElementLocated(getDriver(),
                    By.xpath("//div[contains(@class, \"cdk-overlay-pane\")]//mat-radio-button" +
                            "//span[text() = \"" + library + "\"]//ancestor::mat-radio-button"));
            click(getDriver(), optionField);
            escape(getDriver());
        });
    }

    private static final String MY_WORK = "//section[contains(@class, \"my-work\")]";

    private static String overviewBox(String overview) {
        return "//score-carousel//div[contains(@class, \"box\")][div[contains(@class, \"header\")]/p[normalize-space(.) = \""
                + overview + "\"]]";
    }

    @Override
    public WebElement getMyWorkTab(String kind) {
        return visibilityOfElementLocated(defaultWait(getDriver()),
                By.xpath(MY_WORK + "//*[@role=\"tab\"][starts-with(normalize-space(.), \"" + kind + " (\")]"));
    }

    @Override
    public int getNumberOfMyWork(String kind) {
        String label = getText(getMyWorkTab(kind));
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("\\((\\d+)\\+?\\)").matcher(label);
        if (!matcher.find()) {
            throw new IllegalStateException("The tab of " + kind + " has no number: " + label);
        }
        return Integer.parseInt(matcher.group(1));
    }

    @Override
    public List<WebElement> getMyWorkCards(String kind) {
        click(getMyWorkTab(kind));
        return visibilityOfAllElementsLocatedBy(getDriver(), By.xpath(MY_WORK + "//mat-card[contains(@class, \"work-item\")]"));
    }

    @Override
    public WebElement getMyWorkCard(String kind, String title) {
        click(getMyWorkTab(kind));
        return visibilityOfElementLocated(getDriver(), By.xpath(MY_WORK + "//mat-card[contains(@class, \"work-item\")]"
                + "[.//a[contains(@class, \"card-name\")][normalize-space(.) = \"" + title + "\"]]"));
    }

    @Override
    public void clickMyWorkCard(String kind, String title) {
        click(getMyWorkCard(kind, title).findElement(By.cssSelector("a.card-name")));
        invisibilityOfLoadingContainerElement(getDriver());
    }

    @Override
    public void showOverview(String overview) {
        retry(() -> {
            WebElement box = visibilityOfElementLocated(defaultWait(getDriver()), By.xpath(overviewBox(overview)));
            Long index = (Long) ((JavascriptExecutor) getDriver()).executeScript(
                    "return Array.from(arguments[0].parentElement.children).indexOf(arguments[0]);", box);
            if (index == 0) {
                return;
            }
            // The carousel of the overview, not the ones of the cards of My work, which have dots of their own. The dots that move
            // to the other figures come with the carousel's layout.
            WebElement carousel = box.findElement(By.xpath("./ancestor::score-carousel[1]"));
            By dot = By.xpath(".//button[contains(@class, \"dot\")][@aria-label = \"Show page " + (index + 1) + "\"]");
            defaultWait(getDriver()).until(driver -> !carousel.findElements(dot).isEmpty());
            click(carousel.findElement(dot));
            defaultWait(getDriver()).until(driver -> carousel.findElement(dot).getAttribute("class").contains("active"));
        });
    }

    private WebElement stateChip(String overview, String state) {
        return visibilityOfElementLocated(defaultWait(getDriver()), By.xpath(overviewBox(overview)
                + "//mat-chip[starts-with(normalize-space(.), \"" + state + " \")]"));
    }

    @Override
    public WebElement getStateChip(String overview, String state) {
        showOverview(overview);
        return stateChip(overview, state);
    }

    @Override
    public int getNumberOfStateChip(String overview, String state) {
        showOverview(overview);
        List<WebElement> chips = getDriver().findElements(By.xpath(overviewBox(overview)
                + "//mat-chip[starts-with(normalize-space(.), \"" + state + " \")]"));
        if (chips.isEmpty()) {
            return 0;
        }
        String text = chips.get(0).getText().trim();
        return Integer.parseInt(text.substring(text.lastIndexOf(' ') + 1));
    }

    @Override
    public void clickStateChip(String overview, String state) {
        clickStateChip(overview, state, null);
    }

    @Override
    public void clickStateChip(String overview, String state, String destination) {
        openDestination(() -> click(getStateChip(overview, state)), destination);
    }

    /**
     * What a number does when it is clicked: it opens its list at once, or, when it has several lists, asks which one in a menu
     * at the place of the click. Waits for whichever comes first, chooses from the menu, and waits for the list to be opened.
     * A number whose lists are not known yet (the page is still counting) does nothing, so it is clicked again.
     */
    private void openDestination(Runnable click, String destination) {
        String before = getDriver().getCurrentUrl();
        By item = By.xpath("//div[contains(@class, \"mat-mdc-menu-panel\")]//*[@role = \"menuitem\"]"
                + (destination == null ? "" : "[starts-with(normalize-space(.), \"" + destination + "\")]"));
        for (int attempt = 1; ; ++attempt) {
            click.run();
            try {
                new org.openqa.selenium.support.ui.WebDriverWait(getDriver(), Duration.ofSeconds(5))
                        .until(driver -> !driver.getCurrentUrl().equals(before) || !driver.findElements(item).isEmpty());
                break;
            } catch (TimeoutException nothingHappened) {
                if (attempt == 4) {
                    throw nothingHappened;
                }
            }
        }
        if (getDriver().getCurrentUrl().equals(before)) {
            click(visibilityOfElementLocated(getDriver(), item));
            defaultWait(getDriver()).until(driver -> !driver.getCurrentUrl().equals(before));
        }
        invisibilityOfLoadingContainerElement(getDriver());
    }

    @Override
    public ViewEditCoreComponentPage getViewEditCoreComponentPage() {
        ViewEditCoreComponentPage viewEditCoreComponentPage = new ViewEditCoreComponentPageImpl(this);
        assert viewEditCoreComponentPage.isOpened();
        return viewEditCoreComponentPage;
    }

    @Override
    public ViewEditBIEPage getViewEditBIEPage() {
        ViewEditBIEPage viewEditBIEPage = new ViewEditBIEPageImpl(this);
        assert viewEditBIEPage.isOpened();
        return viewEditBIEPage;
    }

    @Override
    public UsersPanel openUsersPanel(String title) {
        return new UsersPanelImpl(title);
    }

    private class UsersPanelImpl implements UsersPanel {

        private final String panel;

        UsersPanelImpl(String title) {
            this.panel = "//section[contains(@class, \"dash-section\")][.//div[contains(@class, \"panel-head\")]/p[normalize-space(.) = \""
                    + title + "\"]]";
            visibilityOfElementLocated(defaultWait(getDriver()), By.xpath(panel));
        }

        @Override
        public void showTable() {
            WebElement toggle = visibilityOfElementLocated(getDriver(), By.xpath(panel + "//mat-button-toggle//button[@aria-label = \"Table\"]"));
            click(toggle);
            visibilityOfElementLocated(getDriver(), By.xpath(panel + "//table"));
        }

        @Override
        public void selectUser(String loginId) {
            retry(() -> {
                WebElement select = openMatSelect(getDriver(), By.xpath(panel + "//div[contains(@class, \"users-filter\")]//mat-select"));
                sendKeys(matSelectSearchField(getDriver(), select), loginId);
                click(matSelectOption(getDriver(), select, loginId));
                escape(getDriver());
            });
        }

        private By row(String loginId) {
            return By.xpath(panel + "//table//tr[td[contains(@class, \"mat-column-username\")][normalize-space(.) = \"" + loginId + "\"]]");
        }

        @Override
        public boolean hasUser(String loginId) {
            return !getDriver().findElements(row(loginId)).isEmpty();
        }

        @Override
        public int getNumber(String loginId, String column) {
            WebElement cell = visibilityOfElementLocated(getDriver(), row(loginId)).findElement(By.className("mat-column-" + column));
            return Integer.parseInt(cell.getText().trim());
        }

        @Override
        public void clickNumber(String loginId, String column) {
            clickNumber(loginId, column, null);
        }

        @Override
        public void clickNumber(String loginId, String column, String destination) {
            WebElement cell = visibilityOfElementLocated(getDriver(), row(loginId)).findElement(By.className("mat-column-" + column));
            openDestination(() -> click(cell.findElement(By.tagName("a"))), destination);
        }
    }

}
