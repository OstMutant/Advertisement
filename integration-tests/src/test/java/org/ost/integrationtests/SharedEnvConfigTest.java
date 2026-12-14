package org.ost.integrationtests;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Verifies SharedEnvConfig walks up from a start directory to find .env, using isolated temp directories; untagged, so it runs without Docker. */
class SharedEnvConfigTest {

    @Test
    void require_envInStartDirectory_returnsValue(@TempDir Path tempDir) throws IOException {
        Files.writeString(tempDir.resolve(".env"), "POSTGRES_IMAGE=test-image-root\n");

        String value = SharedEnvConfig.require("POSTGRES_IMAGE", tempDir.toFile());

        assertThat(value).isEqualTo("test-image-root");
    }

    @Test
    void require_envInParentDirectory_walksUpAndReturnsValue(@TempDir Path tempDir) throws IOException {
        Files.writeString(tempDir.resolve(".env"), "POSTGRES_IMAGE=test-image-parent\n");
        Path moduleDir = Files.createDirectory(tempDir.resolve("some-module"));

        String value = SharedEnvConfig.require("POSTGRES_IMAGE", moduleDir.toFile());

        assertThat(value).isEqualTo("test-image-parent");
    }

    @Test
    void require_noEnvFileWithinSearchRange_throwsIllegalStateException(@TempDir Path tempDir) {
        assertThatThrownBy(() -> SharedEnvConfig.require("POSTGRES_IMAGE", tempDir.toFile()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Could not find .env");
    }

    @Test
    void require_envFilePresentButKeyMissing_throwsIllegalStateExceptionMentioningKey(@TempDir Path tempDir) throws IOException {
        Files.writeString(tempDir.resolve(".env"), "OTHER_KEY=value\n");

        assertThatThrownBy(() -> SharedEnvConfig.require("POSTGRES_IMAGE", tempDir.toFile()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("POSTGRES_IMAGE");
    }
}
