package io.github.sainm.dbtool.config;

import io.github.sainm.dbtool.datasource.DatabaseType;
import net.jqwik.api.*;
import net.jqwik.api.constraints.*;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Property-based tests for ConfigManager.
 * Feature: db-import-export-tool
 */
class ConfigManagerPropertyTest {

    /**
     * Property 12: Configuration Validation
     * 
     * For any configuration object, validation should fail if required fields 
     * (URL, username, databaseType) are missing, and pass if all required fields are present.
     * 
     * Validates: Requirements 4.4
     */
    @Property(tries = 100)
    @Label("Property 12: Configuration Validation - Valid configs pass validation")
    void validConfigsPassValidation(@ForAll("validConfigs") AppConfig config) {
        ConfigManager manager = new ConfigManagerImpl();
        
        ValidationResult result = manager.validate(config);
        
        assertThat(result.valid())
            .as("Valid configuration should pass validation. Errors: %s", result.errors())
            .isTrue();
        assertThat(result.errors())
            .as("Valid configuration should have no errors")
            .isEmpty();
    }

    @Property(tries = 100)
    @Label("Property 12: Configuration Validation - Missing URL fails validation")
    void missingUrlFailsValidation(@ForAll("configsWithMissingUrl") AppConfig config) {
        ConfigManager manager = new ConfigManagerImpl();
        
        ValidationResult result = manager.validate(config);
        
        assertThat(result.valid())
            .as("Configuration with missing URL should fail validation")
            .isFalse();
        assertThat(result.errors())
            .as("Errors should mention URL")
            .anyMatch(error -> error.toLowerCase().contains("url"));
    }

    @Property(tries = 100)
    @Label("Property 12: Configuration Validation - Missing username fails validation")
    void missingUsernameFailsValidation(@ForAll("configsWithMissingUsername") AppConfig config) {
        ConfigManager manager = new ConfigManagerImpl();
        
        ValidationResult result = manager.validate(config);
        
        assertThat(result.valid())
            .as("Configuration with missing username should fail validation")
            .isFalse();
        assertThat(result.errors())
            .as("Errors should mention username")
            .anyMatch(error -> error.toLowerCase().contains("username"));
    }

    @Property(tries = 100)
    @Label("Property 12: Configuration Validation - Missing databaseType fails validation")
    void missingDatabaseTypeFailsValidation(@ForAll("configsWithMissingDatabaseType") AppConfig config) {
        ConfigManager manager = new ConfigManagerImpl();
        
        ValidationResult result = manager.validate(config);
        
        assertThat(result.valid())
            .as("Configuration with missing databaseType should fail validation")
            .isFalse();
        assertThat(result.errors())
            .as("Errors should mention databaseType")
            .anyMatch(error -> error.toLowerCase().contains("databasetype"));
    }

    @Property(tries = 100)
    @Label("Property 12: Configuration Validation - Empty databases fails validation")
    void emptyDatabasesFailsValidation() {
        ConfigManager manager = new ConfigManagerImpl();
        AppConfig config = AppConfig.builder().build();
        
        ValidationResult result = manager.validate(config);
        
        assertThat(result.valid())
            .as("Configuration with no databases should fail validation")
            .isFalse();
        assertThat(result.errors())
            .as("Errors should mention database configuration required")
            .anyMatch(error -> error.toLowerCase().contains("database"));
    }

    @Provide
    Arbitrary<AppConfig> validConfigs() {
        return Combinators.combine(
            validDatabaseName(),
            validUrl(),
            validUsername(),
            validPassword(),
            Arbitraries.of(DatabaseType.values())
        ).as((name, url, username, password, dbType) -> {
            AppConfig.DatabaseConfig dbConfig = AppConfig.DatabaseConfig.builder()
                .url(url)
                .username(username)
                .password(password)
                .type(dbType)
                .build();
            
            return AppConfig.builder()
                .database(name, dbConfig)
                .build();
        });
    }

