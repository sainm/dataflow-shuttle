package io.github.sainm.dbtool.transform;

/**
 * Types of data masking for sensitive fields.
 * Requirements: 8.3 - Data masking for sensitive fields
 */
public enum MaskType {
    /**
     * Email masking: john.doe@example.com -> j***@example.com
     */
    EMAIL,
    
    /**
     * Phone masking: 13812345678 -> 138****5678
     */
    PHONE,
    
    /**
     * ID card masking: 110101199001011234 -> 110101********1234
     */
    ID_CARD,
    
    /**
     * Credit card masking: 4111111111111111 -> ****1111
     */
    CREDIT_CARD,
    
    /**
     * Name masking: John Doe -> J*** D**
     */
    NAME,
    
    /**
     * Address masking: 123 Main St -> *** Main St
     */
    ADDRESS,
    
    /**
     * Full masking: any value -> ****
     */
    FULL,
    
    /**
     * Custom masking pattern
     */
    CUSTOM
}
