package org.oagi.score.e2e.page.bie;

import org.oagi.score.e2e.obj.BusinessContextObject;
import org.oagi.score.e2e.obj.TopLevelASBIEPObject;
import org.oagi.score.e2e.page.Page;
import org.oagi.score.e2e.page.business_term.AssignBusinessTermBTPage;
import org.oagi.score.e2e.page.business_term.BusinessTermAssignmentPage;
import org.oagi.score.e2e.page.core_component.ACCExtensionViewEditPage;
import org.openqa.selenium.WebElement;

import java.util.List;

/**
 * An interface of 'Edit BIE' page.
 */
public interface EditBIEPage extends Page {

    /**
     * Return the UI element of the input text field for searching nodes.
     *
     * @return the UI element of the input text field for searching nodes
     */
    WebElement getSearchInputTextField();


    /**
     * Return the UI element of the 'Search' button.
     *
     * @return the UI element of the 'Search' button
     */

    WebElement getDeprecatedFlag();

    WebElement getSearchButton();

    /**
     * Return the UI element of the 'Context Menu' icon for the node.
     *
     * @param nodeName Node name
     * @return the UI element of the 'Context Menu' icon
     */
    WebElement getContextMenuIconByNodeName(String nodeName);

    /**
     * Click the drop-down menu to open the context menu on the node.
     *
     * @param path the path of the node
     * @return node UI element
     */
    WebElement clickOnDropDownMenuByPath(String path);

    /**
     * Click the drop-down menu to open the context menu on the node.
     *
     * @param path the path of the node
     * @param dataLevel the level of the node
     * @return node UI element
     */
    WebElement clickOnDropDownMenuByPathAndLevel(String path, int dataLevel);

    /**
     * Return the Top-level ASBIEP.
     *
     * @return the Top-level ASBIEP
     */
    TopLevelASBIEPObject getTopLevelASBIEP();

    /**
     * Return the panel for 'Top-Level ASBIEP' node.
     *
     * @return 'Top-Level ASBIEP' node panel
     */
    TopLevelASBIEPPanel getTopLevelASBIEPPanel();

    /**
     * Return {@code true} if the BIE-root 'OpenAPI Document Information' panel (Issue #1519) is shown for the
     * currently selected node, otherwise {@code false}. The panel surfaces only on the BIE root and only when
     * at least one OpenAPI Document exists.
     *
     * @return {@code true} if the 'OpenAPI Document Information' panel is displayed, otherwise {@code false}
     */
    boolean isOpenAPIDocumentInformationPanelDisplayed();

    /**
     * Expand and return the BIE-root 'OpenAPI Document Information' panel (Issue #1519).
     *
     * @return the 'OpenAPI Document Information' panel
     */
    OpenAPIDocumentInformationPanel openOpenAPIDocumentInformationPanel();

    /**
     * Expand the tree using the given node name.
     *
     * @param nodeName node name
     */
    void expandTree(String nodeName);

    /**
     * Return the UI element of the tree node by the node path.
     *
     * @param path the node path
     * @return the UI element of the tree node
     */
    WebElement getNodeByPath(String path);

    /**
     * Return the UI element of the tree node by the node path.
     *
     * @param path the node path
     * @param retry the number of retry
     * @return the UI element of the tree node
     */
    WebElement getNodeByPath(String path, int retry);

    /**
     * Return the tree-node 'Used' checkbox (the {@code bie-checkbox} rendered next to the
     * expand/collapse chevron) for the given tree node. This is the checkbox whose misclick
     * issue #1755 guards against.
     *
     * @param node the tree node (as returned by {@link #getNodeByPath(String)})
     * @return the UI element of the tree-node 'Used' checkbox
     */
    WebElement getUsedCheckboxAtNode(WebElement node);

    /**
     * Return {@code true} if the node is deprecated, otherwise {@code false}.
     *
     * @param node the node
     * @return {@code true} if the node is deprecated, otherwise {@code false}
     */
    boolean isDeprecated(WebElement node);

    /**
     * Return the UI element of the 'Settings' icon.
     *
     * @return the UI element of the 'Settings' icon
     */
    WebElement getSettingIcon();

    /**
     * Return the UI element of the 'Hide Cardinality' checkbox.
     *
     * @return the UI element of the 'Hide Cardinality' checkbox
     */
    WebElement getHideCardinalityCheckbox();

