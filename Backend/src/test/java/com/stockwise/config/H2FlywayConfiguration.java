package com.stockwise.config;

import org.flywaydb.core.api.FlywayException;
import org.flywaydb.core.api.ResourceProvider;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.flywaydb.core.api.resource.LoadableResource;
import org.springframework.boot.autoconfigure.flyway.FlywayConfigurationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.io.support.ResourcePatternResolver;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Configuration(proxyBeanMethods = false)
@Profile("test")
public class H2FlywayConfiguration {

    private static final String MIGRATION_PATH = "db/migration";
    private static final String V5_FILE = "V5__add_reports_and_settings.sql";
    private static final String H2_V5_ALTER = """
            ALTER TABLE app_users ADD COLUMN token_version INT NOT NULL DEFAULT 0;
            ALTER TABLE app_users ADD COLUMN date_display_format VARCHAR(16) NOT NULL DEFAULT 'DD_MM_YYYY';
            ALTER TABLE app_users ADD COLUMN dashboard_show_health_cards BOOLEAN NOT NULL DEFAULT TRUE;
            ALTER TABLE app_users ADD COLUMN dashboard_show_health_distribution BOOLEAN NOT NULL DEFAULT TRUE;
            ALTER TABLE app_users ADD CONSTRAINT chk_app_users_token_version CHECK (token_version >= 0);
            ALTER TABLE app_users ADD CONSTRAINT chk_app_users_date_display_format
                CHECK (date_display_format IN ('DD_MM_YYYY', 'MM_DD_YYYY', 'YYYY_MM_DD'));
            """;
    private static final Pattern MYSQL_MULTI_ACTION_ALTER = Pattern.compile(
            "ALTER\\s+TABLE\\s+app_users\\s+"
                    + "ADD\\s+COLUMN\\s+token_version\\s+INT\\s+NOT\\s+NULL\\s+DEFAULT\\s+0\\s*,\\s*"
                    + "ADD\\s+COLUMN\\s+date_display_format\\s+VARCHAR\\(16\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+'DD_MM_YYYY'\\s*,\\s*"
                    + "ADD\\s+COLUMN\\s+dashboard_show_health_cards\\s+BOOLEAN\\s+NOT\\s+NULL\\s+DEFAULT\\s+TRUE\\s*,\\s*"
                    + "ADD\\s+COLUMN\\s+dashboard_show_health_distribution\\s+BOOLEAN\\s+NOT\\s+NULL\\s+DEFAULT\\s+TRUE\\s*,\\s*"
                    + "ADD\\s+CONSTRAINT\\s+chk_app_users_token_version\\s+CHECK\\s*\\(\\s*token_version\\s*>=\\s*0\\s*\\)\\s*,\\s*"
                    + "ADD\\s+CONSTRAINT\\s+chk_app_users_date_display_format\\s+CHECK\\s*\\(\\s*date_display_format\\s+IN\\s*"
                    + "\\(\\s*'DD_MM_YYYY'\\s*,\\s*'MM_DD_YYYY'\\s*,\\s*'YYYY_MM_DD'\\s*\\)\\s*\\)\\s*;",
            Pattern.CASE_INSENSITIVE
    );

    @Bean
    FlywayConfigurationCustomizer h2CompatibleV5Migration() {
        return configuration -> configuration.resourceProvider(
                new H2CompatibleResourceProvider(configuration.getClassLoader())
        );
    }

    private static final class H2CompatibleResourceProvider implements ResourceProvider {

        private final ResourcePatternResolver resourceResolver;

        private H2CompatibleResourceProvider(ClassLoader classLoader) {
            resourceResolver = new PathMatchingResourcePatternResolver(classLoader);
        }

        @Override
        public LoadableResource getResource(String name) {
            String path = normalize(name);
            if (!path.startsWith(MIGRATION_PATH + "/")) {
                path = MIGRATION_PATH + "/" + path;
            }
            Resource resource = resourceResolver.getResource("classpath:" + path);
            if (!resource.exists()) {
                return null;
            }
            return loadableResource(resource, MIGRATION_PATH);
        }

