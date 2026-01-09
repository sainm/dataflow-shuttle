package io.github.sainm.dbtool.cli;

import io.github.sainm.dbtool.config.AppConfig;
import io.github.sainm.dbtool.config.ConfigManager;
import io.github.sainm.dbtool.config.ConfigManagerImpl;
import io.github.sainm.dbtool.config.ValidationResult;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;

import java.nio.file.Path;
import java.util.concurrent.Callable;

/**
 * Main CLI command for DB Import Export Tool.
 * Requirements: 5.1, 5.2, 5.4 - Command line interface with export/import commands
 */
@Command(
    name = "dbtool",
    mixinStandardHelpOptions = true,
    version = "DB Import Export Tool 1.0.0",
    description = "A universal database import/export tool supporting multiple database types.",
    subcommands = {
        ExportCommand.class,
        ImportCommand.class,
        MigrateCommand.class,
        CommandLine.HelpCommand.class
    }
)
public class MainCommand implements Callable<Integer> {

    @Option(names = {"-c", "--config"}, description = "Path to YAML configuration file")
    private Path configPath;

    @Option(names = {"-v", "--verbose"}, description = "Enable verbose output")
    private boolean verbose;

    private AppConfig appConfig;
    private final ConfigManager configManager;

    public MainCommand() {
        this.configManager = new ConfigManagerImpl();
    }

    /**
     * Constructor for testing with custom ConfigManager.
     */
    public MainCommand(ConfigManager configManager) {
        this.configManager = configManager;
    }

    @Override
    public Integer call() {
        // When called without subcommand, show help
        CommandLine.usage(this, System.out);
        return 0;
    }

    /**
     * Loads and validates configuration from file or defaults.
     *
     * @return loaded AppConfig
     */
    public AppConfig loadConfig() {
        if (appConfig != null) {
            return appConfig;
        }

        if (configPath != null) {
            appConfig = configManager.loadFromYaml(configPath);
            appConfig = configManager.resolveEnvironmentVariables(appConfig);
            
            ValidationResult validation = configManager.validate(appConfig);
            if (!validation.valid()) {
                throw new IllegalStateException("Invalid configuration: " + 
                    String.join(", ", validation.errors()));
            }
        }

        return appConfig;
    }

    public Path getConfigPath() {
        return configPath;
    }

    public boolean isVerbose() {
        return verbose;
    }

    public void setConfigPath(Path configPath) {
        this.configPath = configPath;
    }

    public void setVerbose(boolean verbose) {
        this.verbose = verbose;
    }

    /**
     * Main entry point for the CLI application.
     *
     * @param args command line arguments
     */
    public static void main(String[] args) {
        int exitCode = new CommandLine(new MainCommand())
            .setExecutionExceptionHandler(new ExceptionHandler())
            .execute(args);
        System.exit(exitCode);
    }

    /**
     * Custom exception handler for CLI errors.
     */
    private static class ExceptionHandler implements CommandLine.IExecutionExceptionHandler {
        @Override
        public int handleExecutionException(Exception ex, CommandLine cmd, 
                                            CommandLine.ParseResult parseResult) {
            cmd.getErr().println(cmd.getColorScheme().errorText("Error: " + ex.getMessage()));
            
            if (parseResult.hasMatchedOption("verbose") || 
                System.getProperty("dbtool.verbose") != null) {
                ex.printStackTrace(cmd.getErr());
            }
            
            return 1;
        }
    }
}