    /**
     * Toggle the 'Hide Cardinality' checkbox
     */
    void toggleHideCardinality();

    /**
     * Return the UI element of the 'Hide Unused' checkbox.
     *
     * @return the UI element of the 'HHide Unused' checkbox
     */
    WebElement getHideUnusedCheckbox();

    /**
     * Toggle the 'Hide Unused' checkbox
     */
    void toggleHideUnused();

    /**
     * Return the UI element of the 'Update' button.
     *
     * @param enabled {@code true} if the button should be enabled, otherwise {@code false}
     * @return the UI element of the 'Update' button
     */
    WebElement getUpdateButton(boolean enabled);

    /**
     * Hit the 'Update' button.
     *
     * @throws AssertionError if updating fails.
     */
    void hitUpdateButton();

    /**
     * Return the UI element of the 'Move to QA' button.
     *
     * @param enabled {@code true} if the button should be enabled, otherwise {@code false}
     * @return the UI element of the 'Move to QA' button
     */
    WebElement getMoveToQAButton(boolean enabled);

    /**
     * Make the BIE to the QA state. It works only if the BIE is in the WIP state and the 'Update' button is disabled.
     *
     * @throws org.openqa.selenium.TimeoutException if the BIE is not in the WIP state or the 'Update' button is enabled.
     */
    void moveToQA();

    /**
     * Return the UI element of the 'Back to WIP' button.
     *
     * @param enabled {@code true} if the button should be enabled, otherwise {@code false}
     * @return the UI element of the 'Back to WIP' button
     */
    WebElement getBackToWIPButton(boolean enabled);

    /**
     * Make the BIE back to the WIP state. It works only if the BIE is in the QA state.
     *
     * @throws org.openqa.selenium.TimeoutException if the BIE is not in the QA state.
     */
    void backToWIP();

    /**
     * Return the UI element of the 'Move to Production' button.
     *
     * @param enabled {@code true} if the button should be enabled, otherwise {@code false}
     * @return the UI element of the 'Move to Production' button
     */
    WebElement getMoveToProductionButton(boolean enabled);

    /**
     * Make the BIE to the Production state. It works only if the BIE is in the QA state.
     *
     * @throws org.openqa.selenium.TimeoutException if the BIE is not in the QA state.
     */
    void moveToProduction();

    void enableChildren(String path);

    void setChildrenMaxCardinalityToOne(String path);

    /**
     * Make the local user extension on the 'Extension' node.
     *
     * @param path the path of the 'Extension' node.
     * @return the local user extension page
     */
    ACCExtensionViewEditPage extendBIELocallyOnNode(String path);

    /**
     * Make the global user extension on the 'Extension' node.
     *
     * @param path the path of the 'Extension' node.
     * @return the global user extension page
     */
    ACCExtensionViewEditPage extendBIEGloballyOnNode(String path);

    /**
     * Retain Reused BIE information on the node
     *
     * @param path the path of the Reused BIE node.
     * @return the EditBIEPage
     */
    void retainReusedBIEOnNode(String path);

    /**
     * Create a top level BIE for the selected ASBIE node
     *
     * @param path the path of the ASBIE node
     * @return the ViewEditBIEPage
     */
    void MakeBIEReusableOnNode(String path);

    /**
     * Return the attention message in the warning dialog.
     * This happens when the user attempts to make the user extension,
     * but another user is working on that extension.
     *
     * @return the attention message in the warning dialog
     */
    String getAttentionDialogMessage();

    /**
     * Continue to extend the 'Extension' BIE after it gets the attention message.
     *
     * @return the local/global user extension page
     * @see #getAttentionDialogMessage()
     */
    ACCExtensionViewEditPage continueToExtendBIEOnNode();

    void getExtendBIELocallyOnNode(String path);

    SelectProfileBIEToReuseDialog reuseBIEOnNode(String path);

    SelectProfileBIEToReuseDialog reuseBIEOnNodeAndLevel(String path, int dataLevel);

    SelectBaseProfileBIEDialog openUseBaseBIEDialog();

    SelectProfileBIEToReuseDialog openOverrideBaseReusedBIEDialog(String path);

    ASBIEPanel getASBIEPanel(WebElement asccpNode);

    BBIEPanel getBBIEPanel(WebElement bccpNode);

