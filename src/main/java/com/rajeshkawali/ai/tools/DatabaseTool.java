package com.rajeshkawali.ai.tools;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Deliberately only fixed, hardcoded, read-only queries - never user- or model-supplied SQL.
 * Letting an LLM construct arbitrary SQL for direct execution is a genuine injection risk;
 * the safe pattern is a small, fixed set of named operations like these two.
 */
@Component
public class DatabaseTool {

    private final JdbcTemplate jdbcTemplate;

    public DatabaseTool(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Tool(description = "Count how many document chunks are currently stored in the pgvector vector store")
    public String countStoredDocuments() {
        try {
            Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM vector_store", Integer.class);
            return "Stored document chunks: " + count;
        } catch (Exception ex) {
            return "Could not query the vector store: " + ex.getMessage();
        }
    }

    @Tool(description = "List the distinct document sources currently stored in the pgvector vector store")
    public String listDistinctSources() {
        try {
            List<String> sources = jdbcTemplate.queryForList(
                    "SELECT DISTINCT metadata->>'source' AS source FROM vector_store WHERE metadata->>'source' IS NOT NULL",
                    String.class);
            return sources.isEmpty() ? "No documents stored yet." : String.join(", ", sources);
        } catch (Exception ex) {
            return "Could not query the vector store: " + ex.getMessage();
        }
    }
}
