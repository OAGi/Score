package org.oagi.score.gateway.http.api.bie_management.service;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class BiePackageZipNameTest {

    @Test
    void joinsShortNamesWithoutSpaces() {
        assertThat(BiePackageQueryService.zipBaseName(1L, "My Package", "Version: A", "1.0"))
                .isEqualTo("MyPackage-VersionA-1.0-1");
    }

    @Test
    void sharesTheBytesEvenlyBetweenLongAsciiValues() {
        String name = BiePackageQueryService.zipBaseName(1795000000000L,
                "n".repeat(200), "v".repeat(200), "i".repeat(200));

        assertThat(name).isEqualTo("n".repeat(78) + "-" + "v".repeat(78) + "-" + "i".repeat(79) + "-1795000000000");
        assertThat((name + ".zip").getBytes(StandardCharsets.UTF_8)).hasSize(255);
    }

    @Test
    void givesTheBytesAShortValueLeavesToTheLongOne() {
        String name = BiePackageQueryService.zipBaseName(1795000000000L, "n".repeat(300), "1.0", "1");

        assertThat(name).isEqualTo("n".repeat(231) + "-1.0-1-1795000000000");
        assertThat((name + ".zip").getBytes(StandardCharsets.UTF_8)).hasSize(255);
    }

    @Test
    void keepsTheZipFileNameWithinTheLimitOfAFileSystemForMultiByteValues() {
        String name = BiePackageQueryService.zipBaseName(1795000000000L,
                "n".repeat(200), "한".repeat(200), "😀".repeat(50));

        assertThat((name + ".zip").getBytes(StandardCharsets.UTF_8)).hasSizeLessThanOrEqualTo(255);
        assertThat(name).isEqualTo("n".repeat(78) + "-" + "한".repeat(27) + "-" + "😀".repeat(19)
                + "-1795000000000");
    }
}
