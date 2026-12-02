package org.oagi.score.e2e.TS_24_EndUserBIEManagement;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.oagi.score.e2e.BaseTest;
import org.oagi.score.e2e.condition.DisabledIfBusinessTermProperty;
import org.oagi.score.e2e.menu.BIEMenu;
import org.oagi.score.e2e.obj.*;
import org.oagi.score.e2e.page.HomePage;
import org.oagi.score.e2e.page.bie.*;
import org.openqa.selenium.WebElement;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static java.time.Duration.ofMillis;
import static java.time.Duration.ofSeconds;
import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.*;
import static org.oagi.score.e2e.AssertionHelper.assertChecked;
import static org.oagi.score.e2e.impl.PageHelper.*;

@Execution(ExecutionMode.CONCURRENT)
public class TC_24_4_CopyBIE extends BaseTest {
    private final List<AppUserObject> randomAccounts = new ArrayList<>();

    @BeforeEach
    public void init() {
        super.init();
    }

    @AfterEach
    public void tearDown() {
        super.tearDown();

        // Delete random accounts
        this.randomAccounts.forEach(randomAccount -> {
            getAPIFactory().getAppUserAPI().deleteAppUserByLoginId(randomAccount.getLoginId());
        });
    }

    private void thisAccountWillBeDeletedAfterTests(AppUserObject appUser) {
        this.randomAccounts.add(appUser);
    }

