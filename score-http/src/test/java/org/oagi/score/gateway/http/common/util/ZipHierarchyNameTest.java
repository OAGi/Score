package org.oagi.score.gateway.http.common.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipFile;

import static org.assertj.core.api.Assertions.assertThat;

class ZipHierarchyNameTest {

    @Test
    void namesTheEntriesAsTheFilesAndDirectoriesAreNamed(@TempDir Path base) throws IOException {
        Path directory = Files.createDirectory(base.resolve("my dir #1"));
        Files.writeString(directory.resolve("my module #2.xsd"), "x");

        File zip = Zip.compressionHierarchy(base.toFile(), List.of(directory.toFile()));
        try (ZipFile entries = new ZipFile(zip)) {
            assertThat(entries.stream().map(entry -> entry.getName()))
                    .contains("my dir #1/", "my dir #1/my module #2.xsd")
                    .noneMatch(name -> name.contains("%"));
        } finally {
            TempFiles.deleteQuietly(zip);
        }
    }
}
