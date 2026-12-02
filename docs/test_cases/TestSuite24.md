# Test Suite 24

**End user BIE Management**

> Test Case 6.2 and Test Case 6.3 cover other end user’s BIE functions.

## Test Case 24.1

**Reuse a BIE**

> BIE reuse allows for top-level BIEs to be reused under another top-level BIE.

Pre-condition: In a latest release, there are existing top-level BIEs in Production, QA, and WIP state that reference the same CC as a BIE under another top-level BIE being edited (we will call these “BIEs to be reused”). There are also some other top-level BIEs in Production state that do not reference that same CC. There are BIEs with the same DENs as “BIEs to be reused” in an older release.


### Test Assertion:

#### Test Assertion #24.1.1
For a particular descendant node (reuse-target node) of a top-level BIE in Editing state, the end user can invoke the ‘Reuse BIE’ function.

##### Test Assertion #24.1.1.a
The reuse-target node can only be ASBIE/ASBIEP/ABIE node but not any BBIE/BBIEP nor SC node. The root top-level BIE node cannot be a reuse-target node.
##### Test Assertion #24.1.1.b
A confirmation dialog shall appear indicating that “Details of descendant BIEs will be lost. Do you want to continue?”
##### Test Assertion #24.1.1.c
Top-level BIEs in any state owned by any user (i.e., end user or developer) in the same Release as the top-level BIE that reference the same ASCCP as the target node can be chosen from. (Maybe from the UI the ‘reference the same ASCCP’ assertion can only be partially tested that only ASBIEPs with the same property terms are in the list). The pop-up dialog for choosing a top-level BIE must include the following details – State, Property Term, Business Term, Owner, Business Context, Remark, Version, Status, and Updated Date Time (Release is NOT needed, they must be in the same release as the reuse-target anyway). Filters shall be available for Business Context, Owner, Updater, Updated Date Time. Business Context and Remark may be visible only when hovering over.
##### Test Assertion #24.1.1.d
An icon indicating a reused BIE shall be present. Clicking on that node shall open the corresponding top-level BIE in another tab.
##### Test Assertion #24.1.1.e
On the detail pane of a reused BIE node, Business Term, Context Definition, Remark, Version, Owner, Business Contexts of the reused ASBIEP shall be display. The user can still customize cardinality, context definition, nillable details of the ASBIE (which belongs to the reusing top-level BIE). Details of the reused BIE and its descendant nodes cannot be changed. Nillable is editable ONLY if Nillable of the underlying ASCCP is true.

#### Test Assertion #24.1.2
The end user can reuse developer top-level BIE.

#### Test Assertion #24.1.3
The end user can reuse a BIE that has a nested BIE Reuse. All reuse information shall appear appropriately on the UI.

#### Test Assertion #24.1.4
The end user can remove the BIE Reuse. This menu option shall be available ONLY on the reused BIE node. After removal:

##### Test Assertion #24.1.4.a
Only the ASBIE details remain on the detail pane of the node.
##### Test Assertion #24.1.4.b
Other children nodes shall be unchecked.

#### Test Assertion #24.1.5
The end user cannot discard a reused BIE that he owns if it is used in another top-level BIE (the reusing BIE can be owned by a different user).

#### Test Assertion #24.1.6
The end user cannot move a reusing BIE from WIP state to QA state if the reused BIE is in WIP state.

#### Test Assertion #24.1.7
The end user cannot move a reusing BIE from QA state to Production state if the reused BIE is in QA state.

#### Test Assertion #24.1.8
The end user can move a reusing BIE from WIP state to QA state if the reused BIE is in QA or Production state

#### Test Assertion #24.1.9
The end user can move a reusing BIE from QA state to Production state if the reused BIE is in Production state.

#### Test Assertion #24.1.10
The end user cannot move a reused BIE from QA state to WIP state if the reusing BIE is in QA state.

#### Test Assertion #24.1.11
The end user can move a reused BIE from QA state to WIP state if the reusing BIE is in WIP state.