    BBIESCPanel getBBIESCPanel(WebElement bdtScNode);

    /**
     * An interface of the panel for 'Top-Level ASBIEP' node.
     */
    interface TopLevelASBIEPPanel {

        /** Return the root-level Inverse Mode checkbox, when the global feature is enabled. */
        WebElement getInverseModeCheckbox();

        /** Toggle the root-level Inverse Mode checkbox. */
        void toggleInverseMode();

        /**
         * Return the UI element of the 'Release' field.
         *
         * @return the UI element of the 'Release' field
         */
        WebElement getReleaseField();

        /**
         * Return the UI element of the 'State' field.
         *
         * @return the UI element of the 'State' field
         */
        WebElement getStateField();

        /**
         * Return the UI element of the 'Owner' field.
         *
         * @return the UI element of the 'Owner' field
         */
        WebElement getOwnerField();

        /**
         * Return the UI element of the 'Business Context' input field.
         *
         * @return the UI element of the 'Business Context' input field
         */
        WebElement getBusinessContextInputField();

        /**
         * Return the UI elements of the 'Business Context' list.
         *
         * @return the UI elements of the 'Business Context' list
         */
        List<WebElement> getBusinessContextList();

        /**
         * Add a business context.
         *
         * @param businessContext a business context
         */
        void addBusinessContext(BusinessContextObject businessContext);

        /**
         * Add a business context by name.
         *
         * @param businessContextName a business context name
         */
        void addBusinessContext(String businessContextName);

        /**
         * Remove a business context.
         *
         * @param businessContext a business context
         */
        void removeBusinessContext(BusinessContextObject businessContext);

        /**
         * Remove a business context by name.
         *
         * @param businessContextName a business context name
         */
        void removeBusinessContext(String businessContextName);

        /**
         * Return the UI element of the 'Business Term' field.
         *
         * @return the UI element of the 'Business Term' field
         */
        WebElement getBusinessTermField();

        /**
         * Set the business term to the 'Business Term' field.
         *
         * @param businessTerm business term
         */
        void setBusinessTerm(String businessTerm);

        /**
         * Return the UI element of the 'Remark' field.
         *
         * @return the UI element of the 'Remark' field
         */
        WebElement getRemarkField();

        /**
         * Set the remark to the 'Remark' field.
         *
         * @param remark remark
         */
        void setRemark(String remark);

        /**
         * Return the UI element of the 'Version' field.
         *
         * @return the UI element of the 'Version' field
         */
        WebElement getVersionField();

        /**
         * Set the version to the 'Version' field.
         *
         * @param version version
         */
        void setVersion(String version);

        /**
         * Return the UI element of the synchronization hint below the 'Version' field.
         *
         * @return the UI element of the version sync {@code mat-hint}
         */
        WebElement getVersionSyncHint();

        /**
         * Return the UI element of the 'Status' field.
         *
         * @return the UI element of the 'Status' field
         */
        WebElement getStatusField();

        /**
         * Set the status to the 'Status' field.
         *
         * @param status status
         */
        void setStatus(String status);

        /**
         * Return the UI element of the 'Context Definition' field.
         *
         * @return the UI element of the 'Context Definition' field
         */
        WebElement getContextDefinitionField();

        /**
         * Set the context definition to the 'Context Definition' field.
         *
         * @param contextDefinition context definition
         */
        void setContextDefinition(String contextDefinition);

        /**
         * Return the UI element of the 'Component Definition' field.
         *
         * @return the UI element of the 'Component Definition' field
         */
        WebElement getComponentDefinitionField();

        /**
         * Return the UI element of the 'Type Definition' field.
         *
         * @return the UI element of the 'Type Definition' field
         */
        WebElement getTypeDefinitionField();

        /**
         * Return the UI element of the 'Reset detail' button.
         *
         * @return the UI element of the 'Reset detail' button
         */
        WebElement getResetDetailButton();

        /**
         * Reset detail
         */
        void resetDetail();

        /**
         * Retrieves the TopLevelASBIEP Panel associated with the base of this top-level ASBIEP.
         *
         * @return the {@link TopLevelASBIEPPanel} representing the base of this top-level ASBIEP
         */
        TopLevelASBIEPPanel getBaseTopLevelASBIEPPanel();

    }

