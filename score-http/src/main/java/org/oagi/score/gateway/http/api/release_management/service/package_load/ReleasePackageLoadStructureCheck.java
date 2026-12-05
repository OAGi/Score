package org.oagi.score.gateway.http.api.release_management.service.package_load;

import org.oagi.score.gateway.http.api.release_management.repository.ReleasePackageLoadQueryRepository;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Sorts the differences between the schema that is served and the one that is loaded into what stops the swap and what does not.
 *
 * <p>The swap puts the loaded tables in place of the served ones, and the records of the users are copied into them by the columns the
 * two have in common. So what is lost is only what exists in the served schema alone and holds something: a column that has values, a table
 * that has records. A column that both have, with another definition, stops the swap if it has values, unless the loaded definition is known
 * to take every value as it is (see {@link ReleasePackageLoadColumnDefinition#fitsInto}). A trigger or a routine that is not the same is kept in the schema, not moved with the tables, so it stops the swap.
 * Whatever else differs (an index, a foreign key, a check, a column or table that is empty, anything that only the loaded schema has) does not
 * lose anything, and is put right by the swap; it is told in the log.</p>
 */
final class ReleasePackageLoadStructureCheck {

    /** How a blocking line starts that is of a column whose definition has changed. */
    static final String CHANGED_COLUMN = "column definition changed: ";

    /** What is found: the differences that stop the swap, and those that do not. */
    record Result(List<String> blocking, List<String> tolerated) {
    }

    private ReleasePackageLoadStructureCheck() {
    }

    static Result of(List<String> differences, String served, ReleasePackageLoadQueryRepository query) {
        String servedOnly = "only in " + served + ": ";
        // The columns as the loaded schema has them: one that the served schema has too has a line on both sides.
        Map<String, String> loadedColumns = new HashMap<>();
        for (String difference : differences) {
            if (!difference.startsWith(servedOnly)) {
                String rest = difference.substring(difference.indexOf(": ") + 2);
                if (rest.startsWith("column ")) {
                    String line = rest.substring("column ".length());
                    loadedColumns.put(ReleasePackageLoadColumnDefinition.keyOf(line), line);
                }
            }
        }
        List<String> blocking = new ArrayList<>();
        List<String> tolerated = new ArrayList<>();
        for (String difference : differences) {
            String changed = changedColumnOf(difference, servedOnly, loadedColumns);
            if (changed != null) {
                if (isLossy(difference.substring((servedOnly + "column ").length()), changed, served, query)) {
                    blocking.add(CHANGED_COLUMN + difference + " -> " + changed);
                } else {
                    tolerated.add(difference);
                }
            } else if (stops(difference, servedOnly, served, query)) {
                blocking.add(difference);
            } else {
                tolerated.add(difference);
            }
        }
        return new Result(blocking, tolerated);
    }

    /** The loaded line of a column of the served schema that the loaded schema has with another definition, or {@code null}. */
    private static String changedColumnOf(String difference, String servedOnly, Map<String, String> loadedColumns) {
        String prefix = servedOnly + "column ";
        if (!difference.startsWith(prefix)) {
            return null;
        }
        String key = ReleasePackageLoadColumnDefinition.keyOf(difference.substring(prefix.length()));
        return key != null ? loadedColumns.get(key) : null;
    }

    private static boolean isLossy(String servedLine, String loadedLine, String served, ReleasePackageLoadQueryRepository query) {
        var from = ReleasePackageLoadColumnDefinition.of(servedLine);
        var to = ReleasePackageLoadColumnDefinition.of(loadedLine);
        if (from != null && to != null && from.fitsInto(to)) {
            return false;
        }
        String[] key = ReleasePackageLoadColumnDefinition.keyOf(servedLine).split("\\|");
        return query.hasValues(served, key[0], key[1]);
    }

    private static boolean stops(String difference, String servedOnly, String served, ReleasePackageLoadQueryRepository query) {
        String rest = difference.startsWith(servedOnly) ? difference.substring(servedOnly.length())
                : difference.substring(difference.indexOf(": ") + 2);
        boolean inServed = difference.startsWith(servedOnly);
        if (rest.startsWith("trigger ") || rest.startsWith("routine ") || rest.startsWith("view ")) {
            return true;
        }
        if (!inServed) {
            return false;
        }
        if (rest.startsWith("table ")) {
            return query.hasRows(served, rest.substring("table ".length()));
        }
        if (rest.startsWith("column ")) {
            String[] parts = rest.substring("column ".length()).split("\\|", 3);
            return parts.length >= 2 && query.hasValues(served, parts[0], parts[1]);
        }
        return false;
    }
}
