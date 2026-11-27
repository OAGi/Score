package org.oagi.score.e2e.TS_28_HomePage;

import org.apache.commons.lang3.RandomUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.oagi.score.e2e.BaseTest;
import org.oagi.score.e2e.obj.*;
import org.oagi.score.e2e.page.HomePage;
import org.oagi.score.e2e.page.bie.ViewEditBIEPage;
import org.openqa.selenium.WebElement;

import java.util.*;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.oagi.score.e2e.impl.PageHelper.click;
import static org.oagi.score.e2e.impl.PageHelper.getText;

@Execution(ExecutionMode.CONCURRENT)
public class TC_28_1_BIEsTab extends BaseTest {

    private List<AppUserObject> randomAccounts = new ArrayList<>();

    private static int extractNumberFromText(String text) {
        return Integer.valueOf(text.replaceAll("\\D", ""));
    }

    private void thisAccountWillBeDeletedAfterTests(AppUserObject appUser) {
        this.randomAccounts.add(appUser);
    }

    private TopLevelASBIEPObject createTopLevelASBIEPByDEN(AppUserObject creator, BusinessContextObject businessContext,
                                                           String den, ReleaseObject release, String state) {
        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryById(release.getLibraryId());
        ASCCPObject asccp = getAPIFactory().getCoreComponentAPI()
                .getASCCPByDENAndReleaseNum(library, den, release.getReleaseNumber());
        return getAPIFactory().getBusinessInformationEntityAPI()
                .generateRandomTopLevelASBIEP(Arrays.asList(businessContext), asccp, creator, state);
    }

    private static final String BIES = "BIEs";
    private static final String BIES_BY_USERS = "BIEs by users";

