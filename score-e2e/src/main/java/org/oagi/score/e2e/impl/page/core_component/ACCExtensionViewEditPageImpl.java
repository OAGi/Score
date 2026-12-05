package org.oagi.score.e2e.impl.page.core_component;

import org.oagi.score.e2e.impl.PageHelper;
import org.oagi.score.e2e.impl.page.BasePageImpl;
import org.oagi.score.e2e.obj.ACCObject;
import org.oagi.score.e2e.obj.NamespaceObject;
import org.oagi.score.e2e.page.BasePage;
import org.oagi.score.e2e.page.core_component.ACCExtensionViewEditPage;
import org.oagi.score.e2e.page.core_component.SelectAssociationDialog;
import org.openqa.selenium.*;
import org.openqa.selenium.interactions.Actions;

import java.time.Duration;
import java.util.List;

import static java.time.Duration.ofMillis;
import static java.time.Duration.ofSeconds;
import static org.oagi.score.e2e.impl.PageHelper.*;

public class ACCExtensionViewEditPageImpl extends BasePageImpl implements ACCExtensionViewEditPage {

    public static final By CONTINUE_AMEND_BUTTON_IN_DIALOG_LOCATOR =
            By.xpath("//mat-dialog-container//span[contains(text(), \"Amend\")]//ancestor::button");
    public static final By CONTINUE_DELETE_BUTTON_IN_DIALOG_LOCATOR =
            By.xpath("//mat-dialog-container//span[contains(text(), \"Delete anyway\")]//ancestor::button");
    public static final By CONTINUE_UPDATE_ANYWAY_BUTTON_IN_DIALOG_LOCATOR =
            By.xpath("//mat-dialog-container//span[contains(text(), \"Update anyway\")]//ancestor::button");
    private static final By CORE_COMPONENT_FIELD_LOCATOR =
            By.xpath("//mat-label[contains(text(), \"Core Component\")]//ancestor::mat-form-field//input");
    private static final By RELEASE_FIELD_LOCATOR =
            By.xpath("//mat-label[contains(text(), \"Release\")]//ancestor::mat-form-field//input");
    private static final By REVISION_FIELD_LOCATOR =
            By.xpath("//mat-label[contains(text(), \"Revision\")]//ancestor::mat-form-field//input");
    private static final By STATE_FIELD_LOCATOR =
            By.xpath("//mat-label[contains(text(), \"State\")]//ancestor::mat-form-field//input");
    private static final By OWNER_FIELD_LOCATOR =
            By.xpath("//mat-label[contains(text(), \"Owner\")]//ancestor::mat-form-field//input");
    private static final By GUID_FIELD_LOCATOR =
            By.xpath("//mat-label[contains(text(), \"GUID\")]//ancestor::mat-form-field//input");
    private static final By DEN_FIELD_LOCATOR =
            By.xpath("//mat-label[contains(text(), \"DEN\")]//ancestor::mat-form-field//input");
    private static final By DEN_COMPONENT_LOCATOR =
            By.xpath("//mat-label[contains(text(), \"DEN\")]//ancestor::mat-form-field");
    private static final By OBJECT_CLASS_TERM_FIELD_LOCATOR =
            By.xpath("//*[contains(text(), \"Object Class Term\")]//ancestor::mat-form-field//input");
    private static final By NAMESPACE_FIELD_LOCATOR =
            By.xpath("//*[contains(text(), \"Namespace\")]//ancestor::mat-form-field//mat-select");
    private static final By EDITABLE_NAMESPACE_FIELD_LOCATOR =
            By.xpath("//*[contains(text(), \"Namespace\")]//ancestor::mat-form-field//mat-select"
                    + "[not(@aria-disabled = 'true') and not(@disabled)]");
    private static final By DEFINITION_SOURCE_FIELD_LOCATOR =
            By.xpath("//*[contains(text(), \"Definition Source\")]//ancestor::mat-form-field//input");
    private static final By DEFINITION_FIELD_LOCATOR =
            By.xpath("//textarea[@placeholder=\"Definition\"]");
    private static final By SEARCH_INPUT_TEXT_FIELD_LOCATOR =
            By.xpath("//div[contains(@class, \"tree-search-box\")]//mat-form-field//input[@type=\"search\"]");
    private static final By APPEND_PROPERTY_AT_LAST_OPTION_LOCATOR =
            By.xpath("//span[contains(text(), \"Append Property at Last\")]");
    private static final By UPDATE_BUTTON_LOCATOR =
            By.xpath("//span[contains(text(), \"Update\")]//ancestor::button[1]");
    private static final By DELETE_BUTTON_LOCATOR =
            By.xpath("//span[contains(text(), \"Delete\")]//ancestor::button[1]");
    private static final By MOVE_TO_QA_BUTTON_LOCATOR =
            By.xpath("//span[contains(text(), \"Move to QA\")]//ancestor::button[1]");
    private static final By BACK_TO_WIP_BUTTON_LOCATOR =
            By.xpath("//span[contains(text(), \"Back to WIP\")]//ancestor::button[1]");
    private static final By MOVE_TO_PRODUCTION_BUTTON_LOCATOR =
            By.xpath("//span[contains(text(), \"Move to Production\")]//ancestor::button[1]");
    private static final By AMEND_BUTTON_LOCATOR =
            By.xpath("//span[contains(text(), \"Amend\")]//ancestor::button[1]");