    /**
     * An interface of the BIE-root 'OpenAPI Document Information' panel (Issue #1519).
     *
     * <p>The panel surfaces the cross-document union of a BIE's OpenAPI bindings (one card per binding) and
     * lets the user add, edit, and remove them in place. Every edit flows through the SAME backend endpoints
     * as the OpenAPI Document editor, so a change made here has the identical effect on the database (and the
     * generated OpenAPI document) as the same change made on the OpenAPI Document screen.</p>
     */
    interface OpenAPIDocumentInformationPanel {

        /**
         * Return {@code true} if the empty-state message ("This BIE is not used in any OpenAPI Document yet.")
         * is shown — i.e. the BIE has no binding yet.
         *
         * @return {@code true} if the empty state is shown, otherwise {@code false}
         */
        boolean isEmptyStateDisplayed();

        /**
         * Return {@code true} if the header '+' (Add to an OpenAPI Document) button is present.
         *
         * @return {@code true} if the add button is present, otherwise {@code false}
         */
        boolean isAddButtonDisplayed();

        /**
         * Return the number of binding cards currently rendered.
         *
         * @return the number of binding cards
         */
        int getBindingCardCount();

        /**
         * Return the binding card whose document chip links to the given OpenAPI Document id.
         *
         * @param oasDocId the OpenAPI Document id
         * @return the binding card element
         */
        WebElement getBindingCard(java.math.BigInteger oasDocId);

        /**
         * Return the binding card whose Operation ID field equals the given value.
         *
         * @param operationId the Operation ID
         * @return the binding card element
         */
        WebElement getBindingCardByOperationId(String operationId);

        /**
         * Return every binding card currently rendered, in document order. Unlike {@link #getBindingCard}
         * (keyed by document id) and {@link #getBindingCardByOperationId}, this returns ALL cards — needed
         * when one OpenAPI Document contributes more than one card that cannot be told apart by either key,
         * e.g. the legacy split-operation shape where an endpoint's Request and Response live on two separate
         * operations that share a single document, Operation ID, and (Resource Name, Verb) (Issue #1757).
         *
         * @return all binding cards
         */
        java.util.List<WebElement> getBindingCards();

        /**
         * Return the document chip text (title [· version]) of a binding card.
         *
         * @param card the binding card
         * @return the document chip text
         */
        String getDocumentChipText(WebElement card);

        String getVerb(WebElement card);

        void setVerb(WebElement card, String verb);

        String getMessageBody(WebElement card);

        void setMessageBody(WebElement card, String messageBody);

        String getResourceName(WebElement card);

        void setResourceName(WebElement card, String resourceName);

        /**
         * Return the inline duplicate-body error on the Resource Name field (empty if none).
         *
         * @param card the binding card
         * @return the error text, or an empty string
         */
        String getResourceNameError(WebElement card);

        String getOperationId(WebElement card);

        void setOperationId(WebElement card, String operationId);

        /**
         * Return the inline error on the Operation ID field (empty if none).
         *
         * @param card the binding card
         * @return the error text, or an empty string
         */
        String getOperationIdError(WebElement card);

        String getTag(WebElement card);

        void setTag(WebElement card, String tag);

        boolean isArrayChecked(WebElement card);

        void setArray(WebElement card, boolean checked);

        boolean isSuppressRootChecked(WebElement card);

        void setSuppressRoot(WebElement card, boolean checked);

        /**
         * Return the selected 'Error Response' body-type label of a binding card (Issue #1347).
         *
         * @param card the binding card
         * @return the error-response body-type label
         */
        String getErrorResponseBodyType(WebElement card);

        /**
         * Set the 'Error Response' body type of a binding card (Issue #1347).
         *
         * @param card  the binding card
         * @param label the body-type label ('No Response Body', 'IETF Problem Details', 'OAGi Confirm Message')
         */
        void setErrorResponseBodyType(WebElement card, String label);

        /**
         * Return {@code true} if the per-card amber "A Request Body on a DELETE operation is ignored in
         * OpenAPI 3.0 ..." warning (Issue #1610) is shown on the given binding card. It appears only when
         * the binding is a {@code DELETE} + {@code Request} and its owning OpenAPI Document targets an OpenAPI
         * version earlier than 3.1. The warning is read-only on the BIE screen — the OpenAPI Version is
         * changed on the OpenAPI Document screen.
         *
         * @param card the binding card
         * @return {@code true} if the DELETE-body warning is displayed on the card, otherwise {@code false}
         */
        boolean isDeleteRequestBodyIgnoredWarningDisplayed(WebElement card);

