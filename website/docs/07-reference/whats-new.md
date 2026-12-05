---
title: What's New
sidebar_position: 1
toc_max_heading_level: 2
---

What's new in the **3.6** line — the latest release of the line is **3.6.2**. connectCenter
follows [Semantic Versioning](./release-numbering.md); each change below links to its GitHub
issue. The same history — including releases before 3.6.0 — is maintained on the
[Release Detail wiki](https://github.com/OAGi/Score/wiki/Release-Detail) and the
[GitHub releases](https://github.com/OAGi/Score/releases). Documentation for the previous line is
available from the version selector (**3.5.3**).

## 3.6.2

This release introduces loading a release package into a running connectCenter and a redesigned Home
page built around the signed-in user's own work. It also adds ownership transfer requests with
editable mail templates, improves the tree search, and includes fixes for Core Components, BIE, Code
Lists, schema export and OpenAPI Documents. The platform is refreshed with Spring Boot 4.2.0 and
Angular 22.3.0.

### Enhancements

#### Release package load

- [Issue #1758 - Integrate the OAGIS data-loader into connectCenter — isolated, drift-resilient release migration loads](https://github.com/OAGi/Score/issues/1758)

  > An administrator can upload a release package, check it, load it in the background, and undo the
  > update within the retention period (7 days by default). The package is loaded into a schema of
  > its own and swapped in only when the checks pass. See
  > [Update from a release package](../04-user-guide/core-component-management/developer/12-release-management.md#update-from-a-release-package).

#### Home page and performance

- [Issue #1915 - Redesign the Home page around my own work](https://github.com/OAGi/Score/issues/1915)

- [Issue #1918 - Open the first page faster by loading each part of the application only when it is needed](https://github.com/OAGi/Score/issues/1918)

#### Search

- [Issue #1909 - Search the text, business terms and value domains of a BIE in the tree search, and check the search against the database](https://github.com/OAGi/Score/issues/1909)

  > The tree search can test the definitions, remark, example, default and fixed values and business
  > terms on the server. See
  > [Text searched on the server](../04-user-guide/core-component-management/03-search-and-browse-cc-library.md#text-searched-on-the-server).

#### Business Term

- [Issue #1916 - Show which BIEs use a business term (Where Used) from the Business Term list, and check it with tests](https://github.com/OAGi/Score/issues/1916)

#### User interface

- [Issue #1917 - Offer only the branches that have BIEs or code lists in the Branch choices](https://github.com/OAGi/Score/issues/1917)

#### Mail and account

- An administrator can edit the [mail templates](../04-user-guide/administration/06-application-settings.md#mail-templates).
- A user can ask the owner to transfer a BIE, a BIE Package or a core component (**Request
  Ownership Transfer**, which needs Email-Based Workflows).
- The [SMTP settings](../04-user-guide/administration/06-application-settings.md#smtp-settings)
  support OAuth2 sign-in, a fixed From address, timeouts and TLS options.

### Bug fixes

#### BIE

- [Issue #844 - Schema generated from BIE should include version information for the BIE version from the BIE meta data](https://github.com/OAGi/Score/issues/844)

#### Additional fixes

This release also includes many smaller fixes, including:

- Core Components and BIE: copying or uplifting a BIE keeps its business terms, Reset detail keeps
  the base BIE's restrictions, a BIE can no longer reuse itself, and cancelling or discarding is
  refused where it would leave references behind.
- Code Lists: the Agency ID List Value is kept when a list is deleted, and Production moves are
  checked against the Agency ID List state.
- Schema export: length facets, default values, fixed values and examples are written correctly,
  and zip entries and file names are safe and consistent.
- OpenAPI: Security Scheme scopes are pruned on edit, and two operations can no longer share an
  endpoint.
- Security: the GitHub OAuth callback is bound to the user who started it, the migration script no
  longer carries passwords and e-mail addresses, and the WebSocket endpoint refuses client
  messages.

### Platform updates

- Spring Boot upgraded from 4.1.2 to 4.2.0, Spring AI from 2.0.2 to 2.1.0, and jOOQ from 3.21.9 to
  3.21.10
- score-web upgraded from Angular 22.2.5 to 22.3.0
- Tomcat upgraded from 11.0.27 to 11.0.29, MariaDB from 11.8.9 to 11.8.10, and nginx-unprivileged
  from 1.31.8 to 1.31.10
- Routine library and security updates

### Upgrade note

Before proceeding with the upgrade, we strongly recommend **backing up your data**. Database
version management is handled by Flyway. On first startup the backend automatically applies the
`V3_6_2` migration — which adds the tables for the release package load and restyles the mail
templates — so you do not need to manually apply a database migration SQL script.

- **Release package load**: the database account used by connectCenter must be allowed to manage
  the `<schema>_load_%`, `<schema>_backup_%` and `<schema>_discarded_%` schemas, where `<schema>`
  is the name of the database that connectCenter serves (`oagi` by default). A new `srt-repo`
  `3.6.2` volume grants this to `MARIADB_USER` for `MARIADB_DATABASE` at its first start. An
  existing volume is not changed, whichever image it runs with; see
  [Upgrading to 3.6.x](../05-operations/upgrade.md#upgrading-to-36x) for the statements to run.
- **E-mail**: set `SCORE_WEB_BASE_URL` to the public address of the web application. Without it,
  e-mails that hold a link are not sent and the GitHub integration is not available.

### Docker environment

If you are running connectCenter in a Docker environment, update the following image tags:

- `srt-web` to `3.6.2`
- `srt-http-gateway` to `3.6.2`
- `srt-repo` to `3.6.2`
- `redis` to `7.4`

> **Note on `srt-repo`:** `srt-repo` `3.6.2` is built from MariaDB 11.8.10 and now sets its
> defaults with `MARIADB_DATABASE`, `MARIADB_USER`, `MARIADB_PASSWORD` and `MARIADB_ROOT_PASSWORD`
> instead of the `MYSQL_*` variables. When you create a new volume, set the `MARIADB_*` variables to
> change them. A script at the first start grants `MARIADB_USER` the privileges for the release
> package load. An existing volume is not changed, so it needs the `GRANT` statements to use the
> release package load. The seed data and schema are unchanged, so an existing installation keeps
> working with an earlier `srt-repo`. A new installation should use `3.6.2`.

See [Installation with Docker](../02-getting-started/installation-docker.md) for an example
`docker-compose.yml`.

## 3.6.1

This release adds support for OpenTelemetry's `traceparent` HTTP request and response headers in
OpenAPI Documents, bulk actions on the Code List list, and a custom page size for every table. It
also fixes the release process, the cancelling of a revision or an amendment, Data Type and BIE
handling, and OpenAPI Document generation, and refreshes the platform with Angular 22.2.5.

### Enhancements

#### OpenAPI / OAS

- [Issue #1791 - OpenAPI Doc: add checkbox to enable Open Telemetry's traceparent HTTP request and response headers](https://github.com/OAGi/Score/issues/1791)

  > The requests and responses of an OpenAPI Document can carry general HTTP headers, with
  > `traceparent` as a preset. The headers are checked against OpenAPI 3.0 and 3.1, and the
  > Operation ID and Resource Name of an operation are now made and checked on the server.

#### Code List and user interface

- [Issue #1881 - Add bulk actions (state change, transfer ownership) to the Code List list](https://github.com/OAGi/Score/issues/1881)
- [Issue #1883 - Let a user type a page size of their own in the Items per page list of every table](https://github.com/OAGi/Score/issues/1883)

### Bug fixes

#### OpenAPI / OAS

- [Issue #1788 - OpenAPI Doc: type: ["string", null] for various format: options including "date-time"](https://github.com/OAGi/Score/issues/1788)
  — the empty example of a date-time, date or time field is no longer written to the OpenAPI schema.
- [Issue #1891 - OpenAPI Doc: names the OpenAPI Specification defines as case-sensitive are compared case-insensitively (database collation)](https://github.com/OAGi/Score/issues/1891)

#### Release

- [Issue #1895 - Releasing a draft or publishing it can leave a release half done, and components can be changed while it is being released](https://github.com/OAGi/Score/issues/1895)

  > The work of a release now runs in a transaction of its own and has a time limit. Only the user
  > who requested it is told when it fails, and **Recover** is offered only for a release that
  > nothing is working on.

#### Core Components and BIE

- [Issue #1896 - Cancelling a revision or an amendment does not always bring a component back as it was, and some screens read an older version of what a component refers to](https://github.com/OAGi/Score/issues/1896)

  > Cancelling a revision or an amendment now gives back everything a Core Component or a Data
  > Type had, and Code Lists and Agency ID Lists follow the same revise, amend and cancel rules as
  > the other components.

- [Issue #1879 - Handle a Data Type whose default Value Constraint is a Code List when creating, editing, and generating a BIE](https://github.com/OAGi/Score/issues/1879)
- [Issue #1884 - Copy the allowed primitives of a base Data Type into the release of the new Data Type](https://github.com/OAGi/Score/issues/1884)
- [Issue #1885 - Make the Core Component list usable with 1000 items per page](https://github.com/OAGi/Score/issues/1885)
- [Issue #1886 - Apply the Date Time / Date / Time primitive rule of #808 wherever a BBIE or BBIE SC starts with a primitive, from one place](https://github.com/OAGi/Score/issues/1886)

### Platform updates

- score-web upgraded to Angular 22.2.5 (Angular Material/CDK 22.2.6), and CodeMirror added for the
  JSON editors.
- AspectJ upgraded from 1.9.26 to 1.9.27, Guava from 33.7.2 to 33.8.0, and Apache Commons Lang
  from 3.21.0 to 3.22.0.
- Routine library and security updates.

### Upgrade note

Before proceeding with the upgrade, we strongly recommend **backing up your data**. Database
version management is handled by Flyway: on first startup the backend automatically applies the
`V3_6_1` migration — which adds the tables and columns for the HTTP headers of an OpenAPI
Document — so you do not need to manually apply a database migration SQL script.

### Docker environment

If you are running connectCenter in a Docker environment, update the following image tags:

- `srt-web` to `3.6.1`
- `srt-http-gateway` to `3.6.1`
- `srt-repo` to `3.6.1` (optional, see the note below)
- `redis` to `7.4`

> **Note on `srt-repo`:** `srt-repo` `3.6.1` is built from the same MariaDB 11.8.9 as `3.6.0`, and
> the seed data and database schema are unchanged. It only refreshes the operating-system packages
> of the image (for example, a security update of Perl). The database schema is updated by the
> backend through Flyway, so an existing installation keeps working with `srt-repo` `3.6.0`, and
> you may update it at your convenience. A new installation should use `3.6.1`.

See [Installation with Docker](../02-getting-started/installation-docker.md) for an example
`docker-compose.yml`.

## 3.6.0

This is a platform and usability release. The backend moves to Spring Boot 4.1 on Java 21 and the
front end to Angular 22; users can sign in with a **passkey**; every tree screen gains an
**XPath-like search**; an **ACC validator** catches duplicate properties and other problems before
a release; core-component reads are served from a cache so large libraries respond faster; and an
empty MariaDB can now initialize itself. It also hardens the API's authorization, CORS and
WebSocket handling, and fixes a large number of input-validation and consistency defects.

### Enhancements

#### Sign-in

- [Issue #1815 - Sign in with a passkey (WebAuthn)](https://github.com/OAGi/Score/issues/1815)

  > Local accounts can sign in with a fingerprint, face, screen lock or security key, add and
  > remove passkeys from **Settings → Account → Passkeys**, and are told by message whenever the
  > passkeys of their account change. The feature is **off by default** and is turned on by
  > setting an RP ID and allowed origins on the server — see
  > [Passkey Setup](../02-getting-started/passkey-setup.md) and
  > [Passkey Sign-in](../04-user-guide/08-passkey-sign-in.md). The sign-in page itself was
  > redesigned.

#### Core components

- [Issue #1528 - Add Duplicate Property validation Rule to a Menu Item on the ellipse of the root component](https://github.com/OAGi/Score/issues/1528)

  > A read-only **Validate** menu item on the root node of an ACC (and of ASCCP, BCCP, BDT and
  > OAGi Extension pages) lists problems — duplicate properties, circular base ACCs, attribute
  > rules, deprecated references — in a panel, with markers on the affected tree nodes. Before
  > a base ACC is set, a property is appended or a property is refactored, the effect on the
  > other ACCs is checked and only the *newly introduced* problems are shown. See
  > [Validate an ACC](../04-user-guide/core-component-management/developer/05-acc-management.md#validate-an-acc).

- [Issue #1817 - Search the trees with XPath-like expressions through their component graph in a Web Worker](https://github.com/OAGi/Score/issues/1817)

  > The search box above the Core Component, Model Browser, BIE editor and BIE uplift trees
  > accepts path expressions (`Sender//Code`, `*[type = ACC and state = Published]`,
  > `*[count(child::*) > 5]`) with suggestions while you type, searches node definitions, and
  > runs in the background so large trees stay responsive. See
  > [Search with path expressions](../04-user-guide/core-component-management/03-search-and-browse-cc-library.md#search-with-path-expressions).

#### BIE packages and expressions

- [Issue #1733 - Populate Backward Compatibility Indicator and Revision Reason Text in BIE Package Manifest](https://github.com/OAGi/Score/issues/1733)

  > The backward compatibility indicator is now defined by explicit rules (reported separately
  > for XML Schema and JSON Schema), pairs each BIE with the BIE it replaces by id, then by
  > source, then by root ASCCP, and lists BIEs new in the package as `false`. See
  > [Backward compatibility indicator](../04-user-guide/bie-management/07-manage-bie-package.md#backward-compatibility-indicator).

- [Issue #1870 - BIE Express page ignores the configured BIE Schema filename expression](https://github.com/OAGi/Score/issues/1870)

  > The configured filename expressions are applied on the BIE Express page and on BIE Package
  > export, and the settings page offers editable samples with backend-driven suggestions.

- OpenAPI: nillable BIEs of OpenAPI 3.0 are marked `nullable` instead of an unconstrained
  `oneOf` branch, a nillable ASBIE that reuses another BIE is marked nullable, an OpenAPI
  Document title that is not a valid file name can be generated, and the **Terms of Service,
  Contact URL, Contact Email and License URL** fields are validated.

#### Settings and navigation

- [Issue #1865 - Split Application settings into sub-menu pages](https://github.com/OAGi/Score/issues/1865)
- [Issue #1866 - Add a compact layout for narrow screens to every table of score-web](https://github.com/OAGi/Score/issues/1866)

  > Application settings is now four pages (**Features**, **SMTP**, **Filename Expressions**,
  > **Web Page**) in the settings menu, and every table switches to a compact card layout on a
  > narrow screen, with a responsive side drawer for navigation.

#### Deployment and operations

- [Issue #1814 - Add a Flyway baseline so an empty MariaDB initializes itself](https://github.com/OAGi/Score/issues/1814)

  > The backend can create the whole schema in an empty MariaDB (11.x, 12.x and 13.x are
  > verified) — the `srt-repo` image is no longer required. See
  > [Using your own MariaDB](../02-getting-started/deployment.md#using-your-own-mariadb).

- Credentialed cross-origin access is now an allow-list (`SCORE_CORS_ALLOWED_ORIGINS`) — see
  [Cross-origin requests](../02-getting-started/deployment.md#cross-origin-requests-cors).

### Performance

- [Issue #1818 - Serve the CC records from a shared cache invalidated by a trigger-written change log](https://github.com/OAGi/Score/issues/1818)

  > Core-component records are cached in the JVM (Caffeine by default; Redis can be selected with
  > `spring.cache.type`) and forgotten, across backend instances, from a change log written by
  > database triggers. A record that changes also forgets the records derived from it.

- [Issue #1820 - Make the levenshtein function faster without changing its result](https://github.com/OAGi/Score/issues/1820)
- [Issue #1821 - Add default primitive lookup indexes for the data type list](https://github.com/OAGi/Score/issues/1821)
- [Issue #1822 - Read less from the database when generating a BIE expression](https://github.com/OAGi/Score/issues/1822)
- [Issue #1823 - Make Where Used of a component cheaper](https://github.com/OAGi/Score/issues/1823)
- [Issue #1824 - Load the CC list with fewer queries and cheaper count and page queries](https://github.com/OAGi/Score/issues/1824)
- [Issue #1825 - Resolve the used flag of Agency ID List and Code List values in one query](https://github.com/OAGi/Score/issues/1825)
- [Issue #1869 - XML Schema generation of a BIE in Inverse Mode runs out of memory because the whole DOM is kept](https://github.com/OAGi/Score/issues/1869)

  > The XML Schema is now written while it is generated instead of building the whole DOM, which
  > keeps memory use low for very large BIEs. Responses and static files are also compressed.

### Bug fixes

- [Issue #1813 - BIE Package XML Schema Generation Produces an Invalid Schema When an Indicator Element Appears In Multiple Files Defining the Schema](https://github.com/OAGi/Score/issues/1813)
  — global types shared by the files of a package are declared once.
- **Security hardening.** State-changing requests from other origins are rejected and sign-out
  is accepted only as `POST`; the session cookie is `SameSite=Lax`; the WebSocket endpoint
  requires a session and limits subscriptions; an open redirect in the GitHub connect flow was
  closed; PlantUML runs in its sandbox profile; and many endpoints now check the caller's role,
  ownership and state (Module Set, Release, Tenant, Tag, Core Component purge and append, Code
  List and Agency ID List purge and revision cancel, BIE Package moves, account enable/disable).
- **Input validation.** Blank or whitespace-only names, versions and identifiers are rejected for
  Libraries, Module Sets, Releases, Context Schemes, Code Lists, Agency ID List values, Tags,
  BIE Packages and Core Component comments; a circular base-ACC chain is refused; URLs of a
  Business Term are opened only when they are `http` or `https`.
- **Consistency.** A discarded library deletes its namespaces, a discarded BIE removes its
  business-term assignments, a Code List derived from another records its base code list, the
  values a base code list overwrites are reported on uplift, several Core Components purge
  together in a dependency-respecting order, and the Home page counts now match their links.
- Multi-tenant mode: an Admin sees the BIEs and business contexts of every tenant, and a
  business context connected to several tenants is listed once.

### Platform updates

- **Backend:** Spring Boot 3.5 → **4.1** (Spring Framework 7, Spring Security 7, Jackson 3) on
  **Java 21** and **Tomcat 11.0** ([Issue #1750](https://github.com/OAGi/Score/issues/1750)); jOOQ 3.21.
- **Front end:** Angular 21 → **22**, TypeScript 6.0, and the shared page, table, dialog and tree
  components that every screen is now built on
  ([Issue #1749](https://github.com/OAGi/Score/issues/1749),
  [#1816](https://github.com/OAGi/Score/issues/1816),
  [#1819](https://github.com/OAGi/Score/issues/1819)). The web image runs on unprivileged nginx.
- Docker images are built for `linux/amd64` and `linux/arm64`.
- Library updates for Trivy and `npm audit` findings.

### Upgrade note

Before proceeding with the upgrade, we strongly recommend **backing up your data**. As with
earlier 3.5 releases, database version management is handled by Flyway: on first startup the
backend applies the `V3_6_0` migration — which adds the passkey tables and lookup indexes — so you
do not need to apply a database migration SQL script manually. See
[Upgrading connectCenter](../05-operations/upgrade.md#upgrading-to-36x) for the platform changes to
check first.

### Docker environment

If you are running connectCenter in a Docker environment, update the following image tags:

- `srt-web` to `3.6.0`
- `srt-http-gateway` to `3.6.0`
- `srt-repo` to `3.6.0`

See [Installation with Docker](../02-getting-started/installation-docker.md) for an example
`docker-compose.yml`.
