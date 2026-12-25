package com.stockwise;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DotenvConfigurationTest {

    @TempDir
    Path temporaryDirectory;

    @Test
    void dotenvValuesBecomeDefaultsAndSystemEnvironmentTakesPrecedence() throws IOException {
        Files.write(
                temporaryDirectory.resolve(".env"),
                (
                        "DB_URL=jdbc:mysql://dotenv-host/stockwise\n"
                                + "DB_USERNAME=dotenv-user\n"
                                + "DB_PASSWORD=dotenv-password\n"
                                + "JWT_SECRET=dotenv-key\n"
                ).getBytes(StandardCharsets.UTF_8)
        );

        Map<String, String> systemEnvironment = new HashMap<>(System.getenv());
        systemEnvironment.put("DB_URL", "jdbc:mysql://system-host/stockwise");
        Map<String, Object> defaults =
                StockWiseApplication.loadDotenvDefaults(temporaryDirectory, systemEnvironment);

        assertFalse(defaults.containsKey("DB_URL"));
        assertFileDefaultUnlessSystemConfigured(systemEnvironment, defaults, "DB_USERNAME", "dotenv-user");
        assertFileDefaultUnlessSystemConfigured(systemEnvironment, defaults, "DB_PASSWORD", "dotenv-password");
        assertFileDefaultUnlessSystemConfigured(systemEnvironment, defaults, "JWT_SECRET", "dotenv-key");
    }

    @Test
    void missingDotenvLeavesSystemEnvironmentAsTheOnlySource() {
        Map<String, Object> defaults = StockWiseApplication.loadDotenvDefaults(
                temporaryDirectory,
                System.getenv()
        );

        assertTrue(defaults.isEmpty());
    }

    private void assertFileDefaultUnlessSystemConfigured(
            Map<String, String> systemEnvironment,
            Map<String, Object> defaults,
            String key,
            String expectedFileValue
    ) {
        if (systemEnvironment.containsKey(key)) {
            assertFalse(defaults.containsKey(key));
        } else {
            assertEquals(expectedFileValue, defaults.get(key));
        }
    }
}