    private AppUserObject newDeveloper() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);
        return developer;
    }

    private UserTopLevelASBIEPContainer newContainer(AppUserObject developer) {
        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        return new UserTopLevelASBIEPContainer(developer, getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.8.4"));
    }

    @Test
    @DisplayName("TC_28_1_1")
    public void developer_can_see_number_of_all_bies_per_state_in_the_bies_figure_of_the_overview() {
        AppUserObject developer = newDeveloper();
        UserTopLevelASBIEPContainer container = newContainer(developer);

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());

        // The figure counts the BIEs of everyone: those of the developer are among them.
        assertTrue(container.numberOfWIPBIEs <= homePage.getNumberOfStateChip(BIES, "WIP"));
        assertTrue(container.numberOfQABIEs <= homePage.getNumberOfStateChip(BIES, "QA"));
        assertTrue(container.numberOfProductionBIEs <= homePage.getNumberOfStateChip(BIES, "Production"));
    }

    @Test
    @DisplayName("TC_28_1_2")
    public void developer_can_click_on_state_to_view_bies_of_that_state_in_the_bies_figure_of_the_overview() {
        AppUserObject developer = newDeveloper();
        UserTopLevelASBIEPContainer container = newContainer(developer);

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());

        Map<String, Integer> expected = new LinkedHashMap<>();
        expected.put("WIP", container.numberOfWIPBIEs);
        expected.put("QA", container.numberOfQABIEs);
        expected.put("Production", container.numberOfProductionBIEs);
        for (Map.Entry<String, Integer> entry : expected.entrySet()) {
            homePage.clickStateChip(BIES, entry.getKey());
            ViewEditBIEPage viewEditBIEPage = homePage.getViewEditBIEPage();
            viewEditBIEPage.showAdvancedSearchPanel();
            viewEditBIEPage.setOwner(developer.getLoginId());
            viewEditBIEPage.hitSearchButton();

            assertEquals(entry.getValue(), viewEditBIEPage.waitForNumberOfOnlyBIEsPerStateAreListed(entry.getKey(), entry.getValue()));
            for (String other : expected.keySet()) {
                if (!other.equals(entry.getKey())) {
                    assertEquals(0, viewEditBIEPage.getNumberOfOnlyBIEsPerStateAreListed(other));
                }
            }

            click(homePage.getConnectCenterLogo()); // to go to the home page again.
        }
    }

    @Test
    @DisplayName("TC_28_1_3")
    public void developer_can_see_number_of_bies_per_user_and_per_state_in_the_bies_by_users_table() {
        List<AppUserObject> developers = List.of(newDeveloper(), newDeveloper(), newDeveloper());
        Map<String, UserTopLevelASBIEPContainer> containers = new LinkedHashMap<>();
        for (AppUserObject developer : developers) {
            containers.put(developer.getLoginId(), newContainer(developer));
        }

        HomePage homePage = loginPage().signIn(developers.get(0).getLoginId(), developers.get(0).getPassword());
        homePage.showOverview(BIES);
        HomePage.UsersPanel usersPanel = homePage.openUsersPanel(BIES_BY_USERS);
        usersPanel.showTable();

        for (AppUserObject developer : developers) {
            UserTopLevelASBIEPContainer container = containers.get(developer.getLoginId());
            // The table is paged: the user is chosen to have the row.
            usersPanel.selectUser(developer.getLoginId());
            assertTrue(container.numberOfWIPBIEs <= usersPanel.getNumber(developer.getLoginId(), "WIP"));
            assertTrue(container.numberOfQABIEs <= usersPanel.getNumber(developer.getLoginId(), "QA"));
            assertTrue(container.numberOfProductionBIEs <= usersPanel.getNumber(developer.getLoginId(), "Production"));
            assertTrue(container.numberOfWIPBIEs + container.numberOfQABIEs + container.numberOfProductionBIEs
                    <= usersPanel.getNumber(developer.getLoginId(), "total"));
            usersPanel.selectUser(developer.getLoginId()); // choose it again to clear it
        }
    }

    @Test
    @DisplayName("TC_28_1_4")
    public void developer_can_select_user_to_narrow_down_the_bies_by_users_table_to_the_user() {
        List<AppUserObject> developers = List.of(newDeveloper(), newDeveloper());
        for (AppUserObject developer : developers) {
            newContainer(developer);
        }

        HomePage homePage = loginPage().signIn(developers.get(0).getLoginId(), developers.get(0).getPassword());
        homePage.showOverview(BIES);
        HomePage.UsersPanel usersPanel = homePage.openUsersPanel(BIES_BY_USERS);
        usersPanel.showTable();

        usersPanel.selectUser(developers.get(1).getLoginId());
        assertTrue(usersPanel.hasUser(developers.get(1).getLoginId()));
        assertFalse(usersPanel.hasUser(developers.get(0).getLoginId()));
    }

    @Test
    @DisplayName("TC_28_1_5")
    public void developer_can_click_on_table_cell_to_view_relevant_bies_in_bie_list_page() {
        AppUserObject developer = newDeveloper();
        UserTopLevelASBIEPContainer container = newContainer(developer);

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());

        Map<String, Integer> expected = new LinkedHashMap<>();
        expected.put("WIP", container.numberOfWIPBIEs);
        expected.put("QA", container.numberOfQABIEs);
        expected.put("Production", container.numberOfProductionBIEs);
        for (Map.Entry<String, Integer> entry : expected.entrySet()) {
            homePage.showOverview(BIES);
            HomePage.UsersPanel usersPanel = homePage.openUsersPanel(BIES_BY_USERS);
            usersPanel.showTable();
            usersPanel.selectUser(developer.getLoginId());
            usersPanel.clickNumber(developer.getLoginId(), entry.getKey());

            ViewEditBIEPage viewEditBIEPage = homePage.getViewEditBIEPage();
            assertEquals(entry.getValue(), viewEditBIEPage.waitForNumberOfOnlyBIEsPerStateAreListed(entry.getKey(), entry.getValue()));
            for (String other : expected.keySet()) {
                if (!other.equals(entry.getKey())) {
                    assertEquals(0, viewEditBIEPage.getNumberOfOnlyBIEsPerStateAreListed(other));
                }
            }

            click(homePage.getConnectCenterLogo()); // to go to the home page again.
        }

        // The total of the user lists the BIEs of every state.
        homePage.showOverview(BIES);
        HomePage.UsersPanel usersPanel = homePage.openUsersPanel(BIES_BY_USERS);
        usersPanel.showTable();
        usersPanel.selectUser(developer.getLoginId());
        usersPanel.clickNumber(developer.getLoginId(), "total");
        ViewEditBIEPage viewEditBIEPage = homePage.getViewEditBIEPage();
        assertEquals(container.numberOfWIPBIEs, viewEditBIEPage.waitForNumberOfOnlyBIEsPerStateAreListed("WIP", container.numberOfWIPBIEs));
        assertEquals(container.numberOfQABIEs, viewEditBIEPage.waitForNumberOfOnlyBIEsPerStateAreListed("QA", container.numberOfQABIEs));
        assertEquals(container.numberOfProductionBIEs,
                viewEditBIEPage.waitForNumberOfOnlyBIEsPerStateAreListed("Production", container.numberOfProductionBIEs));
    }

    @Test
    @DisplayName("TC_28_1_6")
    public void developer_can_see_the_bies_that_he_modified_or_created_in_the_bies_of_my_work() {
        AppUserObject developer = newDeveloper();
        UserTopLevelASBIEPContainer container = newContainer(developer);

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());

        int created = container.recentBIEs.size();
        assertEquals(created, homePage.getNumberOfMyWork(BIES));
        assertEquals(created, homePage.getMyWorkCards(BIES).size());
        for (String bieName : container.recentBIEs) {
            assertTrue(homePage.getMyWorkCard(BIES, bieName).isDisplayed());
        }
    }

    @Test
    @DisplayName("TC_28_1_7")
    public void developer_can_click_on_bie_to_view_it_in_edit_bie_page_in_the_bies_of_my_work() {
        AppUserObject developer = newDeveloper();
        UserTopLevelASBIEPContainer container = newContainer(developer);

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());

        for (String bieName : new LinkedHashSet<>(container.recentBIEs)) {
            homePage.clickMyWorkCard(BIES, bieName);
            String currentUrl = getDriver().getCurrentUrl();
            assertTrue(currentUrl.contains("/profile_bie/"), currentUrl);
            TopLevelASBIEPObject opened = getAPIFactory().getBusinessInformationEntityAPI().getTopLevelASBIEPByID(
                    new java.math.BigInteger(currentUrl.substring(currentUrl.indexOf("/profile_bie/") + "/profile_bie/".length())));
            assertEquals(bieName, opened.getDen());
            assertEquals(developer.getAppUserId(), opened.getOwnerUserId());

            click(homePage.getConnectCenterLogo()); // to go to the home page again.
        }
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
        static List<String> SAMPLED_ASCCP_DEN_LIST = Arrays.asList(
                "Coordinate Reference. Sequenced Identifiers",
                "Account Identifiers. Named Identifiers",
                "Customer Item Identification. Item Identification",
                "Change Product Availability. Change Product Availability",
                "Collaboration Message. Collaboration Message",
                "Production Data. Production Data");
        int numberOfWIPBIEs;
        int numberOfQABIEs;
        int numberOfProductionBIEs;
        private AppUserObject appUser;
        private int yieldPointer = 0;
        private List<String> recentBIEs = new ArrayList<>();

        public UserTopLevelASBIEPContainer(AppUserObject appUser, ReleaseObject release) {
            this(appUser, release, RandomUtils.secure().randomInt(2, 5), RandomUtils.secure().randomInt(2, 5), RandomUtils.secure().randomInt(2, 5));
        }

        public UserTopLevelASBIEPContainer(AppUserObject appUser, ReleaseObject release,
                                           int numberOfWIPBIEs, int numberOfQABIEs, int numberOfProductionBIEs) {
            this.appUser = appUser;
            this.numberOfWIPBIEs = numberOfWIPBIEs;
            this.numberOfQABIEs = numberOfQABIEs;
            this.numberOfProductionBIEs = numberOfProductionBIEs;

            BusinessContextObject context = getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(this.appUser);

            for (int i = 0; i < numberOfWIPBIEs; ++i) {
                String randomASCCP = nextRandomASCCP();
                recentBIEs.add(randomASCCP);
                createTopLevelASBIEPByDEN(this.appUser, context, randomASCCP,
                        release, "WIP");
            }
            for (int i = 0; i < numberOfQABIEs; ++i) {
                String randomASCCP = nextRandomASCCP();
                recentBIEs.add(randomASCCP);
                createTopLevelASBIEPByDEN(this.appUser, context, randomASCCP,
                        release, "QA");
            }
            for (int i = 0; i < numberOfProductionBIEs; ++i) {
                String randomASCCP = nextRandomASCCP();
                recentBIEs.add(randomASCCP);
                createTopLevelASBIEPByDEN(this.appUser, context, randomASCCP,
                        release, "Production");
            }
        }

        String nextRandomASCCP() {
            if (this.yieldPointer == SAMPLED_ASCCP_DEN_LIST.size()) {
                this.yieldPointer = 0;
            }
            return SAMPLED_ASCCP_DEN_LIST.get(this.yieldPointer++);
        }
    }

}
