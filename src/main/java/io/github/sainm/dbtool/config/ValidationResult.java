package io.github.sainm.dbtool.config;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Result of configuration validation.
 * Requirements: 4.4 - Validate configuration completeness before operations
 */
public record ValidationResult(
    boolean valid,
    List<String> errors
) {
    public ValidationResult {
        errors = errors != null ? List.copyOf(errors) : List.of();
    }

    /**
     * Creates a successful validation result.
     */
    public static ValidationResult success() {
        return new ValidationResult(true, List.of());
    }

    /**
     * Creates a failed validation result with errors.
     */
    public static ValidationResult failure(List<String> errors) {
        return new ValidationResult(false, errors);
    }

    /**
     * Creates a failed validation result with a single error.
     */
    public static ValidationResult failure(String error) {
        return new ValidationResult(false, List.of(error));
    }

    /**
     * Builder for accumulating validation errors.
     */
    public static class Builder {
        private final List<String> errors = new ArrayList<>();

        public Builder addError(String error) {
            errors.add(error);
            return this;
        }

        public Builder addErrors(List<String> errors) {
            this.errors.addAll(errors);
            return this;
        }

        public boolean hasErrors() {
            return !errors.isEmpty();
        }

        public ValidationResult build() {
            if (errors.isEmpty()) {
                return ValidationResult.success();
            }
            return ValidationResult.failure(errors);
        }
    }
}
