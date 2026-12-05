package org.oagi.score.e2e.TS_5_OAGISDeveloperAccessRightToScoreCoreFunctions;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.oagi.score.e2e.BaseTest;
import org.oagi.score.e2e.obj.*;
import org.oagi.score.e2e.page.HomePage;
import org.oagi.score.e2e.page.bie.ExpressBIEPage;
import org.openqa.selenium.TimeoutException;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertThrows;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.oagi.score.e2e.AssertionHelper.*;

@Execution(ExecutionMode.SAME_THREAD)
public class TC_5_6_OAGISDeveloperAuthorizedAccessToBIEExpressionGeneration extends BaseTest {

    private List<AppUserObject> randomAccounts = new ArrayList<>();

    @BeforeEach
    public void init() {
        super.init();
    }

    private void thisAccountWillBeDeletedAfterTests(AppUserObject appUser) {
        this.randomAccounts.add(appUser);
    }

    @Test
    @DisplayName("TC_5_6_TA_1")
    public void developer_can_generate_xml_expression_for_owned_non_latest_bie_in_any_state() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);

        BusinessContextObject randomBusinessContext =
                getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(developer);

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        ASCCPObject asccp = getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                "Price List. Price List", "10.6");

        for (String state : Arrays.asList("WIP", "QA", "Production")) {
            TopLevelASBIEPObject topLevelASBIEP = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                    Arrays.asList(randomBusinessContext), asccp, developer, state);

            expressBIEPage.openPage();
            expressBIEPage.selectBIEForExpression(topLevelASBIEP);
            File generatedBIEExpression = null;
            try {
                generatedBIEExpression = expressBIEPage.hitGenerateButton(ExpressBIEPage.ExpressionFormat.XML);
                assertNotNull(generatedBIEExpression);
            } finally {
                if (generatedBIEExpression != null) {
                    generatedBIEExpression.delete();
                }
            }
        }
    }

    @Test
    @DisplayName("TC_5_6_TA_2")
    public void developer_can_generate_xml_expression_for_owned_latest_bie_in_any_state() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);

        BusinessContextObject randomBusinessContext =
                getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(developer);
        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        ReleaseObject latestRelease = getAPIFactory().getReleaseAPI().getTheLatestRelease(library);

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        ASCCPObject asccp = getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, "Person Name. Person Name",
                latestRelease.getReleaseNumber());

        for (String state : Arrays.asList("WIP", "QA", "Production")) {
            TopLevelASBIEPObject topLevelASBIEP = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                    Arrays.asList(randomBusinessContext), asccp, developer, state);

            expressBIEPage.openPage();
            expressBIEPage.selectBIEForExpression(topLevelASBIEP);
            File generatedBIEExpression = null;
            try {
                generatedBIEExpression = expressBIEPage.hitGenerateButton(ExpressBIEPage.ExpressionFormat.XML);
                assertNotNull(generatedBIEExpression);
            } finally {
                if (generatedBIEExpression != null) {
                    generatedBIEExpression.delete();
                }
            }
        }
    }

    @Test
    @DisplayName("TC_5_6_TA_2 (Verify BIE per Branch)")
    public void developer_can_filter_express_bie_search_results_by_selected_branch() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);

        BusinessContextObject randomBusinessContext =
                getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(developer);
        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        ReleaseObject latestRelease = getAPIFactory().getReleaseAPI().getTheLatestRelease(library);

        ASCCPObject asccp = getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                "Price List. Price List", nonLatestRelease.getReleaseNumber());
        TopLevelASBIEPObject topLevelASBIEP_nonLatest = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), asccp, developer, "WIP");

        asccp = getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, "Person Name. Person Name",
                latestRelease.getReleaseNumber());
        TopLevelASBIEPObject topLevelASBIEP_latest = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), asccp, developer, "WIP");

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.showAdvancedSearchPanel();
        expressBIEPage.setBranch(nonLatestRelease.getReleaseNumber());
        expressBIEPage.setOwner(developer.getLoginId());
        expressBIEPage.hitSearchButton();

        assertNotNull(expressBIEPage.getTableRecordByValue(topLevelASBIEP_nonLatest.getPropertyTerm()));
        assertThrows(TimeoutException.class, () -> expressBIEPage.getTableRecordByValue(topLevelASBIEP_latest.getPropertyTerm()));

        expressBIEPage.openPage();
        expressBIEPage.showAdvancedSearchPanel();
        expressBIEPage.setBranch(latestRelease.getReleaseNumber());
        expressBIEPage.setOwner(developer.getLoginId());
        expressBIEPage.hitSearchButton();

        assertNotNull(expressBIEPage.getTableRecordByValue(topLevelASBIEP_latest.getPropertyTerm()));
        assertThrows(TimeoutException.class, () -> expressBIEPage.getTableRecordByValue(topLevelASBIEP_nonLatest.getPropertyTerm()));
    }

    /**
     * The branches of Express BIE are the published branches in which the user can view a BIE, so a user who is to open the list
     * of them needs a BIE of his own in the branch.
     */
    private void createOwnWipBie(AppUserObject user, LibraryObject library, String releaseNum) {
        BusinessContextObject context = getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(user);
        ASCCPObject asccp = getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, "Receiver. Receiver", releaseNum);
        getAPIFactory().getBusinessInformationEntityAPI()
                .generateRandomTopLevelASBIEP(Arrays.asList(context), asccp, user, "WIP");
    }

    @Test
    @DisplayName("TC_5_6_TA_3 (Another Developer)")
    public void developer_cannot_generate_expression_for_another_developers_wip_bie() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);
        AppUserObject anotherDeveloper = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(anotherDeveloper);

        BusinessContextObject randomBusinessContext =
                getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(anotherDeveloper);
        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        ASCCPObject asccp = getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                "Receiver. Receiver", nonLatestRelease.getReleaseNumber());
        TopLevelASBIEPObject topLevelASBIEP = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), asccp, anotherDeveloper, "WIP");
        createOwnWipBie(developer, library, nonLatestRelease.getReleaseNumber());

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.showAdvancedSearchPanel();
        expressBIEPage.setBranch(nonLatestRelease.getReleaseNumber());
        expressBIEPage.setOwner(anotherDeveloper.getLoginId());
        expressBIEPage.hitSearchButton();

        assertThrows(TimeoutException.class, () -> expressBIEPage.getTableRecordByValue(topLevelASBIEP.getPropertyTerm()));
    }

    @Test
    @DisplayName("TC_5_6_TA_3 (Another End-User)")
    public void developer_cannot_generate_expression_for_another_end_users_wip_bie() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);
        AppUserObject endUser = getAPIFactory().getAppUserAPI().createRandomEndUserAccount(false);
        thisAccountWillBeDeletedAfterTests(endUser);

        BusinessContextObject randomBusinessContext =
                getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(endUser);
        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        ASCCPObject asccp = getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                "Receiver. Receiver", nonLatestRelease.getReleaseNumber());
        TopLevelASBIEPObject topLevelASBIEP = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), asccp, endUser, "WIP");
        createOwnWipBie(developer, library, nonLatestRelease.getReleaseNumber());

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.showAdvancedSearchPanel();
        expressBIEPage.setBranch(nonLatestRelease.getReleaseNumber());
        expressBIEPage.setOwner(endUser.getLoginId());
        expressBIEPage.hitSearchButton();

        assertThrows(TimeoutException.class, () -> expressBIEPage.getTableRecordByValue(topLevelASBIEP.getPropertyTerm()));
    }

    @Test
    @DisplayName("TC_5_6_TA_4 (Another Developer)")
    public void developer_can_generate_expression_for_another_developers_qa_bie() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);
        AppUserObject anotherDeveloper = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(anotherDeveloper);

        BusinessContextObject randomBusinessContext =
                getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(anotherDeveloper);
        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        ASCCPObject asccp = getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                "Signature. Signature", nonLatestRelease.getReleaseNumber());
        TopLevelASBIEPObject topLevelASBIEP = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), asccp, anotherDeveloper, "QA");

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.selectBIEForExpression(topLevelASBIEP);
        File generatedBIEExpression = null;
        try {
            generatedBIEExpression = expressBIEPage.hitGenerateButton(ExpressBIEPage.ExpressionFormat.XML);
            assertNotNull(generatedBIEExpression);
        } finally {
            if (generatedBIEExpression != null) {
                generatedBIEExpression.delete();
            }
        }
    }

    @Test
    @DisplayName("TC_5_6_TA_4 (Another End-User)")
    public void developer_can_generate_expression_for_another_end_users_qa_bie() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);
        AppUserObject endUser = getAPIFactory().getAppUserAPI().createRandomEndUserAccount(false);
        thisAccountWillBeDeletedAfterTests(endUser);

        BusinessContextObject randomBusinessContext =
                getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(endUser);
        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        ASCCPObject asccp = getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                "Signature. Signature", nonLatestRelease.getReleaseNumber());
        TopLevelASBIEPObject topLevelASBIEP = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), asccp, endUser, "QA");

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.selectBIEForExpression(topLevelASBIEP);
        File generatedBIEExpression = null;
        try {
            generatedBIEExpression = expressBIEPage.hitGenerateButton(ExpressBIEPage.ExpressionFormat.XML);
            assertNotNull(generatedBIEExpression);
        } finally {
            if (generatedBIEExpression != null) {
                generatedBIEExpression.delete();
            }
        }
    }

    @Test
    @DisplayName("TC_5_6_TA_5 (Another Developer)")
    public void developer_can_generate_expression_for_another_developers_production_bie() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);
        AppUserObject anotherDeveloper = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(anotherDeveloper);

        BusinessContextObject randomBusinessContext =
                getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(anotherDeveloper);
        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        ASCCPObject asccp = getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                "Sender. Sender", nonLatestRelease.getReleaseNumber());
        TopLevelASBIEPObject topLevelASBIEP = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), asccp, anotherDeveloper, "Production");

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.selectBIEForExpression(topLevelASBIEP);
        File generatedBIEExpression = null;
        try {
            generatedBIEExpression = expressBIEPage.hitGenerateButton(ExpressBIEPage.ExpressionFormat.XML);
            assertNotNull(generatedBIEExpression);
        } finally {
            if (generatedBIEExpression != null) {
                generatedBIEExpression.delete();
            }
        }
    }

    @Test
    @DisplayName("TC_5_6_TA_5 (Another End-User)")
    public void developer_can_generate_expression_for_another_end_users_production_bie() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);
        AppUserObject endUser = getAPIFactory().getAppUserAPI().createRandomEndUserAccount(false);
        thisAccountWillBeDeletedAfterTests(endUser);

        BusinessContextObject randomBusinessContext =
                getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(endUser);
        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        ASCCPObject asccp = getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                "Sender. Sender", nonLatestRelease.getReleaseNumber());
        TopLevelASBIEPObject topLevelASBIEP = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), asccp, endUser, "Production");

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.selectBIEForExpression(topLevelASBIEP);
        File generatedBIEExpression = null;
        try {
            generatedBIEExpression = expressBIEPage.hitGenerateButton(ExpressBIEPage.ExpressionFormat.XML);
            assertNotNull(generatedBIEExpression);
        } finally {
            if (generatedBIEExpression != null) {
                generatedBIEExpression.delete();
            }
        }
    }

    @Test
    @DisplayName("TC_5_6_TA_6")
    public void developer_can_generate_multiple_xml_schemas_in_same_package_without_annotations() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);

        BusinessContextObject randomBusinessContext =
                getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(developer);
        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        List<TopLevelASBIEPObject> topLevelASBIEPs = Arrays.asList(
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Sender. Sender", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Person Name. Person Name", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Signature. Signature", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Work Location. Location", nonLatestRelease.getReleaseNumber()), developer, "WIP")
        );

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.selectMultipleBIEsForExpression(nonLatestRelease, topLevelASBIEPs);
        expressBIEPage.selectPutAllSchemasInTheSameFile();
        File generatedBIEExpression = null;
        try {
            generatedBIEExpression = expressBIEPage.hitGenerateButton(ExpressBIEPage.ExpressionFormat.XML,
                    (filename) -> Pattern.matches("[0-9a-f]{32}.xsd", filename));
            assertNotNull(generatedBIEExpression);
        } finally {
            if (generatedBIEExpression != null) {
                generatedBIEExpression.delete();
            }
        }
    }

    @Test
    @DisplayName("TC_5_6_TA_7")
    public void developer_can_generate_single_xml_schema_in_same_package_with_all_annotations() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);

        BusinessContextObject randomBusinessContext =
                getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(developer);
        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        TopLevelASBIEPObject topLevelASBIEP = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                        "Sender. Sender", nonLatestRelease.getReleaseNumber()), developer, "WIP");

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.selectBIEForExpression(topLevelASBIEP);
        expressBIEPage.selectPutAllSchemasInTheSameFile();
        expressBIEPage.toggleBIECCTSMetaData();
        assertChecked(expressBIEPage.getBIECCTSMetaDataCheckbox());
        assertEnabled(expressBIEPage.getIncludeCCTSDefinitionTagCheckbox());
        expressBIEPage.toggleIncludeCCTSDefinitionTag();
        expressBIEPage.toggleBIEGUID();
        expressBIEPage.toggleBusinessContext();
        expressBIEPage.toggleBIEOAGIConnectCenterMetaData();
        assertChecked(expressBIEPage.getBIEOAGIConnectCenterMetaDataCheckbox());
        assertEnabled(expressBIEPage.getIncludeWHOColumnsCheckbox());
        expressBIEPage.toggleIncludeWHOColumns();
        expressBIEPage.toggleBasedCCMetaData();

        File generatedBIEExpression = null;
        try {
            generatedBIEExpression = expressBIEPage.hitGenerateButton(ExpressBIEPage.ExpressionFormat.XML);
            assertNotNull(generatedBIEExpression);
        } finally {
            if (generatedBIEExpression != null) {
                generatedBIEExpression.delete();
            }
        }
    }

    @Test
    @DisplayName("TC_5_6_TA_8")
    public void developer_can_generate_single_xml_schema_with_ccts_metadata_without_definition_tag() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);

        BusinessContextObject randomBusinessContext =
                getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(developer);
        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        TopLevelASBIEPObject topLevelASBIEP = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                        "Sender. Sender", nonLatestRelease.getReleaseNumber()), developer, "WIP");

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.selectBIEForExpression(topLevelASBIEP);
        expressBIEPage.selectPutAllSchemasInTheSameFile();
        expressBIEPage.toggleBIECCTSMetaData();
        assertChecked(expressBIEPage.getBIECCTSMetaDataCheckbox());
        assertEnabled(expressBIEPage.getIncludeCCTSDefinitionTagCheckbox());
        assertNotChecked(expressBIEPage.getIncludeCCTSDefinitionTagCheckbox());

        File generatedBIEExpression = null;
        try {
            generatedBIEExpression = expressBIEPage.hitGenerateButton(ExpressBIEPage.ExpressionFormat.XML);
            assertNotNull(generatedBIEExpression);
        } finally {
            if (generatedBIEExpression != null) {
                generatedBIEExpression.delete();
            }
        }
    }

    @Test
    @DisplayName("TC_5_6_TA_9")
    public void developer_can_generate_single_xml_schema_with_score_metadata_without_who_columns() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);

        BusinessContextObject randomBusinessContext =
                getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(developer);
        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        TopLevelASBIEPObject topLevelASBIEP = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                        "Sender. Sender", nonLatestRelease.getReleaseNumber()), developer, "WIP");

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.selectBIEForExpression(topLevelASBIEP);
        expressBIEPage.selectPutAllSchemasInTheSameFile();
        expressBIEPage.toggleBIEOAGIConnectCenterMetaData();
        assertChecked(expressBIEPage.getBIEOAGIConnectCenterMetaDataCheckbox());
        assertEnabled(expressBIEPage.getIncludeWHOColumnsCheckbox());
        assertNotChecked(expressBIEPage.getIncludeWHOColumnsCheckbox());

        File generatedBIEExpression = null;
        try {
            generatedBIEExpression = expressBIEPage.hitGenerateButton(ExpressBIEPage.ExpressionFormat.XML);
            assertNotNull(generatedBIEExpression);
        } finally {
            if (generatedBIEExpression != null) {
                generatedBIEExpression.delete();
            }
        }
    }

    @Test
    @DisplayName("TC_5_6_TA_10")
    public void developer_cannot_select_include_ccts_definition_tag_without_ccts_metadata() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);

        BusinessContextObject randomBusinessContext =
                getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(developer);
        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        TopLevelASBIEPObject topLevelASBIEP = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                        "Sender. Sender", nonLatestRelease.getReleaseNumber()), developer, "WIP");

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.selectBIEForExpression(topLevelASBIEP);
        expressBIEPage.selectPutAllSchemasInTheSameFile();

        assertNotChecked(expressBIEPage.getBIECCTSMetaDataCheckbox());
        assertDisabled(expressBIEPage.getIncludeCCTSDefinitionTagCheckbox());
        assertNotChecked(expressBIEPage.getIncludeCCTSDefinitionTagCheckbox());

        expressBIEPage.toggleBIECCTSMetaData();
        expressBIEPage.toggleIncludeCCTSDefinitionTag();
        assertChecked(expressBIEPage.getIncludeCCTSDefinitionTagCheckbox());

        expressBIEPage.toggleBIECCTSMetaData();
        assertNotChecked(expressBIEPage.getIncludeCCTSDefinitionTagCheckbox());
    }

    @Test
    @DisplayName("TC_5_6_TA_11")
    public void developer_cannot_select_include_who_columns_without_score_metadata() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);

        BusinessContextObject randomBusinessContext =
                getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(developer);
        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        TopLevelASBIEPObject topLevelASBIEP = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                        "Sender. Sender", nonLatestRelease.getReleaseNumber()), developer, "WIP");

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.selectBIEForExpression(topLevelASBIEP);
        expressBIEPage.selectPutAllSchemasInTheSameFile();

        assertNotChecked(expressBIEPage.getBIEOAGIConnectCenterMetaDataCheckbox());
        assertDisabled(expressBIEPage.getIncludeWHOColumnsCheckbox());
        assertNotChecked(expressBIEPage.getIncludeWHOColumnsCheckbox());

        expressBIEPage.toggleBIEOAGIConnectCenterMetaData();
        expressBIEPage.toggleIncludeWHOColumns();
        assertChecked(expressBIEPage.getIncludeWHOColumnsCheckbox());

        expressBIEPage.toggleBIEOAGIConnectCenterMetaData();
        assertNotChecked(expressBIEPage.getIncludeWHOColumnsCheckbox());
    }

    @Test
    @DisplayName("TC_5_6_TA_12")
    public void developer_can_generate_single_json_schema_in_same_package_without_annotations() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);

        BusinessContextObject randomBusinessContext =
                getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(developer);
        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        TopLevelASBIEPObject topLevelASBIEP = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                        "Sender. Sender", nonLatestRelease.getReleaseNumber()), developer, "WIP");

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.selectBIEForExpression(topLevelASBIEP);
        expressBIEPage.selectJSONSchemaExpression();

        File generatedBIEExpression = null;
        try {
            generatedBIEExpression = expressBIEPage.hitGenerateButton(ExpressBIEPage.ExpressionFormat.JSON);
            assertNotNull(generatedBIEExpression);
        } finally {
            if (generatedBIEExpression != null) {
                generatedBIEExpression.delete();
            }
        }
    }

    @Test
    @DisplayName("TC_5_6_TA_13")
    public void developer_can_generate_single_json_schema_with_bie_definition_annotation() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);

        BusinessContextObject randomBusinessContext =
                getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(developer);
        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        TopLevelASBIEPObject topLevelASBIEP = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                        "Sender. Sender", nonLatestRelease.getReleaseNumber()), developer, "WIP");

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.selectBIEForExpression(topLevelASBIEP);
        expressBIEPage.selectJSONSchemaExpression();
        expressBIEPage.toggleBIEDefinition();

        File generatedBIEExpression = null;
        try {
            generatedBIEExpression = expressBIEPage.hitGenerateButton(ExpressBIEPage.ExpressionFormat.JSON);
            assertNotNull(generatedBIEExpression);
        } finally {
            if (generatedBIEExpression != null) {
                generatedBIEExpression.delete();
            }
        }
    }

    @Test
    @DisplayName("TC_5_6_TA_14")
    public void developer_can_only_use_based_cc_metadata_option_for_json_schema() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);

        BusinessContextObject randomBusinessContext =
                getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(developer);
        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        TopLevelASBIEPObject topLevelASBIEP = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                        "Sender. Sender", nonLatestRelease.getReleaseNumber()), developer, "WIP");

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.selectBIEForExpression(topLevelASBIEP);
        expressBIEPage.selectJSONSchemaExpression();
        assertDisabled(expressBIEPage.getBIECCTSMetaDataCheckbox());
        assertDisabled(expressBIEPage.getIncludeCCTSDefinitionTagCheckbox());
        assertDisabled(expressBIEPage.getBIEGUIDCheckbox());
        assertDisabled(expressBIEPage.getBusinessContextCheckbox());
        assertDisabled(expressBIEPage.getBIEOAGIConnectCenterMetaDataCheckbox());
        assertDisabled(expressBIEPage.getIncludeWHOColumnsCheckbox());
        assertEnabled(expressBIEPage.getBasedCCMetaDataCheckbox());
        assertNotChecked(expressBIEPage.getBasedCCMetaDataCheckbox());
    }

    @Test
    @DisplayName("TC_5_6_TA_15")
    public void developer_can_generate_multiple_xml_schemas_in_same_package_with_selected_annotations() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);

        BusinessContextObject randomBusinessContext =
                getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(developer);
        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        List<TopLevelASBIEPObject> topLevelASBIEPs = Arrays.asList(
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Sender. Sender", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Person Name. Person Name", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Signature. Signature", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Work Location. Location", nonLatestRelease.getReleaseNumber()), developer, "WIP")
        );

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.selectMultipleBIEsForExpression(nonLatestRelease, topLevelASBIEPs);
        expressBIEPage.selectPutAllSchemasInTheSameFile();
        expressBIEPage.toggleBIECCTSMetaData();
        assertChecked(expressBIEPage.getBIECCTSMetaDataCheckbox());
        assertEnabled(expressBIEPage.getIncludeCCTSDefinitionTagCheckbox());
        expressBIEPage.toggleIncludeCCTSDefinitionTag();
        expressBIEPage.toggleBIEGUID();
        expressBIEPage.toggleBusinessContext();
        expressBIEPage.toggleBIEOAGIConnectCenterMetaData();
        assertChecked(expressBIEPage.getBIEOAGIConnectCenterMetaDataCheckbox());
        assertEnabled(expressBIEPage.getIncludeWHOColumnsCheckbox());
        expressBIEPage.toggleIncludeWHOColumns();
        expressBIEPage.toggleBasedCCMetaData();

        File generatedBIEExpression = null;
        try {
            generatedBIEExpression = expressBIEPage.hitGenerateButton(ExpressBIEPage.ExpressionFormat.XML);
            assertNotNull(generatedBIEExpression);
        } finally {
            if (generatedBIEExpression != null) {
                generatedBIEExpression.delete();
            }
        }
    }

    @Test
    @DisplayName("TC_5_6_TA_16")
    public void developer_can_generate_multiple_xml_schemas_in_different_packages_with_selected_annotations() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);

        BusinessContextObject randomBusinessContext =
                getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(developer);
        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        List<TopLevelASBIEPObject> topLevelASBIEPs = Arrays.asList(
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Sender. Sender", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Person Name. Person Name", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Signature. Signature", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Work Location. Location", nonLatestRelease.getReleaseNumber()), developer, "WIP")
        );

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.selectMultipleBIEsForExpression(nonLatestRelease, topLevelASBIEPs);
        expressBIEPage.selectPutEachSchemaInAnIndividualFile();
        expressBIEPage.toggleBIECCTSMetaData();
        assertChecked(expressBIEPage.getBIECCTSMetaDataCheckbox());
        assertEnabled(expressBIEPage.getIncludeCCTSDefinitionTagCheckbox());
        expressBIEPage.toggleIncludeCCTSDefinitionTag();
        expressBIEPage.toggleBIEGUID();
        expressBIEPage.toggleBusinessContext();
        expressBIEPage.toggleBIEOAGIConnectCenterMetaData();
        assertChecked(expressBIEPage.getBIEOAGIConnectCenterMetaDataCheckbox());
        assertEnabled(expressBIEPage.getIncludeWHOColumnsCheckbox());
        expressBIEPage.toggleIncludeWHOColumns();
        expressBIEPage.toggleBasedCCMetaData();

        File generatedBIEExpression = null;
        try {
            generatedBIEExpression = expressBIEPage.hitGenerateButton(ExpressBIEPage.ExpressionFormat.XML, true);
            assertNotNull(generatedBIEExpression);
        } finally {
            if (generatedBIEExpression != null) {
                generatedBIEExpression.delete();
            }
        }
    }

    @Test
    @DisplayName("TC_5_6_TA_17")
    public void developer_can_generate_multiple_json_schemas_in_same_package_with_bie_definition() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);

        BusinessContextObject randomBusinessContext =
                getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(developer);
        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        List<TopLevelASBIEPObject> topLevelASBIEPs = Arrays.asList(
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Sender. Sender", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Person Name. Person Name", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Signature. Signature", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Work Location. Location", nonLatestRelease.getReleaseNumber()), developer, "WIP")
        );

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.selectMultipleBIEsForExpression(nonLatestRelease, topLevelASBIEPs);
        expressBIEPage.selectJSONSchemaExpression();
        expressBIEPage.selectPutAllSchemasInTheSameFile();
        expressBIEPage.toggleBIEDefinition();

        File generatedBIEExpression = null;
        try {
            generatedBIEExpression = expressBIEPage.hitGenerateButton(ExpressBIEPage.ExpressionFormat.JSON,
                    (filename) -> Pattern.matches("[0-9a-f]{32}.json", filename));
            assertNotNull(generatedBIEExpression);
        } finally {
            if (generatedBIEExpression != null) {
                generatedBIEExpression.delete();
            }
        }
    }

    @Test
    @DisplayName("TC_5_6_TA_18")
    public void developer_can_generate_multiple_json_schemas_in_different_packages_with_bie_definition() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);

        BusinessContextObject randomBusinessContext =
                getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(developer);
        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        List<TopLevelASBIEPObject> topLevelASBIEPs = Arrays.asList(
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Sender. Sender", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Person Name. Person Name", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Signature. Signature", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Work Location. Location", nonLatestRelease.getReleaseNumber()), developer, "WIP")
        );

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.selectMultipleBIEsForExpression(nonLatestRelease, topLevelASBIEPs);
        expressBIEPage.selectJSONSchemaExpression();
        expressBIEPage.selectPutEachSchemaInAnIndividualFile();
        expressBIEPage.toggleBIEDefinition();

        File generatedBIEExpression = null;
        try {
            generatedBIEExpression = expressBIEPage.hitGenerateButton(ExpressBIEPage.ExpressionFormat.JSON, true);
            assertNotNull(generatedBIEExpression);
        } finally {
            if (generatedBIEExpression != null) {
                generatedBIEExpression.delete();
            }
        }
    }

    @Test
    @DisplayName("TC_5_6_TA_19")
    public void developer_can_generate_single_json_schema_with_selected_meta_header() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);

        BusinessContextObject randomBusinessContext =
                getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(developer);
        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        TopLevelASBIEPObject topLevelASBIEP = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                        "Sender. Sender", nonLatestRelease.getReleaseNumber()), developer, "WIP");
        TopLevelASBIEPObject metaHeader = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                        "Meta Header. Meta Header", nonLatestRelease.getReleaseNumber()), developer, "WIP");

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.selectBIEForExpression(topLevelASBIEP);
        // TODO:
        // Failed to select a 'Meta Header' record in a small size of the screen.
        getDriver().manage().window().setSize(new org.openqa.selenium.Dimension(1920, 1200));
        ExpressBIEPage.JSONSchemaExpressionOptions jsonSchemaExpressionOptions = expressBIEPage.selectJSONSchemaExpression();
        jsonSchemaExpressionOptions.toggleIncludeMetaHeader(metaHeader, randomBusinessContext);

        File generatedBIEExpression = null;
        try {
            generatedBIEExpression = expressBIEPage.hitGenerateButton(ExpressBIEPage.ExpressionFormat.JSON);
            assertNotNull(generatedBIEExpression);
        } finally {
            if (generatedBIEExpression != null) {
                generatedBIEExpression.delete();
            }
        }
    }

    @Test
    @DisplayName("TC_5_6_TA_20")
    public void developer_can_generate_multiple_json_schemas_with_selected_meta_header() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);

        BusinessContextObject randomBusinessContext =
                getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(developer);
        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        List<TopLevelASBIEPObject> topLevelASBIEPs = Arrays.asList(
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Sender. Sender", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Person Name. Person Name", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Signature. Signature", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Work Location. Location", nonLatestRelease.getReleaseNumber()), developer, "WIP")
        );
        TopLevelASBIEPObject metaHeader = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                        "Meta Header. Meta Header", nonLatestRelease.getReleaseNumber()), developer, "WIP");

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.selectMultipleBIEsForExpression(nonLatestRelease, topLevelASBIEPs);
        // TODO:
        // Failed to select a 'Meta Header' record in a small size of the screen.
        getDriver().manage().window().setSize(new org.openqa.selenium.Dimension(1920, 1200));
        ExpressBIEPage.JSONSchemaExpressionOptions jsonSchemaExpressionOptions = expressBIEPage.selectJSONSchemaExpression();
        jsonSchemaExpressionOptions.toggleIncludeMetaHeader(metaHeader, randomBusinessContext);

        File generatedBIEExpression = null;
        try {
            generatedBIEExpression = expressBIEPage.hitGenerateButton(ExpressBIEPage.ExpressionFormat.JSON, true);
            assertNotNull(generatedBIEExpression);
        } finally {
            if (generatedBIEExpression != null) {
                generatedBIEExpression.delete();
            }
        }
    }

    @Disabled
    @Test
    @DisplayName("TC_5_6_TA_21")
    public void developer_can_search_bies_in_express_bie_page() {
        // Duplicate with developer_can_filter_express_bie_search_results_by_selected_branch
    }

    @Test
    @DisplayName("TC_5_6_TA_22")
    public void developer_can_see_matching_bie_count_in_grid_and_index_summary() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);

        BusinessContextObject randomBusinessContext =
                getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(developer);
        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        List<TopLevelASBIEPObject> topLevelASBIEPs = Arrays.asList(
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Sender. Sender", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Person Name. Person Name", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Signature. Signature", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Work Location. Location", nonLatestRelease.getReleaseNumber()), developer, "WIP")
        );

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.showAdvancedSearchPanel();
        expressBIEPage.setBranch(nonLatestRelease.getReleaseNumber());
        expressBIEPage.setOwner(developer.getLoginId());
        expressBIEPage.hitSearchButton();

        int numberOfBIEsDisplayed = expressBIEPage.getNumberOfBIEsInTable();
        int numberOfBIEsInIndexBox = expressBIEPage.getTotalNumberOfItems();
        assertEquals(topLevelASBIEPs.size(), numberOfBIEsInIndexBox);
        assertEquals(numberOfBIEsDisplayed, numberOfBIEsInIndexBox);
    }

    @Test
    @DisplayName("TC_5_6_TA_23")
    public void developer_can_generate_xml_expression_for_bie_with_multiple_business_contexts() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);

        List<BusinessContextObject> randomBusinessContexts = Arrays.asList(
                getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(developer),
                getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(developer),
                getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(developer)
        );
        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        TopLevelASBIEPObject topLevelASBIEP = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                randomBusinessContexts, getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                        "Sender. Sender", nonLatestRelease.getReleaseNumber()), developer, "WIP");

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.selectBIEForExpression(topLevelASBIEP);
        expressBIEPage.toggleBusinessContext();

        File generatedBIEExpression = null;
        try {
            generatedBIEExpression = expressBIEPage.hitGenerateButton(ExpressBIEPage.ExpressionFormat.XML);
            assertNotNull(generatedBIEExpression);
        } finally {
            if (generatedBIEExpression != null) {
                generatedBIEExpression.delete();
            }
        }
    }

    @Test
    @DisplayName("TC_5_6_TA_24")
    public void developer_can_generate_single_openapi_json_expression_with_get_and_post_templates() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);

        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        BusinessContextObject randomBusinessContext = getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(developer);
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        TopLevelASBIEPObject topLevelASBIEP = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                        "Sender. Sender", nonLatestRelease.getReleaseNumber()), developer, "WIP");
        TopLevelASBIEPObject metaHeader = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                        "Meta Header. Meta Header", nonLatestRelease.getReleaseNumber()), developer, "WIP");
        TopLevelASBIEPObject paginationResponse = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                        "Pagination Response. Pagination Response", nonLatestRelease.getReleaseNumber()), developer, "WIP");

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.selectBIEForExpression(topLevelASBIEP);
        ExpressBIEPage.OpenAPIExpressionOptions openAPIExpressionOptions = expressBIEPage.selectOpenAPIExpression();
        openAPIExpressionOptions.selectJSONOpenAPIFormat();

        ExpressBIEPage.OpenAPIExpressionGETOperationOptions getOperationOptions = openAPIExpressionOptions.toggleGETOperationTemplate();
        // TODO:
        // Failed to select a 'Meta Header' record in a small size of the screen.
        getDriver().manage().window().setSize(new org.openqa.selenium.Dimension(1920, 1200));
        getOperationOptions.toggleIncludeMetaHeader(metaHeader, randomBusinessContext);
        getOperationOptions.toggleIncludePaginationResponse(paginationResponse, randomBusinessContext);
        getOperationOptions.toggleMakeAsAnArray();

        ExpressBIEPage.OpenAPIExpressionPOSTOperationOptions postOperationOptions = openAPIExpressionOptions.togglePOSTOperationTemplate();
        postOperationOptions.toggleIncludeMetaHeader(metaHeader, randomBusinessContext);
        postOperationOptions.toggleMakeAsAnArray();

        File generatedBIEExpression = null;
        try {
            generatedBIEExpression = expressBIEPage.hitGenerateButton(ExpressBIEPage.ExpressionFormat.JSON);
            assertNotNull(generatedBIEExpression);
        } finally {
            if (generatedBIEExpression != null) {
                generatedBIEExpression.delete();
            }
        }
    }

    @Test
    @DisplayName("TC_5_6_TA_25")
    public void developer_can_generate_single_openapi_yaml_expression_with_get_and_post_templates() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);

        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        BusinessContextObject randomBusinessContext = getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(developer);
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        TopLevelASBIEPObject topLevelASBIEP = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                        "Sender. Sender", nonLatestRelease.getReleaseNumber()), developer, "WIP");
        TopLevelASBIEPObject metaHeader = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                        "Meta Header. Meta Header", nonLatestRelease.getReleaseNumber()), developer, "WIP");
        TopLevelASBIEPObject paginationResponse = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                        "Pagination Response. Pagination Response", nonLatestRelease.getReleaseNumber()), developer, "WIP");

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.selectBIEForExpression(topLevelASBIEP);
        ExpressBIEPage.OpenAPIExpressionOptions openAPIExpressionOptions = expressBIEPage.selectOpenAPIExpression();
        openAPIExpressionOptions.selectYAMLOpenAPIFormat();

        ExpressBIEPage.OpenAPIExpressionGETOperationOptions getOperationOptions = openAPIExpressionOptions.toggleGETOperationTemplate();
        // TODO:
        // Failed to select a 'Meta Header' record in a small size of the screen.
        getDriver().manage().window().setSize(new org.openqa.selenium.Dimension(1920, 1200));
        getOperationOptions.toggleIncludeMetaHeader(metaHeader, randomBusinessContext);
        getOperationOptions.toggleIncludePaginationResponse(paginationResponse, randomBusinessContext);
        getOperationOptions.toggleMakeAsAnArray();

        ExpressBIEPage.OpenAPIExpressionPOSTOperationOptions postOperationOptions = openAPIExpressionOptions.togglePOSTOperationTemplate();
        postOperationOptions.toggleIncludeMetaHeader(metaHeader, randomBusinessContext);
        postOperationOptions.toggleMakeAsAnArray();

        File generatedBIEExpression = null;
        try {
            generatedBIEExpression = expressBIEPage.hitGenerateButton(ExpressBIEPage.ExpressionFormat.YML);
            assertNotNull(generatedBIEExpression);
        } finally {
            if (generatedBIEExpression != null) {
                generatedBIEExpression.delete();
            }
        }
    }

    @Test
    @DisplayName("TC_5_6_TA_26")
    public void developer_can_generate_single_openapi_yaml_expression_with_code_generation_friendly_option() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);

        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        BusinessContextObject randomBusinessContext = getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(developer);
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        TopLevelASBIEPObject topLevelASBIEP = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                        "Sender. Sender", nonLatestRelease.getReleaseNumber()), developer, "WIP");

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.selectBIEForExpression(topLevelASBIEP);
        ExpressBIEPage.OpenAPIExpressionOptions openAPIExpressionOptions = expressBIEPage.selectOpenAPIExpression();
        openAPIExpressionOptions.selectYAMLOpenAPIFormat();
        openAPIExpressionOptions.toggleGETOperationTemplate();

        File generatedBIEExpression = null;
        try {
            generatedBIEExpression = expressBIEPage.hitGenerateButton(ExpressBIEPage.ExpressionFormat.YML);
            assertNotNull(generatedBIEExpression);
        } finally {
            if (generatedBIEExpression != null) {
                generatedBIEExpression.delete();
            }
        }
    }

    @Disabled
    @Test
    @DisplayName("TC_5_6_TA_27")
    public void developer_can_generate_multiple_openapi_yaml_expressions_with_code_generation_friendly_option() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);

        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        BusinessContextObject randomBusinessContext = getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(developer);
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        List<TopLevelASBIEPObject> topLevelASBIEPs = Arrays.asList(
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Sender. Sender", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Person Name. Person Name", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Signature. Signature", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Work Location. Location", nonLatestRelease.getReleaseNumber()), developer, "WIP")
        );

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.selectMultipleBIEsForExpression(nonLatestRelease, topLevelASBIEPs);
        ExpressBIEPage.OpenAPIExpressionOptions openAPIExpressionOptions = expressBIEPage.selectOpenAPIExpression();
        openAPIExpressionOptions.selectYAMLOpenAPIFormat();
        openAPIExpressionOptions.toggleGETOperationTemplate();
        expressBIEPage.selectPutEachSchemaInAnIndividualFile();

        File generatedBIEExpression = null;
        try {
            generatedBIEExpression = expressBIEPage.hitGenerateButton(ExpressBIEPage.ExpressionFormat.YML, true);
            assertNotNull(generatedBIEExpression);
        } finally {
            if (generatedBIEExpression != null) {
                generatedBIEExpression.delete();
            }
        }
    }

    @Test
    @DisplayName("TC_5_6_TA_28")
    public void developer_can_generate_single_openapi_json_expression_with_code_generation_friendly_option() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);

        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        BusinessContextObject randomBusinessContext = getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(developer);
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        TopLevelASBIEPObject topLevelASBIEP = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                        "Sender. Sender", nonLatestRelease.getReleaseNumber()), developer, "WIP");

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.selectBIEForExpression(topLevelASBIEP);
        ExpressBIEPage.OpenAPIExpressionOptions openAPIExpressionOptions = expressBIEPage.selectOpenAPIExpression();
        openAPIExpressionOptions.selectJSONOpenAPIFormat();
        openAPIExpressionOptions.toggleGETOperationTemplate();

        File generatedBIEExpression = null;
        try {
            generatedBIEExpression = expressBIEPage.hitGenerateButton(ExpressBIEPage.ExpressionFormat.JSON);
            assertNotNull(generatedBIEExpression);
        } finally {
            if (generatedBIEExpression != null) {
                generatedBIEExpression.delete();
            }
        }
    }

    @Test
    @DisplayName("TC_5_6_TA_29")
    public void developer_can_generate_multiple_openapi_json_expressions_with_code_generation_friendly_option() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);

        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        BusinessContextObject randomBusinessContext = getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(developer);
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        List<TopLevelASBIEPObject> topLevelASBIEPs = Arrays.asList(
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Sender. Sender", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Person Name. Person Name", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Signature. Signature", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Work Location. Location", nonLatestRelease.getReleaseNumber()), developer, "WIP")
        );

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.selectMultipleBIEsForExpression(nonLatestRelease, topLevelASBIEPs);
        ExpressBIEPage.OpenAPIExpressionOptions openAPIExpressionOptions = expressBIEPage.selectOpenAPIExpression();
        openAPIExpressionOptions.selectJSONOpenAPIFormat();
        openAPIExpressionOptions.toggleGETOperationTemplate();
        expressBIEPage.selectPutEachSchemaInAnIndividualFile();

        File generatedBIEExpression = null;
        try {
            generatedBIEExpression = expressBIEPage.hitGenerateButton(ExpressBIEPage.ExpressionFormat.JSON, true);
            assertNotNull(generatedBIEExpression);
        } finally {
            if (generatedBIEExpression != null) {
                generatedBIEExpression.delete();
            }
        }
    }

    @Test
    @DisplayName("TC_5_6_TA_30")
    public void developer_can_generate_single_openapi_yaml_expression_with_get_template_make_array_option() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);

        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        BusinessContextObject randomBusinessContext = getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(developer);
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        TopLevelASBIEPObject topLevelASBIEP = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                        "Sender. Sender", nonLatestRelease.getReleaseNumber()), developer, "WIP");

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.selectBIEForExpression(topLevelASBIEP);
        ExpressBIEPage.OpenAPIExpressionOptions openAPIExpressionOptions = expressBIEPage.selectOpenAPIExpression();
        openAPIExpressionOptions.selectYAMLOpenAPIFormat();
        ExpressBIEPage.OpenAPIExpressionGETOperationOptions getOperationOptions = openAPIExpressionOptions.toggleGETOperationTemplate();
        getOperationOptions.toggleMakeAsAnArray();

        File generatedBIEExpression = null;
        try {
            generatedBIEExpression = expressBIEPage.hitGenerateButton(ExpressBIEPage.ExpressionFormat.YML);
            assertNotNull(generatedBIEExpression);
        } finally {
            if (generatedBIEExpression != null) {
                generatedBIEExpression.delete();
            }
        }
    }

    @Test
    @DisplayName("TC_5_6_TA_31")
    public void developer_can_generate_multiple_openapi_yaml_expressions_with_get_template_make_array_option() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);

        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        BusinessContextObject randomBusinessContext = getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(developer);
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        List<TopLevelASBIEPObject> topLevelASBIEPs = Arrays.asList(
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Sender. Sender", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Person Name. Person Name", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Signature. Signature", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Work Location. Location", nonLatestRelease.getReleaseNumber()), developer, "WIP")
        );

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.selectMultipleBIEsForExpression(nonLatestRelease, topLevelASBIEPs);
        ExpressBIEPage.OpenAPIExpressionOptions openAPIExpressionOptions = expressBIEPage.selectOpenAPIExpression();
        openAPIExpressionOptions.selectYAMLOpenAPIFormat();
        ExpressBIEPage.OpenAPIExpressionGETOperationOptions getOperationOptions = openAPIExpressionOptions.toggleGETOperationTemplate();
        getOperationOptions.toggleMakeAsAnArray();
        expressBIEPage.selectPutEachSchemaInAnIndividualFile();

        File generatedBIEExpression = null;
        try {
            generatedBIEExpression = expressBIEPage.hitGenerateButton(ExpressBIEPage.ExpressionFormat.YML, true);
            assertNotNull(generatedBIEExpression);
        } finally {
            if (generatedBIEExpression != null) {
                generatedBIEExpression.delete();
            }
        }
    }

    @Test
    @DisplayName("TC_5_6_TA_32")
    public void developer_can_generate_single_openapi_yaml_expression_with_get_template_meta_header() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);

        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        BusinessContextObject randomBusinessContext = getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(developer);
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        TopLevelASBIEPObject topLevelASBIEP = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                        "Sender. Sender", nonLatestRelease.getReleaseNumber()), developer, "WIP");
        TopLevelASBIEPObject metaHeader = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                        "Meta Header. Meta Header", nonLatestRelease.getReleaseNumber()), developer, "WIP");

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.selectBIEForExpression(topLevelASBIEP);
        ExpressBIEPage.OpenAPIExpressionOptions openAPIExpressionOptions = expressBIEPage.selectOpenAPIExpression();
        openAPIExpressionOptions.selectYAMLOpenAPIFormat();
        ExpressBIEPage.OpenAPIExpressionGETOperationOptions getOperationOptions = openAPIExpressionOptions.toggleGETOperationTemplate();// TODO:
        // Failed to select a 'Meta Header' record in a small size of the screen.
        getDriver().manage().window().setSize(new org.openqa.selenium.Dimension(1920, 1200));
        getOperationOptions.toggleIncludeMetaHeader(metaHeader, randomBusinessContext);
        getOperationOptions.toggleMakeAsAnArray();

        File generatedBIEExpression = null;
        try {
            generatedBIEExpression = expressBIEPage.hitGenerateButton(ExpressBIEPage.ExpressionFormat.YML);
            assertNotNull(generatedBIEExpression);
        } finally {
            if (generatedBIEExpression != null) {
                generatedBIEExpression.delete();
            }
        }
    }

    @Test
    @DisplayName("TC_5_6_TA_33")
    public void developer_can_generate_multiple_openapi_yaml_expressions_with_get_template_meta_header() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);

        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        BusinessContextObject randomBusinessContext = getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(developer);
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        List<TopLevelASBIEPObject> topLevelASBIEPs = Arrays.asList(
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Sender. Sender", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Person Name. Person Name", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Signature. Signature", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Work Location. Location", nonLatestRelease.getReleaseNumber()), developer, "WIP")
        );
        TopLevelASBIEPObject metaHeader = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                        "Meta Header. Meta Header", nonLatestRelease.getReleaseNumber()), developer, "WIP");

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.selectMultipleBIEsForExpression(nonLatestRelease, topLevelASBIEPs);
        ExpressBIEPage.OpenAPIExpressionOptions openAPIExpressionOptions = expressBIEPage.selectOpenAPIExpression();
        openAPIExpressionOptions.selectYAMLOpenAPIFormat();
        ExpressBIEPage.OpenAPIExpressionGETOperationOptions getOperationOptions = openAPIExpressionOptions.toggleGETOperationTemplate();// TODO:
        // Failed to select a 'Meta Header' record in a small size of the screen.
        getDriver().manage().window().setSize(new org.openqa.selenium.Dimension(1920, 1200));
        getOperationOptions.toggleIncludeMetaHeader(metaHeader, randomBusinessContext);
        expressBIEPage.selectPutEachSchemaInAnIndividualFile();

        File generatedBIEExpression = null;
        try {
            generatedBIEExpression = expressBIEPage.hitGenerateButton(ExpressBIEPage.ExpressionFormat.YML, true);
            assertNotNull(generatedBIEExpression);
        } finally {
            if (generatedBIEExpression != null) {
                generatedBIEExpression.delete();
            }
        }
    }

    @Test
    @DisplayName("TC_5_6_TA_34")
    public void developer_can_generate_single_openapi_yaml_expression_with_get_template_meta_header_and_pagination_response() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);

        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        BusinessContextObject randomBusinessContext = getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(developer);
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        TopLevelASBIEPObject topLevelASBIEP = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                        "Sender. Sender", nonLatestRelease.getReleaseNumber()), developer, "WIP");
        TopLevelASBIEPObject metaHeader = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                        "Meta Header. Meta Header", nonLatestRelease.getReleaseNumber()), developer, "WIP");
        TopLevelASBIEPObject paginationResponse = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                        "Pagination Response. Pagination Response", nonLatestRelease.getReleaseNumber()), developer, "WIP");

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.selectBIEForExpression(topLevelASBIEP);
        ExpressBIEPage.OpenAPIExpressionOptions openAPIExpressionOptions = expressBIEPage.selectOpenAPIExpression();
        openAPIExpressionOptions.selectYAMLOpenAPIFormat();
        ExpressBIEPage.OpenAPIExpressionGETOperationOptions getOperationOptions = openAPIExpressionOptions.toggleGETOperationTemplate();// TODO:
        // Failed to select a 'Meta Header' record in a small size of the screen.
        getDriver().manage().window().setSize(new org.openqa.selenium.Dimension(1920, 1200));
        getOperationOptions.toggleIncludeMetaHeader(metaHeader, randomBusinessContext);
        getOperationOptions.toggleIncludePaginationResponse(paginationResponse, randomBusinessContext);

        File generatedBIEExpression = null;
        try {
            generatedBIEExpression = expressBIEPage.hitGenerateButton(ExpressBIEPage.ExpressionFormat.YML);
            assertNotNull(generatedBIEExpression);
        } finally {
            if (generatedBIEExpression != null) {
                generatedBIEExpression.delete();
            }
        }
    }

    @Test
    @DisplayName("TC_5_6_TA_35")
    public void developer_can_generate_multiple_openapi_yaml_expressions_with_get_template_meta_header_and_pagination_response() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);

        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        BusinessContextObject randomBusinessContext = getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(developer);
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        List<TopLevelASBIEPObject> topLevelASBIEPs = Arrays.asList(
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Sender. Sender", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Person Name. Person Name", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Signature. Signature", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Work Location. Location", nonLatestRelease.getReleaseNumber()), developer, "WIP")
        );
        TopLevelASBIEPObject metaHeader = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                        "Meta Header. Meta Header", nonLatestRelease.getReleaseNumber()), developer, "WIP");
        TopLevelASBIEPObject paginationResponse = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                        "Pagination Response. Pagination Response", nonLatestRelease.getReleaseNumber()), developer, "WIP");

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.selectMultipleBIEsForExpression(nonLatestRelease, topLevelASBIEPs);
        ExpressBIEPage.OpenAPIExpressionOptions openAPIExpressionOptions = expressBIEPage.selectOpenAPIExpression();
        openAPIExpressionOptions.selectYAMLOpenAPIFormat();
        ExpressBIEPage.OpenAPIExpressionGETOperationOptions getOperationOptions = openAPIExpressionOptions.toggleGETOperationTemplate();// TODO:
        // Failed to select a 'Meta Header' record in a small size of the screen.
        getDriver().manage().window().setSize(new org.openqa.selenium.Dimension(1920, 1200));
        getOperationOptions.toggleIncludeMetaHeader(metaHeader, randomBusinessContext);
        getOperationOptions.toggleIncludePaginationResponse(paginationResponse, randomBusinessContext);
        expressBIEPage.selectPutEachSchemaInAnIndividualFile();

        File generatedBIEExpression = null;
        try {
            generatedBIEExpression = expressBIEPage.hitGenerateButton(ExpressBIEPage.ExpressionFormat.YML, true);
            assertNotNull(generatedBIEExpression);
        } finally {
            if (generatedBIEExpression != null) {
                generatedBIEExpression.delete();
            }
        }
    }

    @Test
    @DisplayName("TC_5_6_TA_36")
    public void developer_can_generate_single_openapi_yaml_expression_with_post_template_make_array_option() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);

        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        BusinessContextObject randomBusinessContext = getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(developer);
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        TopLevelASBIEPObject topLevelASBIEP = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                        "Sender. Sender", nonLatestRelease.getReleaseNumber()), developer, "WIP");

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.selectBIEForExpression(topLevelASBIEP);
        ExpressBIEPage.OpenAPIExpressionOptions openAPIExpressionOptions = expressBIEPage.selectOpenAPIExpression();
        openAPIExpressionOptions.selectYAMLOpenAPIFormat();
        ExpressBIEPage.OpenAPIExpressionPOSTOperationOptions postOperationOptions = openAPIExpressionOptions.togglePOSTOperationTemplate();
        postOperationOptions.toggleMakeAsAnArray();

        File generatedBIEExpression = null;
        try {
            generatedBIEExpression = expressBIEPage.hitGenerateButton(ExpressBIEPage.ExpressionFormat.YML);
            assertNotNull(generatedBIEExpression);
        } finally {
            if (generatedBIEExpression != null) {
                generatedBIEExpression.delete();
            }
        }
    }

    @Test
    @DisplayName("TC_5_6_TA_37")
    public void developer_can_generate_multiple_openapi_yaml_expressions_with_post_template_make_array_option() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);

        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        BusinessContextObject randomBusinessContext = getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(developer);
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        List<TopLevelASBIEPObject> topLevelASBIEPs = Arrays.asList(
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Sender. Sender", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Person Name. Person Name", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Signature. Signature", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Work Location. Location", nonLatestRelease.getReleaseNumber()), developer, "WIP")
        );

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.selectMultipleBIEsForExpression(nonLatestRelease, topLevelASBIEPs);
        ExpressBIEPage.OpenAPIExpressionOptions openAPIExpressionOptions = expressBIEPage.selectOpenAPIExpression();
        openAPIExpressionOptions.selectYAMLOpenAPIFormat();
        ExpressBIEPage.OpenAPIExpressionPOSTOperationOptions postOperationOptions = openAPIExpressionOptions.togglePOSTOperationTemplate();
        postOperationOptions.toggleMakeAsAnArray();
        expressBIEPage.selectPutEachSchemaInAnIndividualFile();

        File generatedBIEExpression = null;
        try {
            generatedBIEExpression = expressBIEPage.hitGenerateButton(ExpressBIEPage.ExpressionFormat.YML, true);
            assertNotNull(generatedBIEExpression);
        } finally {
            if (generatedBIEExpression != null) {
                generatedBIEExpression.delete();
            }
        }
    }

    @Test
    @DisplayName("TC_5_6_TA_38")
    public void developer_can_generate_single_openapi_yaml_expression_with_post_template_meta_header() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);

        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        BusinessContextObject randomBusinessContext = getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(developer);
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        TopLevelASBIEPObject topLevelASBIEP = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                        "Sender. Sender", nonLatestRelease.getReleaseNumber()), developer, "WIP");
        TopLevelASBIEPObject metaHeader = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                        "Meta Header. Meta Header", nonLatestRelease.getReleaseNumber()), developer, "WIP");

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.selectBIEForExpression(topLevelASBIEP);
        ExpressBIEPage.OpenAPIExpressionOptions openAPIExpressionOptions = expressBIEPage.selectOpenAPIExpression();
        openAPIExpressionOptions.selectYAMLOpenAPIFormat();
        ExpressBIEPage.OpenAPIExpressionPOSTOperationOptions postOperationOptions = openAPIExpressionOptions.togglePOSTOperationTemplate();// TODO:
        // Failed to select a 'Meta Header' record in a small size of the screen.
        getDriver().manage().window().setSize(new org.openqa.selenium.Dimension(1920, 1200));
        postOperationOptions.toggleIncludeMetaHeader(metaHeader, randomBusinessContext);

        File generatedBIEExpression = null;
        try {
            generatedBIEExpression = expressBIEPage.hitGenerateButton(ExpressBIEPage.ExpressionFormat.YML);
            assertNotNull(generatedBIEExpression);
        } finally {
            if (generatedBIEExpression != null) {
                generatedBIEExpression.delete();
            }
        }
    }

    @Test
    @DisplayName("TC_5_6_TA_39")
    public void developer_can_generate_multiple_openapi_yaml_expressions_with_post_template_meta_header() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);

        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        BusinessContextObject randomBusinessContext = getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(developer);
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        List<TopLevelASBIEPObject> topLevelASBIEPs = Arrays.asList(
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Sender. Sender", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Person Name. Person Name", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Signature. Signature", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Work Location. Location", nonLatestRelease.getReleaseNumber()), developer, "WIP")
        );
        TopLevelASBIEPObject metaHeader = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                        "Meta Header. Meta Header", nonLatestRelease.getReleaseNumber()), developer, "WIP");

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.selectMultipleBIEsForExpression(nonLatestRelease, topLevelASBIEPs);
        ExpressBIEPage.OpenAPIExpressionOptions openAPIExpressionOptions = expressBIEPage.selectOpenAPIExpression();
        openAPIExpressionOptions.selectYAMLOpenAPIFormat();
        ExpressBIEPage.OpenAPIExpressionPOSTOperationOptions postOperationOptions = openAPIExpressionOptions.togglePOSTOperationTemplate();// TODO:
        // Failed to select a 'Meta Header' record in a small size of the screen.
        getDriver().manage().window().setSize(new org.openqa.selenium.Dimension(1920, 1200));
        postOperationOptions.toggleIncludeMetaHeader(metaHeader, randomBusinessContext);
        expressBIEPage.selectPutEachSchemaInAnIndividualFile();

        File generatedBIEExpression = null;
        try {
            generatedBIEExpression = expressBIEPage.hitGenerateButton(ExpressBIEPage.ExpressionFormat.YML, true);
            assertNotNull(generatedBIEExpression);
        } finally {
            if (generatedBIEExpression != null) {
                generatedBIEExpression.delete();
            }
        }
    }

    @Test
    @DisplayName("TC_5_6_TA_40")
    public void developer_can_generate_single_openapi_yaml_expression_with_get_template_meta_header_pagination_response_and_make_array() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);

        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        BusinessContextObject randomBusinessContext = getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(developer);
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        TopLevelASBIEPObject topLevelASBIEP = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                        "Sender. Sender", nonLatestRelease.getReleaseNumber()), developer, "WIP");
        TopLevelASBIEPObject metaHeader = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                        "Meta Header. Meta Header", nonLatestRelease.getReleaseNumber()), developer, "WIP");
        TopLevelASBIEPObject paginationResponse = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                        "Pagination Response. Pagination Response", nonLatestRelease.getReleaseNumber()), developer, "WIP");

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.selectBIEForExpression(topLevelASBIEP);
        ExpressBIEPage.OpenAPIExpressionOptions openAPIExpressionOptions = expressBIEPage.selectOpenAPIExpression();
        openAPIExpressionOptions.selectYAMLOpenAPIFormat();
        ExpressBIEPage.OpenAPIExpressionGETOperationOptions getOperationOptions = openAPIExpressionOptions.toggleGETOperationTemplate();// TODO:
        // Failed to select a 'Meta Header' record in a small size of the screen.
        getDriver().manage().window().setSize(new org.openqa.selenium.Dimension(1920, 1200));
        getOperationOptions.toggleIncludeMetaHeader(metaHeader, randomBusinessContext);
        getOperationOptions.toggleIncludePaginationResponse(paginationResponse, randomBusinessContext);
        getOperationOptions.toggleMakeAsAnArray();

        File generatedBIEExpression = null;
        try {
            generatedBIEExpression = expressBIEPage.hitGenerateButton(ExpressBIEPage.ExpressionFormat.YML);
            assertNotNull(generatedBIEExpression);
        } finally {
            if (generatedBIEExpression != null) {
                generatedBIEExpression.delete();
            }
        }
    }

    @Test
    @DisplayName("TC_5_6_TA_41")
    public void developer_can_generate_multiple_openapi_yaml_expressions_with_get_template_meta_header_pagination_response_and_make_array() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);

        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        BusinessContextObject randomBusinessContext = getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(developer);
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        List<TopLevelASBIEPObject> topLevelASBIEPs = Arrays.asList(
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Sender. Sender", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Person Name. Person Name", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Signature. Signature", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Work Location. Location", nonLatestRelease.getReleaseNumber()), developer, "WIP")
        );
        TopLevelASBIEPObject metaHeader = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                        "Meta Header. Meta Header", nonLatestRelease.getReleaseNumber()), developer, "WIP");
        TopLevelASBIEPObject paginationResponse = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                        "Pagination Response. Pagination Response", nonLatestRelease.getReleaseNumber()), developer, "WIP");

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.selectMultipleBIEsForExpression(nonLatestRelease, topLevelASBIEPs);
        ExpressBIEPage.OpenAPIExpressionOptions openAPIExpressionOptions = expressBIEPage.selectOpenAPIExpression();
        openAPIExpressionOptions.selectYAMLOpenAPIFormat();
        ExpressBIEPage.OpenAPIExpressionGETOperationOptions getOperationOptions = openAPIExpressionOptions.toggleGETOperationTemplate();// TODO:
        // Failed to select a 'Meta Header' record in a small size of the screen.
        getDriver().manage().window().setSize(new org.openqa.selenium.Dimension(1920, 1200));
        getOperationOptions.toggleIncludeMetaHeader(metaHeader, randomBusinessContext);
        getOperationOptions.toggleIncludePaginationResponse(paginationResponse, randomBusinessContext);
        getOperationOptions.toggleMakeAsAnArray();
        expressBIEPage.selectPutEachSchemaInAnIndividualFile();

        File generatedBIEExpression = null;
        try {
            generatedBIEExpression = expressBIEPage.hitGenerateButton(ExpressBIEPage.ExpressionFormat.YML, true);
            assertNotNull(generatedBIEExpression);
        } finally {
            if (generatedBIEExpression != null) {
                generatedBIEExpression.delete();
            }
        }
    }

    @Disabled
    @Test
    @DisplayName("TC_5_6_TA_42")
    public void developer_can_generate_single_openapi_yaml_expression_with_get_and_post_templates_meta_header_pagination_response_and_make_array() {
        // Duplicate with TC_5_6_TA_25
    }

    @Test
    @DisplayName("TC_5_6_TA_43")
    public void developer_can_generate_multiple_openapi_yaml_expressions_with_get_and_post_templates_meta_header_pagination_response_and_make_array() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);

        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        BusinessContextObject randomBusinessContext = getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(developer);
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        List<TopLevelASBIEPObject> topLevelASBIEPs = Arrays.asList(
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Sender. Sender", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Person Name. Person Name", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Signature. Signature", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Work Location. Location", nonLatestRelease.getReleaseNumber()), developer, "WIP")
        );
        TopLevelASBIEPObject metaHeader = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                        "Meta Header. Meta Header", nonLatestRelease.getReleaseNumber()), developer, "WIP");
        TopLevelASBIEPObject paginationResponse = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                        "Pagination Response. Pagination Response", nonLatestRelease.getReleaseNumber()), developer, "WIP");

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.selectMultipleBIEsForExpression(nonLatestRelease, topLevelASBIEPs);
        ExpressBIEPage.OpenAPIExpressionOptions openAPIExpressionOptions = expressBIEPage.selectOpenAPIExpression();
        openAPIExpressionOptions.selectYAMLOpenAPIFormat();

        ExpressBIEPage.OpenAPIExpressionGETOperationOptions getOperationOptions = openAPIExpressionOptions.toggleGETOperationTemplate();// TODO:
        // Failed to select a 'Meta Header' record in a small size of the screen.
        getDriver().manage().window().setSize(new org.openqa.selenium.Dimension(1920, 1200));
        getOperationOptions.toggleIncludeMetaHeader(metaHeader, randomBusinessContext);
        getOperationOptions.toggleIncludePaginationResponse(paginationResponse, randomBusinessContext);
        getOperationOptions.toggleMakeAsAnArray();

        ExpressBIEPage.OpenAPIExpressionPOSTOperationOptions postOperationOptions = openAPIExpressionOptions.togglePOSTOperationTemplate();
        postOperationOptions.toggleIncludeMetaHeader(metaHeader, randomBusinessContext);
        postOperationOptions.toggleMakeAsAnArray();

        expressBIEPage.selectPutEachSchemaInAnIndividualFile();

        File generatedBIEExpression = null;
        try {
            generatedBIEExpression = expressBIEPage.hitGenerateButton(ExpressBIEPage.ExpressionFormat.YML, true);
            assertNotNull(generatedBIEExpression);
        } finally {
            if (generatedBIEExpression != null) {
                generatedBIEExpression.delete();
            }
        }
    }

    @Disabled
    @Test
    @DisplayName("TC_5_6_TA_44")
    public void developer_can_generate_single_openapi_json_expression_with_get_and_post_templates_meta_header_pagination_response_and_make_array() {
        // Duplicate with TC_5_6_TA_24
    }

    @Test
    @DisplayName("TC_5_6_TA_45")
    public void developer_can_generate_multiple_openapi_json_expressions_with_get_and_post_templates_meta_header_pagination_response_and_make_array() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);

        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        BusinessContextObject randomBusinessContext = getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(developer);
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        List<TopLevelASBIEPObject> topLevelASBIEPs = Arrays.asList(
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Sender. Sender", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Person Name. Person Name", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Signature. Signature", nonLatestRelease.getReleaseNumber()), developer, "WIP"),
                getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                        Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                                "Work Location. Location", nonLatestRelease.getReleaseNumber()), developer, "WIP")
        );
        TopLevelASBIEPObject metaHeader = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                        "Meta Header. Meta Header", nonLatestRelease.getReleaseNumber()), developer, "WIP");
        TopLevelASBIEPObject paginationResponse = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                        "Pagination Response. Pagination Response", nonLatestRelease.getReleaseNumber()), developer, "WIP");

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.selectMultipleBIEsForExpression(nonLatestRelease, topLevelASBIEPs);
        ExpressBIEPage.OpenAPIExpressionOptions openAPIExpressionOptions = expressBIEPage.selectOpenAPIExpression();
        openAPIExpressionOptions.selectJSONOpenAPIFormat();

        ExpressBIEPage.OpenAPIExpressionGETOperationOptions getOperationOptions = openAPIExpressionOptions.toggleGETOperationTemplate();// TODO:
        // Failed to select a 'Meta Header' record in a small size of the screen.
        getDriver().manage().window().setSize(new org.openqa.selenium.Dimension(1920, 1200));
        getOperationOptions.toggleIncludeMetaHeader(metaHeader, randomBusinessContext);
        getOperationOptions.toggleIncludePaginationResponse(paginationResponse, randomBusinessContext);
        getOperationOptions.toggleMakeAsAnArray();

        ExpressBIEPage.OpenAPIExpressionPOSTOperationOptions postOperationOptions = openAPIExpressionOptions.togglePOSTOperationTemplate();
        postOperationOptions.toggleIncludeMetaHeader(metaHeader, randomBusinessContext);
        postOperationOptions.toggleMakeAsAnArray();

        expressBIEPage.selectPutEachSchemaInAnIndividualFile();

        File generatedBIEExpression = null;
        try {
            generatedBIEExpression = expressBIEPage.hitGenerateButton(ExpressBIEPage.ExpressionFormat.JSON, true);
            assertNotNull(generatedBIEExpression);
        } finally {
            if (generatedBIEExpression != null) {
                generatedBIEExpression.delete();
            }
        }
    }

    @Test
    @DisplayName("TC_5_6_TA_46")
    public void developer_can_include_bie_version_in_generated_xml_filename() {
        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);

        BusinessContextObject randomBusinessContext =
                getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(developer);
        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        ASCCPObject asccp = getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                "Sender. Sender", nonLatestRelease.getReleaseNumber());
        TopLevelASBIEPObject topLevelASBIEP = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), asccp, developer, "WIP");
        String version = "V1.0";
        topLevelASBIEP.setVersion(version);
        getAPIFactory().getBusinessInformationEntityAPI().updateTopLevelASBIEP(topLevelASBIEP);

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.selectBIEForExpression(topLevelASBIEP);
        expressBIEPage.toggleIncludeVersionInFilename();

        File generatedBIEExpression = null;
        try {
            String expectedFilename = asccp.getPropertyTerm() + "-" + version.replace(".", "_") + ".xsd";
            generatedBIEExpression = expressBIEPage.hitGenerateButton(ExpressBIEPage.ExpressionFormat.XML,
                    (filename) -> expectedFilename.equals(filename));
            assertNotNull(generatedBIEExpression);
        } finally {
            if (generatedBIEExpression != null) {
                generatedBIEExpression.delete();
            }
        }
    }

    @Test
    @DisplayName("TC_5_6_TA_47")
    public void developer_can_refresh_express_bie_page_and_still_select_meta_header_for_post_operation_template() {
        // we had an issue that the Meta-header does not listed in the dialog after refreashing the page

        AppUserObject developer = getAPIFactory().getAppUserAPI().createRandomDeveloperAccount(false);
        thisAccountWillBeDeletedAfterTests(developer);

        BusinessContextObject randomBusinessContext =
                getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(developer);
        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        ReleaseObject nonLatestRelease = getAPIFactory().getReleaseAPI().getReleaseByReleaseNumber(library, "10.6");
        ASCCPObject asccp = getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                "Sender. Sender", nonLatestRelease.getReleaseNumber());
        TopLevelASBIEPObject topLevelASBIEP = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), asccp, developer, "WIP");
        TopLevelASBIEPObject metaHeader = getAPIFactory().getBusinessInformationEntityAPI().generateRandomTopLevelASBIEP(
                Arrays.asList(randomBusinessContext), getAPIFactory().getCoreComponentAPI().getASCCPByDENAndReleaseNum(library, 
                        "Meta Header. Meta Header", nonLatestRelease.getReleaseNumber()), developer, "WIP");

        HomePage homePage = loginPage().signIn(developer.getLoginId(), developer.getPassword());
        ExpressBIEPage expressBIEPage = homePage.getBIEMenu().openExpressBIESubMenu();
        expressBIEPage.selectBIEForExpression(topLevelASBIEP);
        ExpressBIEPage.OpenAPIExpressionOptions openAPIExpressionOptions = expressBIEPage.selectOpenAPIExpression();
        openAPIExpressionOptions.selectJSONOpenAPIFormat();
        ExpressBIEPage.OpenAPIExpressionPOSTOperationOptions postOperationOptions = openAPIExpressionOptions.togglePOSTOperationTemplate();// TODO:
        // Failed to select a 'Meta Header' record in a small size of the screen.
        getDriver().manage().window().setSize(new org.openqa.selenium.Dimension(1920, 1200));
        postOperationOptions.toggleIncludeMetaHeader(metaHeader, randomBusinessContext);

        // Refresh
        expressBIEPage.openPage();
        expressBIEPage.selectBIEForExpression(topLevelASBIEP);
        openAPIExpressionOptions = expressBIEPage.selectOpenAPIExpression();
        openAPIExpressionOptions.selectJSONOpenAPIFormat();
        postOperationOptions = openAPIExpressionOptions.togglePOSTOperationTemplate();
        postOperationOptions.toggleIncludeMetaHeader(metaHeader, randomBusinessContext);

        File generatedBIEExpression = null;
        try {
            generatedBIEExpression = expressBIEPage.hitGenerateButton(ExpressBIEPage.ExpressionFormat.JSON);
            assertNotNull(generatedBIEExpression);
        } finally {
            if (generatedBIEExpression != null) {
                generatedBIEExpression.delete();
            }
        }
    }

    @AfterEach
    public void tearDown() {
        super.tearDown();

        // Delete random accounts
        this.randomAccounts.forEach(newUser -> {
            getAPIFactory().getAppUserAPI().deleteAppUserByLoginId(newUser.getLoginId());
        });
    }

}
