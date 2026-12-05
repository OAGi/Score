---
title: "Application Settings"
sidebar_position: 6
---

Users with the Admin right can change application-wide settings from the "Application settings" page.
In the Settings area, the "Application settings" entry is available only to users with the Admin right; for other users it is greyed out with an "Admin only" note.

To open the page:

1. On the right side of the top menu of the page, click the account's name.

2. Choose "Settings" from the drop-down list.

3. In the settings menu on the left side of the page, click the page you need under "Application settings".
   Clicking "Application settings" itself opens the "Features" page.

The "Application settings" menu is divided into five pages: "Features", "SMTP", "Filename Expressions", "Web Page", and "Mail Templates".

![Application settings page showing the Application Features toggles and the SMTP settings section, with the settings navigation on the left](/img/user-guide/settings_application_settings.png)

## Application Features

The "Features" page (section "Application Features") lists the feature toggles "Multi-tenant mode", "Business term function", "BIE Inverse Mode", "Email-Based Workflows", and "Browse Standard mode".
Each feature has an "Enable" and a "Disable" button; the button matching the current state is greyed out, so the buttons also show whether the feature is currently on or off.

Enabling or disabling a feature follows the same pattern:

1. Click "Enable" (or "Disable") for the feature.

2. A confirmation dialog opens; review the message and click "Enable" (or "Disable") to apply the change.
   Click "Cancel" if you do not want to change the setting.

3. Wait for the "Updated" message.

![Enable multi-tenant mode confirmation dialog warning that some functionalities will be unavailable, with Cancel and Enable buttons](/img/user-guide/settings_feature_toggle_dialog.png)

### Multi-tenant mode

Multi-tenant management is activated when the multi-tenant mode configuration is enabled.
Note that some functionalities such as creating user extensions, BIE reuse, BIE uplifting, and the business term function will be unavailable in the multi-tenant mode.
See [Multi-tenant mode feature restrictions](./multi-tenant-management/04-multi-tenant-mode-feature-restrictions.md) for more details.

Enabling multi-tenant mode automatically disables the business term function, and the "Business term function" buttons stay unavailable while multi-tenant mode is on.

### Business term function

Business term management is activated when the business term configuration is enabled.
Note that changing this setting may cause loss of legacy business term data in BIEs; the confirmation dialog warns about this.
See [Manage Business Terms](../bie-management/09-manage-business-terms.md) for more details.

### BIE Inverse Mode

