package org.oagi.score.e2e.TS_28_HomePage;

import org.apache.commons.lang3.RandomUtils;
import org.apache.commons.math3.util.Pair;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.oagi.score.e2e.BaseTest;
import org.oagi.score.e2e.api.CoreComponentAPI;
import org.oagi.score.e2e.menu.BIEMenu;
import org.oagi.score.e2e.obj.*;
import org.oagi.score.e2e.page.HomePage;
import org.oagi.score.e2e.page.bie.EditBIEPage;
import org.oagi.score.e2e.page.bie.ViewEditBIEPage;
import org.oagi.score.e2e.page.core_component.ACCExtensionViewEditPage;
import org.oagi.score.e2e.page.core_component.ViewEditCoreComponentPage;
import org.openqa.selenium.WebElement;

import java.util.*;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.oagi.score.e2e.impl.PageHelper.*;

@Execution(ExecutionMode.CONCURRENT)
public class TC_28_3_UserExtensionsTabForEndUsers extends BaseTest {

    private List<AppUserObject> randomAccounts = new ArrayList<>();

    private static int extractNumberFromText(String text) {
        return Integer.valueOf(text.replaceAll("\\D", ""));
    }

    @BeforeEach
    public void init() {
        super.init();
    }

    private void thisAccountWillBeDeletedAfterTests(AppUserObject appUser) {
        this.randomAccounts.add(appUser);
    }

    private static final String UES = "User Extensions";
    private static final String UES_BY_USERS = "User Extensions by users";
    private static final String RELEASE = "10.8.4";

    private AppUserObject newEndUser() {
        AppUserObject endUser = getAPIFactory().getAppUserAPI().createRandomEndUserAccount(false);
        thisAccountWillBeDeletedAfterTests(endUser);
        return endUser;
    }

