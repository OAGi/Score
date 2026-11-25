-- Runs as root before oagis.sql (files execute in name order, after MYSQL_USER is created).
-- Lets 'oagi' make, use and drop the schemas that loading a release package goes through, and no other.
-- The same statements are shown to the administrator by the application when its database account is not allowed to.
-- Staging: the release package is loaded and checked in a new schema, which replaces 'oagi' only when everything is right.
GRANT ALL PRIVILEGES ON `oagi\_load\_%`.* TO 'oagi'@'%';
-- Backup: the previous 'oagi' is renamed to this when an update is applied, and kept so that the update can be undone.
GRANT ALL PRIVILEGES ON `oagi\_backup\_%`.* TO 'oagi'@'%';
-- Undo: when an update is undone, what was loaded is moved to this schema and dropped with it.
GRANT ALL PRIVILEGES ON `oagi\_discarded\_%`.* TO 'oagi'@'%';
FLUSH PRIVILEGES;
