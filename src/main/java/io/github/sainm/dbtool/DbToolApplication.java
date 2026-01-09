package io.github.sainm.dbtool;

import io.github.sainm.dbtool.cli.MainCommand;
import picocli.CommandLine;

/**
 * Main entry point for the DB Import Export Tool.
 */
public class DbToolApplication {
    
    public static void main(String[] args) {
        int exitCode = new CommandLine(new MainCommand()).execute(args);
        System.exit(exitCode);
    }
}