        /**
         * Unbind a binding (the per-card '−'): removes this BIE from that operation, confirming the dialog.
         *
         * @param card the binding card
         */
        void unbind(WebElement card);

        /**
         * Open the header '+' 'Add to OpenAPI Document' dialog.
         *
         * @return the add dialog
         */
        BieOpenAPIDocumentAddDialog openAddDialog();

        /**
         * Return {@code true} if the 'Update OpenAPI Information' button is enabled.
         *
         * @return {@code true} if enabled, otherwise {@code false}
         */
        boolean isUpdateButtonEnabled();

        /**
         * Click the 'Update OpenAPI Information' button and wait for the success snackbar.
         */
        void hitUpdateButton();
    }

    /**
     * Return the Reused ASBIE Panel
     *
     * @param asccpNode ASCCP node
     * @return the Reused ASBIE Panel
     */
    ReusedASBIEPanel getReusedASBIEPanel(WebElement asccpNode);

    interface ASBIEPanel {

        BusinessTermAssignmentPage clickShowBusinessTermsButton();

        AssignBusinessTermBTPage clickAssignBusinessTermButton();

        /**
         * Return the UI element of the 'Used' checkbox.
         *
         * @return the UI element of the 'Used' checkbox
         */
        WebElement getUsedCheckbox();

        void toggleUsed();

        /**
         * Return the UI element of the 'Nillable' checkbox.
         *
         * @return the UI element of the 'Nillable' checkbox
         */
        WebElement getNillableCheckbox();

        /**
         * Toggle the 'Nillable' checkbox
         */
        void toggleNillable();

        /**
         * Return the UI element of the 'Cardinality Min' field.
         *
         * @return the UI element of the 'Cardinality Min' field
         */
        WebElement getCardinalityMinField();

        void setCardinalityMin(int cardinalityMin);

        /**
         * Return the UI element of the 'Cardinality Max' field.
         *
         * @return the UI element of the 'Cardinality Max' field
         */
        WebElement getCardinalityMaxField();

        void setCardinalityMax(int cardinalityMax);

        /**
         * Return the UI element of the 'Remark' field.
         *
         * @return the UI element of the 'Remark' field
         */
        WebElement getRemarkField();

        void setRemark(String remark);

        /**
         * Return the UI element of the 'Context Definition' field.
         *
         * @return the UI element of the 'Context Definition' field
         */
        WebElement getContextDefinitionField();

        void setContextDefinition(String contextDefinition);

        /**
         * Return the UI element of the 'Association Definition' field.
         *
         * @return the UI element of the 'Association Definition' field
         */
        WebElement getAssociationDefinitionField();

        /**
         * Return the UI element of the 'Component Definition' field.
         *
         * @return the UI element of the 'Component Definition' field
         */
        WebElement getComponentDefinitionField();

        /**
         * Return the UI element of the 'Type Definition' field.
         *
         * @return the UI element of the 'Type Definition' field
         */
        WebElement getTypeDefinitionField();

        WebElement getBusinessTermField();

        WebElement getShowBusinessTermsButton();

        WebElement getAssignBusinessTermButton(boolean enabled);

        // --- Issue #1754: in-place 'Business Terms' chip field ---

        /**
         * Return the in-place 'Business Terms' chip field ({@code mat-chip-grid.bt-chip-set}) for
         * this node's detail pane.
         *
         * @return the chip-field element
         */
        WebElement getBusinessTermChipField();

        /**
         * Return the assigned-business-term chips ({@code mat-chip-row.bt-chip}) in this node's chip
         * field.
         *
         * @return the list of chip elements (possibly empty)
         */
        java.util.List<WebElement> getBusinessTermChips();

        /**
         * Return the chip whose term equals the given Business Term name.
         *
         * @param businessTerm the Business Term name
         * @return the chip element
         */
        WebElement getBusinessTermChipByTerm(String businessTerm);

        /**
         * Return the preferred-star icon of the given chip.
         *
         * @param chip the chip element
         * @return the star icon element
         */
        WebElement getPreferredStar(WebElement chip);

        /**
         * @param chip the chip element
         * @return whether the chip is marked preferred (its star is on)
         */
        boolean isChipPreferred(WebElement chip);

