# Sourced by docker-entrypoint.sh at the first start, before oagis.sql (files run in name order, after MARIADB_USER is created).
# Lets the application account (MARIADB_USER) make, use and drop the schemas that
# loading a release package goes through (named after MARIADB_DATABASE), and no other. The same statements are shown to the
# administrator by the application when its database account is not allowed to.
# This directory does not run for a volume that exists, so such a database needs the statements to be run by hand.
if [ -z "$MARIADB_USER" ] || [ -z "$MARIADB_DATABASE" ]; then
	mysql_note "MARIADB_USER or MARIADB_DATABASE is not set: not granting the schemas of a release package load"
else
	_grant_account="'$(docker_sql_escape_string_literal "$MARIADB_USER")'@'$(docker_sql_escape_string_literal "${MARIADB_USER_HOST:-%}")'"
	# '_' is escaped so that only the schemas of this name are named and not those that merely look like it.
	_grant_prefix="${MARIADB_DATABASE//\`/\`\`}"
	_grant_prefix="${_grant_prefix//_/\\_}"
	docker_process_sql <<EOSQL
-- Staging: the release package is loaded and checked in a new schema, which replaces '${MARIADB_DATABASE}' only when everything is right.
GRANT ALL PRIVILEGES ON \`${_grant_prefix}\\_load\\_%\`.* TO ${_grant_account};
-- Backup: the previous '${MARIADB_DATABASE}' is renamed to this when an update is applied, and kept so that the update can be undone.
GRANT ALL PRIVILEGES ON \`${_grant_prefix}\\_backup\\_%\`.* TO ${_grant_account};
-- Undo: when an update is undone, what was loaded is moved to this schema and dropped with it.
GRANT ALL PRIVILEGES ON \`${_grant_prefix}\\_discarded\\_%\`.* TO ${_grant_account};
FLUSH PRIVILEGES;
EOSQL
	unset _grant_account _grant_prefix
fi
