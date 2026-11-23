package org.ost.integrationtests;

import lombok.NonNull;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Properties;

/** Reads the repo-root .env file by walking up from the working directory, shared with Docker Compose. */
final class SharedEnvConfig {

    private static final int MAX_PARENT_LEVELS = 5;

    private SharedEnvConfig() {
    }

    static String require(String key) {
        return require(key, new File("").getAbsoluteFile());
    }

    /** Overload taking an explicit start directory, used by SharedEnvConfigTest to exercise the walk-up logic. */
    static String require(String key, @NonNull File startDir) {
        Properties properties = load(startDir);
        String value = properties.getProperty(key);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(
                    "Missing required key '" + key + "' in .env — searched up to "
                            + MAX_PARENT_LEVELS + " parent levels from " + startDir.getAbsolutePath());
        }
        return value;
    }

    private static Properties load(@NonNull File startDir) {
        File dir = startDir;
        for (int i = 0; i <= MAX_PARENT_LEVELS && dir != null; i++, dir = dir.getParentFile()) {
            File envFile = new File(dir, ".env");
            if (envFile.isFile()) {
                Properties properties = new Properties();
                try (FileInputStream in = new FileInputStream(envFile)) {
                    properties.load(in);
                } catch (IOException e) {
                    throw new UncheckedIOException("Failed to read " + envFile, e);
                }
                return properties;
            }
        }
        throw new IllegalStateException(
                "Could not find .env within " + MAX_PARENT_LEVELS + " parent levels of "
                        + startDir.getAbsolutePath());
    }
}
