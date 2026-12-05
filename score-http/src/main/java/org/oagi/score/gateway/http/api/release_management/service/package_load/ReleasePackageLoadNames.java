package org.oagi.score.gateway.http.api.release_management.service.package_load;

import org.oagi.score.gateway.http.api.release_management.model.ReleasePackageLoadJobId;

/**
 * The names of the schemas a load makes. Each starts with the name of the schema the application serves, so that one
 * privilege on the schemas of that name (the name and a '%') is all the database user of the application is given, whatever
 * the name of the served schema is.
 */
public final class ReleasePackageLoadNames {

    private static final int LONGEST = 64;

    private ReleasePackageLoadNames() {
    }

    private static final String STAGING = "_load_";
    private static final String BACKUP = "_backup_";
    private static final String DISCARDED = "_discarded_";

    public static String staging(String served, ReleasePackageLoadJobId job) {
        return name(served, STAGING, job);
    }

    public static String backup(String served, ReleasePackageLoadJobId job) {
        return name(served, BACKUP, job);
    }

    public static String discarded(String served, ReleasePackageLoadJobId job) {
        return name(served, DISCARDED, job);
    }

    /** What every staging schema of the served one starts with; the same goes for {@link #backupPrefix} and {@link #discardedPrefix}. */
    public static String stagingPrefix(String served) {
        return prefix(served, STAGING);
    }

    public static String backupPrefix(String served) {
        return prefix(served, BACKUP);
    }

    public static String discardedPrefix(String served) {
        return prefix(served, DISCARDED);
    }

    private static String prefix(String served, String kind) {
        if (served == null || !served.matches("[A-Za-z0-9_]+")) {
            throw new ReleasePackageLoadRefusedException(ReleasePackageLoadMessages.UNSUPPORTED_NAME);
        }
        return served + kind;
    }

    private static String name(String served, String kind, ReleasePackageLoadJobId job) {
        String name = prefix(served, kind) + job;
        if (name.length() > LONGEST) {
            throw new ReleasePackageLoadRefusedException(ReleasePackageLoadMessages.UNSUPPORTED_NAME);
        }
        return name;
    }
}