    private final ACCObject acc;

    public ACCExtensionViewEditPageImpl(BasePage parent, ACCObject acc) {
        super(parent);
        this.acc = acc;
    }

    @Override
    protected String getPageUrl() {
        return getConfig().getBaseUrl().resolve("/core_component/extension/" + this.acc.getAccManifestId()).toString();
    }

    @Override
    public boolean isOpened() {
        invisibilityOfLoadingContainerElement(getDriver());
        return super.isOpened();
    }

    @Override
    public void openPage() {
        String url = getPageUrl();
        getDriver().get(url);
        invisibilityOfLoadingContainerElement(getDriver());
        waitFor(ofSeconds(2L));
        assert "ACC".equals(getCoreComponentTypeFieldValue());
    }

    @Override
    public WebElement getTitle() {
        invisibilityOfLoadingContainerElement(getDriver());
        try {
            return visibilityOfElementLocated(PageHelper.wait(getDriver(), Duration.ofSeconds(15L), ofMillis(100L)),
                    By.xpath("//mat-tab-header//div[@class=\"mat-mdc-tab-labels\"]/div[contains(@class, \"mdc-tab\")][1]"));
        } catch (WebDriverException e) {
            return visibilityOfElementLocated(PageHelper.wait(getDriver(), Duration.ofSeconds(15L), ofMillis(100L)),
                    CORE_COMPONENT_FIELD_LOCATOR);
        }
    }

    @Override
    public WebElement getCoreComponentTypeField() {
        return visibilityOfElementLocated(getDriver(), CORE_COMPONENT_FIELD_LOCATOR);
    }

    @Override
    public String getCoreComponentTypeFieldValue() {
        return getText(getCoreComponentTypeField());
    }

    @Override
    public WebElement getReleaseField() {
        return visibilityOfElementLocated(getDriver(), RELEASE_FIELD_LOCATOR);
    }

    @Override
    public String getReleaseFieldValue() {
        return getText(getReleaseField());
    }

    @Override
    public WebElement getRevisionField() {
        return visibilityOfElementLocated(getDriver(), REVISION_FIELD_LOCATOR);
    }

    @Override
    public String getRevisionFieldValue() {
        return getText(getRevisionField());
    }

    @Override
    public WebElement getStateField() {
        return visibilityOfElementLocated(getDriver(), STATE_FIELD_LOCATOR);
    }

    @Override
    public String getStateFieldValue() {
        return getText(getStateField());
    }

    @Override
    public WebElement getOwnerField() {
        return visibilityOfElementLocated(getDriver(), OWNER_FIELD_LOCATOR);
    }

    @Override
    public String getOwnerFieldValue() {
        return getText(getOwnerField());
    }

