package io.github.sainm.dbtool.config;

import io.github.sainm.dbtool.datasource.DatabaseType;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Implementation of ConfigManager using SnakeYAML.
 * Requirements: 4.1 - Support YAML configuration files
 * Requirements: 4.2 - Support programmatic configuration through builder pattern
 * Requirements: 4.3 - Support environment variable override
 * Requirements: 4.4 - Validate configuration completeness
 */
public class ConfigManagerImpl implements ConfigManager {

    private static final Pattern ENV_VAR_PATTERN = Pattern.compile("\\$\\{([^}]+)}");
    
    private final Yaml yaml;
    private final EnvironmentProvider environmentProvider;

    public ConfigManagerImpl() {
        this(System::getenv);
    }

    /**
     * Constructor with custom environment provider for testing.
     */
    public ConfigManagerImpl(EnvironmentProvider environmentProvider) {
        this.environmentProvider = environmentProvider;
        DumperOptions options = new DumperOptions();
        options.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
        options.setPrettyFlow(true);
        this.yaml = new Yaml(options);
    }

    @Override
    public AppConfig loadFromYaml(Path configPath) {
        try {
            String content = Files.readString(configPath);
            return loadFromYamlString(content);
        } catch (IOException e) {
            throw new ConfigurationException("Failed to read configuration file: " + configPath, e);
        }
    }

    @Override
    public AppConfig loadFromYamlString(String yamlContent) {
        try {
            Map<String, Object> rawConfig = yaml.load(yamlContent);
            if (rawConfig == null) {
                return AppConfig.builder().build();
            }
            return parseConfig(rawConfig);
        } catch (Exception e) {
            throw new ConfigurationException("Failed to parse YAML configuration", e);
        }
    }

    @Override
    public String toYamlString(AppConfig config) {
        Map<String, Object> map = configToMap(config);
        StringWriter writer = new StringWriter();
        yaml.dump(map, writer);
        return writer.toString();
    }

    @Override
    public void saveToYaml(AppConfig config, Path outputPath) {
        try {
            String yamlContent = toYamlString(config);
            Files.writeString(outputPath, yamlContent);
        } catch (IOException e) {
            throw new ConfigurationException("Failed to write configuration file: " + outputPath, e);
        }
    }

    @Override
    public AppConfig resolveEnvironmentVariables(AppConfig config) {
        Map<String, AppConfig.DatabaseConfig> resolvedDatabases = new HashMap<>();
        
        for (Map.Entry<String, AppConfig.DatabaseConfig> entry : config.databases().entrySet()) {
            AppConfig.DatabaseConfig dbConfig = entry.getValue();
            AppConfig.DatabaseConfig resolved = AppConfig.DatabaseConfig.builder()
                .url(resolveEnvVar(dbConfig.url()))
                .username(resolveEnvVar(dbConfig.username()))
                .password(resolveEnvVar(dbConfig.password()))
                .driver(resolveEnvVar(dbConfig.driver()))
                .type(dbConfig.type())
                .pool(dbConfig.pool())
                .build();
            resolvedDatabases.put(entry.getKey(), resolved);
        }

        AppConfig.LoggingConfig logging = config.logging();
        if (logging != null) {
            logging = AppConfig.LoggingConfig.builder()
                .level(resolveEnvVar(logging.level()))
                .file(resolveEnvVar(logging.file()))
                .build();
        }

        return AppConfig.builder()
            .databases(resolvedDatabases)
            .export(config.export())
            .import_(config.import_())
            .logging(logging)
            .build();
    }

    @Override
    public AppConfig mergeConfigs(AppConfig base, AppConfig override) {
        if (base == null) return override;
        if (override == null) return base;

        Map<String, AppConfig.DatabaseConfig> mergedDatabases = new HashMap<>(base.databases());
        mergedDatabases.putAll(override.databases());

        AppConfig.ExportConfig exportConfig = override.export() != null ? override.export() : base.export();
        AppConfig.ImportConfig importConfig = override.import_() != null ? override.import_() : base.import_();
        AppConfig.LoggingConfig loggingConfig = override.logging() != null ? override.logging() : base.logging();

        return AppConfig.builder()
            .databases(mergedDatabases)
            .export(exportConfig)
            .import_(importConfig)
            .logging(loggingConfig)
            .build();
    }