When the BIE inverse mode is enabled, BIE editors can turn on an "Inverse Mode" option on a BIE, which processes all disabled nodes under the root BIE as enabled nodes.
Note that the BIE expression could fail if the system does not have enough memory to express a large BIE.
See [Restrict a BIE](../bie-management/06-manage-bie.md#restrict-a-bie) for more details.

### Email-Based Workflows

Email-based workflows are activated when the Email-Based Workflows configuration is enabled.
This feature depends on valid SMTP settings.
If SMTP is not configured correctly, email-based actions may not operate properly, so configure and save the SMTP settings first.
When it is enabled, users can resend the e-mail address validation request, and ask the owner of a BIE, a BIE Package or a core component (ACC, ASCCP, BCCP or DT) to transfer it, with the "Request Ownership Transfer" action on the list of each.
The mail to the owner tells how long its link is valid, 3 days by default; `score.ownership-transfer-request.validity` in `application.yml` (or `SCORE_OWNERSHIP_TRANSFER_REQUEST_VALIDITY`, for example `P3D` or `PT12H`) sets it.
After that time the link says that the request is not valid or has expired, and the one who asked asks again.
The mails also tell the date and the time at which a link is not valid any more, with the time zone of the server (for example `Dec 4, 2026, 12:10 PM EST`), as the application does not know the time zone of the user who gets the mail.
The owner accepts the request with the link in the mail.

### Browse Standard mode

Browse Standard mode can be enabled or disabled for end users.
When enabled, end users see a single "Browse Standard" item in the top menu instead of the regular "Core Component" menu.
See [Browser View Mode](../core-component-management/03-search-and-browse-cc-library.md#browser-view-mode) for more details about the resulting browsing experience.

## SMTP settings

Administrators can configure the SMTP connection and authentication on the "SMTP" page under "Application settings".
The page also provides a "Test" button to validate the email settings.

- **Host, Port, Enable STARTTLS, Enable SSL**: the connection. Use STARTTLS with port 587, or SSL with port 465.
- **Auth method**: "Password" (the auth username and password) or "OAuth2 (XOAUTH2)", which providers such as Gmail and Microsoft 365 require instead of a password. Without "Enable Auth", no authentication is used.
- **OAuth2**: the page shows "Mailbox (E-mail Address)" instead of "Auth Username", and the password is replaced by the OAuth2 fields. Enter the mailbox the mail is sent through, the token URL (it must be https), the client ID and secret, and the scope.
  With a refresh token, the refresh token grant is used; without one, the client credentials grant.
  The "Provider" list fills the token URL and the scope for the common providers, and shows what has to be done at the provider first. "Google" is for Gmail and Google Workspace and needs a refresh token. For Microsoft 365, choose "the application itself" (client credentials, no refresh token; the app needs the SMTP.SendAsApp permission and its service principal has to be registered in Exchange) or "a user" (a refresh token); enter the tenant ID or domain of your Microsoft 365. Choose "Other" for any other provider and enter the values it documents.
  The client ID and the client secret are issued by the provider when the application is registered there; the page cannot get them.
  To get the refresh token, register the redirect URI that the page shows (the address of the SMTP page) at the provider, enter the client ID and the client secret, and click "Authorize with the provider". The page saves the settings and opens the sign-in page of the provider. Sign in with the account whose mailbox sends the mail and agree.
  The provider sends you back to the SMTP page, which stores the refresh token (the box stays empty, as a stored secret is never shown). Only an administrator can do this, and the sign-in has to be finished within 10 minutes and on the same server it was started on. If the provider does not return a refresh token, remove the access that the application was given in the account of the provider, and authorize again.
  The server gets an access token from the token URL when it sends a mail, and reuses it until it expires.
- **From address**: the address the mail is sent from. When it is blank, the mail is sent from the address of the user who sends it. When it is set (for example `noreply@example.com`, which a mail server that only accepts mail from a verified address needs), that user gets the replies.
- **Timeouts**: connection, read, and write timeouts in seconds. When they are 0 or blank, 10, 30, and 30 seconds are used. The connection and read timeouts also apply to the requests to the token URL of the OAuth2 provider.
- **TLS protocols, Trusted hosts, Verify server identity**: for a mail server that does not meet the defaults, for example a server with a self-signed certificate (add its host to "Trusted hosts"). Leave them as they are when the server has a certificate from a public authority.

The client secret, the refresh token, and the password are never shown again after they are saved.
A stored one is shown as dots. To keep it, leave the box as it is; to remove it, click the "X" at the right end of the box.

The password, the client secret, and the refresh token are stored encrypted with the application secret key (`SCORE_APP_SECRET_KEY`, see [Administrator setup](../08-passkey-sign-in.md#administrator-setup)). Saving one of them is refused until that key is set on the server.
A value that was stored before this (as plain text) keeps working and is encrypted the next time it is saved.
If the key is lost or changed without keeping the old one, the stored values cannot be read: enter them again.

To update the SMTP settings:

1. Enter or change the SMTP host, port, and optional authentication settings.

2. Click the "Update" button.

3. Wait for the "Updated" message.

To test the SMTP settings, click the "Test" button.
connectCenter sends a test email to the email address of your own account; if the test succeeds, the page shows the message "The test message has been sent.".
If email-based features do not work as expected, review the auth, STARTTLS, and SSL settings and test again.

:::note[Web address of the application]
The links in the e-mails the server sends (e-mail verification, BIE ownership transfer requests and acceptances, BIE Package ownership transfer acceptances) are built from the server setting `SCORE_WEB_BASE_URL`, the address users open the web application at, for example `https://connectcenter.example.org`.
An installation that sends e-mail must set it. When it is not set, the e-mails that hold such a link are not sent (the request that needs one reports that the e-mail was not sent), the GitHub integration is not available, and the server writes a warning to its log at startup.
The setting is not part of the SMTP page: set it in the environment of the backend container and restart it.
The links of the ownership-transfer e-mails stay valid for 3 days (`P3D`); change it with `SCORE_OWNERSHIP_TRANSFER_REQUEST_VALIDITY` (an ISO-8601 duration greater than zero, for example `P7D`).
:::

## Filename Expressions

Administrators can configure filename expressions for generated BIE schema files and BIE Package schema files.
The section provides editable expressions, duplicate-handler expressions, and sample filename previews.
Open the built-in "Guide" area in the section to see the same syntax reference while editing.

![Filename Expressions section with the Guide expanded, showing the filename syntax, placeholders, and the BIE Schema and BIE Package Schema expression fields with sample filename previews](/img/user-guide/settings_filename_expressions.png)

The filename expression syntax supports the following forms:

| Syntax | Meaning |
|---|---|
| `{Placeholder}` | Inserts the value of a placeholder directly into the generated filename. |
| `(optional-group)` | Wraps a part of the expression that may be omitted when its contents do not produce a value. |
| `{Placeholder?flag}` | Includes the placeholder only when the specified flag is enabled. |
| `{Placeholder:separator('-')}` | Joins multiple values from the placeholder by using the given separator; whitespace inside each value is replaced with the separator as well. |
| `{Placeholder:replace('regex', 'replacement')}` | Replaces text in the placeholder value by using the given regular expression and replacement string. |

The duplicate-handler expression supports values such as `-{Incremental}` and `~{BIE ID}`.
Use this expression to generate a different filename when the main filename already exists.
Duplicate-handler expressions do not support `?flag` conditions.

The available flags are `includeBusinessContext` and `includeVersion`.
These flags can be used in conditional placeholder syntax such as `{BIE Version?includeVersion}`.

Common placeholders include `BIE Property Term`, `BIE Display Name`, `BIE Version`, `BIE DEN`, `BIE Status`, `BIE Remark`, `BIE ID`, `Business Context Names`, and `Business Context Name[0]`.
BIE Package expressions also support `BIE Package Name`, `BIE Package Version ID`, and `BIE Package Version Name`.
Duplicate-handler expressions support the placeholders `Incremental` and `BIE ID`.

:::note
Inside `replace()` arguments, a backslash works as an escape character.
Escape regular-expression backslashes by doubling them: write `\\.` for a literal dot and `\\s+` for whitespace.
:::

Example BIE Schema expression:

```text
{BIE Property Term:separator('-')}(-{Business Context Name[0]?includeBusinessContext})(-{BIE Version?includeVersion:replace('\\.', '_')})
```

Example BIE Package Schema expression:

```text
{BIE Package Name}-{BIE Package Version ID}_{Business Context Names:replace('\\s+', ''):separator('+')}_{BIE Property Term}([{BIE Display Name}])(-{BIE Version})
```

To update the filename expressions:

1. Edit the "BIE Schema Expression" and its "Duplicate Handler Expression" fields as needed.

2. Edit the "BIE Package Schema Expression" and its "Duplicate Handler Expression" fields as needed.

3. Review the sample filename previews for both sections.
   The previews update while you edit the expressions.

4. Click the "Update" button.

5. If the expressions are valid, wait for the "Updated" message.
   If an expression is invalid, an error message appears and the update is not applied.

## Web Page Settings

On the "Web Page" page under "Application settings", administrators can change the brand logo on the navigation bar, the favicon of the webpage, the sign-in page statement, and the colors for component states, release states, and user roles.

![Web Page Settings section with the Brand Logo, Favicon Link, and Sign-in Page Statement fields, their previews on the right, and the Component State Colors below](/img/user-guide/settings_web_page_settings.png)

1. Brand Logo: paste the text of the brand logo in SVG format into the "Brand Logo" input field (the recommended size is 160x26).
   A preview of the brand logo appears on the right side of the input field.

2. Favicon: paste the URL of the favicon into the "Favicon Link (URL)" input field.
   A preview of the favicon appears on the right side of the input field.

3. Sign-in Page Statement: paste the text of the sign-in page statement in Markdown format into the "Sign-in Page Statement" input field.
   A preview of the statement appears on the right side of the input field.

4. Component State/Release State/User Role Colors: enter the font and background colors as CSS color values (e.g., `#000000`) for each item.
   A preview of the item appears above its "Font" and "Background" input fields.

After changing the settings, click the "Update" button at the bottom of the section to apply the changes.
Some changes take effect for users after they sign in again.

## Mail Templates

The "Mail Templates" page, which is listed under "SMTP Settings" in the "Application settings" menu, shows the mails that the application stores a template for: the test mail, the e-mail verification, and the ownership transfer requests and acceptances of BIEs, BIE Packages and core components.
Choose the mail with the selector next to the page title. The page shows the content of the mail on the left side, with a preview of it on the right side, and the placeholders that the mail can use under both.
On a wide screen the preview can be folded away with the "Hide preview" button next to the content (and shown again with "Show preview"). On a narrow screen the content and the preview are two tabs, which take turns.
The subject and the content type of a mail cannot be changed on the page.
(Only the mails of the test, the e-mail verification, and the BIE and BIE Package ownership transfer, except the BIE Package request, are sent by the application at present.)

To change a mail:

1. Choose the mail with the selector next to the page title.

2. Change the "Content". The editor colors the HTML, and marks a mistake under the text and in the gutter on its left: a placeholder that the mail does not fill, a placeholder that is not closed, and an HTML tag that is not closed. The preview shows the content as the recipient gets it, with sample values in the places of the placeholders.
   A placeholder is written `${name}` in the content, for example `${recipientName}`, and the server replaces it when it sends the mail.
   Under the content are the placeholders that this mail can use. Click one to put it where the caret is in the content; hover over it to see what it stands for.

3. Click the "Update" button (or press Ctrl/Command+S), and wait for the "Updated" message. The next mail that is sent uses the new template.
   A mail whose name in the selector ends with an asterisk (*) has changes that are not saved yet. The "Revert" button discards them.

:::note[Placeholders]
The users in a mail have placeholders of their own: `${sender}` and `${recipient}` are the login ID followed by the first name in parentheses, for example `alice (Alice)` for a user named Alice Kim, and just the login ID for a user who has no name.
`${senderLoginId}`, `${senderName}`, `${recipientLoginId}` and `${recipientName}` are the parts alone; a name that is not set is empty.
The e-mail verification mail tells how long its link is valid (`${emailValidationValidity}`) and until when (`${emailValidationValidUntil}`), the ownership transfer requests tell it too (`${requestValidity}`, for example `3 days`, and `${requestValidUntil}`), and the BIE ownership transfer request and acceptance tell the BIE by its DEN (`${bieDen}`, for example `Purchase Order. Purchase Order`; `${biePropertyTerm}` is its property term alone), its library (`${bieLibraryName}`) and its release (`${bieReleaseNum}`).

A mail can only use the placeholders listed under its content, because the server fills only those.
The page shows an error and does not save a template that uses another one, or that has a placeholder that is not closed, which would otherwise show in the mail as typed.
The preview of an HTML content is shown without scripts.
:::

The mails are laid out like the sign-in page: the same fonts and colors, a header with the name of the application, and a button for the action of the mail, with the address of the button to copy when the button does not work.
Each mail ends, below a thin line, with a warning not to click the button or a link in a mail that was not expected or that looks suspicious.
A new installation, and an upgrade to this version, restore this layout in all of the mails above, replacing what an administrator changed in them.