    @Provide
    Arbitrary<AppConfig> configsWithMissingUrl() {
        return Combinators.combine(
            validDatabaseName(),
            Arbitraries.oneOf(
                Arbitraries.just((String) null),
                Arbitraries.just(""),
                Arbitraries.just("   ")
            ),
            validUsername(),
            validPassword(),
            Arbitraries.of(DatabaseType.values())
        ).as((name, url, username, password, dbType) -> {
            AppConfig.DatabaseConfig dbConfig = AppConfig.DatabaseConfig.builder()
                .url(url)
                .username(username)
                .password(password)
                .type(dbType)
                .build();
            
            return AppConfig.builder()
                .database(name, dbConfig)
                .build();
        });
    }

    @Provide
    Arbitrary<AppConfig> configsWithMissingUsername() {
        return Combinators.combine(
            validDatabaseName(),
            validUrl(),
            Arbitraries.oneOf(
                Arbitraries.just((String) null),
                Arbitraries.just(""),
                Arbitraries.just("   ")
            ),
            validPassword(),
            Arbitraries.of(DatabaseType.values())
        ).as((name, url, username, password, dbType) -> {
            AppConfig.DatabaseConfig dbConfig = AppConfig.DatabaseConfig.builder()
                .url(url)
                .username(username)
                .password(password)
                .type(dbType)
                .build();
            
            return AppConfig.builder()
                .database(name, dbConfig)
                .build();
        });
    }

    @Provide
    Arbitrary<AppConfig> configsWithMissingDatabaseType() {
        return Combinators.combine(
            validDatabaseName(),
            validUrl(),
            validUsername(),
            validPassword()
        ).as((name, url, username, password) -> {
            AppConfig.DatabaseConfig dbConfig = AppConfig.DatabaseConfig.builder()
                .url(url)
                .username(username)
                .password(password)
                .type(null)  // Missing database type
                .build();
            
            return AppConfig.builder()
                .database(name, dbConfig)
                .build();
        });
    }

    private Arbitrary<String> validDatabaseName() {
        return Arbitraries.strings()
            .alpha()
            .ofMinLength(1)
            .ofMaxLength(20);
    }

    private Arbitrary<String> validUrl() {
        return Arbitraries.of(
            "jdbc:h2:mem:testdb",
            "jdbc:mysql://localhost:3306/mydb",
            "jdbc:postgresql://localhost:5432/mydb",
            "jdbc:oracle:thin:@localhost:1521:orcl",
            "jdbc:sqlserver://localhost:1433;databaseName=mydb"
        );
    }

    private Arbitrary<String> validUsername() {
        return Arbitraries.strings()
            .alpha()
            .ofMinLength(1)
            .ofMaxLength(30);
    }

    private Arbitrary<String> validPassword() {
        return Arbitraries.strings()
            .ascii()
            .ofMinLength(0)
            .ofMaxLength(50);
    }

    // ==================== Property 13 Tests ====================

    /**
     * Property 13: Environment Variable Override
     * 
     * For any configuration with ${ENV_VAR} placeholders, the resolved configuration 
     * should contain the actual environment variable values, not the placeholder strings.
     * 
     * Validates: Requirements 4.3
     */
    @Property(tries = 100)
    @Label("Property 13: Environment Variable Override - Placeholders are resolved")
    void environmentVariablePlaceholdersAreResolved(
            @ForAll("envVarNames") String envVarName,
            @ForAll("envVarValues") String envVarValue) {
        
        // Create a mock environment provider
        Map<String, String> mockEnv = new HashMap<>();
        mockEnv.put(envVarName, envVarValue);
        
        ConfigManagerImpl manager = new ConfigManagerImpl(mockEnv::get);
        
        // Create config with placeholder
        String placeholder = "${" + envVarName + "}";
        AppConfig.DatabaseConfig dbConfig = AppConfig.DatabaseConfig.builder()
            .url("jdbc:h2:mem:test")
            .username("user")
            .password(placeholder)  // Use placeholder for password
            .type(DatabaseType.H2)
            .build();
        
        AppConfig config = AppConfig.builder()
            .database("test", dbConfig)
            .build();
        
        // Resolve environment variables
        AppConfig resolved = manager.resolveEnvironmentVariables(config);
        
        // Verify placeholder is replaced with actual value
        String resolvedPassword = resolved.databases().get("test").password();
        assertThat(resolvedPassword)
            .as("Placeholder should be replaced with environment variable value")
            .isEqualTo(envVarValue);
        assertThat(resolvedPassword)
            .as("Resolved value should not contain placeholder syntax")
            .doesNotContain("${");
    }

