package io.github.sainm.dbtool.transform;

import io.github.sainm.dbtool.datasource.DatabaseType;

/**
 * Interface for converting data types between different database vendors.
 * Requirements: 9.2 - Handle data type mapping between different database vendors
 */
public interface TypeConverter {

    /**
     * Convert a data type from source database to target database.
     *
     * @param sourceType the source data type name
     * @param source the source database type
     * @param target the target database type
     * @return equivalent data type for target database
     */
    String convertType(String sourceType, DatabaseType source, DatabaseType target);

    /**
     * Convert a data type with size information.
     *
     * @param sourceType the source data type name
     * @param size the column size
     * @param decimalDigits decimal digits for numeric types
     * @param source the source database type
     * @param target the target database type
     * @return equivalent data type for target database with size
     */
    String convertType(String sourceType, int size, int decimalDigits, 
                      DatabaseType source, DatabaseType target);

    /**
     * Check if a type conversion is supported.
     *
     * @param sourceType the source data type
     * @param source the source database type
     * @param target the target database type
     * @return true if conversion is supported
     */
    boolean isConversionSupported(String sourceType, DatabaseType source, DatabaseType target);
}