    @Override
    public WebElement getGUIDField() {
        return visibilityOfElementLocated(getDriver(), GUID_FIELD_LOCATOR);
    }

    @Override
    public String getGUIDFieldValue() {
        return getText(getGUIDField());
    }

    @Override
    public WebElement getDENField() {
        return visibilityOfElementLocated(getDriver(), DEN_FIELD_LOCATOR);
    }

    @Override
    public String getDENFieldValue() {
        return getText(getDENField());
    }

    @Override
    public WebElement getObjectClassTermField() {
        return visibilityOfElementLocated(getDriver(), OBJECT_CLASS_TERM_FIELD_LOCATOR);
    }

    @Override
    public String getObjectClassTermFieldLabel() {
        return getObjectClassTermField().getAttribute("placeholder");
    }

    @Override
    public String getDENFieldLabel() {
        return visibilityOfElementLocated(getDriver(), DEN_COMPONENT_LOCATOR).findElement(By.tagName("mat-label")).getText();
    }

    @Override
    public String getObjectClassTermFieldValue() {
        return getText(getObjectClassTermField());
    }

    @Override
    public WebElement getNamespaceField() {
        return elementToBeClickable(getDriver(), NAMESPACE_FIELD_LOCATOR);
    }

    @Override
    public String getNamespaceFieldValue() {
        return getText(getNamespaceField());
    }

    @Override
    public void setNamespace(NamespaceObject namespace) {
        retry(() -> {
            selectRootNode();
            WebElement namespaceSelect = openNamespaceDropdown();
            try {
                sendKeys(PageHelper.matSelectSearchField(
                        PageHelper.wait(getDriver(), ofSeconds(2L), ofMillis(100L)), getDriver(), namespaceSelect),
                        namespace.getUri());
            } catch (TimeoutException | ElementNotInteractableException e) {
                // Some extension views render a plain namespace select without ngx-mat-select-search.
                // The target option is still selectable, so do not make the optional search input a
                // prerequisite for setting the namespace.
            }
            click(matSelectOption(getDriver(), namespaceSelect, namespace.getUri()));
        });
    }

    private void selectRootNode() {
        if (this.acc == null || this.acc.getDen() == null) {
            return;
        }
        // Click the label: the row also contains buttons that stop click propagation.
        click(elementToBeClickable(getDriver(), By.xpath(
                "//cdk-virtual-scroll-viewport//div[contains(@class, 'mat-tree-node')]"
                        + "/span[normalize-space(.) = " + xpathLiteral(this.acc.getDen()) + "]")));
        invisibilityOfLoadingContainerElement(getDriver());
        waitFor(ofMillis(500L));
    }

    private WebElement openNamespaceDropdown() {
        return openMatSelect(getDriver(), EDITABLE_NAMESPACE_FIELD_LOCATOR);
    }

    @Override
    public void setDefinition(String definition) {
        clear(getDefinitionField());
        sendKeys(getDefinitionField(), definition);
    }

    @Override
    public void hitDeleteButton() {
        retry(() -> click(getDeleteButton(true)));
        invisibilityOfLoadingContainerElement(getDriver());
        click(elementToBeClickable(getDriver(), CONTINUE_DELETE_BUTTON_IN_DIALOG_LOCATOR));
        waitFor(ofMillis(1000L));
    }

    @Override
    public WebElement getDeleteButton(boolean enabled) {
        if (enabled) {
            return elementToBeClickable(getDriver(), DELETE_BUTTON_LOCATOR);
        } else {
            return visibilityOfElementLocated(getDriver(), DELETE_BUTTON_LOCATOR);
        }
    }

    @Override
    public WebElement getNodeByPath(String path) {
        return retry(() -> goToNode(path));
    }

    @Override
    public WebElement getDefinitionSourceField() {
        return visibilityOfElementLocated(getDriver(), DEFINITION_SOURCE_FIELD_LOCATOR);
    }

    @Override
    public String getDefinitionSourceFieldValue() {
        return getText(getDefinitionSourceField());
    }

