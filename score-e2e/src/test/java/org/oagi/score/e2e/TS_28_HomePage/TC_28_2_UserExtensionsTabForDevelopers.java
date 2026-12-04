package org.oagi.score.e2e.TS_28_HomePage;

import org.apache.commons.lang3.RandomUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.oagi.score.e2e.BaseTest;
import org.oagi.score.e2e.obj.*;
import org.oagi.score.e2e.page.HomePage;
import org.oagi.score.e2e.page.core_component.ViewEditCoreComponentPage;
import org.openqa.selenium.WebElement;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.oagi.score.e2e.impl.PageHelper.getText;
import static org.oagi.score.e2e.impl.PageHelper.retry;

/**
 * What a developer sees of the Core Components on the Home page: the Core Components figure of the Overview (the ones in progress
 * of every state), the Core Components by users, and the Core Components of My work. A developer has no User Extensions of its own
 * on the Home page; the User Extensions are those of the end users (see TC_28_3).
 */
@Execution(ExecutionMode.CONCURRENT)
public class TC_28_2_UserExtensionsTabForDevelopers extends BaseTest {

    private static final String CCS = "Core Components";
    private static final String CCS_IN_PROGRESS = "Core Components in Progress";
    private static final String CCS_BY_USERS = "Core Components by users";
    private static final List<String> STATES = List.of("WIP", "Draft", "Candidate");

    private List<AppUserObject> randomAccounts = new ArrayList<>();

    @BeforeEach
    public void init() {
        super.init();
    }