    @Property(tries = 100)
    @Label("Property 13: Environment Variable Override - Multiple placeholders in same field")
    void multipleEnvironmentVariablesInSameField(
            @ForAll("envVarNames") String envVar1,
            @ForAll("envVarNames") String envVar2,
            @ForAll("envVarValues") String value1,
            @ForAll("envVarValues") String value2) {
        
        // Ensure different env var names
        if (envVar1.equals(envVar2)) {
            envVar2 = envVar2 + "_2";
        }
        
        Map<String, String> mockEnv = new HashMap<>();
        mockEnv.put(envVar1, value1);
        mockEnv.put(envVar2, value2);
        
        ConfigManagerImpl manager = new ConfigManagerImpl(mockEnv::get);
        
        // Create URL with multiple placeholders
        String urlWithPlaceholders = "jdbc:mysql://${" + envVar1 + "}:3306/${" + envVar2 + "}";
        String expectedUrl = "jdbc:mysql://" + value1 + ":3306/" + value2;
        
        AppConfig.DatabaseConfig dbConfig = AppConfig.DatabaseConfig.builder()
            .url(urlWithPlaceholders)
            .username("user")
            .password("pass")
            .type(DatabaseType.MYSQL)
            .build();
        
        AppConfig config = AppConfig.builder()
            .database("test", dbConfig)
            .build();
        
        AppConfig resolved = manager.resolveEnvironmentVariables(config);
        
        assertThat(resolved.databases().get("test").url())
            .as("All placeholders should be resolved")
            .isEqualTo(expectedUrl);
    }

    @Property(tries = 100)
    @Label("Property 13: Environment Variable Override - Unset env vars become empty string")
    void unsetEnvironmentVariablesResolveToEmpty(
            @ForAll("envVarNames") String envVarName) {
        
        // Empty environment - no variables set
        ConfigManagerImpl manager = new ConfigManagerImpl(name -> null);
        
        String placeholder = "${" + envVarName + "}";
        AppConfig.DatabaseConfig dbConfig = AppConfig.DatabaseConfig.builder()
            .url("jdbc:h2:mem:test")
            .username("user")
            .password(placeholder)
            .type(DatabaseType.H2)
            .build();
        
        AppConfig config = AppConfig.builder()
            .database("test", dbConfig)
            .build();
        
        AppConfig resolved = manager.resolveEnvironmentVariables(config);
        
        assertThat(resolved.databases().get("test").password())
            .as("Unset environment variable should resolve to empty string")
            .isEmpty();
        assertThat(resolved.databases().get("test").password())
            .as("Resolved value should not contain placeholder syntax")
            .doesNotContain("${");
    }

    @Property(tries = 100)
    @Label("Property 13: Environment Variable Override - Non-placeholder values unchanged")
    void nonPlaceholderValuesRemainUnchanged(
            @ForAll("nonPlaceholderStrings") String value) {
        
        ConfigManagerImpl manager = new ConfigManagerImpl(name -> "SHOULD_NOT_APPEAR");
        
        AppConfig.DatabaseConfig dbConfig = AppConfig.DatabaseConfig.builder()
            .url("jdbc:h2:mem:test")
            .username(value)
            .password(value)
            .type(DatabaseType.H2)
            .build();
        
        AppConfig config = AppConfig.builder()
            .database("test", dbConfig)
            .build();
        
        AppConfig resolved = manager.resolveEnvironmentVariables(config);
        
        assertThat(resolved.databases().get("test").username())
            .as("Non-placeholder value should remain unchanged")
            .isEqualTo(value);
        assertThat(resolved.databases().get("test").password())
            .as("Non-placeholder value should remain unchanged")
            .isEqualTo(value);
    }

