package org.oagi.score.e2e.page;

import org.oagi.score.e2e.menu.*;
import org.oagi.score.e2e.page.bie.EditBIEPage;
import org.oagi.score.e2e.page.bie.ViewEditBIEPage;
import org.oagi.score.e2e.page.core_component.ViewEditCoreComponentPage;
import org.oagi.score.e2e.page.message.MessageListPage;
import org.openqa.selenium.WebElement;

import java.util.List;

/**
 * An interface of home page.
 */
public interface HomePage extends Page {

    /**
     * Return the login ID of the user in the current session.
     *
     * @return the login ID of the user in the current session
     */
    String getLoginID();

    /**
     * Return the UI element of the connectCenter logo.
     *
     * @return the UI element of the connectCenter logo
     */
    WebElement getConnectCenterLogo();

    /**
     * Return the menu object of the 'BIE' menu.
     *
     * @return the menu object of the 'BIE' menu
     */
    BIEMenu getBIEMenu();

    /**
     * Return the menu object of the 'Context' menu.
     *
     * @return the menu object of the 'Context' menu
     */
    ContextMenu getContextMenu();

    /**
     * Return the menu object of the 'Core Component' menu.
     *
     * @return the menu object of the 'Core Component' menu
     */
    CoreComponentMenu getCoreComponentMenu();

    /**
     * Return the menu object of the 'Module' menu.
     *
     * @return the menu object of the 'Module' menu
     */
    ModuleMenu getModuleMenu();

    /**
     * Return the menu object of the 'Library' menu.
     *
     * @return the menu object of the 'Library' menu
     */
    LibraryMenu getLibraryMenu();

    /**
     * Return the menu object of the 'Admin' menu.
     *
     * @return the menu object of the 'Admin' menu
     */
    AdminMenu getAdminMenu();

    /**
     * Return the menu object of the 'Help' menu.
     *
     * @return the menu object of the 'Help' menu
     */
    HelpMenu getHelpMenu();

    /**
     * Return the menu object of the menu with the login ID.
     *
     * @return the menu object of the menu with the login ID
     */

    LoginIDMenu getLoginIDMenu();

    /**
     * Return the UI element of the NIST/OAGi logo.
     *
     * @return the UI element of the NIST/OAGi logo
     */
    WebElement getNISTOAGiLogo();

    /**
     * Return the UI element of the 'Browse Standard' menu.
     *
     * @return the UI element of the 'Browse Standard' menu
     */
    WebElement getBrowseStandardMenu();

    /**
     * Return {@code true} if the 'Browse Standard' menu is visible, otherwise {@code false}.
     *
     * @return {@code true} if the 'Browse Standard' menu is visible, otherwise {@code false}
     */
    boolean hasBrowseStandardMenu();

    /**
     * Return {@code true} if the 'Admin' menu is visible, otherwise {@code false}.
     *
     * @return {@code true} if the 'Admin' menu is visible, otherwise {@code false}
     */
    boolean hasAdminMenu();

    /**
     * Return {@code true} if the 'Context' menu is visible, otherwise {@code false}.
     *
     * @return {@code true} if the 'Context' menu is visible, otherwise {@code false}
     */
    boolean hasContextMenu();

    /**
     * Return {@code true} if the 'Core Component' menu is visible, otherwise {@code false}.
     *
     * @return {@code true} if the 'Core Component' menu is visible, otherwise {@code false}
     */
    boolean hasCoreComponentMenu();

    /**
     * Return {@code true} if the 'Module' menu is visible, otherwise {@code false}.
     *
     * @return {@code true} if the 'Module' menu is visible, otherwise {@code false}
     */
    boolean hasModuleMenu();

    /**
     * Return {@code true} if the 'Library' menu is visible, otherwise {@code false}.
     *
     * @return {@code true} if the 'Library' menu is visible, otherwise {@code false}
     */
    boolean hasLibraryMenu();

    /**
     * Open the 'Browse Standard' menu to enter the page.
     *
     * @return the 'Core Component' page object
     */
    ViewEditCoreComponentPage openBrowseStandardMenu();

    /**
     * Return the UI element of the notification icon.
     *
     * @return the UI element of the notification icon
     */
    WebElement getNotificationIcon();

    /**
     * Open the message list page from the notification icon.
     *
     * @return the 'Message' page object
     */
    MessageListPage openMessageListPage();

    /**
     * Log out of the current account.
     *
     * @return Login page
     */
    LoginPage logout();

    WebElement getLibrarySelectorField();

    void setLibrary(String library);

    /**
     * The tab of 'My work' that holds the cards of a kind: 'Core Components', 'BIEs' or 'User Extensions'.
     */
    WebElement getMyWorkTab(String kind);

    /**
     * How many items the tab of a kind of 'My work' says it has: the number in its label (a label that gives more than it shows,
     * such as '100+', gives the number it shows).
     */
    int getNumberOfMyWork(String kind);

    /**
     * Open the tab of a kind of 'My work' and return the cards that it shows.
     */
    List<WebElement> getMyWorkCards(String kind);

    /**
     * Open the tab of a kind of 'My work' and return the card with the title.
     */
    WebElement getMyWorkCard(String kind, String title);

    /**
     * Open the page that the title of a card of 'My work' links to.
     */
    void clickMyWorkCard(String kind, String title);

    /**
     * Move the 'Overview' to the figure with the title: 'Core Components in Progress', 'BIEs' or 'User Extensions'. The panel
     * of the users of that figure is the one that is shown below it.
     */
    void showOverview(String overview);

    /**
     * The chip of a state in the figure of the 'Overview': it has the name of the state and its number, and there is none for a
     * state that has no item.
     */
    WebElement getStateChip(String overview, String state);

    /**
     * The number that the chip of a state in the figure of the 'Overview' gives, 0 when there is no chip.
     */
    int getNumberOfStateChip(String overview, String state);

    /**
     * Click the chip of a state in the figure of the 'Overview'; the list that it opens is the one of the figure.
     */
    void clickStateChip(String overview, String state);

    /**
     * Click the chip of a state when its number opens a menu of the lists to choose from (a list for each kind of Core Component,
     * or for each release that has User Extensions): the item whose text starts with {@code destination} is chosen.
     */
    void clickStateChip(String overview, String state, String destination);

    /**
     * The View/Edit BIE page that a chip or a number of the Home page has opened.
     */
    ViewEditBIEPage getViewEditBIEPage();

    /**
     * The View/Edit Core Component page that a chip or a number of the Home page has opened.
     */
    ViewEditCoreComponentPage getViewEditCoreComponentPage();

    /**
     * Show the panel of the users of a figure of the 'Overview' (the one that {@link #showOverview(String)} moved to).
     *
     * @param title 'Core Components by users', 'BIEs by users' or 'User Extensions by users'
     */
    UsersPanel openUsersPanel(String title);

    interface UsersPanel {

        /** Show the numbers as a table, which the ranking chart is the other view of. */
        void showTable();

        /** Narrow the panel down to the user, as the 'User' filter does. */
        void selectUser(String loginId);

        /** Whether the table has a row of the user. */
        boolean hasUser(String loginId);

        /** The number that the table gives for the user in a column: a state (WIP, QA, Production, ...) or 'total'. */
        int getNumber(String loginId, String column);

        /** Click the number of the user in a column; the list that it opens is of the user and the state. */
        void clickNumber(String loginId, String column);

        /**
         * Click the number of the user in a column when it opens a menu of the lists to choose from: the item whose text starts
         * with {@code destination} is chosen.
         */
        void clickNumber(String loginId, String column, String destination);
    }

}
