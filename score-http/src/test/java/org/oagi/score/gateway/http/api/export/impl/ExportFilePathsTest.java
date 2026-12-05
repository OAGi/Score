package org.oagi.score.gateway.http.api.export.impl;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.oagi.score.gateway.http.common.util.Zip;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ExportFilePathsTest {

    @Test
    void placesAModuleFileUnderTheBaseDirectory(@TempDir Path base) throws IOException {
        File file = ExportFilePaths.moduleFile(base.toFile(), "Model" + File.separator + "Nouns" + File.separator + "Item", ".xsd");

        assertEquals(base.toRealPath().resolve("Model").resolve("Nouns").resolve("Item.xsd").toFile(), file);
    }

    @Test
    void refusesAModulePathThatLeavesTheBaseDirectory(@TempDir Path base) throws IOException {
        File baseDir = Files.createDirectory(base.resolve("export")).toFile();

        for (String path : new String[]{"../escape", "a/../../escape"}) {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> ExportFilePaths.moduleFile(baseDir, path, ".xsd"));
            assertThat(ex.getMessage()).contains(path);
        }
    }

    @Test
    void doesNotTakeASiblingDirectoryWithTheSameBeginningForInside(@TempDir Path base) throws IOException {
        File baseDir = Files.createDirectory(base.resolve("export")).toFile();

        assertThrows(IllegalArgumentException.class, () -> ExportFilePaths.moduleFile(baseDir, "../export-evil/x", ".xsd"));
    }

    @Test
    void placesTheDirectoryOfAModuleSetDirectlyUnderTheBaseDirectory(@TempDir Path base) throws IOException {
        assertEquals(base.toRealPath().resolve("OAGIS").toFile(), ExportFilePaths.moduleSetDirectory(base.toFile(), "OAGIS", "OAGIS"));
    }

    @Test
    void refusesTheNameOfAModuleSetThatIsNotTheNameOfOneDirectory(@TempDir Path base) throws IOException {
        File baseDir = Files.createDirectory(base.resolve("export")).toFile();

        // A Module Set that was named ".." before the names were checked
        for (String name : new String[]{"..", ".", "", "a/b", "../x"}) {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> ExportFilePaths.moduleSetDirectory(baseDir, name, "the set"));
            assertThat(ex.getMessage()).contains("the set");
        }
        assertThat(base.resolve("export")).isEmptyDirectory();
    }

    @Test
    void refusesToCompressAFileOutsideOfTheBaseDirectory(@TempDir Path base) throws IOException {
        File baseDir = Files.createDirectory(base.resolve("export")).toFile();
        File outside = Files.writeString(base.resolve("outside.xsd"), "x").toFile();

        assertThrows(IllegalArgumentException.class, () -> Zip.compressionHierarchy(baseDir, List.of(outside)));
    }
}
