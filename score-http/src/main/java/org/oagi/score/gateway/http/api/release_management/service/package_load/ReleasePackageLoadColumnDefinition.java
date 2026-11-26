package org.oagi.score.gateway.http.api.release_management.service.package_load;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A column as the catalog line of the structure check tells it:
 * {@code table|column|column_type|is_nullable|column_default|extra|collation}.
 */
record ReleasePackageLoadColumnDefinition(String type, boolean nullable, String extra, String collation) {

    /** The types of a family, from the shortest to the longest. */
    private static final List<List<String>> ORDERED_FAMILIES = List.of(
            List.of("tinyint", "smallint", "mediumint", "int", "bigint"),
            List.of("tinytext", "text", "mediumtext", "longtext"),
            List.of("tinyblob", "blob", "mediumblob", "longblob"));

    /** The name, the length or display width, and what follows (such as {@code unsigned}). */
    private static final Pattern TYPE = Pattern.compile("([a-z]+)(?:\\((\\d+)\\))?((?: [a-z]+)*)");

    /** {@code table|column}, or {@code null} for a line that has not got both. */
    static String keyOf(String line) {
        String[] parts = line.split("\\|", 3);
        return parts.length >= 2 ? parts[0] + "|" + parts[1] : null;
    }

    /**
     * {@code null} for a line that cannot be read for certain. The default may have a {@code |} of its own, so what follows it
     * is read from the end. A type that has one (an enum) leaves no readable nullability.
     */
    static ReleasePackageLoadColumnDefinition of(String line) {
        String[] parts = line.split("\\|", -1);
        if (parts.length < 7 || !(parts[3].equals("YES") || parts[3].equals("NO"))) {
            return null;
        }
        return new ReleasePackageLoadColumnDefinition(parts[2], parts[3].equals("YES"),
                parts[parts.length - 2], parts[parts.length - 1]);
    }

    /**
     * Whether every value of this column is the same value in a column of the other definition. Only the changes that are known to
     * be so are: a difference of the default, a longer type of the same family, {@code NOT NULL} becoming nullable, and a collation
     * that keeps the character set or goes from utf8mb3 to utf8mb4. No difference of {@code extra} is known to be safe.
     */
    boolean fitsInto(ReleasePackageLoadColumnDefinition other) {
        return fitsType(type, other.type)
                && (other.nullable || !nullable)
                && extra.equals(other.extra)
                && fitsCollation(collation, other.collation);
    }

    private static boolean fitsType(String from, String to) {
        if (from.equals(to)) {
            return true;
        }
        Matcher source = TYPE.matcher(from);
        Matcher target = TYPE.matcher(to);
        if (!source.matches() || !target.matches() || !source.group(3).equals(target.group(3))) {
            return false;
        }
        String sourceName = source.group(1);
        String targetName = target.group(1);
        if (sourceName.equals(targetName) && (sourceName.equals("char") || sourceName.equals("varchar") || sourceName.equals("varbinary"))) {
            return source.group(2) != null && target.group(2) != null
                    && Long.parseLong(target.group(2)) >= Long.parseLong(source.group(2));
        }
        // Zero-filled numbers are shown by their width, so that is not only a matter of display.
        if (source.group(3).contains("zerofill")) {
            return false;
        }
        return ORDERED_FAMILIES.stream().anyMatch(family -> family.contains(sourceName)
                && family.indexOf(targetName) >= family.indexOf(sourceName));
    }

    private static boolean fitsCollation(String from, String to) {
        if (from.equals(to)) {
            return true;
        }
        if (from.isEmpty() || to.isEmpty()) {
            return false;
        }
        String source = characterSetOf(from);
        String target = characterSetOf(to);
        return source.equals(target) || (source.equals("utf8mb3") && target.equals("utf8mb4"));
    }

    /** The name of a collation starts with that of its character set; {@code utf8} is the old name of utf8mb3. */
    private static String characterSetOf(String collation) {
        int end = collation.indexOf('_');
        String name = end < 0 ? collation : collation.substring(0, end);
        return name.equals("utf8") ? "utf8mb3" : name;
    }
}