    @Override
    public ValidationResult validate(AppConfig config) {
        ValidationResult.Builder builder = new ValidationResult.Builder();

        if (config == null) {
            builder.addError("Configuration cannot be null");
            return builder.build();
        }

        // Validate database configurations
        if (config.databases() == null || config.databases().isEmpty()) {
            builder.addError("At least one database configuration is required");
        } else {
            for (Map.Entry<String, AppConfig.DatabaseConfig> entry : config.databases().entrySet()) {
                String name = entry.getKey();
                AppConfig.DatabaseConfig dbConfig = entry.getValue();
                validateDatabaseConfig(name, dbConfig, builder);
            }
        }

        return builder.build();
    }

    private void validateDatabaseConfig(String name, AppConfig.DatabaseConfig config, 
                                         ValidationResult.Builder builder) {
        if (config == null) {
            builder.addError("Database configuration '" + name + "' is null");
            return;
        }

        if (config.url() == null || config.url().isBlank() || isUnresolvedEnvVar(config.url())) {
            builder.addError("Database '" + name + "': URL is required");
        }

        if (config.username() == null || config.username().isBlank() || isUnresolvedEnvVar(config.username())) {
            builder.addError("Database '" + name + "': username is required");
        }

        if (config.type() == null) {
            builder.addError("Database '" + name + "': databaseType is required");
        }
    }

    private boolean isUnresolvedEnvVar(String value) {
        return value != null && ENV_VAR_PATTERN.matcher(value).find();
    }

