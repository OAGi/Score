# Test Suite 28

**Home Page**

> The Home page starts with “My work”: a tab for each kind of item (Core Components for a developer, BIEs, and User Extensions for an end user when the tenant mode is off) that holds a card for each item the user modified or created lately. Below it, the “Overview” has a figure for each kind of item, with a chip for each state and its number, and, under the figure that is shown, the panel of the users of that kind of item, as a chart or as a table.

## Test Case 28.1

**BIEs**

Pre-condition: N/A


### Test Assertion:

#### Test Assertion #28.1.1
In the “BIEs” figure of the Overview, the developer can see the number of all BIEs per state.

#### Test Assertion #28.1.2
In the “BIEs” figure of the Overview, the developer can click on a state to view the BIEs of that state in the BIE List page.

#### Test Assertion #28.1.3
In the “BIEs by users” panel, the developer can see the number of BIEs per user and per state.

#### Test Assertion #28.1.4
In the “BIEs by users” panel, the developer can select the user to narrow down the list and see only the row of that user.

#### Test Assertion #28.1.5
In the “BIEs by users” panel, the developer can click on a table cell, which contains the number of BIEs for a user and a state, or the total of a user, to view the relevant BIEs in the BIE List page.

#### Test Assertion #28.1.6
In the “BIEs” tab of My work, the developer can see the BIEs that he modified or created: the number in the tab and a card for each BIE.

#### Test Assertion #28.1.7
In the “BIEs” tab of My work, the developer can click on the title of a BIE card to view the BIE in the Edit BIE page.

### Test Step Pre-condition:
1. A developer account and top-level BIEs of the developer exist across `WIP`, `QA`, and `Production` states for release `10.8.4`.
2. For the `BIEs by users` table, several developer accounts with their own BIEs exist.

### Test Step:
1. A developer signs in and opens the Home page.
2. Verify the numbers of the state chips of the `BIEs` figure are at least the BIEs created, and open the `WIP`, `QA`, and `Production` chips to confirm that the returned BIE list contains only records of the selected state. (Assertions [#28.1.1](#test-assertion-2811), [#28.1.2](#test-assertion-2812))
3. Move the Overview to the `BIEs` figure, show the `BIEs by users` panel as a table, choose a user to have the row, and verify the numbers per state and the total. Choose a user to narrow the table down to the row of that user. (Assertions [#28.1.3](#test-assertion-2813), [#28.1.4](#test-assertion-2814))
4. Open the `WIP`, `QA`, `Production`, and total cells of the user to confirm the linked BIE list results. (Assertion [#28.1.5](#test-assertion-2815))
5. Verify the `BIEs` tab of My work (its number and its cards) and open a BIE from its card into the BIE editor. (Assertions [#28.1.6](#test-assertion-2816), [#28.1.7](#test-assertion-2817))

## Test Case 28.2

**Core Components for Developers**

> A developer has no User Extensions on the Home page; the User Extensions are those of the end users (Test Case 28.3). What a developer works on are the Core Components, which the Home page counts together with the Data Types, Code Lists, and Agency ID Lists that are in progress.

Pre-condition: N/A


### Test Assertion:

#### Test Assertion #28.2.1
In the “Core Components in Progress” figure of the Overview, the developer can see the number of all Core Components in progress per state (`WIP`, `Draft`, and `Candidate`).

#### Test Assertion #28.2.2
In the “Core Components in Progress” figure of the Overview, the developer can click on a state, and choose the Core Components among the lists that the number opens, to view the Core Components of that state in the Core Component List page.

#### Test Assertion #28.2.3
In the “Core Components by users” panel, the developer can see the number of Core Components per user and per state.

#### Test Assertion #28.2.4
In the “Core Components by users” panel, the developer can select the user to narrow down the list and see only the row of that user.

#### Test Assertion #28.2.5
In the “Core Components by users” panel, the developer can click on a table cell, which contains the number of Core Components for a user and a state, to view the relevant Core Components in the Core Component List page.

#### Test Assertion #28.2.6
In the “Core Components” tab of My work, the developer can see the Core Components that he modified or created: the number in the tab and a card for each of them, and can click on the title of a card to view the Core Component.

### Test Step Pre-condition:
1. Developer accounts exist, and each owns Core Components (ACCs) in the Working branch in `WIP`, `Draft`, and `Candidate` states.

### Test Step:
1. A developer signs in and opens the Home page.
2. Verify the numbers of the state chips of the `Core Components in Progress` figure, and open each chip (choosing the Core Components list) to confirm the returned list has the Core Components of the developer in the selected state only. (Assertions [#28.2.1](#test-assertion-2821), [#28.2.2](#test-assertion-2822))
3. Show the `Core Components by users` panel as a table, verify the numbers of a user, and narrow the table down to another user. (Assertions [#28.2.3](#test-assertion-2823), [#28.2.4](#test-assertion-2824))
4. Open the state cells of the developer to confirm the linked Core Component list results. (Assertion [#28.2.5](#test-assertion-2825))
5. Verify the `Core Components` tab of My work (its number and its cards) and open a Core Component from its card. (Assertion [#28.2.6](#test-assertion-2826))

## Test Case 28.3

**User Extensions for End Users**

> The User Extensions are on the Home page of an end user when the tenant mode is off.

Pre-condition: N/A


### Test Assertion:

#### Test Assertion #28.3.1
In the “User Extensions” figure of the Overview, the end user can see the number of all extensions per state (`WIP`, `QA`, and `Production`).

#### Test Assertion #28.3.2
In the “User Extensions” figure of the Overview, the end user can click on a state, and choose a release when the extensions are of several, to view the extensions of that state in the Core Component List page.

#### Test Assertion #28.3.3
In the “User Extensions by users” panel, the end user can see the number of extensions per user and per state.

#### Test Assertion #28.3.4
In the “User Extensions by users” panel, the end user can select the user to narrow down the list and see only the row of that user.

#### Test Assertion #28.3.5
In the “User Extensions by users” panel, the end user can click on a table cell, which contains the number of UEGs for a user and a state, to view the relevant UEGs in the Core Component List page.

#### Test Assertion #28.3.6
In the “User Extensions” tab of My work, the end user can see the extensions that he owns: the number in the tab and a card for each of them, and can click on the title of a card to view and edit the extension.

### Test Step Pre-condition:
1. End-user accounts, release `10.8.4`, and end-user-owned user extension groups exist across `WIP`, `QA`, and `Production` states.
2. The tenant mode is off.

### Test Step:
1. An end user signs in and opens the Home page.
2. Verify the numbers of the state chips of the `User Extensions` figure, and open each chip (choosing release `10.8.4`) to confirm the returned core component list has the extensions of the selected state only. The list of the Browser View, which a new user starts with, has the properties only, so the page is switched to the Dev View, where the extensions (ACCs) are listed. (Assertions [#28.3.1](#test-assertion-2831), [#28.3.2](#test-assertion-2832))
3. Move the Overview to the `User Extensions` figure, show the `User Extensions by users` panel as a table, verify the numbers of a user, and narrow the table down to another user. (Assertions [#28.3.3](#test-assertion-2833), [#28.3.4](#test-assertion-2834))
4. Open the state cells of the user (choosing release `10.8.4`) to confirm the linked core component list results. (Assertion [#28.3.5](#test-assertion-2835))
5. Verify the `User Extensions` tab of My work (its number and its cards) and open an extension from its card. (Assertion [#28.3.6](#test-assertion-2836))
