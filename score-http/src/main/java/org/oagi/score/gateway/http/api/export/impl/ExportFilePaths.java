package org.oagi.score.gateway.http.api.export.impl;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;

/**
 * Where the files of a schema export are allowed to be: under the directory that was made for the export, and nowhere
 * else, whatever the names and the stored paths of the modules are.
 */
public final class ExportFilePaths {

    private ExportFilePaths() {
    }

    /**
     * The file of a module, {@code <module path><extension>} under the base directory.
     *
     * @throws IllegalArgumentException when the file would not be under the base directory
     */
    public static File moduleFile(File baseDir, String modulePath, String extension) throws IOException {
        File file = new File(baseDir, modulePath + extension).getCanonicalFile();
        if (!isInside(baseDir, file)) {
            throw new IllegalArgumentException("The module path '" + modulePath + "' is outside of the export directory."
                    + " Rename the module so that its name has no '..' and no path separator.");
        }
        return file;
    }

    /**
     * The directory of a Module Set, which must be directly under the base directory.
     *
     * @throws IllegalArgumentException when the name is not the name of one directory
     */
    public static File moduleSetDirectory(File baseDir, String directoryName, String moduleSetName) throws IOException {
        File directory = new File(baseDir, directoryName).getCanonicalFile();
        Path parent = directory.toPath().getParent();
        if (directoryName.isEmpty() || parent == null || !parent.equals(baseDir.getCanonicalFile().toPath())) {
            throw new IllegalArgumentException("The Module Set name '" + moduleSetName + "' cannot be used as the name of"
                    + " a directory. Rename the Module Set without '..' and path separators.");
        }
        return directory;
    }

    /** Whether the file is under the directory, by the parts of the path and not by the beginning of its text. */
    public static boolean isInside(File baseDir, File file) throws IOException {
        return file.getCanonicalFile().toPath().startsWith(baseDir.getCanonicalFile().toPath());
    }
}
