package com.stockwise;

import com.stockwise.config.StockIntelligenceProperties;
import io.github.cdimascio.dotenv.Dotenv;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

@SpringBootApplication
@EnableConfigurationProperties(StockIntelligenceProperties.class)
public class StockWiseApplication {

    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(StockWiseApplication.class);
        application.setDefaultProperties(loadDotenvDefaults(backendDirectory(), System.getenv()));
        application.run(args);
    }

    static Map<String, Object> loadDotenvDefaults(
            Path backendDirectory,
            Map<String, String> systemEnvironment
    ) {
        Dotenv dotenv = Dotenv.configure()
                .directory(backendDirectory.toAbsolutePath().normalize().toString())
                .ignoreIfMissing()
                .load();

        Map<String, Object> defaults = new HashMap<>();
        for (String key : new String[]{"DB_URL", "DB_USERNAME", "DB_PASSWORD", "JWT_SECRET"}) {
            String value = dotenv.get(key);
            if (value != null && !systemEnvironment.containsKey(key)) {
                defaults.put(key, value);
            }
        }
        return defaults;
    }

    private static Path backendDirectory() {
        Path workingDirectory = Path.of("").toAbsolutePath().normalize();
        return Files.isRegularFile(workingDirectory.resolve("Backend").resolve("pom.xml"))
                ? workingDirectory.resolve("Backend")
                : workingDirectory;
    }
}
