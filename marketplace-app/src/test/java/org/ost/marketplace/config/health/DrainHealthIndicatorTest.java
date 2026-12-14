package org.ost.marketplace.config.health;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.health.contributor.Status;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/** Checks that the drain health component is out of service only while the configured marker file exists. */
class DrainHealthIndicatorTest {

    @TempDir
    Path directory;

    private static Status statusFor(String markerFile) {
        return new DrainHealthIndicator(new DrainProperties(markerFile)).health().getStatus();
    }

    @Test
    void withoutAConfiguredFile_isUp() {
        assertThat(statusFor("")).isEqualTo(Status.UP);
    }

    @Test
    void whileTheFileIsMissing_isUp() {
        assertThat(statusFor(directory.resolve("draining").toString())).isEqualTo(Status.UP);
    }

    @Test
    void onceTheFileExists_isOutOfService() throws IOException {
        Path marker = Files.createFile(directory.resolve("draining"));

        assertThat(statusFor(marker.toString())).isEqualTo(Status.OUT_OF_SERVICE);
    }
}