    @Provide
    Arbitrary<String> envVarNames() {
        return Arbitraries.strings()
            .withChars('A', 'B', 'C', 'D', 'E', 'F', 'G', 'H', 'I', 'J', 'K', 'L', 'M',
                       'N', 'O', 'P', 'Q', 'R', 'S', 'T', 'U', 'V', 'W', 'X', 'Y', 'Z',
                       '0', '1', '2', '3', '4', '5', '6', '7', '8', '9', '_')
            .ofMinLength(1)
            .ofMaxLength(20)
            .filter(s -> !s.isEmpty() && Character.isLetter(s.charAt(0)));
    }

    @Provide
    Arbitrary<String> envVarValues() {
        return Arbitraries.strings()
            .ascii()
            .ofMinLength(0)
            .ofMaxLength(50)
            .filter(s -> !s.contains("${") && !s.contains("}"));  // Avoid nested placeholders
    }

    @Provide
    Arbitrary<String> nonPlaceholderStrings() {
        return Arbitraries.strings()
            .ascii()
            .ofMinLength(1)
            .ofMaxLength(50)
            .filter(s -> !s.contains("${"));  // No placeholder syntax
    }

    // ==================== Property 16 Tests ====================

    /**
     * Property 16: YAML Configuration Round Trip
     * 
     * For any valid AppConfig object, serializing to YAML and deserializing back 
     * should produce an equivalent configuration object.
     * 
     * Validates: Requirements 4.1
     */
    @Property(tries = 100)
    @Label("Property 16: YAML Configuration Round Trip - Full config round trip")
    void yamlConfigurationRoundTrip(@ForAll("fullConfigs") AppConfig original) {
        ConfigManagerImpl manager = new ConfigManagerImpl();
        
        // Serialize to YAML
        String yaml = manager.toYamlString(original);
        
        // Deserialize back
        AppConfig restored = manager.loadFromYamlString(yaml);
        
        // Verify equivalence
        assertThat(restored.databases().keySet())
            .as("Database names should match")
            .containsExactlyInAnyOrderElementsOf(original.databases().keySet());
        
        for (String dbName : original.databases().keySet()) {
            AppConfig.DatabaseConfig originalDb = original.databases().get(dbName);
            AppConfig.DatabaseConfig restoredDb = restored.databases().get(dbName);
            
            assertThat(restoredDb.url())
                .as("Database '%s' URL should match", dbName)
                .isEqualTo(originalDb.url());
            assertThat(restoredDb.username())
                .as("Database '%s' username should match", dbName)
                .isEqualTo(originalDb.username());
            assertThat(restoredDb.password())
                .as("Database '%s' password should match", dbName)
                .isEqualTo(originalDb.password());
            assertThat(restoredDb.driver())
                .as("Database '%s' driver should match", dbName)
                .isEqualTo(originalDb.driver());
            assertThat(restoredDb.type())
                .as("Database '%s' type should match", dbName)
                .isEqualTo(originalDb.type());
            
            if (originalDb.pool() != null) {
                assertThat(restoredDb.pool())
                    .as("Database '%s' pool settings should not be null", dbName)
                    .isNotNull();
                assertThat(restoredDb.pool().enabled())
                    .as("Database '%s' pool enabled should match", dbName)
                    .isEqualTo(originalDb.pool().enabled());
                assertThat(restoredDb.pool().minIdle())
                    .as("Database '%s' pool minIdle should match", dbName)
                    .isEqualTo(originalDb.pool().minIdle());
                assertThat(restoredDb.pool().maxSize())
                    .as("Database '%s' pool maxSize should match", dbName)
                    .isEqualTo(originalDb.pool().maxSize());
            }
        }
        
        // Verify export config
        if (original.export() != null) {
            assertThat(restored.export())
                .as("Export config should not be null")
                .isNotNull();
            assertThat(restored.export().defaultFormat())
                .as("Export defaultFormat should match")
                .isEqualTo(original.export().defaultFormat());
            assertThat(restored.export().batchSize())
                .as("Export batchSize should match")
                .isEqualTo(original.export().batchSize());
            assertThat(restored.export().compress())
                .as("Export compress should match")
                .isEqualTo(original.export().compress());
        }
        
        // Verify import config
        if (original.import_() != null) {
            assertThat(restored.import_())
                .as("Import config should not be null")
                .isNotNull();
            assertThat(restored.import_().batchSize())
                .as("Import batchSize should match")
                .isEqualTo(original.import_().batchSize());
            assertThat(restored.import_().useTransaction())
                .as("Import useTransaction should match")
                .isEqualTo(original.import_().useTransaction());
        }
        
        // Verify logging config
        if (original.logging() != null) {
            assertThat(restored.logging())
                .as("Logging config should not be null")
                .isNotNull();
            assertThat(restored.logging().level())
                .as("Logging level should match")
                .isEqualTo(original.logging().level());
            assertThat(restored.logging().file())
                .as("Logging file should match")
                .isEqualTo(original.logging().file());
        }
    }