    @Override
    public WebElement getDefinitionField() {
        return visibilityOfElementLocated(getDriver(), DEFINITION_FIELD_LOCATOR);
    }

    @Override
    public String getDefinitionFieldValue() {
        return getText(getDefinitionField());
    }

    public WebElement getNodeByName(String name) {
        return elementToBeClickable(getDriver(), By.xpath(
                "//cdk-virtual-scroll-viewport//div[contains(@class, \"mat-tree-node\")][.//*[normalize-space(.) = \"" + name + "\" or contains(., \"" + name + "\")]]"));
    }

    @Override
    public WebElement getContextMenuIconByNodeName(String nodeName) {
        WebElement node = getNodeByName(nodeName);
        return getContextMenuIcon(node);
    }

    public WebElement getContextMenuIcon(WebElement node) {
        return node.findElement(By.xpath(".//mat-icon[contains(text(), \"more_vert\")]"));
    }

    @Override
    public SelectAssociationDialog appendPropertyAtLast(String path) {
        return retry(() -> {
            WebElement node = clickOnDropDownMenuByPath(path);
            try {
                click(elementToBeClickable(getDriver(), APPEND_PROPERTY_AT_LAST_OPTION_LOCATOR));
            } catch (TimeoutException e) {
                click(node);
                new Actions(getDriver()).sendKeys("O").perform();
                click(elementToBeClickable(getDriver(), APPEND_PROPERTY_AT_LAST_OPTION_LOCATOR));
            }
            SelectAssociationDialog selectAssociationDialog =
                    new SelectAssociationDialogImpl(this, "Append Property at Last");
            if (!selectAssociationDialog.isOpened()) {
                throw new WebDriverException("Select Association dialog is not opened");
            }
            return selectAssociationDialog;
        });
    }

    @Override
    public WebElement clickOnDropDownMenuByPath(String path) {
        WebElement node = goToNode(path);
        click(node);
        waitFor(ofMillis(500L));
        WebElement contextMenuIcon = getContextMenuIcon(node);
        click(getDriver(), contextMenuIcon);
        waitFor(ofMillis(500L));
        return node;
    }

    @Override
    public void validate(String path) {
        retry(() -> {
            clickOnDropDownMenuByPath(path);
            click(elementToBeClickable(getDriver(), By.id("cc-validate")));
        });
    }

    @Override
    public WebElement getSearchInputTextField() {
        return elementToBeClickable(PageHelper.wait(getDriver(), Duration.ofSeconds(30L), ofMillis(100L)),
                SEARCH_INPUT_TEXT_FIELD_LOCATOR);
    }

    @Override
    public WebElement getUpdateButton(boolean enabled) {
        if (enabled) {
            return elementToBeClickable(getDriver(), UPDATE_BUTTON_LOCATOR);
        } else {
            return visibilityOfElementLocated(getDriver(), UPDATE_BUTTON_LOCATOR);
        }
    }

    @Override
    public void hitUpdateButton() {
        retry(() -> click(getUpdateButton(true)));
        WebElement next = PageHelper.wait(getDriver(), ofSeconds(10L), ofMillis(100L)).until(driver -> {
            List<WebElement> dialogButtons = driver.findElements(CONTINUE_UPDATE_ANYWAY_BUTTON_IN_DIALOG_LOCATOR);
            if (!dialogButtons.isEmpty() && dialogButtons.get(0).isDisplayed() && dialogButtons.get(0).isEnabled()) {
                return dialogButtons.get(0);
            }
            List<WebElement> snackBars = driver.findElements(By.xpath("//simple-snack-bar/div"));
            if (!snackBars.isEmpty() && snackBars.get(0).isDisplayed()) {
                return snackBars.get(0);
            }
            return null;
        });
        if (!"div".equalsIgnoreCase(next.getTagName())) {
            click(next);
            invisibilityOfLoadingContainerElement(getDriver());
        }
        assert "Updated".equals(getSnackBarMessage(getDriver()));
    }

