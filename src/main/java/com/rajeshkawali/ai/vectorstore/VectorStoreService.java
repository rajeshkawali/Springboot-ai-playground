package com.rajeshkawali.ai.vectorstore;

import com.rajeshkawali.dto.vectorstore.VectorSearchResult;

import java.util.List;
import java.util.Map;

/**
 * Module 5 - Vector Store, backed by Spring AI's {@code PgVectorStore} - a real,
 * persistent, indexed store, unlike Module 4's placeholder in-process map.
 */
public interface VectorStoreService {

    /**
     * @return the document id used - the given {@code id}, or a generated one if none was given
     */
    String insert(String id, String text, Map<String, Object> metadata);

    /**
     * pgvector has no separate update statement - re-adding a document under an
     * existing id upserts it, so update and insert share one code path.
     */
    void update(String id, String text, Map<String, Object> metadata);

    void delete(String id);

    List<VectorSearchResult> search(String query, int topK, Double similarityThreshold, Map<String, Object> filters);
}
