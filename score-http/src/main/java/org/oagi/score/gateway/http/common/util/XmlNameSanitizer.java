package org.oagi.score.gateway.http.common.util;

/**
 * Sanitizes strings into valid XML 1.0 NCNames (Namespaces in XML 1.0, Third Edition).
 * Already-valid NCNames are returned unchanged.
 */
public final class XmlNameSanitizer {

    private static final String DEFAULT_FALLBACK = "_";

    private XmlNameSanitizer() {
    }

    /**
     * Returns {@code true} if {@code name} is a valid XML 1.0 NCName.
     */
    public static boolean isValidNCName(String name) {
        if (name == null || name.isEmpty()) {
            return false;
        }
        int first = name.codePointAt(0);
        if (!isNCNameStartChar(first)) {
            return false;
        }
        for (int i = Character.charCount(first); i < name.length(); ) {
            int cp = name.codePointAt(i);
            if (!isNCNameChar(cp)) {
                return false;
            }
            i += Character.charCount(cp);
        }
        return true;
    }

    /**
     * Sanitizes {@code name} into a valid XML 1.0 NCName, returning {@code name} unchanged
     * if it is already valid, or {@code "_"} if no valid NCName characters remain.
     */
    public static String sanitizeNCName(String name) {
        return sanitizeNCName(name, DEFAULT_FALLBACK);
    }

    /**
     * Sanitizes {@code name} into a valid XML 1.0 NCName, returning {@code name} unchanged
     * if it is already valid, or {@code fallback} (if valid, else {@code "_"}) if empty.
     */
    public static String sanitizeNCName(String name, String fallback) {
        if (name == null) {
            return null;
        }
        if (isValidNCName(name)) {
            return name;
        }
        StringBuilder sb = new StringBuilder(name.length());
        for (int i = 0; i < name.length(); ) {
            int cp = name.codePointAt(i);
            if (isNCNameChar(cp)) {
                sb.appendCodePoint(cp);
            }
            i += Character.charCount(cp);
        }
        if (sb.isEmpty()) {
            return (fallback != null && isValidNCName(fallback)) ? fallback : DEFAULT_FALLBACK;
        }
        if (!isNCNameStartChar(sb.codePointAt(0))) {
            sb.insert(0, '_');
        }
        return sb.toString();
    }

    public static boolean isNCNameStartChar(int cp) {
        return (cp >= 'A' && cp <= 'Z')
                || cp == '_'
                || (cp >= 'a' && cp <= 'z')
                || (cp >= 0xC0 && cp <= 0xD6)
                || (cp >= 0xD8 && cp <= 0xF6)
                || (cp >= 0xF8 && cp <= 0x2FF)
                || (cp >= 0x370 && cp <= 0x37D)
                || (cp >= 0x37F && cp <= 0x1FFF)
                || (cp >= 0x200C && cp <= 0x200D)
                || (cp >= 0x2070 && cp <= 0x218F)
                || (cp >= 0x2C00 && cp <= 0x2FEF)
                || (cp >= 0x3001 && cp <= 0xD7FF)
                || (cp >= 0xF900 && cp <= 0xFDCF)
                || (cp >= 0xFDF0 && cp <= 0xFFFD)
                || (cp >= 0x10000 && cp <= 0xEFFFF);
    }

    public static boolean isNCNameChar(int cp) {
        return isNCNameStartChar(cp)
                || cp == '-'
                || cp == '.'
                || (cp >= '0' && cp <= '9')
                || cp == 0xB7
                || (cp >= 0x0300 && cp <= 0x036F)
                || (cp >= 0x203F && cp <= 0x2040);
    }
}