    private WebElement goToNode(String path) {
        WebElement searchInput = getSearchInputTextField();
        click(getDriver(), searchInput);
        retry(() -> {
            sendKeys(searchInput, path);
            if (!path.equals(getText(searchInput))) {
                throw new WebDriverException();
            }
        });
        searchInput.sendKeys(Keys.ENTER);
        // The tree search re-renders its input once the search ran, so the element held above can be detached.
        clear(getSearchInputTextField());
        // The keyboard shortcuts of the tree (such as "O" for its context menu) are ignored while the search input has the focus.
        ((JavascriptExecutor) getDriver()).executeScript("if (document.activeElement) { document.activeElement.blur(); }");

        String[] nodes = path.split("/");
        String nodeName = nodes[nodes.length - 1];
        return getNodeByName(nodeName);
    }

    @Override
    public WebElement getMoveToQAButton(boolean enabled) {
        if (enabled) {
            return elementToBeClickable(getDriver(), MOVE_TO_QA_BUTTON_LOCATOR);
        } else {
            return visibilityOfElementLocated(getDriver(), MOVE_TO_QA_BUTTON_LOCATOR);
        }
    }

    @Override
    public void moveToQA() {
        retry(() -> {
            click(getMoveToQAButton(true));
            click(elementToBeClickable(getDriver(), By.xpath(
                    "//mat-dialog-container//button[contains(., \"Update\")]")));
        });
        invisibilityOfLoadingContainerElement(getDriver());
        waitFor(ofMillis(2000L));
    }

    @Override
    public WebElement getBackToWIPButton(boolean enabled) {
        if (enabled) {
            return elementToBeClickable(getDriver(), BACK_TO_WIP_BUTTON_LOCATOR);
        } else {
            return visibilityOfElementLocated(getDriver(), BACK_TO_WIP_BUTTON_LOCATOR);
        }
    }

    @Override
    public void backToWIP() {
        retry(() -> {
            click(getBackToWIPButton(true));
            click(elementToBeClickable(getDriver(), By.xpath(
                    "//mat-dialog-container//button[contains(., \"Update\")]")));
        });
        invisibilityOfLoadingContainerElement(getDriver());
        waitFor(ofMillis(2000L));
    }

    @Override
    public WebElement getMoveToProductionButton(boolean enabled) {
        if (enabled) {
            return elementToBeClickable(getDriver(), MOVE_TO_PRODUCTION_BUTTON_LOCATOR);
        } else {
            return visibilityOfElementLocated(getDriver(), MOVE_TO_PRODUCTION_BUTTON_LOCATOR);
        }
    }

    @Override
    public void moveToProduction() {
        retry(() -> {
            click(getMoveToProductionButton(true));
            click(elementToBeClickable(getDriver(), By.xpath(
                    "//mat-dialog-container//button[contains(., \"Update\")]")));
        });
        invisibilityOfLoadingContainerElement(getDriver());
        waitFor(ofMillis(2000L));
    }

    @Override
    public WebElement getAmendButton(boolean enabled) {
        if (enabled) {
            return elementToBeClickable(getDriver(), AMEND_BUTTON_LOCATOR);
        } else {
            return visibilityOfElementLocated(getDriver(), AMEND_BUTTON_LOCATOR);
        }
    }

    @Override
    public void hitAmendButton() {
        click(getAmendButton(true));
        click(elementToBeClickable(getDriver(), CONTINUE_AMEND_BUTTON_IN_DIALOG_LOCATOR));
        invisibilityOfLoadingContainerElement(getDriver());
        waitFor(Duration.ofMillis(500L));
        assert "Amended".equals(getSnackBarMessage(getDriver()));
    }

    private WebElement getInputFieldByName(String name) {
        return visibilityOfElementLocated(getDriver(), By.xpath(
                "//*[contains(text(), \"" + name + "\")]//ancestor::div[1]//input"));
    }

    @Override
    public ACCPanel getACCPanel(WebElement accNode) {
        return retry(() -> {
            click(accNode);
            waitFor(ofMillis(500L));
            return new ACCPanelImpl("(//div[contains(@class, \"tree-detail-panel\")])[1]");
        });
    }

