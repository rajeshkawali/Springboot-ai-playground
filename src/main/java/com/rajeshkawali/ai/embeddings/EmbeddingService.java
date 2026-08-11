package com.rajeshkawali.ai.embeddings;

import com.rajeshkawali.dto.embeddings.SearchResult;

import java.util.List;

/**
 * Module 4 - Embeddings. Generation and comparison always go through {@code EmbeddingModel}
 * directly; {@link #store}/{@link #search} back onto a naive in-process map, not a real
 * vector database - that's the entire subject of Module 5 (Vector Store), which replaces
 * this map with pgvector without changing what "similarity search" means conceptually.
 */
public interface EmbeddingService {

    float[] embed(String text);

    List<float[]> embedBatch(List<String> texts);

    double cosineSimilarity(String textA, String textB);

    void store(String id, String text);

    List<SearchResult> search(String query, int topK);

    void delete(String id);

    List<String> listIds();
}