    @Property(tries = 100)
    @Label("Property 16: YAML Configuration Round Trip - Database config only")
    void yamlDatabaseConfigRoundTrip(@ForAll("databaseConfigs") AppConfig.DatabaseConfig original,
                                      @ForAll("validDatabaseName") String dbName) {
        ConfigManagerImpl manager = new ConfigManagerImpl();
        
        AppConfig config = AppConfig.builder()
            .database(dbName, original)
            .build();
        
        // Round trip
        String yaml = manager.toYamlString(config);
        AppConfig restored = manager.loadFromYamlString(yaml);
        
        AppConfig.DatabaseConfig restoredDb = restored.databases().get(dbName);
        
        assertThat(restoredDb)
            .as("Restored database config should not be null")
            .isNotNull();
        assertThat(restoredDb.url())
            .as("URL should match after round trip")
            .isEqualTo(original.url());
        assertThat(restoredDb.username())
            .as("Username should match after round trip")
            .isEqualTo(original.username());
        assertThat(restoredDb.password())
            .as("Password should match after round trip")
            .isEqualTo(original.password());
        assertThat(restoredDb.type())
            .as("Database type should match after round trip")
            .isEqualTo(original.type());
    }

    @Property(tries = 100)
    @Label("Property 16: YAML Configuration Round Trip - Multiple databases")
    void yamlMultipleDatabasesRoundTrip(
            @ForAll("multipleDatabaseConfigs") AppConfig original) {
        
        ConfigManagerImpl manager = new ConfigManagerImpl();
        
        // Round trip
        String yaml = manager.toYamlString(original);
        AppConfig restored = manager.loadFromYamlString(yaml);
        
        assertThat(restored.databases().size())
            .as("Number of databases should match")
            .isEqualTo(original.databases().size());
        
        for (String dbName : original.databases().keySet()) {
            assertThat(restored.databases())
                .as("Restored config should contain database '%s'", dbName)
                .containsKey(dbName);
        }
    }

    @Provide
    Arbitrary<AppConfig> multipleDatabaseConfigs() {
        return Arbitraries.integers().between(1, 5).flatMap(count -> {
            Arbitrary<AppConfig.DatabaseConfig> dbConfigArb = databaseConfigs();
            Arbitrary<String> nameArb = validDatabaseName();
            
            return Combinators.combine(
                nameArb.list().ofSize(count).map(names -> {
                    // Ensure unique names
                    java.util.Set<String> uniqueNames = new java.util.LinkedHashSet<>(names);
                    while (uniqueNames.size() < count) {
                        uniqueNames.add("db" + uniqueNames.size());
                    }
                    return new java.util.ArrayList<>(uniqueNames);
                }),
                dbConfigArb.list().ofSize(count)
            ).as((names, configs) -> {
                AppConfig.Builder builder = AppConfig.builder();
                for (int i = 0; i < names.size(); i++) {
                    builder.database(names.get(i), configs.get(i));
                }
                return builder.build();
            });
        });
    }