    private String resolveEnvVar(String value) {
        if (value == null) return null;
        
        Matcher matcher = ENV_VAR_PATTERN.matcher(value);
        StringBuilder result = new StringBuilder();
        
        while (matcher.find()) {
            String envVarName = matcher.group(1);
            String envValue = environmentProvider.getEnv(envVarName);
            String replacement = envValue != null ? envValue : "";
            matcher.appendReplacement(result, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(result);
        
        return result.toString();
    }

    @SuppressWarnings("unchecked")
    private AppConfig parseConfig(Map<String, Object> rawConfig) {
        AppConfig.Builder builder = AppConfig.builder();

        // Parse databases
        Map<String, Object> databases = (Map<String, Object>) rawConfig.get("databases");
        if (databases != null) {
            for (Map.Entry<String, Object> entry : databases.entrySet()) {
                Map<String, Object> dbMap = (Map<String, Object>) entry.getValue();
                AppConfig.DatabaseConfig dbConfig = parseDatabaseConfig(dbMap);
                builder.database(entry.getKey(), dbConfig);
            }
        }

        // Parse export config
        Map<String, Object> exportMap = (Map<String, Object>) rawConfig.get("export");
        if (exportMap != null) {
            builder.export(parseExportConfig(exportMap));
        }

        // Parse import config (note: "import" is a reserved word, using "import" key)
        Map<String, Object> importMap = (Map<String, Object>) rawConfig.get("import");
        if (importMap != null) {
            builder.import_(parseImportConfig(importMap));
        }

        // Parse logging config
        Map<String, Object> loggingMap = (Map<String, Object>) rawConfig.get("logging");
        if (loggingMap != null) {
            builder.logging(parseLoggingConfig(loggingMap));
        }

        return builder.build();
    }

    @SuppressWarnings("unchecked")
    private AppConfig.DatabaseConfig parseDatabaseConfig(Map<String, Object> map) {
        AppConfig.DatabaseConfig.Builder builder = AppConfig.DatabaseConfig.builder()
            .url((String) map.get("url"))
            .username((String) map.get("username"))
            .password((String) map.get("password"))
            .driver((String) map.get("driver"));

        String typeStr = (String) map.get("type");
        if (typeStr != null) {
            builder.type(DatabaseType.valueOf(typeStr.toUpperCase()));
        }

        Map<String, Object> poolMap = (Map<String, Object>) map.get("pool");
        if (poolMap != null) {
            builder.pool(parsePoolSettings(poolMap));
        }

        return builder.build();
    }

    private AppConfig.PoolSettings parsePoolSettings(Map<String, Object> map) {
        return AppConfig.PoolSettings.builder()
            .enabled(getBooleanOrDefault(map, "enabled", true))
            .minIdle(getIntOrDefault(map, "minIdle", 5))
            .maxSize(getIntOrDefault(map, "maxSize", 20))
            .build();
    }

    private AppConfig.ExportConfig parseExportConfig(Map<String, Object> map) {
        return AppConfig.ExportConfig.builder()
            .defaultFormat((String) map.get("defaultFormat"))
            .batchSize(getIntOrDefault(map, "batchSize", 1000))
            .compress(getBooleanOrDefault(map, "compress", false))
            .build();
    }

    private AppConfig.ImportConfig parseImportConfig(Map<String, Object> map) {
        return AppConfig.ImportConfig.builder()
            .batchSize(getIntOrDefault(map, "batchSize", 500))
            .useTransaction(getBooleanOrDefault(map, "useTransaction", true))
            .build();
    }

    private AppConfig.LoggingConfig parseLoggingConfig(Map<String, Object> map) {
        return AppConfig.LoggingConfig.builder()
            .level((String) map.get("level"))
            .file((String) map.get("file"))
            .build();
    }

    private int getIntOrDefault(Map<String, Object> map, String key, int defaultValue) {
        Object value = map.get(key);
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        return defaultValue;
    }

    private boolean getBooleanOrDefault(Map<String, Object> map, String key, boolean defaultValue) {
        Object value = map.get(key);
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        return defaultValue;
    }

    private Map<String, Object> configToMap(AppConfig config) {
        Map<String, Object> map = new LinkedHashMap<>();

        // Convert databases
        if (!config.databases().isEmpty()) {
            Map<String, Object> databases = new LinkedHashMap<>();
            for (Map.Entry<String, AppConfig.DatabaseConfig> entry : config.databases().entrySet()) {
                databases.put(entry.getKey(), databaseConfigToMap(entry.getValue()));
            }
            map.put("databases", databases);
        }

        // Convert export config
        if (config.export() != null) {
            map.put("export", exportConfigToMap(config.export()));
        }

        // Convert import config
        if (config.import_() != null) {
            map.put("import", importConfigToMap(config.import_()));
        }

        // Convert logging config
        if (config.logging() != null) {
            map.put("logging", loggingConfigToMap(config.logging()));
        }

        return map;
    }

    private Map<String, Object> databaseConfigToMap(AppConfig.DatabaseConfig config) {
        Map<String, Object> map = new LinkedHashMap<>();
        if (config.url() != null) map.put("url", config.url());
        if (config.username() != null) map.put("username", config.username());
        if (config.password() != null) map.put("password", config.password());
        if (config.driver() != null) map.put("driver", config.driver());
        if (config.type() != null) map.put("type", config.type().name());
        if (config.pool() != null) {
            map.put("pool", poolSettingsToMap(config.pool()));
        }
        return map;
    }

    private Map<String, Object> poolSettingsToMap(AppConfig.PoolSettings pool) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("enabled", pool.enabled());
        map.put("minIdle", pool.minIdle());
        map.put("maxSize", pool.maxSize());
        return map;
    }

    private Map<String, Object> exportConfigToMap(AppConfig.ExportConfig config) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("defaultFormat", config.defaultFormat());
        map.put("batchSize", config.batchSize());
        map.put("compress", config.compress());
        return map;
    }

    private Map<String, Object> importConfigToMap(AppConfig.ImportConfig config) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("batchSize", config.batchSize());
        map.put("useTransaction", config.useTransaction());
        return map;
    }

    private Map<String, Object> loggingConfigToMap(AppConfig.LoggingConfig config) {
        Map<String, Object> map = new LinkedHashMap<>();
        if (config.level() != null) map.put("level", config.level());
        if (config.file() != null) map.put("file", config.file());
        return map;
    }

    /**
     * Functional interface for environment variable lookup.
     * Allows for testing with mock environment variables.
     */
    @FunctionalInterface
    public interface EnvironmentProvider {
        String getEnv(String name);
    }
}