    @Test
    @DisplayName("TC_24_4_TA_1")
    @DisabledIfBusinessTermProperty(value = false)
    public void end_user_copy_bie_copies_assigned_business_terms_on_asbie_and_bbie() {
        AppUserObject endUser = getAPIFactory().getAppUserAPI().createRandomEndUserAccount(false);
        thisAccountWillBeDeletedAfterTests(endUser);

        String releaseNumber = "10.8.8";
        LibraryObject library = getAPIFactory().getLibraryAPI().getLibraryByName("connectSpec");
        ASCCPObject asccp = getAPIFactory().getCoreComponentAPI()
                .getASCCPByDENAndReleaseNum(library, "Change Acknowledge Shipment Status. Change Acknowledge Shipment Status", releaseNumber);

        BusinessContextObject sourceContext =
                getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(endUser);
        BusinessContextObject copiedContext =
                getAPIFactory().getBusinessContextAPI().createRandomBusinessContext(endUser);
        TopLevelASBIEPObject sourceBIE = getAPIFactory().getBusinessInformationEntityAPI()
                .generateRandomTopLevelASBIEP(Collections.singletonList(sourceContext), asccp, endUser, "WIP");

        BusinessTermObject asbieTerm = getAPIFactory().getBusinessTermAPI().createRandomBusinessTerm(endUser);
        BusinessTermObject bbieTerm = getAPIFactory().getBusinessTermAPI().createRandomBusinessTerm(endUser);
        String asbiePath = "/Change Acknowledge Shipment Status/Application Area";
        String bbiePath = "/Change Acknowledge Shipment Status/System Environment Code";
        String asbieTypeCode = "ASBIE_TC";
        String bbieTypeCode = "BBIE_TC";

        HomePage homePage = loginPage().signIn(endUser.getLoginId(), endUser.getPassword());
        BIEMenu bieMenu = homePage.getBIEMenu();
        EditBIEPage editBIEPage = bieMenu.openViewEditBIESubMenu().openEditBIEPage(sourceBIE);

        EditBIEPage.ASBIEPanel asbiePanel = editBIEPage.getASBIEPanel(editBIEPage.getNodeByPath(asbiePath));
        if (!isChecked(asbiePanel.getUsedCheckbox())) {
            asbiePanel.toggleUsed();
        }
        asbiePanel.setRemark("Source ASBIE remark");
        editBIEPage.hitUpdateButton();

        asbiePanel = editBIEPage.getASBIEPanel(editBIEPage.getNodeByPath(asbiePath));
        BieBusinessTermAssignDialog asbieAssignDialog = asbiePanel.openBusinessTermAssignDialog();
        asbieAssignDialog.setSearchBusinessTerm(asbieTerm.getBusinessTerm());
        asbieAssignDialog.hitSearch();
        click(asbieAssignDialog.getRowCheckboxByTerm(asbieTerm.getBusinessTerm()));
        asbieAssignDialog.setTypeCode(asbieTypeCode);
        asbieAssignDialog.hitAssign();

        asbiePanel = editBIEPage.getASBIEPanel(editBIEPage.getNodeByPath(asbiePath));
        WebElement asbieChip = asbiePanel.getBusinessTermChipByTerm(asbieTerm.getBusinessTerm());
        assertNotNull(asbieChip);
        asbiePanel.clickPreferredStar(asbieChip);
        await().atMost(ofSeconds(10L)).pollInterval(ofMillis(300L)).until(() -> {
            EditBIEPage.ASBIEPanel panel = editBIEPage.getASBIEPanel(editBIEPage.getNodeByPath(asbiePath));
            return panel.isChipPreferred(panel.getBusinessTermChipByTerm(asbieTerm.getBusinessTerm()));
        });

        EditBIEPage.BBIEPanel bbiePanel = editBIEPage.getBBIEPanel(editBIEPage.getNodeByPath(bbiePath));
        bbiePanel.toggleUsed();
        editBIEPage.hitUpdateButton();

        bbiePanel = editBIEPage.getBBIEPanel(editBIEPage.getNodeByPath(bbiePath));
        BieBusinessTermAssignDialog bbieAssignDialog = bbiePanel.openBusinessTermAssignDialog();
        bbieAssignDialog.setSearchBusinessTerm(bbieTerm.getBusinessTerm());
        bbieAssignDialog.hitSearch();
        click(bbieAssignDialog.getRowCheckboxByTerm(bbieTerm.getBusinessTerm()));
        bbieAssignDialog.setTypeCode(bbieTypeCode);
        bbieAssignDialog.hitAssign();

        CopyBIEForSelectBusinessContextsPage copyContextsPage = bieMenu.openCopyBIESubMenu();
        CopyBIEForSelectBIEPage copySelectBIEPage = copyContextsPage.next(Collections.singletonList(copiedContext));
        copySelectBIEPage.setOwner(endUser.getLoginId());
        ViewEditBIEPage viewEditBIEPage = copySelectBIEPage.copyBIE(asccp.getDen(), releaseNumber);

        waitFor(ofMillis(2000L));
        viewEditBIEPage.showAdvancedSearchPanel();
        viewEditBIEPage.setBusinessContext(copiedContext.getName());
        AtomicReference<WebElement> copiedRowRef = new AtomicReference<>();
        await().atMost(ofSeconds(60L)).pollInterval(ofSeconds(1L)).ignoreExceptions().until(() -> {
            viewEditBIEPage.hitSearchButton();
            WebElement tr = viewEditBIEPage.getTableRecordByValue(asccp.getDen());
            if (tr != null) {
                copiedRowRef.set(tr);
                return true;
            }
            return false;
        });

        EditBIEPage copiedEditPage = viewEditBIEPage.openEditBIEPage(copiedRowRef.get());

        EditBIEPage.ASBIEPanel copiedAsbiePanel = copiedEditPage.getASBIEPanel(copiedEditPage.getNodeByPath(asbiePath));
        assertChecked(copiedAsbiePanel.getUsedCheckbox());
        WebElement copiedAsbieChip = copiedAsbiePanel.getBusinessTermChipByTerm(asbieTerm.getBusinessTerm());
        assertNotNull(copiedAsbieChip, "Copied ASBIE should retain assigned business term");
        assertTrue(copiedAsbiePanel.isChipPreferred(copiedAsbieChip),
                "Copied ASBIE business term should preserve Preferred indicator");
        assertEquals(asbieTypeCode, copiedAsbiePanel.getChipTypeCode(copiedAsbieChip),
                "Copied ASBIE business term should preserve Type Code");

        EditBIEPage.BBIEPanel copiedBbiePanel = copiedEditPage.getBBIEPanel(copiedEditPage.getNodeByPath(bbiePath));
        assertChecked(copiedBbiePanel.getUsedCheckbox());
        WebElement copiedBbieChip = copiedBbiePanel.getBusinessTermChipByTerm(bbieTerm.getBusinessTerm());
        assertNotNull(copiedBbieChip, "Copied BBIE should retain assigned business term");
        assertFalse(copiedBbiePanel.isChipPreferred(copiedBbieChip),
                "Copied BBIE business term should preserve non-Preferred indicator");
        assertEquals(bbieTypeCode, copiedBbiePanel.getChipTypeCode(copiedBbieChip),
                "Copied BBIE business term should preserve Type Code");

        EditBIEPage reopenedSourcePage = bieMenu.openViewEditBIESubMenu().openEditBIEPage(sourceBIE);
        EditBIEPage.ASBIEPanel sourceAsbiePanel = reopenedSourcePage.getASBIEPanel(reopenedSourcePage.getNodeByPath(asbiePath));
        WebElement sourceAsbieChip = sourceAsbiePanel.getBusinessTermChipByTerm(asbieTerm.getBusinessTerm());
        assertNotNull(sourceAsbieChip, "Source ASBIE should retain its assigned business term");
        assertTrue(sourceAsbiePanel.isChipPreferred(sourceAsbieChip));
        assertEquals(asbieTypeCode, sourceAsbiePanel.getChipTypeCode(sourceAsbieChip));

        EditBIEPage.BBIEPanel sourceBbiePanel = reopenedSourcePage.getBBIEPanel(reopenedSourcePage.getNodeByPath(bbiePath));
        WebElement sourceBbieChip = sourceBbiePanel.getBusinessTermChipByTerm(bbieTerm.getBusinessTerm());
        assertNotNull(sourceBbieChip, "Source BBIE should retain its assigned business term");
        assertFalse(sourceBbiePanel.isChipPreferred(sourceBbieChip));
        assertEquals(bbieTypeCode, sourceBbiePanel.getChipTypeCode(sourceBbieChip));
    }
}