        /**
         * Click the given chip's preferred star (toggles preferred).
         *
         * @param chip the chip element
         */
        void clickPreferredStar(WebElement chip);

        /**
         * @param chip the chip element
         * @return the chip's Type Code text, or {@code null} if none
         */
        String getChipTypeCode(WebElement chip);

        /**
         * Begin the inline Type Code edit on the given chip (opens its inline input).
         *
         * @param chip the chip element
         */
        void startTypeCodeInlineEdit(WebElement chip);

        /**
         * Set the value of the currently-open inline Type Code edit input.
         *
         * @param typeCode the type code to type
         */
        void setTypeCodeInlineEditValue(String typeCode);

        /**
         * Save the currently-open inline Type Code edit.
         */
        void saveTypeCodeInlineEdit();

        /**
         * @return the field-level inline error text on the chip field ({@code mat-error}), or an
         * empty string when none
         */
        String getTypeCodeInlineError();

        /**
         * Return the '+' (Assign a Business Term) button of this node's chip field (may be disabled
         * until the node has a persisted id).
         *
         * @return the add button element
         */
        WebElement getAddBusinessTermButton();

        /**
         * Click the '+' (Assign a Business Term) button and return the multi-select assign dialog.
         *
         * @return the assign dialog
         */
        BieBusinessTermAssignDialog openBusinessTermAssignDialog();

        /**
         * Remove (unassign) the given chip via its {@code matChipRemove} control, then confirm the
         * confirmation dialog.
         *
         * @param chip the chip element
         */
        void removeBusinessTermChip(WebElement chip);

        /**
         * Hover the given chip and return the resulting hover preview card
         * ({@code mat-card.bt-hover-card}).
         *
         * @param chip the chip element
         * @return the hover-card element
         */
        WebElement getBusinessTermHoverCard(WebElement chip);

        /**
         * Return the UI element of the 'Reset detail' button.
         *
         * @return the UI element of the 'Reset detail' button
         */
        WebElement getResetDetailButton();

        /**
         * Reset detail
         */
        void resetDetail();

        /**
         * Retrieves the ASBIE Panel associated with the base of this ASBIE.
         *
         * @return the {@link ASBIEPanel} representing the base of this ASBIE
         */
        ASBIEPanel getBaseASBIEPanel();
    }

    interface ReusedASBIEPanel {

        /**
         * Return the UI element of the 'Release' field.
         *
         * @return the UI element of the 'Release' field
         */
        WebElement getReleaseField();

        /**
         * Return the UI element of the 'State' field.
         *
         * @return the UI element of the 'State field
         */
        WebElement getStateField();

        /**
         * Return the UI element of the 'Owner' field.
         *
         * @return the UI element of the 'Owner' field
         */
        WebElement getOwnerField();

        /**
         * Return the UI element of the 'Business Context' field.
         *
         * @return the UI element of the 'Business Context' field
         */
        WebElement getBusinessContextField();

        /**
         * Return the UI element of the 'Legacy Business Term' field.
         *
         * @return the UI element of the 'Legacy Business Term' field
         */
        WebElement getLegacyBusinessTermField();

        /**
         * Return the UI element of the 'Remark' field.
         *
         * @return the UI element of the 'Remark' field
         */
        WebElement getRemarkField();

        /**
         * Return the UI element of the 'Version' field.
         *
         * @return the UI element of the 'Version' field
         */
        WebElement getVersionField();

        /**
         * Return the UI element of the 'Status' field.
         *
         * @return the UI element of the 'Status' field
         */
        WebElement getStatusField();

        /**
         * Return the UI element of the 'Context Definition' field.
         *
         * @return the UI element of the 'Context Definition' field
         */
        WebElement getContextDefinitionField();
    }

    interface BBIEPanel {

        BusinessTermAssignmentPage clickShowBusinessTermsButton();

        AssignBusinessTermBTPage clickAssignBusinessTermButton();

        /**
         * Return the UI element of the 'Used' checkbox.
         *
         * @return the UI element of the 'Used' checkbox
         */
        WebElement getUsedCheckbox();

        WebElement getBusinessTermField();

        WebElement getShowBusinessTermsButton();

        WebElement getAssignBusinessTermButton(boolean enabled);

        // --- Issue #1754: in-place 'Business Terms' chip field ---

