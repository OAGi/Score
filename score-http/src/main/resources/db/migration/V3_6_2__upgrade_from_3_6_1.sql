-- ----------------------------------------------------
-- Migration script for Score v3.6.2                 --
--                                                   --
-- Author: Hakju Oh <hakju.oh@nist.gov>              --
-- ----------------------------------------------------

SET @OLD_FOREIGN_KEY_CHECKS = @@FOREIGN_KEY_CHECKS;
SET FOREIGN_KEY_CHECKS = 0;

SET @OLD_SQL_NOTES = @@SQL_NOTES;
SET SQL_NOTES = 0;

-- ------------------------------------------------------------------
-- The loads of release packages (#1758)
-- ------------------------------------------------------------------
--
-- A release package is loaded into a schema of its own, which is then swapped for the schema the application serves.
--
-- This table stays where it is when the schema is swapped (the swap moves every other table), so that a load can be followed
-- from its start to its end, and after it. For the same reason it has no foreign key: a foreign key to a table that is moved
-- would go with that table.
CREATE TABLE `release_package_load_job`
(
    `release_package_load_job_id` bigint(20) unsigned NOT NULL AUTO_INCREMENT COMMENT 'Primary key.',
    `state`                 varchar(20)         NOT NULL COMMENT 'Where the load is: PENDING, PREFLIGHT, LOADING, MIGRATING, COPYING, VERIFYING, SWAPPING or ROLLING_BACK while it goes on; SUCCEEDED, FAILED or ROLLED_BACK when it is over.',
    `message`               text                         DEFAULT NULL COMMENT 'What the load is doing, or why it failed.',
    `package_file_name`     varchar(255)        NOT NULL COMMENT 'The name of the file of the release package that is loaded.',
    `release_num`           varchar(100)                 DEFAULT NULL COMMENT 'The release the package adds.',
    `staging_schema`        varchar(64)                  DEFAULT NULL COMMENT 'The schema the package is loaded into, which is dropped when the load is over.',
    `backup_schema`         varchar(64)                  DEFAULT NULL COMMENT 'The schema that holds the tables the swap took out, until the swap is undone or the schema is dropped.',
    `discarded_schema`      varchar(64)                  DEFAULT NULL COMMENT 'The schema that holds the tables of the load when the swap has been undone.',
    `node_id`               varchar(100)                 DEFAULT NULL COMMENT 'The server that does the load, which is the one that was given the package.',
    `owner_user_id`         bigint(20) unsigned NOT NULL COMMENT 'The user who started the load. Not a foreign key, see the table.',
    `creation_timestamp`    datetime(6)         NOT NULL COMMENT 'Timestamp when the load was started.',
    `last_update_timestamp` datetime(6)         NOT NULL COMMENT 'Timestamp when the state or the message of the load last changed; a load that goes on and has not changed for long is taken to have been abandoned.',
    PRIMARY KEY (`release_package_load_job_id`),
    KEY `release_package_load_job_state_idx` (`state`, `last_update_timestamp`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci
  ROW_FORMAT = DYNAMIC COMMENT ='The loads of release packages, each into a schema of its own, to be swapped for the schema the application serves.';

-- ------------------------------------------------------------------
-- A lock by name, kept in the database (#1758)
-- ------------------------------------------------------------------
--
-- Every process that uses this database can take it, and keeps it until the end of a transaction.
--
-- A row is a lock: a process takes it with SELECT ... LOCK IN SHARE MODE (to go on together with the others that do) or FOR UPDATE (to be
-- alone), and holds it until its transaction ends or its connection is lost. The first use is the gate that stops every writer, of any
-- process, while the schema is swapped for one that a release package was loaded into: the writers read 'write_gate' with a shared lock
-- before they write, and a load takes it with an exclusive one. Like release_package_load_job this table stays where it is when the schema is
-- swapped (so the rows are the same before and after it), and has no foreign key and no trigger.
CREATE TABLE `named_lock`
(
    `lock_name` varchar(100) NOT NULL COMMENT 'Primary key. What the lock is for.',
    PRIMARY KEY (`lock_name`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci
  ROW_FORMAT = DYNAMIC COMMENT ='The rows that are locked, by name, to coordinate processes through the database. A lock whose row is missing does not lock anything.';

INSERT INTO `named_lock` (`lock_name`) VALUES ('write_gate');

-- ------------------------------------------------------------------
-- One check of the JSON snapshot of a log
-- ------------------------------------------------------------------

-- The column-level check `snapshot` of log.snapshot is the one to keep (V3_6_0 states it on the column).
-- A database made from the 3.4.0 baseline also has the table-level check `log_chk_1` of the same condition, which is dropped here.
-- A database that never had it is left as it is.
ALTER TABLE `log` DROP CONSTRAINT IF EXISTS `log_chk_1`;

-- ------------------------------------------------------------------
-- The primitive of an XBT manifest moved to the allowed primitives of a data type
-- ------------------------------------------------------------------

-- The CDT_PRI_ID of XBT_MANIFEST is not used any more: how a data type maps to a CDT primitive is kept in DT_AWD_PRI and DT_SC_AWD_PRI.
-- A database upgraded from before 3.4.0 still has the column (and its key and foreign key); one made from the 3.4.0 baseline does not.
ALTER TABLE `xbt_manifest`
    DROP FOREIGN KEY IF EXISTS `xbt_manifest_cdt_pri_id_fk`,
    DROP INDEX IF EXISTS `xbt_manifest_cdt_pri_id_fk`,
    DROP COLUMN IF EXISTS `cdt_pri_id`;

-- ----------------------------------------------------
-- Restyles the mail templates like the sign-in, pending and disabled pages: the same fonts, the colours of the
-- sign-in page, and the buttons of the page. The subjects are as they were.
--
-- A template that an administrator edited on the "Mail Templates" page is replaced too. A template that a database
-- does not have yet is added, with the subject that it has always had.
-- ----------------------------------------------------

UPDATE `text_template` SET `content_type` = 'text/html', `template` = REPLACE('<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta http-equiv="Content-Type" content="text/html; charset=UTF-8" />
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>Test message</title>
</head>
<body style="margin:0;padding:0;background-color:#f4f6f9;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
    <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="background-color:#f4f6f9;">
      <tr><td align="center" style="padding:32px 12px;">
        <table role="presentation" width="560" cellspacing="0" cellpadding="0" border="0" style="width:100%;max-width:560px;background-color:#ffffff;border-radius:12px;border-collapse:separate;overflow:hidden;">
          <tr>
            <td bgcolor="#051e38" style="background-color:#051e38;padding:24px 36px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <div style="color:#ffffff;font-size:20px;font-weight:600;letter-spacing:-0.3px;line-height:1.3;">NIST/OAGi connectCenter <span style="color:#ffffff;opacity:0.7;font-size:13px;font-weight:400;letter-spacing:0;">(formerly Score)</span></div>
            </td>
          </tr>
          <tr>
            <td style="padding:36px 36px 20px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <h2 style="margin:0 0 24px;color:#0077b6;font-size:28px;font-weight:700;letter-spacing:-0.5px;line-height:1.15;">Test message</h2>
              <p style="margin:0 0 14px;color:#1f2d3d;font-size:14px;line-height:1.6;">Hello @{recipient},</p>
              <p style="margin:0 0 14px;color:#1f2d3d;font-size:14px;line-height:1.6;">This is a test message sent by <b>@{sender}</b>.</p>
            </td>
          </tr>
          <tr>
            <td style="padding:0 36px 28px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <div style="border-top:1px solid #d9ebf4;padding-top:16px;color:#5b6877;font-size:12px;line-height:1.5;">If you did not expect this email, or you think the request is suspicious, do not click the button or any link in it.</div>
            </td>
          </tr>
        </table>
      </td></tr>
    </table>
</body>
</html>
', '@{', CONCAT(CHAR(36), '{')) WHERE `name` = 'test';

INSERT INTO `text_template` (`name`, `subject`, `content_type`, `template`)
SELECT 'test', 'Test', 'text/html', REPLACE('<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta http-equiv="Content-Type" content="text/html; charset=UTF-8" />
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>Test message</title>
</head>
<body style="margin:0;padding:0;background-color:#f4f6f9;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
    <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="background-color:#f4f6f9;">
      <tr><td align="center" style="padding:32px 12px;">
        <table role="presentation" width="560" cellspacing="0" cellpadding="0" border="0" style="width:100%;max-width:560px;background-color:#ffffff;border-radius:12px;border-collapse:separate;overflow:hidden;">
          <tr>
            <td bgcolor="#051e38" style="background-color:#051e38;padding:24px 36px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <div style="color:#ffffff;font-size:20px;font-weight:600;letter-spacing:-0.3px;line-height:1.3;">NIST/OAGi connectCenter <span style="color:#ffffff;opacity:0.7;font-size:13px;font-weight:400;letter-spacing:0;">(formerly Score)</span></div>
            </td>
          </tr>
          <tr>
            <td style="padding:36px 36px 20px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <h2 style="margin:0 0 24px;color:#0077b6;font-size:28px;font-weight:700;letter-spacing:-0.5px;line-height:1.15;">Test message</h2>
              <p style="margin:0 0 14px;color:#1f2d3d;font-size:14px;line-height:1.6;">Hello @{recipient},</p>
              <p style="margin:0 0 14px;color:#1f2d3d;font-size:14px;line-height:1.6;">This is a test message sent by <b>@{sender}</b>.</p>
            </td>
          </tr>
          <tr>
            <td style="padding:0 36px 28px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <div style="border-top:1px solid #d9ebf4;padding-top:16px;color:#5b6877;font-size:12px;line-height:1.5;">If you did not expect this email, or you think the request is suspicious, do not click the button or any link in it.</div>
            </td>
          </tr>
        </table>
      </td></tr>
    </table>
</body>
</html>
', '@{', CONCAT(CHAR(36), '{'))
WHERE NOT EXISTS (SELECT 1 FROM `text_template` WHERE `name` = 'test');

UPDATE `text_template` SET `content_type` = 'text/html', `template` = REPLACE('<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta http-equiv="Content-Type" content="text/html; charset=UTF-8" />
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>Verify your email address</title>
</head>
<body style="margin:0;padding:0;background-color:#f4f6f9;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
    <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="background-color:#f4f6f9;">
      <tr><td align="center" style="padding:32px 12px;">
        <table role="presentation" width="560" cellspacing="0" cellpadding="0" border="0" style="width:100%;max-width:560px;background-color:#ffffff;border-radius:12px;border-collapse:separate;overflow:hidden;">
          <tr>
            <td bgcolor="#051e38" style="background-color:#051e38;padding:24px 36px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <div style="color:#ffffff;font-size:20px;font-weight:600;letter-spacing:-0.3px;line-height:1.3;">NIST/OAGi connectCenter <span style="color:#ffffff;opacity:0.7;font-size:13px;font-weight:400;letter-spacing:0;">(formerly Score)</span></div>
            </td>
          </tr>
          <tr>
            <td style="padding:36px 36px 20px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <h2 style="margin:0 0 24px;color:#0077b6;font-size:28px;font-weight:700;letter-spacing:-0.5px;line-height:1.15;">Verify your email address</h2>
              <p style="margin:0 0 14px;color:#1f2d3d;font-size:14px;line-height:1.6;">Hello @{recipient},</p>
              <p style="margin:0 0 14px;color:#1f2d3d;font-size:14px;line-height:1.6;">Click the button below to verify this was you. If this wasn&rsquo;t you, please change your password.</p>
              <p style="margin:0 0 14px;color:#1f2d3d;font-size:14px;line-height:1.6;">This link is valid for <b>@{emailValidationValidity}</b>, until <b>@{emailValidationValidUntil}</b>. After that, you need to request a new one.</p>
              <table role="presentation" cellspacing="0" cellpadding="0" border="0" style="margin:22px 0 6px;"><tr><td align="center" bgcolor="#051e38" style="border-radius:8px;"><a href="@{emailValidationLink}" target="_blank" style="display:inline-block;padding:12px 28px;line-height:20px;color:#ffffff;font-size:14px;font-weight:600;text-decoration:none;border-radius:8px;">Verify Email Address</a></td></tr></table>
              <p style="margin:14px 0 0;color:#5b6877;font-size:12px;line-height:1.5;word-break:break-all;">If the button does not work, copy this address into your browser:<br><a href="@{emailValidationLink}" target="_blank" style="color:#0077b6;text-decoration:none;font-weight:600;">@{emailValidationLink}</a></p>
            </td>
          </tr>
          <tr>
            <td style="padding:0 36px 28px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <div style="border-top:1px solid #d9ebf4;padding-top:16px;color:#5b6877;font-size:12px;line-height:1.5;">If you did not expect this email, or you think the request is suspicious, do not click the button or any link in it.</div>
            </td>
          </tr>
        </table>
      </td></tr>
    </table>
</body>
</html>
', '@{', CONCAT(CHAR(36), '{')) WHERE `name` = 'email-validation';

INSERT INTO `text_template` (`name`, `subject`, `content_type`, `template`)
SELECT 'email-validation', 'Email Validation', 'text/html', REPLACE('<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta http-equiv="Content-Type" content="text/html; charset=UTF-8" />
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>Verify your email address</title>
</head>
<body style="margin:0;padding:0;background-color:#f4f6f9;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
    <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="background-color:#f4f6f9;">
      <tr><td align="center" style="padding:32px 12px;">
        <table role="presentation" width="560" cellspacing="0" cellpadding="0" border="0" style="width:100%;max-width:560px;background-color:#ffffff;border-radius:12px;border-collapse:separate;overflow:hidden;">
          <tr>
            <td bgcolor="#051e38" style="background-color:#051e38;padding:24px 36px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <div style="color:#ffffff;font-size:20px;font-weight:600;letter-spacing:-0.3px;line-height:1.3;">NIST/OAGi connectCenter <span style="color:#ffffff;opacity:0.7;font-size:13px;font-weight:400;letter-spacing:0;">(formerly Score)</span></div>
            </td>
          </tr>
          <tr>
            <td style="padding:36px 36px 20px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <h2 style="margin:0 0 24px;color:#0077b6;font-size:28px;font-weight:700;letter-spacing:-0.5px;line-height:1.15;">Verify your email address</h2>
              <p style="margin:0 0 14px;color:#1f2d3d;font-size:14px;line-height:1.6;">Hello @{recipient},</p>
              <p style="margin:0 0 14px;color:#1f2d3d;font-size:14px;line-height:1.6;">Click the button below to verify this was you. If this wasn&rsquo;t you, please change your password.</p>
              <p style="margin:0 0 14px;color:#1f2d3d;font-size:14px;line-height:1.6;">This link is valid for <b>@{emailValidationValidity}</b>, until <b>@{emailValidationValidUntil}</b>. After that, you need to request a new one.</p>
              <table role="presentation" cellspacing="0" cellpadding="0" border="0" style="margin:22px 0 6px;"><tr><td align="center" bgcolor="#051e38" style="border-radius:8px;"><a href="@{emailValidationLink}" target="_blank" style="display:inline-block;padding:12px 28px;line-height:20px;color:#ffffff;font-size:14px;font-weight:600;text-decoration:none;border-radius:8px;">Verify Email Address</a></td></tr></table>
              <p style="margin:14px 0 0;color:#5b6877;font-size:12px;line-height:1.5;word-break:break-all;">If the button does not work, copy this address into your browser:<br><a href="@{emailValidationLink}" target="_blank" style="color:#0077b6;text-decoration:none;font-weight:600;">@{emailValidationLink}</a></p>
            </td>
          </tr>
          <tr>
            <td style="padding:0 36px 28px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <div style="border-top:1px solid #d9ebf4;padding-top:16px;color:#5b6877;font-size:12px;line-height:1.5;">If you did not expect this email, or you think the request is suspicious, do not click the button or any link in it.</div>
            </td>
          </tr>
        </table>
      </td></tr>
    </table>
</body>
</html>
', '@{', CONCAT(CHAR(36), '{'))
WHERE NOT EXISTS (SELECT 1 FROM `text_template` WHERE `name` = 'email-validation');

UPDATE `text_template` SET `content_type` = 'text/html', `template` = REPLACE('<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta http-equiv="Content-Type" content="text/html; charset=UTF-8" />
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>BIE ownership transfer request</title>
</head>
<body style="margin:0;padding:0;background-color:#f4f6f9;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
    <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="background-color:#f4f6f9;">
      <tr><td align="center" style="padding:32px 12px;">
        <table role="presentation" width="560" cellspacing="0" cellpadding="0" border="0" style="width:100%;max-width:560px;background-color:#ffffff;border-radius:12px;border-collapse:separate;overflow:hidden;">
          <tr>
            <td bgcolor="#051e38" style="background-color:#051e38;padding:24px 36px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <div style="color:#ffffff;font-size:20px;font-weight:600;letter-spacing:-0.3px;line-height:1.3;">NIST/OAGi connectCenter <span style="color:#ffffff;opacity:0.7;font-size:13px;font-weight:400;letter-spacing:0;">(formerly Score)</span></div>
            </td>
          </tr>
          <tr>
            <td style="padding:36px 36px 20px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <h2 style="margin:0 0 24px;color:#0077b6;font-size:28px;font-weight:700;letter-spacing:-0.5px;line-height:1.15;">BIE ownership transfer request</h2>
              <p style="margin:0 0 14px;color:#1f2d3d;font-size:14px;line-height:1.6;">Hello @{recipient},</p>
              <p style="margin:0 0 14px;color:#1f2d3d;font-size:14px;line-height:1.6;"><b>@{sender}</b> requests the ownership transfer of the BIE below. Click the button below to accept this request.</p>
              <p style="margin:0 0 14px;color:#1f2d3d;font-size:14px;line-height:1.6;">This request is valid for <b>@{requestValidity}</b>, until <b>@{requestValidUntil}</b>. After that, the link expires and <b>@{sender}</b> has to send a new request.</p>
              <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="margin:4px 0 0;border-top:1px solid #d9ebf4;border-bottom:1px solid #d9ebf4;"><tr><td style="padding:7px 16px 7px 0;color:#5b6877;font-size:12px;white-space:nowrap;vertical-align:top;">BIE</td><td style="padding:7px 0;color:#1f2d3d;font-size:14px;font-weight:600;line-height:1.4;"><a href="@{bieLink}" target="_blank" style="color:#0077b6;text-decoration:none;font-weight:600;">@{bieDen}</a></td></tr><tr><td style="padding:7px 16px 7px 0;color:#5b6877;font-size:12px;white-space:nowrap;vertical-align:top;">Library</td><td style="padding:7px 0;color:#1f2d3d;font-size:14px;font-weight:600;line-height:1.4;">@{bieLibraryName}</td></tr><tr><td style="padding:7px 16px 7px 0;color:#5b6877;font-size:12px;white-space:nowrap;vertical-align:top;">Release</td><td style="padding:7px 0;color:#1f2d3d;font-size:14px;font-weight:600;line-height:1.4;">@{bieReleaseNum}</td></tr></table>
              <table role="presentation" cellspacing="0" cellpadding="0" border="0" style="margin:22px 0 6px;"><tr><td align="center" bgcolor="#051e38" style="border-radius:8px;"><a href="@{bieLink}/accept-ownership-transfer-request?q=@{requestToken}" target="_blank" style="display:inline-block;padding:12px 28px;line-height:20px;color:#ffffff;font-size:14px;font-weight:600;text-decoration:none;border-radius:8px;">Accept the ownership transfer request</a></td></tr></table>
              <p style="margin:14px 0 0;color:#5b6877;font-size:12px;line-height:1.5;word-break:break-all;">If the button does not work, copy this address into your browser:<br><a href="@{bieLink}/accept-ownership-transfer-request?q=@{requestToken}" target="_blank" style="color:#0077b6;text-decoration:none;font-weight:600;">@{bieLink}/accept-ownership-transfer-request?q=@{requestToken}</a></p>
            </td>
          </tr>
          <tr>
            <td style="padding:0 36px 28px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <div style="border-top:1px solid #d9ebf4;padding-top:16px;color:#5b6877;font-size:12px;line-height:1.5;">If you did not expect this email, or you think the request is suspicious, do not click the button or any link in it.</div>
            </td>
          </tr>
        </table>
      </td></tr>
    </table>
</body>
</html>
', '@{', CONCAT(CHAR(36), '{')) WHERE `name` = 'bie-ownership-transfer-request';

INSERT INTO `text_template` (`name`, `subject`, `content_type`, `template`)
SELECT 'bie-ownership-transfer-request', 'Request for BIE Ownership Transfer', 'text/html', REPLACE('<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta http-equiv="Content-Type" content="text/html; charset=UTF-8" />
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>BIE ownership transfer request</title>
</head>
<body style="margin:0;padding:0;background-color:#f4f6f9;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
    <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="background-color:#f4f6f9;">
      <tr><td align="center" style="padding:32px 12px;">
        <table role="presentation" width="560" cellspacing="0" cellpadding="0" border="0" style="width:100%;max-width:560px;background-color:#ffffff;border-radius:12px;border-collapse:separate;overflow:hidden;">
          <tr>
            <td bgcolor="#051e38" style="background-color:#051e38;padding:24px 36px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <div style="color:#ffffff;font-size:20px;font-weight:600;letter-spacing:-0.3px;line-height:1.3;">NIST/OAGi connectCenter <span style="color:#ffffff;opacity:0.7;font-size:13px;font-weight:400;letter-spacing:0;">(formerly Score)</span></div>
            </td>
          </tr>
          <tr>
            <td style="padding:36px 36px 20px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <h2 style="margin:0 0 24px;color:#0077b6;font-size:28px;font-weight:700;letter-spacing:-0.5px;line-height:1.15;">BIE ownership transfer request</h2>
              <p style="margin:0 0 14px;color:#1f2d3d;font-size:14px;line-height:1.6;">Hello @{recipient},</p>
              <p style="margin:0 0 14px;color:#1f2d3d;font-size:14px;line-height:1.6;"><b>@{sender}</b> requests the ownership transfer of the BIE below. Click the button below to accept this request.</p>
              <p style="margin:0 0 14px;color:#1f2d3d;font-size:14px;line-height:1.6;">This request is valid for <b>@{requestValidity}</b>, until <b>@{requestValidUntil}</b>. After that, the link expires and <b>@{sender}</b> has to send a new request.</p>
              <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="margin:4px 0 0;border-top:1px solid #d9ebf4;border-bottom:1px solid #d9ebf4;"><tr><td style="padding:7px 16px 7px 0;color:#5b6877;font-size:12px;white-space:nowrap;vertical-align:top;">BIE</td><td style="padding:7px 0;color:#1f2d3d;font-size:14px;font-weight:600;line-height:1.4;"><a href="@{bieLink}" target="_blank" style="color:#0077b6;text-decoration:none;font-weight:600;">@{bieDen}</a></td></tr><tr><td style="padding:7px 16px 7px 0;color:#5b6877;font-size:12px;white-space:nowrap;vertical-align:top;">Library</td><td style="padding:7px 0;color:#1f2d3d;font-size:14px;font-weight:600;line-height:1.4;">@{bieLibraryName}</td></tr><tr><td style="padding:7px 16px 7px 0;color:#5b6877;font-size:12px;white-space:nowrap;vertical-align:top;">Release</td><td style="padding:7px 0;color:#1f2d3d;font-size:14px;font-weight:600;line-height:1.4;">@{bieReleaseNum}</td></tr></table>
              <table role="presentation" cellspacing="0" cellpadding="0" border="0" style="margin:22px 0 6px;"><tr><td align="center" bgcolor="#051e38" style="border-radius:8px;"><a href="@{bieLink}/accept-ownership-transfer-request?q=@{requestToken}" target="_blank" style="display:inline-block;padding:12px 28px;line-height:20px;color:#ffffff;font-size:14px;font-weight:600;text-decoration:none;border-radius:8px;">Accept the ownership transfer request</a></td></tr></table>
              <p style="margin:14px 0 0;color:#5b6877;font-size:12px;line-height:1.5;word-break:break-all;">If the button does not work, copy this address into your browser:<br><a href="@{bieLink}/accept-ownership-transfer-request?q=@{requestToken}" target="_blank" style="color:#0077b6;text-decoration:none;font-weight:600;">@{bieLink}/accept-ownership-transfer-request?q=@{requestToken}</a></p>
            </td>
          </tr>
          <tr>
            <td style="padding:0 36px 28px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <div style="border-top:1px solid #d9ebf4;padding-top:16px;color:#5b6877;font-size:12px;line-height:1.5;">If you did not expect this email, or you think the request is suspicious, do not click the button or any link in it.</div>
            </td>
          </tr>
        </table>
      </td></tr>
    </table>
</body>
</html>
', '@{', CONCAT(CHAR(36), '{'))
WHERE NOT EXISTS (SELECT 1 FROM `text_template` WHERE `name` = 'bie-ownership-transfer-request');

UPDATE `text_template` SET `content_type` = 'text/html', `template` = REPLACE('<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta http-equiv="Content-Type" content="text/html; charset=UTF-8" />
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>BIE ownership transfer accepted</title>
</head>
<body style="margin:0;padding:0;background-color:#f4f6f9;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
    <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="background-color:#f4f6f9;">
      <tr><td align="center" style="padding:32px 12px;">
        <table role="presentation" width="560" cellspacing="0" cellpadding="0" border="0" style="width:100%;max-width:560px;background-color:#ffffff;border-radius:12px;border-collapse:separate;overflow:hidden;">
          <tr>
            <td bgcolor="#051e38" style="background-color:#051e38;padding:24px 36px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <div style="color:#ffffff;font-size:20px;font-weight:600;letter-spacing:-0.3px;line-height:1.3;">NIST/OAGi connectCenter <span style="color:#ffffff;opacity:0.7;font-size:13px;font-weight:400;letter-spacing:0;">(formerly Score)</span></div>
            </td>
          </tr>
          <tr>
            <td style="padding:36px 36px 20px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <h2 style="margin:0 0 24px;color:#0077b6;font-size:28px;font-weight:700;letter-spacing:-0.5px;line-height:1.15;">BIE ownership transfer accepted</h2>
              <p style="margin:0 0 14px;color:#1f2d3d;font-size:14px;line-height:1.6;">Hello @{recipient},</p>
              <p style="margin:0 0 14px;color:#1f2d3d;font-size:14px;line-height:1.6;"><b>@{sender}</b> accepted your ownership transfer request for the BIE below.</p>
              <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="margin:4px 0 0;border-top:1px solid #d9ebf4;border-bottom:1px solid #d9ebf4;"><tr><td style="padding:7px 16px 7px 0;color:#5b6877;font-size:12px;white-space:nowrap;vertical-align:top;">BIE</td><td style="padding:7px 0;color:#1f2d3d;font-size:14px;font-weight:600;line-height:1.4;"><a href="@{bieLink}" target="_blank" style="color:#0077b6;text-decoration:none;font-weight:600;">@{bieDen}</a></td></tr><tr><td style="padding:7px 16px 7px 0;color:#5b6877;font-size:12px;white-space:nowrap;vertical-align:top;">Library</td><td style="padding:7px 0;color:#1f2d3d;font-size:14px;font-weight:600;line-height:1.4;">@{bieLibraryName}</td></tr><tr><td style="padding:7px 16px 7px 0;color:#5b6877;font-size:12px;white-space:nowrap;vertical-align:top;">Release</td><td style="padding:7px 0;color:#1f2d3d;font-size:14px;font-weight:600;line-height:1.4;">@{bieReleaseNum}</td></tr></table>
              <table role="presentation" cellspacing="0" cellpadding="0" border="0" style="margin:22px 0 6px;"><tr><td align="center" bgcolor="#051e38" style="border-radius:8px;"><a href="@{bieLink}" target="_blank" style="display:inline-block;padding:12px 28px;line-height:20px;color:#ffffff;font-size:14px;font-weight:600;text-decoration:none;border-radius:8px;">Open the BIE</a></td></tr></table>
              <p style="margin:14px 0 0;color:#5b6877;font-size:12px;line-height:1.5;word-break:break-all;">If the button does not work, copy this address into your browser:<br><a href="@{bieLink}" target="_blank" style="color:#0077b6;text-decoration:none;font-weight:600;">@{bieLink}</a></p>
            </td>
          </tr>
          <tr>
            <td style="padding:0 36px 28px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <div style="border-top:1px solid #d9ebf4;padding-top:16px;color:#5b6877;font-size:12px;line-height:1.5;">If you did not expect this email, or you think the request is suspicious, do not click the button or any link in it.</div>
            </td>
          </tr>
        </table>
      </td></tr>
    </table>
</body>
</html>
', '@{', CONCAT(CHAR(36), '{')) WHERE `name` = 'bie-ownership-transfer-acceptance';

INSERT INTO `text_template` (`name`, `subject`, `content_type`, `template`)
SELECT 'bie-ownership-transfer-acceptance', 'BIE Ownership Transfer Acceptance', 'text/html', REPLACE('<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta http-equiv="Content-Type" content="text/html; charset=UTF-8" />
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>BIE ownership transfer accepted</title>
</head>
<body style="margin:0;padding:0;background-color:#f4f6f9;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
    <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="background-color:#f4f6f9;">
      <tr><td align="center" style="padding:32px 12px;">
        <table role="presentation" width="560" cellspacing="0" cellpadding="0" border="0" style="width:100%;max-width:560px;background-color:#ffffff;border-radius:12px;border-collapse:separate;overflow:hidden;">
          <tr>
            <td bgcolor="#051e38" style="background-color:#051e38;padding:24px 36px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <div style="color:#ffffff;font-size:20px;font-weight:600;letter-spacing:-0.3px;line-height:1.3;">NIST/OAGi connectCenter <span style="color:#ffffff;opacity:0.7;font-size:13px;font-weight:400;letter-spacing:0;">(formerly Score)</span></div>
            </td>
          </tr>
          <tr>
            <td style="padding:36px 36px 20px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <h2 style="margin:0 0 24px;color:#0077b6;font-size:28px;font-weight:700;letter-spacing:-0.5px;line-height:1.15;">BIE ownership transfer accepted</h2>
              <p style="margin:0 0 14px;color:#1f2d3d;font-size:14px;line-height:1.6;">Hello @{recipient},</p>
              <p style="margin:0 0 14px;color:#1f2d3d;font-size:14px;line-height:1.6;"><b>@{sender}</b> accepted your ownership transfer request for the BIE below.</p>
              <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="margin:4px 0 0;border-top:1px solid #d9ebf4;border-bottom:1px solid #d9ebf4;"><tr><td style="padding:7px 16px 7px 0;color:#5b6877;font-size:12px;white-space:nowrap;vertical-align:top;">BIE</td><td style="padding:7px 0;color:#1f2d3d;font-size:14px;font-weight:600;line-height:1.4;"><a href="@{bieLink}" target="_blank" style="color:#0077b6;text-decoration:none;font-weight:600;">@{bieDen}</a></td></tr><tr><td style="padding:7px 16px 7px 0;color:#5b6877;font-size:12px;white-space:nowrap;vertical-align:top;">Library</td><td style="padding:7px 0;color:#1f2d3d;font-size:14px;font-weight:600;line-height:1.4;">@{bieLibraryName}</td></tr><tr><td style="padding:7px 16px 7px 0;color:#5b6877;font-size:12px;white-space:nowrap;vertical-align:top;">Release</td><td style="padding:7px 0;color:#1f2d3d;font-size:14px;font-weight:600;line-height:1.4;">@{bieReleaseNum}</td></tr></table>
              <table role="presentation" cellspacing="0" cellpadding="0" border="0" style="margin:22px 0 6px;"><tr><td align="center" bgcolor="#051e38" style="border-radius:8px;"><a href="@{bieLink}" target="_blank" style="display:inline-block;padding:12px 28px;line-height:20px;color:#ffffff;font-size:14px;font-weight:600;text-decoration:none;border-radius:8px;">Open the BIE</a></td></tr></table>
              <p style="margin:14px 0 0;color:#5b6877;font-size:12px;line-height:1.5;word-break:break-all;">If the button does not work, copy this address into your browser:<br><a href="@{bieLink}" target="_blank" style="color:#0077b6;text-decoration:none;font-weight:600;">@{bieLink}</a></p>
            </td>
          </tr>
          <tr>
            <td style="padding:0 36px 28px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <div style="border-top:1px solid #d9ebf4;padding-top:16px;color:#5b6877;font-size:12px;line-height:1.5;">If you did not expect this email, or you think the request is suspicious, do not click the button or any link in it.</div>
            </td>
          </tr>
        </table>
      </td></tr>
    </table>
</body>
</html>
', '@{', CONCAT(CHAR(36), '{'))
WHERE NOT EXISTS (SELECT 1 FROM `text_template` WHERE `name` = 'bie-ownership-transfer-acceptance');

UPDATE `text_template` SET `content_type` = 'text/html', `template` = REPLACE('<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta http-equiv="Content-Type" content="text/html; charset=UTF-8" />
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>BIE Package ownership transfer request</title>
</head>
<body style="margin:0;padding:0;background-color:#f4f6f9;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
    <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="background-color:#f4f6f9;">
      <tr><td align="center" style="padding:32px 12px;">
        <table role="presentation" width="560" cellspacing="0" cellpadding="0" border="0" style="width:100%;max-width:560px;background-color:#ffffff;border-radius:12px;border-collapse:separate;overflow:hidden;">
          <tr>
            <td bgcolor="#051e38" style="background-color:#051e38;padding:24px 36px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <div style="color:#ffffff;font-size:20px;font-weight:600;letter-spacing:-0.3px;line-height:1.3;">NIST/OAGi connectCenter <span style="color:#ffffff;opacity:0.7;font-size:13px;font-weight:400;letter-spacing:0;">(formerly Score)</span></div>
            </td>
          </tr>
          <tr>
            <td style="padding:36px 36px 20px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <h2 style="margin:0 0 24px;color:#0077b6;font-size:28px;font-weight:700;letter-spacing:-0.5px;line-height:1.15;">BIE Package ownership transfer request</h2>
              <p style="margin:0 0 14px;color:#1f2d3d;font-size:14px;line-height:1.6;">Hello @{recipient},</p>
              <p style="margin:0 0 14px;color:#1f2d3d;font-size:14px;line-height:1.6;"><b>@{sender}</b> requests the ownership transfer of the BIE Package below. Click the button below to accept this request.</p>
              <p style="margin:0 0 14px;color:#1f2d3d;font-size:14px;line-height:1.6;">This request is valid for <b>@{requestValidity}</b>, until <b>@{requestValidUntil}</b>. After that, the link expires and <b>@{sender}</b> has to send a new request.</p>
              <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="margin:4px 0 0;border-top:1px solid #d9ebf4;border-bottom:1px solid #d9ebf4;"><tr><td style="padding:7px 16px 7px 0;color:#5b6877;font-size:12px;white-space:nowrap;vertical-align:top;">Package Name</td><td style="padding:7px 0;color:#1f2d3d;font-size:14px;font-weight:600;line-height:1.4;"><a href="@{biePackageLink}" target="_blank" style="color:#0077b6;text-decoration:none;font-weight:600;">@{biePackageName}</a></td></tr><tr><td style="padding:7px 16px 7px 0;color:#5b6877;font-size:12px;white-space:nowrap;vertical-align:top;">Version ID</td><td style="padding:7px 0;color:#1f2d3d;font-size:14px;font-weight:600;line-height:1.4;">@{biePackageVersionId}</td></tr><tr><td style="padding:7px 16px 7px 0;color:#5b6877;font-size:12px;white-space:nowrap;vertical-align:top;">Version Name</td><td style="padding:7px 0;color:#1f2d3d;font-size:14px;font-weight:600;line-height:1.4;">@{biePackageVersionName}</td></tr></table>
              <table role="presentation" cellspacing="0" cellpadding="0" border="0" style="margin:22px 0 6px;"><tr><td align="center" bgcolor="#051e38" style="border-radius:8px;"><a href="@{biePackageLink}/accept-ownership-transfer-request?q=@{requestToken}" target="_blank" style="display:inline-block;padding:12px 28px;line-height:20px;color:#ffffff;font-size:14px;font-weight:600;text-decoration:none;border-radius:8px;">Accept the ownership transfer request</a></td></tr></table>
              <p style="margin:14px 0 0;color:#5b6877;font-size:12px;line-height:1.5;word-break:break-all;">If the button does not work, copy this address into your browser:<br><a href="@{biePackageLink}/accept-ownership-transfer-request?q=@{requestToken}" target="_blank" style="color:#0077b6;text-decoration:none;font-weight:600;">@{biePackageLink}/accept-ownership-transfer-request?q=@{requestToken}</a></p>
            </td>
          </tr>
          <tr>
            <td style="padding:0 36px 28px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <div style="border-top:1px solid #d9ebf4;padding-top:16px;color:#5b6877;font-size:12px;line-height:1.5;">If you did not expect this email, or you think the request is suspicious, do not click the button or any link in it.</div>
            </td>
          </tr>
        </table>
      </td></tr>
    </table>
</body>
</html>
', '@{', CONCAT(CHAR(36), '{')) WHERE `name` = 'bie-package-ownership-transfer-request';

INSERT INTO `text_template` (`name`, `subject`, `content_type`, `template`)
SELECT 'bie-package-ownership-transfer-request', 'Request for BIE Package Ownership Transfer', 'text/html', REPLACE('<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta http-equiv="Content-Type" content="text/html; charset=UTF-8" />
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>BIE Package ownership transfer request</title>
</head>
<body style="margin:0;padding:0;background-color:#f4f6f9;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
    <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="background-color:#f4f6f9;">
      <tr><td align="center" style="padding:32px 12px;">
        <table role="presentation" width="560" cellspacing="0" cellpadding="0" border="0" style="width:100%;max-width:560px;background-color:#ffffff;border-radius:12px;border-collapse:separate;overflow:hidden;">
          <tr>
            <td bgcolor="#051e38" style="background-color:#051e38;padding:24px 36px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <div style="color:#ffffff;font-size:20px;font-weight:600;letter-spacing:-0.3px;line-height:1.3;">NIST/OAGi connectCenter <span style="color:#ffffff;opacity:0.7;font-size:13px;font-weight:400;letter-spacing:0;">(formerly Score)</span></div>
            </td>
          </tr>
          <tr>
            <td style="padding:36px 36px 20px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <h2 style="margin:0 0 24px;color:#0077b6;font-size:28px;font-weight:700;letter-spacing:-0.5px;line-height:1.15;">BIE Package ownership transfer request</h2>
              <p style="margin:0 0 14px;color:#1f2d3d;font-size:14px;line-height:1.6;">Hello @{recipient},</p>
              <p style="margin:0 0 14px;color:#1f2d3d;font-size:14px;line-height:1.6;"><b>@{sender}</b> requests the ownership transfer of the BIE Package below. Click the button below to accept this request.</p>
              <p style="margin:0 0 14px;color:#1f2d3d;font-size:14px;line-height:1.6;">This request is valid for <b>@{requestValidity}</b>, until <b>@{requestValidUntil}</b>. After that, the link expires and <b>@{sender}</b> has to send a new request.</p>
              <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="margin:4px 0 0;border-top:1px solid #d9ebf4;border-bottom:1px solid #d9ebf4;"><tr><td style="padding:7px 16px 7px 0;color:#5b6877;font-size:12px;white-space:nowrap;vertical-align:top;">Package Name</td><td style="padding:7px 0;color:#1f2d3d;font-size:14px;font-weight:600;line-height:1.4;"><a href="@{biePackageLink}" target="_blank" style="color:#0077b6;text-decoration:none;font-weight:600;">@{biePackageName}</a></td></tr><tr><td style="padding:7px 16px 7px 0;color:#5b6877;font-size:12px;white-space:nowrap;vertical-align:top;">Version ID</td><td style="padding:7px 0;color:#1f2d3d;font-size:14px;font-weight:600;line-height:1.4;">@{biePackageVersionId}</td></tr><tr><td style="padding:7px 16px 7px 0;color:#5b6877;font-size:12px;white-space:nowrap;vertical-align:top;">Version Name</td><td style="padding:7px 0;color:#1f2d3d;font-size:14px;font-weight:600;line-height:1.4;">@{biePackageVersionName}</td></tr></table>
              <table role="presentation" cellspacing="0" cellpadding="0" border="0" style="margin:22px 0 6px;"><tr><td align="center" bgcolor="#051e38" style="border-radius:8px;"><a href="@{biePackageLink}/accept-ownership-transfer-request?q=@{requestToken}" target="_blank" style="display:inline-block;padding:12px 28px;line-height:20px;color:#ffffff;font-size:14px;font-weight:600;text-decoration:none;border-radius:8px;">Accept the ownership transfer request</a></td></tr></table>
              <p style="margin:14px 0 0;color:#5b6877;font-size:12px;line-height:1.5;word-break:break-all;">If the button does not work, copy this address into your browser:<br><a href="@{biePackageLink}/accept-ownership-transfer-request?q=@{requestToken}" target="_blank" style="color:#0077b6;text-decoration:none;font-weight:600;">@{biePackageLink}/accept-ownership-transfer-request?q=@{requestToken}</a></p>
            </td>
          </tr>
          <tr>
            <td style="padding:0 36px 28px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <div style="border-top:1px solid #d9ebf4;padding-top:16px;color:#5b6877;font-size:12px;line-height:1.5;">If you did not expect this email, or you think the request is suspicious, do not click the button or any link in it.</div>
            </td>
          </tr>
        </table>
      </td></tr>
    </table>
</body>
</html>
', '@{', CONCAT(CHAR(36), '{'))
WHERE NOT EXISTS (SELECT 1 FROM `text_template` WHERE `name` = 'bie-package-ownership-transfer-request');

UPDATE `text_template` SET `content_type` = 'text/html', `template` = REPLACE('<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta http-equiv="Content-Type" content="text/html; charset=UTF-8" />
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>BIE Package ownership transfer accepted</title>
</head>
<body style="margin:0;padding:0;background-color:#f4f6f9;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
    <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="background-color:#f4f6f9;">
      <tr><td align="center" style="padding:32px 12px;">
        <table role="presentation" width="560" cellspacing="0" cellpadding="0" border="0" style="width:100%;max-width:560px;background-color:#ffffff;border-radius:12px;border-collapse:separate;overflow:hidden;">
          <tr>
            <td bgcolor="#051e38" style="background-color:#051e38;padding:24px 36px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <div style="color:#ffffff;font-size:20px;font-weight:600;letter-spacing:-0.3px;line-height:1.3;">NIST/OAGi connectCenter <span style="color:#ffffff;opacity:0.7;font-size:13px;font-weight:400;letter-spacing:0;">(formerly Score)</span></div>
            </td>
          </tr>
          <tr>
            <td style="padding:36px 36px 20px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <h2 style="margin:0 0 24px;color:#0077b6;font-size:28px;font-weight:700;letter-spacing:-0.5px;line-height:1.15;">BIE Package ownership transfer accepted</h2>
              <p style="margin:0 0 14px;color:#1f2d3d;font-size:14px;line-height:1.6;">Hello @{recipient},</p>
              <p style="margin:0 0 14px;color:#1f2d3d;font-size:14px;line-height:1.6;"><b>@{sender}</b> accepted your ownership transfer request for the BIE Package below.</p>
              <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="margin:4px 0 0;border-top:1px solid #d9ebf4;border-bottom:1px solid #d9ebf4;"><tr><td style="padding:7px 16px 7px 0;color:#5b6877;font-size:12px;white-space:nowrap;vertical-align:top;">Package Name</td><td style="padding:7px 0;color:#1f2d3d;font-size:14px;font-weight:600;line-height:1.4;"><a href="@{biePackageLink}" target="_blank" style="color:#0077b6;text-decoration:none;font-weight:600;">@{biePackageName}</a></td></tr><tr><td style="padding:7px 16px 7px 0;color:#5b6877;font-size:12px;white-space:nowrap;vertical-align:top;">Version ID</td><td style="padding:7px 0;color:#1f2d3d;font-size:14px;font-weight:600;line-height:1.4;">@{biePackageVersionId}</td></tr><tr><td style="padding:7px 16px 7px 0;color:#5b6877;font-size:12px;white-space:nowrap;vertical-align:top;">Version Name</td><td style="padding:7px 0;color:#1f2d3d;font-size:14px;font-weight:600;line-height:1.4;">@{biePackageVersionName}</td></tr></table>
              <table role="presentation" cellspacing="0" cellpadding="0" border="0" style="margin:22px 0 6px;"><tr><td align="center" bgcolor="#051e38" style="border-radius:8px;"><a href="@{biePackageLink}" target="_blank" style="display:inline-block;padding:12px 28px;line-height:20px;color:#ffffff;font-size:14px;font-weight:600;text-decoration:none;border-radius:8px;">Open the BIE Package</a></td></tr></table>
              <p style="margin:14px 0 0;color:#5b6877;font-size:12px;line-height:1.5;word-break:break-all;">If the button does not work, copy this address into your browser:<br><a href="@{biePackageLink}" target="_blank" style="color:#0077b6;text-decoration:none;font-weight:600;">@{biePackageLink}</a></p>
            </td>
          </tr>
          <tr>
            <td style="padding:0 36px 28px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <div style="border-top:1px solid #d9ebf4;padding-top:16px;color:#5b6877;font-size:12px;line-height:1.5;">If you did not expect this email, or you think the request is suspicious, do not click the button or any link in it.</div>
            </td>
          </tr>
        </table>
      </td></tr>
    </table>
</body>
</html>
', '@{', CONCAT(CHAR(36), '{')) WHERE `name` = 'bie-package-ownership-transfer-acceptance';

INSERT INTO `text_template` (`name`, `subject`, `content_type`, `template`)
SELECT 'bie-package-ownership-transfer-acceptance', 'BIE Package Ownership Transfer Acceptance', 'text/html', REPLACE('<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta http-equiv="Content-Type" content="text/html; charset=UTF-8" />
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>BIE Package ownership transfer accepted</title>
</head>
<body style="margin:0;padding:0;background-color:#f4f6f9;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
    <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="background-color:#f4f6f9;">
      <tr><td align="center" style="padding:32px 12px;">
        <table role="presentation" width="560" cellspacing="0" cellpadding="0" border="0" style="width:100%;max-width:560px;background-color:#ffffff;border-radius:12px;border-collapse:separate;overflow:hidden;">
          <tr>
            <td bgcolor="#051e38" style="background-color:#051e38;padding:24px 36px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <div style="color:#ffffff;font-size:20px;font-weight:600;letter-spacing:-0.3px;line-height:1.3;">NIST/OAGi connectCenter <span style="color:#ffffff;opacity:0.7;font-size:13px;font-weight:400;letter-spacing:0;">(formerly Score)</span></div>
            </td>
          </tr>
          <tr>
            <td style="padding:36px 36px 20px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <h2 style="margin:0 0 24px;color:#0077b6;font-size:28px;font-weight:700;letter-spacing:-0.5px;line-height:1.15;">BIE Package ownership transfer accepted</h2>
              <p style="margin:0 0 14px;color:#1f2d3d;font-size:14px;line-height:1.6;">Hello @{recipient},</p>
              <p style="margin:0 0 14px;color:#1f2d3d;font-size:14px;line-height:1.6;"><b>@{sender}</b> accepted your ownership transfer request for the BIE Package below.</p>
              <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="margin:4px 0 0;border-top:1px solid #d9ebf4;border-bottom:1px solid #d9ebf4;"><tr><td style="padding:7px 16px 7px 0;color:#5b6877;font-size:12px;white-space:nowrap;vertical-align:top;">Package Name</td><td style="padding:7px 0;color:#1f2d3d;font-size:14px;font-weight:600;line-height:1.4;"><a href="@{biePackageLink}" target="_blank" style="color:#0077b6;text-decoration:none;font-weight:600;">@{biePackageName}</a></td></tr><tr><td style="padding:7px 16px 7px 0;color:#5b6877;font-size:12px;white-space:nowrap;vertical-align:top;">Version ID</td><td style="padding:7px 0;color:#1f2d3d;font-size:14px;font-weight:600;line-height:1.4;">@{biePackageVersionId}</td></tr><tr><td style="padding:7px 16px 7px 0;color:#5b6877;font-size:12px;white-space:nowrap;vertical-align:top;">Version Name</td><td style="padding:7px 0;color:#1f2d3d;font-size:14px;font-weight:600;line-height:1.4;">@{biePackageVersionName}</td></tr></table>
              <table role="presentation" cellspacing="0" cellpadding="0" border="0" style="margin:22px 0 6px;"><tr><td align="center" bgcolor="#051e38" style="border-radius:8px;"><a href="@{biePackageLink}" target="_blank" style="display:inline-block;padding:12px 28px;line-height:20px;color:#ffffff;font-size:14px;font-weight:600;text-decoration:none;border-radius:8px;">Open the BIE Package</a></td></tr></table>
              <p style="margin:14px 0 0;color:#5b6877;font-size:12px;line-height:1.5;word-break:break-all;">If the button does not work, copy this address into your browser:<br><a href="@{biePackageLink}" target="_blank" style="color:#0077b6;text-decoration:none;font-weight:600;">@{biePackageLink}</a></p>
            </td>
          </tr>
          <tr>
            <td style="padding:0 36px 28px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <div style="border-top:1px solid #d9ebf4;padding-top:16px;color:#5b6877;font-size:12px;line-height:1.5;">If you did not expect this email, or you think the request is suspicious, do not click the button or any link in it.</div>
            </td>
          </tr>
        </table>
      </td></tr>
    </table>
</body>
</html>
', '@{', CONCAT(CHAR(36), '{'))
WHERE NOT EXISTS (SELECT 1 FROM `text_template` WHERE `name` = 'bie-package-ownership-transfer-acceptance');

UPDATE `text_template` SET `content_type` = 'text/html', `template` = REPLACE('<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta http-equiv="Content-Type" content="text/html; charset=UTF-8" />
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>Core component ownership transfer request</title>
</head>
<body style="margin:0;padding:0;background-color:#f4f6f9;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
    <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="background-color:#f4f6f9;">
      <tr><td align="center" style="padding:32px 12px;">
        <table role="presentation" width="560" cellspacing="0" cellpadding="0" border="0" style="width:100%;max-width:560px;background-color:#ffffff;border-radius:12px;border-collapse:separate;overflow:hidden;">
          <tr>
            <td bgcolor="#051e38" style="background-color:#051e38;padding:24px 36px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <div style="color:#ffffff;font-size:20px;font-weight:600;letter-spacing:-0.3px;line-height:1.3;">NIST/OAGi connectCenter <span style="color:#ffffff;opacity:0.7;font-size:13px;font-weight:400;letter-spacing:0;">(formerly Score)</span></div>
            </td>
          </tr>
          <tr>
            <td style="padding:36px 36px 20px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <h2 style="margin:0 0 24px;color:#0077b6;font-size:28px;font-weight:700;letter-spacing:-0.5px;line-height:1.15;">Core component ownership transfer request</h2>
              <p style="margin:0 0 14px;color:#1f2d3d;font-size:14px;line-height:1.6;">Hello @{recipient},</p>
              <p style="margin:0 0 14px;color:#1f2d3d;font-size:14px;line-height:1.6;"><b>@{sender}</b> requests the ownership transfer of the core component below. Click the button below to accept this request.</p>
              <p style="margin:0 0 14px;color:#1f2d3d;font-size:14px;line-height:1.6;">This request is valid for <b>@{requestValidity}</b>, until <b>@{requestValidUntil}</b>. After that, the link expires and <b>@{sender}</b> has to send a new request.</p>
              <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="margin:4px 0 0;border-top:1px solid #d9ebf4;border-bottom:1px solid #d9ebf4;"><tr><td style="padding:7px 16px 7px 0;color:#5b6877;font-size:12px;white-space:nowrap;vertical-align:top;">Core Component</td><td style="padding:7px 0;color:#1f2d3d;font-size:14px;font-weight:600;line-height:1.4;"><a href="@{ccLink}" target="_blank" style="color:#0077b6;text-decoration:none;font-weight:600;">@{ccDen}</a></td></tr><tr><td style="padding:7px 16px 7px 0;color:#5b6877;font-size:12px;white-space:nowrap;vertical-align:top;">Type</td><td style="padding:7px 0;color:#1f2d3d;font-size:14px;font-weight:600;line-height:1.4;">@{ccType}</td></tr><tr><td style="padding:7px 16px 7px 0;color:#5b6877;font-size:12px;white-space:nowrap;vertical-align:top;">Library</td><td style="padding:7px 0;color:#1f2d3d;font-size:14px;font-weight:600;line-height:1.4;">@{ccLibraryName}</td></tr><tr><td style="padding:7px 16px 7px 0;color:#5b6877;font-size:12px;white-space:nowrap;vertical-align:top;">Release</td><td style="padding:7px 0;color:#1f2d3d;font-size:14px;font-weight:600;line-height:1.4;">@{ccReleaseNum}</td></tr></table>
              <table role="presentation" cellspacing="0" cellpadding="0" border="0" style="margin:22px 0 6px;"><tr><td align="center" bgcolor="#051e38" style="border-radius:8px;"><a href="@{ccLink}/accept-ownership-transfer-request?q=@{requestToken}" target="_blank" style="display:inline-block;padding:12px 28px;line-height:20px;color:#ffffff;font-size:14px;font-weight:600;text-decoration:none;border-radius:8px;">Accept the ownership transfer request</a></td></tr></table>
              <p style="margin:14px 0 0;color:#5b6877;font-size:12px;line-height:1.5;word-break:break-all;">If the button does not work, copy this address into your browser:<br><a href="@{ccLink}/accept-ownership-transfer-request?q=@{requestToken}" target="_blank" style="color:#0077b6;text-decoration:none;font-weight:600;">@{ccLink}/accept-ownership-transfer-request?q=@{requestToken}</a></p>
            </td>
          </tr>
          <tr>
            <td style="padding:0 36px 28px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <div style="border-top:1px solid #d9ebf4;padding-top:16px;color:#5b6877;font-size:12px;line-height:1.5;">If you did not expect this email, or you think the request is suspicious, do not click the button or any link in it.</div>
            </td>
          </tr>
        </table>
      </td></tr>
    </table>
</body>
</html>
', '@{', CONCAT(CHAR(36), '{')) WHERE `name` = 'cc-ownership-transfer-request';

INSERT INTO `text_template` (`name`, `subject`, `content_type`, `template`)
SELECT 'cc-ownership-transfer-request', 'Request for Core Component Ownership Transfer', 'text/html', REPLACE('<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta http-equiv="Content-Type" content="text/html; charset=UTF-8" />
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>Core component ownership transfer request</title>
</head>
<body style="margin:0;padding:0;background-color:#f4f6f9;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
    <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="background-color:#f4f6f9;">
      <tr><td align="center" style="padding:32px 12px;">
        <table role="presentation" width="560" cellspacing="0" cellpadding="0" border="0" style="width:100%;max-width:560px;background-color:#ffffff;border-radius:12px;border-collapse:separate;overflow:hidden;">
          <tr>
            <td bgcolor="#051e38" style="background-color:#051e38;padding:24px 36px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <div style="color:#ffffff;font-size:20px;font-weight:600;letter-spacing:-0.3px;line-height:1.3;">NIST/OAGi connectCenter <span style="color:#ffffff;opacity:0.7;font-size:13px;font-weight:400;letter-spacing:0;">(formerly Score)</span></div>
            </td>
          </tr>
          <tr>
            <td style="padding:36px 36px 20px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <h2 style="margin:0 0 24px;color:#0077b6;font-size:28px;font-weight:700;letter-spacing:-0.5px;line-height:1.15;">Core component ownership transfer request</h2>
              <p style="margin:0 0 14px;color:#1f2d3d;font-size:14px;line-height:1.6;">Hello @{recipient},</p>
              <p style="margin:0 0 14px;color:#1f2d3d;font-size:14px;line-height:1.6;"><b>@{sender}</b> requests the ownership transfer of the core component below. Click the button below to accept this request.</p>
              <p style="margin:0 0 14px;color:#1f2d3d;font-size:14px;line-height:1.6;">This request is valid for <b>@{requestValidity}</b>, until <b>@{requestValidUntil}</b>. After that, the link expires and <b>@{sender}</b> has to send a new request.</p>
              <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="margin:4px 0 0;border-top:1px solid #d9ebf4;border-bottom:1px solid #d9ebf4;"><tr><td style="padding:7px 16px 7px 0;color:#5b6877;font-size:12px;white-space:nowrap;vertical-align:top;">Core Component</td><td style="padding:7px 0;color:#1f2d3d;font-size:14px;font-weight:600;line-height:1.4;"><a href="@{ccLink}" target="_blank" style="color:#0077b6;text-decoration:none;font-weight:600;">@{ccDen}</a></td></tr><tr><td style="padding:7px 16px 7px 0;color:#5b6877;font-size:12px;white-space:nowrap;vertical-align:top;">Type</td><td style="padding:7px 0;color:#1f2d3d;font-size:14px;font-weight:600;line-height:1.4;">@{ccType}</td></tr><tr><td style="padding:7px 16px 7px 0;color:#5b6877;font-size:12px;white-space:nowrap;vertical-align:top;">Library</td><td style="padding:7px 0;color:#1f2d3d;font-size:14px;font-weight:600;line-height:1.4;">@{ccLibraryName}</td></tr><tr><td style="padding:7px 16px 7px 0;color:#5b6877;font-size:12px;white-space:nowrap;vertical-align:top;">Release</td><td style="padding:7px 0;color:#1f2d3d;font-size:14px;font-weight:600;line-height:1.4;">@{ccReleaseNum}</td></tr></table>
              <table role="presentation" cellspacing="0" cellpadding="0" border="0" style="margin:22px 0 6px;"><tr><td align="center" bgcolor="#051e38" style="border-radius:8px;"><a href="@{ccLink}/accept-ownership-transfer-request?q=@{requestToken}" target="_blank" style="display:inline-block;padding:12px 28px;line-height:20px;color:#ffffff;font-size:14px;font-weight:600;text-decoration:none;border-radius:8px;">Accept the ownership transfer request</a></td></tr></table>
              <p style="margin:14px 0 0;color:#5b6877;font-size:12px;line-height:1.5;word-break:break-all;">If the button does not work, copy this address into your browser:<br><a href="@{ccLink}/accept-ownership-transfer-request?q=@{requestToken}" target="_blank" style="color:#0077b6;text-decoration:none;font-weight:600;">@{ccLink}/accept-ownership-transfer-request?q=@{requestToken}</a></p>
            </td>
          </tr>
          <tr>
            <td style="padding:0 36px 28px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <div style="border-top:1px solid #d9ebf4;padding-top:16px;color:#5b6877;font-size:12px;line-height:1.5;">If you did not expect this email, or you think the request is suspicious, do not click the button or any link in it.</div>
            </td>
          </tr>
        </table>
      </td></tr>
    </table>
</body>
</html>
', '@{', CONCAT(CHAR(36), '{'))
WHERE NOT EXISTS (SELECT 1 FROM `text_template` WHERE `name` = 'cc-ownership-transfer-request');

UPDATE `text_template` SET `content_type` = 'text/html', `template` = REPLACE('<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta http-equiv="Content-Type" content="text/html; charset=UTF-8" />
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>Core component ownership transfer accepted</title>
</head>
<body style="margin:0;padding:0;background-color:#f4f6f9;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
    <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="background-color:#f4f6f9;">
      <tr><td align="center" style="padding:32px 12px;">
        <table role="presentation" width="560" cellspacing="0" cellpadding="0" border="0" style="width:100%;max-width:560px;background-color:#ffffff;border-radius:12px;border-collapse:separate;overflow:hidden;">
          <tr>
            <td bgcolor="#051e38" style="background-color:#051e38;padding:24px 36px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <div style="color:#ffffff;font-size:20px;font-weight:600;letter-spacing:-0.3px;line-height:1.3;">NIST/OAGi connectCenter <span style="color:#ffffff;opacity:0.7;font-size:13px;font-weight:400;letter-spacing:0;">(formerly Score)</span></div>
            </td>
          </tr>
          <tr>
            <td style="padding:36px 36px 20px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <h2 style="margin:0 0 24px;color:#0077b6;font-size:28px;font-weight:700;letter-spacing:-0.5px;line-height:1.15;">Core component ownership transfer accepted</h2>
              <p style="margin:0 0 14px;color:#1f2d3d;font-size:14px;line-height:1.6;">Hello @{recipient},</p>
              <p style="margin:0 0 14px;color:#1f2d3d;font-size:14px;line-height:1.6;"><b>@{sender}</b> accepted your ownership transfer request for the core component below.</p>
              <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="margin:4px 0 0;border-top:1px solid #d9ebf4;border-bottom:1px solid #d9ebf4;"><tr><td style="padding:7px 16px 7px 0;color:#5b6877;font-size:12px;white-space:nowrap;vertical-align:top;">Core Component</td><td style="padding:7px 0;color:#1f2d3d;font-size:14px;font-weight:600;line-height:1.4;"><a href="@{ccLink}" target="_blank" style="color:#0077b6;text-decoration:none;font-weight:600;">@{ccDen}</a></td></tr><tr><td style="padding:7px 16px 7px 0;color:#5b6877;font-size:12px;white-space:nowrap;vertical-align:top;">Type</td><td style="padding:7px 0;color:#1f2d3d;font-size:14px;font-weight:600;line-height:1.4;">@{ccType}</td></tr><tr><td style="padding:7px 16px 7px 0;color:#5b6877;font-size:12px;white-space:nowrap;vertical-align:top;">Library</td><td style="padding:7px 0;color:#1f2d3d;font-size:14px;font-weight:600;line-height:1.4;">@{ccLibraryName}</td></tr><tr><td style="padding:7px 16px 7px 0;color:#5b6877;font-size:12px;white-space:nowrap;vertical-align:top;">Release</td><td style="padding:7px 0;color:#1f2d3d;font-size:14px;font-weight:600;line-height:1.4;">@{ccReleaseNum}</td></tr></table>
              <table role="presentation" cellspacing="0" cellpadding="0" border="0" style="margin:22px 0 6px;"><tr><td align="center" bgcolor="#051e38" style="border-radius:8px;"><a href="@{ccLink}" target="_blank" style="display:inline-block;padding:12px 28px;line-height:20px;color:#ffffff;font-size:14px;font-weight:600;text-decoration:none;border-radius:8px;">Open the core component</a></td></tr></table>
              <p style="margin:14px 0 0;color:#5b6877;font-size:12px;line-height:1.5;word-break:break-all;">If the button does not work, copy this address into your browser:<br><a href="@{ccLink}" target="_blank" style="color:#0077b6;text-decoration:none;font-weight:600;">@{ccLink}</a></p>
            </td>
          </tr>
          <tr>
            <td style="padding:0 36px 28px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <div style="border-top:1px solid #d9ebf4;padding-top:16px;color:#5b6877;font-size:12px;line-height:1.5;">If you did not expect this email, or you think the request is suspicious, do not click the button or any link in it.</div>
            </td>
          </tr>
        </table>
      </td></tr>
    </table>
</body>
</html>
', '@{', CONCAT(CHAR(36), '{')) WHERE `name` = 'cc-ownership-transfer-acceptance';

INSERT INTO `text_template` (`name`, `subject`, `content_type`, `template`)
SELECT 'cc-ownership-transfer-acceptance', 'Core Component Ownership Transfer Acceptance', 'text/html', REPLACE('<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta http-equiv="Content-Type" content="text/html; charset=UTF-8" />
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>Core component ownership transfer accepted</title>
</head>
<body style="margin:0;padding:0;background-color:#f4f6f9;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
    <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="background-color:#f4f6f9;">
      <tr><td align="center" style="padding:32px 12px;">
        <table role="presentation" width="560" cellspacing="0" cellpadding="0" border="0" style="width:100%;max-width:560px;background-color:#ffffff;border-radius:12px;border-collapse:separate;overflow:hidden;">
          <tr>
            <td bgcolor="#051e38" style="background-color:#051e38;padding:24px 36px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <div style="color:#ffffff;font-size:20px;font-weight:600;letter-spacing:-0.3px;line-height:1.3;">NIST/OAGi connectCenter <span style="color:#ffffff;opacity:0.7;font-size:13px;font-weight:400;letter-spacing:0;">(formerly Score)</span></div>
            </td>
          </tr>
          <tr>
            <td style="padding:36px 36px 20px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <h2 style="margin:0 0 24px;color:#0077b6;font-size:28px;font-weight:700;letter-spacing:-0.5px;line-height:1.15;">Core component ownership transfer accepted</h2>
              <p style="margin:0 0 14px;color:#1f2d3d;font-size:14px;line-height:1.6;">Hello @{recipient},</p>
              <p style="margin:0 0 14px;color:#1f2d3d;font-size:14px;line-height:1.6;"><b>@{sender}</b> accepted your ownership transfer request for the core component below.</p>
              <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="margin:4px 0 0;border-top:1px solid #d9ebf4;border-bottom:1px solid #d9ebf4;"><tr><td style="padding:7px 16px 7px 0;color:#5b6877;font-size:12px;white-space:nowrap;vertical-align:top;">Core Component</td><td style="padding:7px 0;color:#1f2d3d;font-size:14px;font-weight:600;line-height:1.4;"><a href="@{ccLink}" target="_blank" style="color:#0077b6;text-decoration:none;font-weight:600;">@{ccDen}</a></td></tr><tr><td style="padding:7px 16px 7px 0;color:#5b6877;font-size:12px;white-space:nowrap;vertical-align:top;">Type</td><td style="padding:7px 0;color:#1f2d3d;font-size:14px;font-weight:600;line-height:1.4;">@{ccType}</td></tr><tr><td style="padding:7px 16px 7px 0;color:#5b6877;font-size:12px;white-space:nowrap;vertical-align:top;">Library</td><td style="padding:7px 0;color:#1f2d3d;font-size:14px;font-weight:600;line-height:1.4;">@{ccLibraryName}</td></tr><tr><td style="padding:7px 16px 7px 0;color:#5b6877;font-size:12px;white-space:nowrap;vertical-align:top;">Release</td><td style="padding:7px 0;color:#1f2d3d;font-size:14px;font-weight:600;line-height:1.4;">@{ccReleaseNum}</td></tr></table>
              <table role="presentation" cellspacing="0" cellpadding="0" border="0" style="margin:22px 0 6px;"><tr><td align="center" bgcolor="#051e38" style="border-radius:8px;"><a href="@{ccLink}" target="_blank" style="display:inline-block;padding:12px 28px;line-height:20px;color:#ffffff;font-size:14px;font-weight:600;text-decoration:none;border-radius:8px;">Open the core component</a></td></tr></table>
              <p style="margin:14px 0 0;color:#5b6877;font-size:12px;line-height:1.5;word-break:break-all;">If the button does not work, copy this address into your browser:<br><a href="@{ccLink}" target="_blank" style="color:#0077b6;text-decoration:none;font-weight:600;">@{ccLink}</a></p>
            </td>
          </tr>
          <tr>
            <td style="padding:0 36px 28px;font-family:&quot;DM Sans&quot;, Inter, system-ui, -apple-system, &quot;Segoe UI&quot;, Roboto, Helvetica, Arial, sans-serif;">
              <div style="border-top:1px solid #d9ebf4;padding-top:16px;color:#5b6877;font-size:12px;line-height:1.5;">If you did not expect this email, or you think the request is suspicious, do not click the button or any link in it.</div>
            </td>
          </tr>
        </table>
      </td></tr>
    </table>
</body>
</html>
', '@{', CONCAT(CHAR(36), '{'))
WHERE NOT EXISTS (SELECT 1 FROM `text_template` WHERE `name` = 'cc-ownership-transfer-acceptance');

SET FOREIGN_KEY_CHECKS = @OLD_FOREIGN_KEY_CHECKS;
SET SQL_NOTES = @OLD_SQL_NOTES;