    private UserTopLevelASBIEPContainer newContainer(AppUserObject endUser) {
        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        ReleaseObject release = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, RELEASE);
        NamespaceObject endUserNamespace = getAPIFactory().getNamespaceAPI().createRandomEndUserNamespace(endUser, library);
        return new UserTopLevelASBIEPContainer(endUser, release, endUserNamespace);
    }

    private void assertListedByStateAndOwner(ViewEditCoreComponentPage page, String state, List<Pair<String, String>> expected) {
        // The list that a number of the Home page opens is of the User Extensions (ACCs): the Dev View lists them, the Browser View,
        // which a new user starts with, lists the properties (ASCCPs and BCCPs) only.
        page.toggleToDevView();
        page.hitSearchButton();
        page.setItemsPerPage(50);
        for (String other : List.of("WIP", "QA", "Production")) {
            if (!other.equals(state)) {
                assertEquals(0, page.getNumberOfOnlyCCsPerStateAreListed(other));
            }
        }
        // The rows come after the search and after the page size: the list is read until it has the number.
        retry(() -> assertTrue(expected.size() <= page.getNumberOfOnlyCCsPerStateAreListed(state)));
        for (Pair<String, String> extension : expected) {
            WebElement tr = page.getTableRecordByValue(extension.getKey());
            assertTrue(getText(page.getColumnByName(tr, "owner")).startsWith(extension.getValue()));
        }
    }

    @Test
    @DisplayName("TC_28_3_1")
    public void end_user_can_see_number_of_all_extensions_per_state_in_the_user_extensions_figure_of_the_overview() {
        AppUserObject endUser1 = newEndUser();
        AppUserObject endUser2 = newEndUser();
        UserTopLevelASBIEPContainer container1 = newContainer(endUser1);
        UserTopLevelASBIEPContainer container2 = newContainer(endUser2);

        HomePage homePage = loginPage().signIn(endUser1.getLoginId(), endUser1.getPassword());

        assertTrue(container1.numberOfWIPUEGs + container2.numberOfWIPUEGs <= homePage.getNumberOfStateChip(UES, "WIP"));
        assertTrue(container1.numberOfQAUEGs + container2.numberOfQAUEGs <= homePage.getNumberOfStateChip(UES, "QA"));
        assertTrue(container1.numberOfProductionUEGs + container2.numberOfProductionUEGs
                <= homePage.getNumberOfStateChip(UES, "Production"));
    }

    @Test
    @DisplayName("TC_28_3_2")
    public void end_user_can_click_state_to_view_extensions_of_that_state_in_the_user_extensions_figure_of_the_overview() {
        AppUserObject endUser = newEndUser();
        UserTopLevelASBIEPContainer container = newContainer(endUser);

        HomePage homePage = loginPage().signIn(endUser.getLoginId(), endUser.getPassword());

        // A number of the User Extensions asks which release's list to open.
        homePage.clickStateChip(UES, "WIP", RELEASE);
        assertListedByStateAndOwner(homePage.getViewEditCoreComponentPage(), "WIP", container.ccWIPList);

        homePage.openPage();
        homePage.clickStateChip(UES, "QA", RELEASE);
        assertListedByStateAndOwner(homePage.getViewEditCoreComponentPage(), "QA", container.ccQAList);

        homePage.openPage();
        homePage.clickStateChip(UES, "Production", RELEASE);
        assertListedByStateAndOwner(homePage.getViewEditCoreComponentPage(), "Production", container.ccProductionList);
    }

    @Test
    @DisplayName("TC_28_3_3")
    public void end_user_can_see_number_of_extensions_per_user_and_per_state_in_the_user_extensions_by_users_table() {
        List<AppUserObject> endUsers = List.of(newEndUser(), newEndUser(), newEndUser());
        Map<String, UserTopLevelASBIEPContainer> containers = new LinkedHashMap<>();
        for (AppUserObject endUser : endUsers) {
            containers.put(endUser.getLoginId(), newContainer(endUser));
        }

        HomePage homePage = loginPage().signIn(endUsers.get(0).getLoginId(), endUsers.get(0).getPassword());
        homePage.showOverview(UES);
        HomePage.UsersPanel usersPanel = homePage.openUsersPanel(UES_BY_USERS);
        usersPanel.showTable();

        for (AppUserObject endUser : endUsers) {
            UserTopLevelASBIEPContainer container = containers.get(endUser.getLoginId());
            // The table is paged: the user is chosen to have the row.
            usersPanel.selectUser(endUser.getLoginId());
            assertTrue(container.numberOfWIPUEGs <= usersPanel.getNumber(endUser.getLoginId(), "WIP"));
            assertTrue(container.numberOfQAUEGs <= usersPanel.getNumber(endUser.getLoginId(), "QA"));
            assertTrue(container.numberOfProductionUEGs <= usersPanel.getNumber(endUser.getLoginId(), "Production"));
            assertTrue(container.numberOfWIPUEGs + container.numberOfQAUEGs + container.numberOfProductionUEGs
                    <= usersPanel.getNumber(endUser.getLoginId(), "total"));
            usersPanel.selectUser(endUser.getLoginId()); // choose it again to clear it
        }
    }

    @Test
    @DisplayName("TC_28_3_4")
    public void end_user_can_select_user_to_narrow_down_the_user_extensions_by_users_table_to_the_user() {
        List<AppUserObject> endUsers = List.of(newEndUser(), newEndUser());
        for (AppUserObject endUser : endUsers) {
            newContainer(endUser);
        }

        HomePage homePage = loginPage().signIn(endUsers.get(0).getLoginId(), endUsers.get(0).getPassword());
        homePage.showOverview(UES);
        HomePage.UsersPanel usersPanel = homePage.openUsersPanel(UES_BY_USERS);
        usersPanel.showTable();

        usersPanel.selectUser(endUsers.get(1).getLoginId());
        assertTrue(usersPanel.hasUser(endUsers.get(1).getLoginId()));
        assertFalse(usersPanel.hasUser(endUsers.get(0).getLoginId()));
    }

    @Test
    @DisplayName("TC_28_3_5")
    public void end_user_can_click_table_cell_to_view_relevant_user_extensions_of_the_user_and_the_state() {
        AppUserObject endUser = newEndUser();
        UserTopLevelASBIEPContainer container = newContainer(endUser);

        HomePage homePage = loginPage().signIn(endUser.getLoginId(), endUser.getPassword());

        Map<String, List<Pair<String, String>>> expected = new LinkedHashMap<>();
        expected.put("WIP", container.ccWIPList);
        expected.put("QA", container.ccQAList);
        expected.put("Production", container.ccProductionList);
        for (Map.Entry<String, List<Pair<String, String>>> entry : expected.entrySet()) {
            homePage.showOverview(UES);
            HomePage.UsersPanel usersPanel = homePage.openUsersPanel(UES_BY_USERS);
            usersPanel.showTable();
            usersPanel.selectUser(endUser.getLoginId());
            usersPanel.clickNumber(endUser.getLoginId(), entry.getKey(), RELEASE);

            assertListedByStateAndOwner(homePage.getViewEditCoreComponentPage(), entry.getKey(), entry.getValue());

            homePage.openPage();
        }
    }

    @Test
    @DisplayName("TC_28_3_6")
    public void end_user_can_see_and_open_the_user_extensions_that_he_owns_in_the_user_extensions_of_my_work() {
        AppUserObject endUser = newEndUser();
        UserTopLevelASBIEPContainer container = newContainer(endUser);

        HomePage homePage = loginPage().signIn(endUser.getLoginId(), endUser.getPassword());

        int created = container.numberOfWIPUEGs + container.numberOfQAUEGs + container.numberOfProductionUEGs;
        assertEquals(created, homePage.getNumberOfMyWork(UES));
        assertEquals(created, homePage.getMyWorkCards(UES).size());

        List<Pair<String, String>> all = new ArrayList<>();
        all.addAll(container.ccWIPList);
        all.addAll(container.ccQAList);
        all.addAll(container.ccProductionList);
        for (Pair<String, String> extension : all) {
            assertTrue(homePage.getMyWorkCard(UES, extension.getKey()).isDisplayed());
        }

        homePage.clickMyWorkCard(UES, all.get(0).getKey());
        assertTrue(getDriver().getCurrentUrl().contains("/core_component/extension/"), getDriver().getCurrentUrl());
    }

    @AfterEach
    public void tearDown() {
        super.tearDown();

        // Delete random accounts
        this.randomAccounts.forEach(randomAccount -> {
            getAPIFactory().getAppUserAPI().deleteAppUserByLoginId(randomAccount.getLoginId());
        });
    }

    private class UserTopLevelASBIEPContainer {

        int numberOfWIPUEGs;
        int numberOfQAUEGs;
        int numberOfProductionUEGs;
        private AppUserObject appUser;
        private NamespaceObject userNamespace;
        private List<Pair<String, String>> ccWIPList = new ArrayList<Pair<String, String>>();
        private List<Pair<String, String>> ccQAList = new ArrayList<Pair<String, String>>();
        private List<Pair<String, String>> ccProductionList = new ArrayList<Pair<String, String>>();

        public UserTopLevelASBIEPContainer(AppUserObject appUser, ReleaseObject release, NamespaceObject namespace) {
            this(appUser, release, namespace, RandomUtils.secure().randomInt(1, 3), RandomUtils.secure().randomInt(1, 3), RandomUtils.secure().randomInt(1, 3));
        }

        public UserTopLevelASBIEPContainer(AppUserObject appUser, ReleaseObject release, NamespaceObject userNamespace,
                                           int numberOfWIPUEGs, int numberOfQAUEGs, int numberOfProductionUEGs) {
            this.appUser = appUser;
            this.userNamespace = userNamespace;
            this.numberOfWIPUEGs = numberOfWIPUEGs;
            this.numberOfQAUEGs = numberOfQAUEGs;
            this.numberOfProductionUEGs = numberOfProductionUEGs;

            BusinessContextObject context = getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(this.appUser);
            AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
            thisAccountWillBeDeletedAfterTests(developer);

            LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryById(release.getLibraryId());

            HomePage homePage = loginPage().signIn(this.appUser.getLoginId(), this.appUser.getPassword());
            for (int i = 0; i < numberOfWIPUEGs; ++i) {
                ASCCPObject asccp;
                {
                    CoreComponentAPI coreComponentAPI = getAPIFactory().getCoreComponentAPI();
                    NamespaceObject namespace = getAPIFactory().getNamespaceAPI().getNamespaceByURI(library, "http://www.openapplications.org/oagis/10");

                    ACCObject acc = coreComponentAPI.createRandomACC(developer, release, namespace, "Published");
                    coreComponentAPI.appendExtension(acc, developer, namespace, "Published");

                    asccp = coreComponentAPI.createRandomASCCP(acc, developer, namespace, "Published");
                }
                TopLevelASBIEPObject topLevelAsbiep = getAPIFactory().getBusinessInformationEntityAPI()
                        .generateRandomTopLevelASBIEP(Arrays.asList(context), asccp, this.appUser, "WIP");

                BIEMenu bieMenu = homePage.getBIEMenu();
                ViewEditBIEPage viewEditBIEPage = bieMenu.openViewEditBIESubMenu();
                EditBIEPage editBIEPage = viewEditBIEPage.openEditBIEPage(topLevelAsbiep);
                ACCExtensionViewEditPage accExtensionViewEditPage =
                        editBIEPage.extendBIELocallyOnNode("/" + asccp.getPropertyTerm() + "/Extension");
                accExtensionViewEditPage.setNamespace(userNamespace);
                accExtensionViewEditPage.hitUpdateButton();
                ccWIPList.add(new Pair<String, String>(accExtensionViewEditPage.getDENFieldValue(), this.appUser.getLoginId()));
            }

            for (int i = 0; i < numberOfQAUEGs; ++i) {
                ASCCPObject asccp;
                {
                    CoreComponentAPI coreComponentAPI = getAPIFactory().getCoreComponentAPI();
                    NamespaceObject namespace = getAPIFactory().getNamespaceAPI().getNamespaceByURI(library, "http://www.openapplications.org/oagis/10");

                    ACCObject acc = coreComponentAPI.createRandomACC(developer, release, namespace, "Published");
                    coreComponentAPI.appendExtension(acc, developer, namespace, "Published");

                    asccp = coreComponentAPI.createRandomASCCP(acc, developer, namespace, "Published");
                }
                TopLevelASBIEPObject topLevelAsbiep = getAPIFactory().getBusinessInformationEntityAPI()
                        .generateRandomTopLevelASBIEP(Arrays.asList(context), asccp, this.appUser, "WIP");

                BIEMenu bieMenu = homePage.getBIEMenu();
                ViewEditBIEPage viewEditBIEPage = bieMenu.openViewEditBIESubMenu();
                EditBIEPage editBIEPage = viewEditBIEPage.openEditBIEPage(topLevelAsbiep);
                ACCExtensionViewEditPage accExtensionViewEditPage =
                        editBIEPage.extendBIELocallyOnNode("/" + asccp.getPropertyTerm() + "/Extension");
                accExtensionViewEditPage.setNamespace(userNamespace);
                accExtensionViewEditPage.hitUpdateButton();
                ccQAList.add(new Pair<String, String>(accExtensionViewEditPage.getDENFieldValue(), this.appUser.getLoginId()));
                accExtensionViewEditPage.moveToQA();

                topLevelAsbiep.setState("QA");
                getAPIFactory().getBusinessInformationEntityAPI()
                        .updateTopLevelASBIEP(topLevelAsbiep);

            }

            for (int i = 0; i < numberOfProductionUEGs; ++i) {
                ASCCPObject asccp;
                {
                    CoreComponentAPI coreComponentAPI = getAPIFactory().getCoreComponentAPI();
                    NamespaceObject namespace = getAPIFactory().getNamespaceAPI().getNamespaceByURI(library, "http://www.openapplications.org/oagis/10");

                    ACCObject acc = coreComponentAPI.createRandomACC(developer, release, namespace, "Published");
                    coreComponentAPI.appendExtension(acc, developer, namespace, "Published");

                    asccp = coreComponentAPI.createRandomASCCP(acc, developer, namespace, "Published");
                }
                TopLevelASBIEPObject topLevelAsbiep = getAPIFactory().getBusinessInformationEntityAPI()
                        .generateRandomTopLevelASBIEP(Arrays.asList(context), asccp, this.appUser, "WIP");

                BIEMenu bieMenu = homePage.getBIEMenu();
                ViewEditBIEPage viewEditBIEPage = bieMenu.openViewEditBIESubMenu();
                EditBIEPage editBIEPage = viewEditBIEPage.openEditBIEPage(topLevelAsbiep);
                ACCExtensionViewEditPage accExtensionViewEditPage =
                        editBIEPage.extendBIELocallyOnNode("/" + asccp.getPropertyTerm() + "/Extension");
                accExtensionViewEditPage.setNamespace(userNamespace);
                accExtensionViewEditPage.hitUpdateButton();

                ccProductionList.add(new Pair<String, String>(accExtensionViewEditPage.getDENFieldValue(), this.appUser.getLoginId()));
                accExtensionViewEditPage.moveToQA();

                topLevelAsbiep.setState("QA");
                getAPIFactory().getBusinessInformationEntityAPI()
                        .updateTopLevelASBIEP(topLevelAsbiep);

                accExtensionViewEditPage.moveToProduction();

                topLevelAsbiep.setState("Production");
                getAPIFactory().getBusinessInformationEntityAPI()
                        .updateTopLevelASBIEP(topLevelAsbiep);
            }

            homePage.logout();
        }

    }

}