        /**
         * Return the in-place 'Business Terms' chip field ({@code mat-chip-grid.bt-chip-set}) for
         * this node's detail pane.
         *
         * @return the chip-field element
         */
        WebElement getBusinessTermChipField();

        /**
         * Return the assigned-business-term chips ({@code mat-chip-row.bt-chip}) in this node's chip
         * field.
         *
         * @return the list of chip elements (possibly empty)
         */
        java.util.List<WebElement> getBusinessTermChips();

        /**
         * Return the chip whose term equals the given Business Term name.
         *
         * @param businessTerm the Business Term name
         * @return the chip element
         */
        WebElement getBusinessTermChipByTerm(String businessTerm);

        /**
         * Return the preferred-star icon of the given chip.
         *
         * @param chip the chip element
         * @return the star icon element
         */
        WebElement getPreferredStar(WebElement chip);

        /**
         * @param chip the chip element
         * @return whether the chip is marked preferred (its star is on)
         */
        boolean isChipPreferred(WebElement chip);

        /**
         * Click the given chip's preferred star (toggles preferred).
         *
         * @param chip the chip element
         */
        void clickPreferredStar(WebElement chip);

        /**
         * @param chip the chip element
         * @return the chip's Type Code text, or {@code null} if none
         */
        String getChipTypeCode(WebElement chip);

        /**
         * Begin the inline Type Code edit on the given chip (opens its inline input).
         *
         * @param chip the chip element
         */
        void startTypeCodeInlineEdit(WebElement chip);

        /**
         * Set the value of the currently-open inline Type Code edit input.
         *
         * @param typeCode the type code to type
         */
        void setTypeCodeInlineEditValue(String typeCode);

        /**
         * Save the currently-open inline Type Code edit.
         */
        void saveTypeCodeInlineEdit();

        /**
         * @return the field-level inline error text on the chip field ({@code mat-error}), or an
         * empty string when none
         */
        String getTypeCodeInlineError();

        /**
         * Return the '+' (Assign a Business Term) button of this node's chip field (may be disabled
         * until the node has a persisted id).
         *
         * @return the add button element
         */
        WebElement getAddBusinessTermButton();

        /**
         * Click the '+' (Assign a Business Term) button and return the multi-select assign dialog.
         *
         * @return the assign dialog
         */
        BieBusinessTermAssignDialog openBusinessTermAssignDialog();

        /**
         * Remove (unassign) the given chip via its {@code matChipRemove} control, then confirm the
         * confirmation dialog.
         *
         * @param chip the chip element
         */
        void removeBusinessTermChip(WebElement chip);

        /**
         * Hover the given chip and return the resulting hover preview card
         * ({@code mat-card.bt-hover-card}).
         *
         * @param chip the chip element
         * @return the hover-card element
         */
        WebElement getBusinessTermHoverCard(WebElement chip);

        void toggleUsed();

        /**
         * Return the UI element of the 'Nillable' checkbox.
         *
         * @return the UI element of the 'Nillable' checkbox
         */
        WebElement getNillableCheckbox();

        /**
         * Toggle the 'Nillable' checkbox
         */
        void toggleNillable();

        /**
         * Return the UI element of the 'Cardinality Min' field.
         *
         * @return the UI element of the 'Cardinality Min' field
         */
        WebElement getCardinalityMinField();

        void setCardinalityMin(int cardinalityMin);

        /**
         * Return the UI element of the 'Cardinality Max' field.
         *
         * @return the UI element of the 'Cardinality Max' field
         */
        WebElement getCardinalityMaxField();

        void setCardinalityMax(int cardinalityMax);

        /**
         * Return the UI element of the 'Remark' field.
         *
         * @return the UI element of the 'Remark' field
         */
        WebElement getRemarkField();

        void setRemark(String remark);

        /**
         * Return the UI element of the 'Example' field.
         *
         * @return the UI element of the 'Example' field
         */
        WebElement getExampleField();

        void setExample(String example);

        WebElement getValueConstraintSelectField();

        /**
         * @param value "None", "Fixed Value", "Default Value"
         * @return
         */
        WebElement getValueConstraintFieldByValue(String value);

        void setValueConstraint(String value);

        /**
         * Return the UI element of the 'Fixed Value' field.
         *
         * @return the UI element of the 'Fixed Value' field
         */
        WebElement getFixedValueField();

        void setFixedValue(String fixedValue);

