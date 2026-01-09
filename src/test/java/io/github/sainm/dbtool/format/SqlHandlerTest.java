package io.github.sainm.dbtool.format;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

import java.io.*;
import java.util.*;

class SqlHandlerTest {

    @Test
    void testSimpleRoundTrip() {
        SqlHandler handler = new SqlHandler("test_table");
        
        Map<String, Object> record = new LinkedHashMap<>();
        record.put("id", 1);
        record.put("name", "test");
        
        List<Map<String, Object>> records = List.of(record);
        
        // Write
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        handler.write(records, out);
        String sql = out.toString();
        System.out.println("Generated SQL: " + sql);
        
        // Read
        ByteArrayInputStream in = new ByteArrayInputStream(sql.getBytes());
        List<Map<String, Object>> result = handler.read(in);
        
        System.out.println("Parsed records: " + result);
        assertThat(result).hasSize(1);
    }

    @Test
    void testParseInsert() {
        SqlHandler handler = new SqlHandler("test_table");
        
        String sql = "INSERT INTO `test_table` (`id`, `name`) VALUES (1, 'test');";
        Map<String, Object> record = handler.parseInsert(sql);
        
        System.out.println("Parsed: " + record);
        assertThat(record).isNotEmpty();
        assertThat(record).containsKey("id");
        assertThat(record).containsKey("name");
    }

    @Test
    void testGenerateInsert() {
        SqlHandler handler = new SqlHandler("test_table");
        
        Map<String, Object> record = new LinkedHashMap<>();
        record.put("id", 1);
        record.put("name", "test");
        
        String sql = handler.generateInsert(record);
        System.out.println("Generated: " + sql);
        
        assertThat(sql).contains("INSERT INTO");
        assertThat(sql).contains("VALUES");
    }
}
