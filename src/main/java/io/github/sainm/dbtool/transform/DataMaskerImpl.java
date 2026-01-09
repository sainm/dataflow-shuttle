package io.github.sainm.dbtool.transform;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Implementation of DataMasker for masking sensitive data.
 * Requirements: 8.3 - Data masking for sensitive fields (email, phone, ID card)
 */
public class DataMaskerImpl implements DataMasker {

    private static final String MASK_CHAR = "*";

    @Override
    public Object mask(String columnName, Object value, MaskType type) {
        if (value == null) {
            return null;
        }

        String str = value.toString();
        if (str.isEmpty()) {
            return str;
        }

        return switch (type) {
            case EMAIL -> maskEmail(str);
            case PHONE -> maskPhone(str);
            case ID_CARD -> maskIdCard(str);
            case CREDIT_CARD -> maskCreditCard(str);
            case NAME -> maskName(str);
            case ADDRESS -> maskAddress(str);
            case FULL -> maskFull(str);
            case CUSTOM -> maskCustom(str);
        };
    }

    /**
     * Mask email: john.doe@example.com -> j***@example.com
     */
    private String maskEmail(String email) {
        int atIndex = email.indexOf('@');
        if (atIndex <= 0) {
            return maskFull(email);
        }

        String localPart = email.substring(0, atIndex);
        String domain = email.substring(atIndex);

        if (localPart.length() <= 1) {
            return localPart + MASK_CHAR.repeat(3) + domain;
        }

        return localPart.charAt(0) + MASK_CHAR.repeat(3) + domain;
    }

    /**
     * Mask phone: 13812345678 -> 138****5678
     */
    private String maskPhone(String phone) {
        // Remove non-digits for processing
        String digits = phone.replaceAll("[^0-9]", "");
        
        if (digits.length() < 7) {
            return maskFull(phone);
        }

        // Keep first 3 and last 4 digits
        int maskLength = digits.length() - 7;
        return digits.substring(0, 3) + MASK_CHAR.repeat(Math.max(4, maskLength)) + 
               digits.substring(digits.length() - 4);
    }

    /**
     * Mask ID card: 110101199001011234 -> 110101********1234
     */
    private String maskIdCard(String idCard) {
        if (idCard.length() < 10) {
            return maskFull(idCard);
        }

        // Keep first 6 and last 4 characters
        int maskLength = idCard.length() - 10;
        return idCard.substring(0, 6) + MASK_CHAR.repeat(Math.max(8, maskLength)) + 
               idCard.substring(idCard.length() - 4);
    }

    /**
     * Mask credit card: 4111111111111111 -> ****1111
     */
    private String maskCreditCard(String cardNumber) {
        String digits = cardNumber.replaceAll("[^0-9]", "");
        
        if (digits.length() < 4) {
            return maskFull(cardNumber);
        }

        // Show only last 4 digits
        return MASK_CHAR.repeat(4) + digits.substring(digits.length() - 4);
    }

    /**
     * Mask name: John Doe -> J*** D**
     */
    private String maskName(String name) {
        String[] parts = name.split("\\s+");
        StringBuilder result = new StringBuilder();
        
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) {
                result.append(" ");
            }
            String part = parts[i];
            if (part.length() <= 1) {
                result.append(part);
            } else {
                result.append(part.charAt(0)).append(MASK_CHAR.repeat(part.length() - 1));
            }
        }
        
        return result.toString();
    }

    /**
     * Mask address: 123 Main St -> *** Main St
     */
    private String maskAddress(String address) {
        // Mask the first word (usually house number)
        int firstSpace = address.indexOf(' ');
        if (firstSpace <= 0) {
            return maskFull(address);
        }

        String firstPart = address.substring(0, firstSpace);
        String rest = address.substring(firstSpace);
        
        return MASK_CHAR.repeat(firstPart.length()) + rest;
    }

    /**
     * Full masking: any value -> ****
     */
    private String maskFull(String value) {
        return MASK_CHAR.repeat(Math.min(value.length(), 4));
    }

    /**
     * Custom masking: keep first and last character
     */
    private String maskCustom(String value) {
        if (value.length() <= 2) {
            return MASK_CHAR.repeat(value.length());
        }
        return value.charAt(0) + MASK_CHAR.repeat(value.length() - 2) + 
               value.charAt(value.length() - 1);
    }

    @Override
    public Map<String, Object> maskRow(Map<String, Object> row, Map<String, MaskType> maskConfig) {
        if (row == null) {
            return null;
        }
        if (maskConfig == null || maskConfig.isEmpty()) {
            return new LinkedHashMap<>(row);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : row.entrySet()) {
            String column = entry.getKey();
            Object value = entry.getValue();
            
            if (maskConfig.containsKey(column)) {
                result.put(column, mask(column, value, maskConfig.get(column)));
            } else {
                result.put(column, value);
            }
        }
        return result;
    }

    @Override
    public List<Map<String, Object>> maskRows(List<Map<String, Object>> rows, Map<String, MaskType> maskConfig) {
        if (rows == null) {
            return null;
        }
        if (maskConfig == null || maskConfig.isEmpty()) {
            return rows.stream()
                .map(LinkedHashMap::new)
                .collect(Collectors.toList());
        }

        return rows.stream()
            .map(row -> maskRow(row, maskConfig))
            .collect(Collectors.toList());
    }
}