        @Override
        public Collection<LoadableResource> getResources(String prefix, String[] suffixes) {
            Resource[] resources = findResources("classpath:" + MIGRATION_PATH + "/**");
            List<LoadableResource> migrations = new ArrayList<>();
            for (Resource resource : resources) {
                String filename = resource.getFilename();
                if (filename == null
                        || !filename.startsWith(prefix)
                        || Arrays.stream(suffixes).noneMatch(filename::endsWith)) {
                    continue;
                }
                migrations.add(loadableResource(resource, MIGRATION_PATH));
            }
            migrations.sort(LoadableResource::compareTo);
            return List.copyOf(migrations);
        }

        private Resource[] findResources(String pattern) {
            try {
                return resourceResolver.getResources(pattern);
            } catch (IOException exception) {
                throw new FlywayException("Unable to resolve test migration resources.", exception);
            }
        }

        private LoadableResource loadableResource(Resource resource, String root) {
            String filename = resource.getFilename();
            String relativePath = relativePath(resource, root, filename);
            String replacement = V5_FILE.equals(filename)
                    ? adaptV5(readResource(resource))
                    : null;
            return new LoadableResource() {
                @Override
                public Reader read() {
                    if (replacement != null) {
                        return new StringReader(replacement);
                    }
                    try {
                        return new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8);
                    } catch (IOException exception) {
                        throw new FlywayException(
                                "Unable to read test migration " + relativePath + ".",
                                exception
                        );
                    }
                }

                @Override
                public String getAbsolutePath() {
                    return absolutePath(resource);
                }

                @Override
                public String getAbsolutePathOnDisk() {
                    try {
                        return resource.getFile().getAbsolutePath();
                    } catch (IOException exception) {
                        return getAbsolutePath();
                    }
                }

                @Override
                public String getFilename() {
                    return filename;
                }

                @Override
                public String getRelativePath() {
                    return relativePath;
                }
            };
        }

        private String readResource(Resource resource) {
            try (Reader reader = new InputStreamReader(
                    resource.getInputStream(),
                    StandardCharsets.UTF_8
            )) {
                StringBuilder content = new StringBuilder();
                char[] buffer = new char[4096];
                int count;
                while ((count = reader.read(buffer)) != -1) {
                    content.append(buffer, 0, count);
                }
                return content.toString();
            } catch (IOException exception) {
                throw new FlywayException("Unable to read the V5 test migration.", exception);
            }
        }

        private String adaptV5(String sql) {
            Matcher matcher = MYSQL_MULTI_ACTION_ALTER.matcher(sql);
            if (!matcher.find()) {
                throw new FlywayException(
                        "The expected MySQL V5 ALTER TABLE statement was not found; "
                                + "refusing to alter the test migration."
                );
            }
            return matcher.replaceFirst(Matcher.quoteReplacement(H2_V5_ALTER));
        }

        private String relativePath(Resource resource, String root, String filename) {
            try {
                String path = resource.getURL().toExternalForm().replace('\\', '/');
                String marker = "/" + root + "/";
                int markerIndex = path.lastIndexOf(marker);
                if (markerIndex >= 0) {
                    return path.substring(markerIndex + marker.length());
                }
            } catch (IOException exception) {
                throw new FlywayException("Unable to locate test migration resource.", exception);
            }
            return filename;
        }

        private String absolutePath(Resource resource) {
            try {
                return resource.getURL().toExternalForm();
            } catch (IOException exception) {
                throw new FlywayException("Unable to locate test migration resource.", exception);
            }
        }

        private String normalize(String path) {
            String normalized = path
                    .replace('\\', '/')
                    .replaceFirst("^classpath\\*?:", "")
                    .replaceFirst("^/+", "");
            while (normalized.endsWith("/")) {
                normalized = normalized.substring(0, normalized.length() - 1);
            }
            return normalized;
        }
    }
}