    private AppUserObject newDeveloper() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        this.randomAccounts.add(developer);
        return developer;
    }

    /** The Core Components (ACCs) of a developer in the Working branch, by state. */
    private class DeveloperCoreComponents {
        final AppUserObject developer;
        final Map<String, List<ACCObject>> accs = new LinkedHashMap<>();

        DeveloperCoreComponents(AppUserObject developer) {
            this.developer = developer;
            LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
            ReleaseObject workingBranch = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "Working");
            NamespaceObject namespace = getAPIFactory().getNamespaceAPI().getNamespaceByURI(library, "http://www.openapplications.org/oagis/10");
            for (String state : STATES) {
                List<ACCObject> list = new ArrayList<>();
                for (int i = RandomUtils.secure().randomInt(1, 3); i > 0; --i) {
                    list.add(getAPIFactory().getCoreComponentAPI().createRandomACC(developer, workingBranch, namespace, state));
                }
                accs.put(state, list);
            }
        }

        int number(String state) {
            return accs.get(state).size();
        }

        int total() {
            return accs.values().stream().mapToInt(List::size).sum();
        }
    }

    private void assertListedByStateAndOwner(ViewEditCoreComponentPage page, String state, DeveloperCoreComponents components) {
        page.hitSearchButton();
        page.setItemsPerPage(50);
        for (String other : STATES) {
            if (!other.equals(state)) {
                assertEquals(0, page.getNumberOfOnlyCCsPerStateAreListed(other));
            }
        }
        // The rows come after the search and after the page size: the list is read until it has the number.
        retry(() -> assertTrue(components.number(state) <= page.getNumberOfOnlyCCsPerStateAreListed(state)));
        for (ACCObject acc : components.accs.get(state)) {
            WebElement tr = page.getTableRecordByValue(acc.getDen());
            assertTrue(getText(page.getColumnByName(tr, "owner")).startsWith(components.developer.getLoginId()));
        }
    }

    @Test
    @DisplayName("TC_28_2_1")
    public void developer_can_see_number_of_all_core_components_per_state_in_the_core_components_figure_of_the_overview() {
        AppUserObject developer = newDeveloper();
        DeveloperCoreComponents components = new DeveloperCoreComponents(developer);

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());

        for (String state : STATES) {
            assertTrue(components.number(state) <= homePage.getNumberOfStateChip(CCS_IN_PROGRESS, state), state);
        }
    }

    @Test
    @DisplayName("TC_28_2_2")
    public void developer_can_click_state_to_view_core_components_of_that_state_in_the_core_components_figure_of_the_overview() {
        AppUserObject developer = newDeveloper();
        DeveloperCoreComponents components = new DeveloperCoreComponents(developer);

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());

        for (String state : STATES) {
            // A number of the Core Components asks which list to open: of the Core Components, Data Types, Code Lists, ...
            homePage.clickStateChip(CCS_IN_PROGRESS, state, CCS);
            assertListedByStateAndOwner(homePage.getViewEditCoreComponentPage(), state, components);
            homePage.openPage();
        }
    }

    @Test
    @DisplayName("TC_28_2_3")
    public void developer_can_see_number_of_core_components_per_user_and_per_state_in_the_core_components_by_users_table() {
        List<DeveloperCoreComponents> all = List.of(
                new DeveloperCoreComponents(newDeveloper()), new DeveloperCoreComponents(newDeveloper()));

        HomePage homePage = loginPage().signIn(all.get(0).developer.getLoginId(), all.get(0).developer.getPassword());
        homePage.showOverview(CCS_IN_PROGRESS);
        HomePage.UsersPanel usersPanel = homePage.openUsersPanel(CCS_BY_USERS);
        usersPanel.showTable();

        for (DeveloperCoreComponents components : all) {
            String loginId = components.developer.getLoginId();
            // The table is paged: the user is chosen to have the row.
            usersPanel.selectUser(loginId);
            for (String state : STATES) {
                assertTrue(components.number(state) <= usersPanel.getNumber(loginId, state), state);
            }
            assertTrue(components.total() <= usersPanel.getNumber(loginId, "total"));
            usersPanel.selectUser(loginId); // choose it again to clear it
        }
    }

    @Test
    @DisplayName("TC_28_2_4")
    public void developer_can_select_user_to_narrow_down_the_core_components_by_users_table_to_the_user() {
        List<DeveloperCoreComponents> all = List.of(
                new DeveloperCoreComponents(newDeveloper()), new DeveloperCoreComponents(newDeveloper()));

        HomePage homePage = loginPage().signIn(all.get(0).developer.getLoginId(), all.get(0).developer.getPassword());
        homePage.showOverview(CCS_IN_PROGRESS);
        HomePage.UsersPanel usersPanel = homePage.openUsersPanel(CCS_BY_USERS);
        usersPanel.showTable();

        usersPanel.selectUser(all.get(1).developer.getLoginId());
        assertTrue(usersPanel.hasUser(all.get(1).developer.getLoginId()));
        assertFalse(usersPanel.hasUser(all.get(0).developer.getLoginId()));
    }

    @Test
    @DisplayName("TC_28_2_5")
    public void developer_can_click_table_cell_to_view_relevant_core_components_of_the_user_and_the_state() {
        AppUserObject developer = newDeveloper();
        DeveloperCoreComponents components = new DeveloperCoreComponents(developer);

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());

        for (String state : STATES) {
            homePage.showOverview(CCS_IN_PROGRESS);
            HomePage.UsersPanel usersPanel = homePage.openUsersPanel(CCS_BY_USERS);
            usersPanel.showTable();
            usersPanel.selectUser(developer.getLoginId());
            usersPanel.clickNumber(developer.getLoginId(), state, CCS);

            assertListedByStateAndOwner(homePage.getViewEditCoreComponentPage(), state, components);
            homePage.openPage();
        }
    }

    @Test
    @DisplayName("TC_28_2_6")
    public void developer_can_see_and_open_the_core_components_that_he_modified_or_created_in_the_core_components_of_my_work() {
        AppUserObject developer = newDeveloper();
        DeveloperCoreComponents components = new DeveloperCoreComponents(developer);

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());

        assertEquals(components.total(), homePage.getNumberOfMyWork(CCS));
        assertEquals(components.total(), homePage.getMyWorkCards(CCS).size());
        for (List<ACCObject> list : components.accs.values()) {
            for (ACCObject acc : list) {
                assertTrue(homePage.getMyWorkCard(CCS, acc.getDen()).isDisplayed());
            }
        }

        ACCObject first = components.accs.get("WIP").get(0);
        homePage.clickMyWorkCard(CCS, first.getDen());
        assertTrue(getDriver().getCurrentUrl().contains("/core_component/acc/" + first.getAccManifestId()), getDriver().getCurrentUrl());
    }

    @AfterEach
    public void tearDown() {
        super.tearDown();

        // Delete random accounts
        this.randomAccounts.forEach(randomAccount -> {
            getAPIFactory().getAppUserAPI().deleteAppUserByLoginId(randomAccount.getLoginId());
        });
    }

}
