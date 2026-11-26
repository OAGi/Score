package org.oagi.score.gateway.http.api.module_management.service;

import static org.springframework.util.StringUtils.hasLength;

/**
 * What a name of a module or a Module Set may be. The name becomes a part of a file path when the schemas are exported,
 * so it must not be able to name another folder or be refused by a file system.
 */
public final class ModuleNameRules {

    private static final String FORBIDDEN_CHARACTERS = "/\\:*?\"<>|";

    private ModuleNameRules() {
    }

    /**
     * @param kind what is named, for the message: "module" or "Module Set"
     * @throws IllegalArgumentException when the name breaks the rule; an empty name is not judged here
     */
    public static void requireValidName(String name, String kind) {
        if (!hasLength(name)) {
            return;
        }
        // The export takes the spaces out of the name of a Module Set for its folder, so ". ." is ".." there.
        String withoutSpaces = name.replace(" ", "");
        if (name.equals(".") || name.equals("..") || withoutSpaces.equals(".") || withoutSpaces.equals("..")) {
            throw invalid(name, kind);
        }
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (Character.isISOControl(c) || FORBIDDEN_CHARACTERS.indexOf(c) >= 0) {
                throw invalid(name, kind);
            }
        }
    }

    private static IllegalArgumentException invalid(String name, String kind) {
        return new IllegalArgumentException("The " + kind + " name '" + name.replaceAll("\\p{Cntrl}", "?")
                + "' is not valid. It cannot be '.' or '..', and it cannot contain control characters or any of"
                + " / \\ : * ? \" < > |");
    }
}