    private class ACCPanelImpl implements ACCPanel {

        private final String baseXPath;

        public ACCPanelImpl(String baseXPath) {
            this.baseXPath = baseXPath;
        }

        @Override
        public WebElement getCoreComponentField() {
            return getInputFieldByName(baseXPath, "Core Component");
        }

        @Override
        public WebElement getReleaseField() {
            return getInputFieldByName(baseXPath, "Release");
        }

        @Override
        public WebElement getRevisionField() {
            return getInputFieldByName(baseXPath, "Revision");
        }

        @Override
        public WebElement getStateField() {
            return getInputFieldByName(baseXPath, "State");
        }

        @Override
        public WebElement getOwnerField() {
            return getInputFieldByName(baseXPath, "Owner");
        }

        @Override
        public WebElement getGUIDField() {
            return getInputFieldByName(baseXPath, "GUID");
        }

        @Override
        public WebElement getDENField() {
            return getInputFieldByName(baseXPath, "DEN");
        }

        @Override
        public WebElement getObjectClassTermField() {
            return getInputFieldByName(baseXPath, "Object Class Term");
        }

        @Override
        public void setObjectClassTerm(String objectClassTerm) {
            sendKeys(getObjectClassTermField(), objectClassTerm);
        }

        @Override
        public WebElement getComponentTypeSelectField() {
            return getSelectFieldByName(baseXPath, "Component Type");
        }

        @Override
        public void setComponentType(String componentType) {
            click(getComponentTypeSelectField());
            waitFor(ofMillis(1000L));
            WebElement option = elementToBeClickable(getDriver(), By.xpath(
                    "//span[contains(text(), \"" + componentType + "\")]//ancestor::mat-option"));
            click(option);
            waitFor(ofMillis(1000L));
            assert getText(getComponentTypeSelectField()).equals(componentType);
        }

        @Override
        public WebElement getAbstractCheckbox() {
            return getCheckboxByName(baseXPath, "Abstract");
        }

        private WebElement getCheckboxByName(String baseXPath, String name) {
            return visibilityOfElementLocated(getDriver(), By.xpath(
                    baseXPath + "//*[contains(., \"" + name + "\")]//ancestor::mat-checkbox[1]"));
        }

        @Override
        public WebElement getDeprecatedCheckbox() {
            return getCheckboxByName(baseXPath, "Deprecated");
        }

        @Override
        public WebElement getNamespaceSelectField() {
            return getSelectFieldByName(baseXPath, "Namespace");
        }

        @Override
        public void setNamespace(String namespace) {
            click(getNamespaceSelectField());
            waitFor(ofMillis(1000L));
            WebElement option = elementToBeClickable(getDriver(), By.xpath(
                    "//span[contains(text(), \"" + namespace + "\")]//ancestor::mat-option"));
            click(option);
            waitFor(ofMillis(1000L));
            assert getText(getNamespaceSelectField()).equals(namespace);
        }

        @Override
        public WebElement getDefinitionSourceField() {
            return getInputFieldByName(baseXPath, "Definition Source");
        }

        @Override
        public WebElement getDefinitionField() {
            return getTextAreaFieldByName(baseXPath, "Definition");
        }

        private WebElement getTextAreaFieldByName(String baseXPath, String name) {
            return visibilityOfElementLocated(getDriver(), By.xpath(
                    baseXPath + "//textarea[@placeholder=\"" + name + "\"]"));
        }

        private WebElement getSelectFieldByName(String baseXPath, String name) {
            return visibilityOfElementLocated(getDriver(), By.xpath(
                    baseXPath + "//*[contains(text(), \"" + name + "\")]//ancestor::div[1]/mat-select"));
        }

        private WebElement getInputFieldByName(String baseXPath, String name) {
            return visibilityOfElementLocated(getDriver(), By.xpath(
                    baseXPath + "//*[contains(text(), \"" + name + "\")]//ancestor::div[1]//input"));
        }
    }


}