        /**
         * Return the UI element of the 'Default Value' field.
         *
         * @return the UI element of the 'Default Value' field
         */
        WebElement getDefaultValueField();

        void setDefaultValue(String defaultValue);

        WebElement getValueDomainRestrictionSelectField();

        void setValueDomainRestriction(String valueDomainRestriction);

        WebElement getValueDomainField();

        void setValueDomain(String valueDomain);

        /**
         * Return the UI element of the 'Context Definition' field.
         *
         * @return the UI element of the 'Context Definition' field
         */
        WebElement getContextDefinitionField();

        void setContextDefinition(String contextDefinition);

        /**
         * Return the UI element of the 'Association Definition' field.
         *
         * @return the UI element of the 'Association Definition' field
         */
        WebElement getAssociationDefinitionField();

        /**
         * Return the UI element of the 'Component Definition' field.
         *
         * @return the UI element of the 'Component Definition' field
         */
        WebElement getComponentDefinitionField();

        void setBusinessTerm(String business_term);

        void hitResetButton();

        void confirmToReset();

        String getResetDialogMessage();

        String getValueDomainWarningMessage(String valueDomain);

        /**
         * Return the UI element of the 'Reset detail' button.
         *
         * @return the UI element of the 'Reset detail' button
         */
        WebElement getResetDetailButton();

        /**
         * Reset detail
         */
        void resetDetail();

        /**
         * Retrieves the BBIE Panel associated with the base of this BBIE.
         *
         * @return the {@link BBIEPanel} representing the base of this BBIE
         */
        BBIEPanel getBaseBBIEPanel();
    }

    interface BBIESCPanel {

        /**
         * Return the UI element of the 'Used' checkbox.
         *
         * @return the UI element of the 'Used' checkbox
         */
        WebElement getUsedCheckbox();

        void toggleUsed();

        /**
         * Return the UI element of the 'Cardinality Min' field.
         *
         * @return the UI element of the 'Cardinality Min' field
         */
        WebElement getCardinalityMinField();

        void setCardinalityMin(int cardinalityMin);

        /**
         * Return the UI element of the 'Cardinality Max' field.
         *
         * @return the UI element of the 'Cardinality Max' field
         */
        WebElement getCardinalityMaxField();

        void setCardinalityMax(int cardinalityMax);

        /**
         * Return the UI element of the 'Business Term' field.
         *
         * @return the UI element of the 'Business Term' field
         */
        WebElement getBusinessTermField();

        void setBusinessTerm(String businessTerm);

        /**
         * Return the UI element of the 'Remark' field.
         *
         * @return the UI element of the 'Remark' field
         */
        WebElement getRemarkField();

        void setRemark(String remark);

        /**
         * Return the UI element of the 'Example' field.
         *
         * @return the UI element of the 'Example' field
         */
        WebElement getExampleField();

        void setExample(String example);

        WebElement getValueConstraintSelectField();

        /**
         * @param value "None", "Fixed Value", "Default Value"
         * @return
         */
        WebElement getValueConstraintFieldByValue(String value);

        void setValueConstraint(String value);

        /**
         * Return the UI element of the 'Fixed Value' field.
         *
         * @return the UI element of the 'Fixed Value' field
         */
        WebElement getFixedValueField();

        void setFixedValue(String fixedValue);

        /**
         * Return the UI element of the 'Default Value' field.
         *
         * @return the UI element of the 'Default Value' field
         */
        WebElement getDefaultValueField();

        void setDefaultValue(String defaultValue);

        WebElement getValueDomainRestrictionSelectField();

        void setValueDomainRestriction(String valueDomainRestriction);

        WebElement getValueDomainField();

        void setValueDomain(String valueDomain);

        /**
         * Return the UI element of the 'Context Definition' field.
         *
         * @return the UI element of the 'Context Definition' field
         */
        WebElement getContextDefinitionField();

        void setContextDefinition(String contextDefinition);

        /**
         * Return the UI element of the 'Component Definition' field.
         *
         * @return the UI element of the 'Component Definition' field
         */
        WebElement getComponentDefinitionField();

        /**
         * Retrieves the BBIESC Panel associated with the base of this BBIESC.
         *
         * @return the {@link BBIESCPanel} representing the base of this BBIESC
         */
        BBIESCPanel getBaseBBIESCPanel();

    }

}