    @Provide
    Arbitrary<AppConfig> fullConfigs() {
        return Combinators.combine(
            databaseConfigs(),
            exportConfigs(),
            importConfigs(),
            loggingConfigs(),
            validDatabaseName()
        ).as((dbConfig, exportConfig, importConfig, loggingConfig, dbName) -> 
            AppConfig.builder()
                .database(dbName, dbConfig)
                .export(exportConfig)
                .import_(importConfig)
                .logging(loggingConfig)
                .build()
        );
    }

    @Provide
    Arbitrary<AppConfig.DatabaseConfig> databaseConfigs() {
        return Combinators.combine(
            yamlSafeUrl(),
            yamlSafeString(),
            yamlSafeString(),
            yamlSafeString(),
            Arbitraries.of(DatabaseType.values()),
            poolSettings()
        ).as((url, username, password, driver, type, pool) ->
            AppConfig.DatabaseConfig.builder()
                .url(url)
                .username(username)
                .password(password)
                .driver(driver)
                .type(type)
                .pool(pool)
                .build()
        );
    }

    @Provide
    Arbitrary<AppConfig.PoolSettings> poolSettings() {
        return Combinators.combine(
            Arbitraries.of(true, false),
            Arbitraries.integers().between(1, 10),
            Arbitraries.integers().between(10, 50)
        ).as((enabled, minIdle, maxSize) ->
            AppConfig.PoolSettings.builder()
                .enabled(enabled)
                .minIdle(minIdle)
                .maxSize(maxSize)
                .build()
        );
    }

    @Provide
    Arbitrary<AppConfig.ExportConfig> exportConfigs() {
        return Combinators.combine(
            Arbitraries.of("CSV", "JSON", "SQL"),
            Arbitraries.integers().between(100, 10000),
            Arbitraries.of(true, false)
        ).as((format, batchSize, compress) ->
            AppConfig.ExportConfig.builder()
                .defaultFormat(format)
                .batchSize(batchSize)
                .compress(compress)
                .build()
        );
    }

    @Provide
    Arbitrary<AppConfig.ImportConfig> importConfigs() {
        return Combinators.combine(
            Arbitraries.integers().between(100, 5000),
            Arbitraries.of(true, false)
        ).as((batchSize, useTransaction) ->
            AppConfig.ImportConfig.builder()
                .batchSize(batchSize)
                .useTransaction(useTransaction)
                .build()
        );
    }

    @Provide
    Arbitrary<AppConfig.LoggingConfig> loggingConfigs() {
        return Combinators.combine(
            Arbitraries.of("DEBUG", "INFO", "WARN", "ERROR"),
            yamlSafeFilePath()
        ).as((level, file) ->
            AppConfig.LoggingConfig.builder()
                .level(level)
                .file(file)
                .build()
        );
    }

    private Arbitrary<String> yamlSafeUrl() {
        return Arbitraries.of(
            "jdbc:h2:mem:testdb",
            "jdbc:mysql://localhost:3306/mydb",
            "jdbc:postgresql://localhost:5432/mydb",
            "jdbc:oracle:thin:@localhost:1521:orcl",
            "jdbc:sqlserver://localhost:1433;databaseName=mydb"
        );
    }

    private Arbitrary<String> yamlSafeString() {
        // Generate strings that are safe for YAML serialization
        return Arbitraries.strings()
            .withCharRange('a', 'z')
            .withCharRange('A', 'Z')
            .withCharRange('0', '9')
            .withChars('_', '-')
            .ofMinLength(1)
            .ofMaxLength(30);
    }

    private Arbitrary<String> yamlSafeFilePath() {
        return Arbitraries.of(
            "logs/app.log",
            "logs/db-tool.log",
            "/var/log/dbtool.log",
            "output.log"
        );
    }

    @Provide("validDatabaseName")
    Arbitrary<String> validDatabaseNameProvider() {
        return validDatabaseName();
    }
}
