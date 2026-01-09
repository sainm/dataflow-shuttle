package io.github.sainm.dbtool.config;

import java.nio.file.Path;

/**
 * Configuration manager interface.
 * Requirements: 4.1 - Support YAML configuration files
 * Requirements: 4.2 - Support programmatic configuration
 * Requirements: 4.3 - Support environment variable override
 * Requirements: 4.4 - Validate configuration completeness
 */
public interface ConfigManager {
    
    /**
     * Loads configuration from a YAML file.
     *
     * @param configPath path to the YAML configuration file
     * @return parsed AppConfig
     * @throws ConfigurationException if file cannot be read or parsed
     */
    AppConfig loadFromYaml(Path configPath);

    /**
     * Loads configuration from a YAML string.
     *
     * @param yamlContent YAML content as string
     * @return parsed AppConfig
     * @throws ConfigurationException if content cannot be parsed
     */
    AppConfig loadFromYamlString(String yamlContent);

    /**
     * Serializes configuration to YAML string.
     *
     * @param config the configuration to serialize
     * @return YAML string representation
     */
    String toYamlString(AppConfig config);

    /**
     * Saves configuration to a YAML file.
     *
     * @param config the configuration to save
     * @param outputPath path to write the YAML file
     * @throws ConfigurationException if file cannot be written
     */
    void saveToYaml(AppConfig config, Path outputPath);

    /**
     * Resolves environment variable placeholders in configuration.
     * Placeholders use the format ${ENV_VAR_NAME}.
     *
     * @param config configuration with potential placeholders
     * @return configuration with resolved environment variables
     */
    AppConfig resolveEnvironmentVariables(AppConfig config);

    /**
     * Merges two configurations, with override taking precedence.
     *
     * @param base base configuration
     * @param override configuration to override base values
     * @return merged configuration
     */
    AppConfig mergeConfigs(AppConfig base, AppConfig override);

    /**
     * Validates configuration completeness.
     *
     * @param config configuration to validate
     * @return validation result with any errors
     */
    ValidationResult validate(AppConfig config);
}
