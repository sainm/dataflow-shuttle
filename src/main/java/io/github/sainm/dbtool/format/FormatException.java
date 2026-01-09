package io.github.sainm.dbtool.format;

/**
 * Exception thrown when format handling operations fail.
 */
public class FormatException extends RuntimeException {
    
    private final FormatType formatType;
    private final String operation;

    public FormatException(String message, FormatType formatType, String operation) {
        super(message);
        this.formatType = formatType;
        this.operation = operation;
    }

    public FormatException(String message, FormatType formatType, String operation, Throwable cause) {
        super(message, cause);
        this.formatType = formatType;
        this.operation = operation;
    }

    public FormatType getFormatType() {
        return formatType;
    }

    public String getOperation() {
        return operation;
    }

    @Override
    public String getMessage() {
        return String.format("[%s %s] %s", formatType, operation, super.getMessage());
    }
}