#### Test Assertion #24.1.12
The end user can see the details of a reused BIE node that he does not own, and it is in WIP or QA state. He can also edit the details of the association of the BIE Reuse node.

#### Test Assertion #24.1.13
The end user can express a reusing BIE that reuses a BIE in WIP state and owned by a different user.

#### Test Assertion #24.1.14
The end user can remove reused BIE references at any level even if there's another same reused BIE at a different level.

#### Test Assertion #24.1.15
Enable the global schema for reused BIE references no matter it has nested reused BIE or not.

#### Test Assertion #24.1.16
Retain all enabled properties under the reused BIE hierarchy when the user clicks the 'Retain Reused BIE' context menu.

### Test Step Pre-condition:
1. The stated test-case pre-condition is satisfied: In a latest release, there are existing top-level BIEs in Production, QA, and WIP state that reference the same CC as a BIE under another top-level BIE being edited (we will call these “BIEs to be reused”). There are also some other top-level BIEs in Production state that do not reference that same CC. There are BIEs with the same DENs as “BIEs to be reused” in an older release.
2. The end-user, developer, release, business-context, and BIE records needed to exercise BIE reuse scenarios are available in connectCenter.
3. Assertions [#24.1.13](#test-assertion-24113) and [#24.1.15](#test-assertion-24115) are not currently automated in `TS_24`. The express-BIE assertion is present but disabled in the test class, and the global-schema assertion has a placeholder test method with no executable steps.

### Test Step:
1. The relevant end user signs in to connectCenter, opens a top-level BIE for editing, and navigates to reusable descendant ASBIE nodes.
2. Invoke `Reuse BIE` on valid descendant nodes, verify the selection dialog contents, and reuse top-level BIEs owned by the same user, other end users, and developers where covered by the suite. (Assertions [#24.1.1](#test-assertion-2411), [#24.1.2](#test-assertion-2412))
3. Verify the reused-node UI behavior: reuse icon, detail-pane content, nested reuse behavior, remove-reuse behavior, and visibility of reused BIEs owned by another user. (Assertions [#24.1.1](#test-assertion-2411), [#24.1.3](#test-assertion-2413), [#24.1.4](#test-assertion-2414), [#24.1.12](#test-assertion-24112), [#24.1.14](#test-assertion-24114), [#24.1.16](#test-assertion-24116))
4. Verify the state-transition restrictions and allowed transitions between reusing and reused BIEs across WIP, QA, and Production scenarios. (Assertions [#24.1.5](#test-assertion-2415), [#24.1.6](#test-assertion-2416), [#24.1.7](#test-assertion-2417), [#24.1.8](#test-assertion-2418), [#24.1.9](#test-assertion-2419), [#24.1.10](#test-assertion-24110), [#24.1.11](#test-assertion-24111))
5. Verify reused-node retain behavior on the reusing BIE so that reused references are removed while retained association details remain editable in the resulting node. Then edit the remark of the retained node, save the BIE, reopen it, and verify that the edited remark is shown. (Assertion [#24.1.16](#test-assertion-24116))
## Test Case 24.2

**Create a Top-level BIE from a BIE node**

> This functionality allows the user to create a top-level BIE from a descendant BIE node within a top-level BIE. The created top-level BIE may be reused within another top-level BIE afterward.

Pre-condition: N/A


### Test Assertion:

#### Test Assertion #24.2.1
An end user opens a top-level BIE to view. The top-level BIE can be in any state and owned by anyone as long as it can be viewed by the end user. On any of the descendant ASBIE/ASBIEP/ABIE node that is not a reuse, the end user can invoke ‘Create top-level BIE’. Consequently:

##### Test Assertion #24.2.1.a
A top-level BIE is created based on the content of the selected ASBIEP. It shall be a copy of that ASBIEP.
##### Test Assertion #24.2.1.b
The newly created top-level BIE shall be in WIP state (after finish copying) and appear in the same release branch as the originating top-level BIE.
##### Test Assertion #24.2.1.c
The new top-level BIE is owned by the end user invoking the creation.

### Test Step Pre-condition:
1. The end-user, release, business-context, and top-level BIE records needed to exercise this test case are available in connectCenter.
2. The originating top-level BIE contains a descendant non-reuse ASBIE/ASBIEP/ABIE node from which a reusable top-level BIE can be created.


### Test Step:
1. One end user prepares a top-level BIE whose details are later reused, and another end user opens a different top-level BIE in the same release for editing.
2. Reuse the prepared descendant BIE under the second user’s top-level BIE, customize the association details on the reused node, and invoke `Create top-level BIE` from the ancestor descendant node.
3. Open the newly created top-level BIE and verify that it exists in the same release branch, retains the reused subtree content, and is owned by the user who invoked the creation. (Assertion [#24.2.1](#test-assertion-2421))

## Test Case 24.3

**Search the text of a BIE**

> The search bar of the BIE editor finds the nodes of a BIE by an expression. The text of the BIE (its definition, remark, and the like) is searched through the server, together with the attributes that the browser holds, and a text that is typed and not saved yet is judged by what is typed.

Pre-condition: N/A


### Test Assertion:

#### Test Assertion #24.3.1
In the search bar of the BIE editor, an expression on the text of a BIE that is typed and not saved yet (for example, its definition) finds the node by what is typed.

#### Test Assertion #24.3.2
After the BIE is saved, the same expression finds the node on the server, whatever the case of the text, and an expression whose text is nowhere finds nothing.

#### Test Assertion #24.3.3
An expression that mixes a condition on the text, which the server judges, with a condition on an attribute that the browser judges, finds the nodes that satisfy both; the node that does not satisfy the condition on the attribute is not found.

### Test Step Pre-condition:
1. An end-user account, a business context, and a top-level BIE of the end user in `WIP` state exist in release `10.8.8`, and the BIE has a node with a Code or Text property.

### Test Step:
1. The end user signs in, opens the BIE in the BIE editor, and types a unique text into the context definition of the top-level BIE without saving it.
2. Search for the text with an expression on the definition, and verify that the search bar reports one match. (Assertion [#24.3.1](#test-assertion-2431))
3. Save the BIE, reload the page, and search again with the same expression; verify one match. Search with an expression whose text is nowhere and verify no match. (Assertion [#24.3.2](#test-assertion-2432))
4. Search with an expression that adds `used = true` to the condition on the text and verify one match, then with one that negates the condition on the text and asks for an ABIE node and verify no match. (Assertion [#24.3.3](#test-assertion-2433))


## Test Case 24.4
Copy a BIE
### Test Assertion:
#### Test Assertion #24.4.1
When copying a BIE, assigned Business Terms (including the Preferred indicator and Type Code) on used `ASBIE` and `BBIE` nodes are copied to the new BIE while the source BIE retains its existing Business Term assignments.

### Test Step Pre-condition:
1. An end user owns a top-level BIE with a used `ASBIE` node and a used `BBIE` node, each having an assigned Business Term (with Preferred indicator and Type Code configured).
2. At least one target Business Context exists for the copied BIE.

### Test Step:
1. The end user signs in, opens the source BIE in the BIE editor, and assigns distinct Business Terms (with Preferred indicator and Type Code) to a used `ASBIE` node and a used `BBIE` node.
2. Navigate to Copy BIE, select the target Business Context and the source BIE, and execute the copy operation.
3. Open the newly copied BIE in the BIE editor and verify that the assigned Business Terms, Preferred indicators, and Type Codes are present on the corresponding `ASBIE` and `BBIE` nodes. (Assertion [#24.4.1](#test-assertion-2441))
4. Reopen the source BIE and verify that its assigned Business Terms, Preferred indicators, and Type Codes remain intact. (Assertion [#24.4.1](#test-assertion-2441))
