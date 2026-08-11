package com.rajeshkawali.ai.vectorstore;

import com.rajeshkawali.dto.vectorstore.VectorSearchResult;
import com.rajeshkawali.exception.AiServiceException;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
public class VectorStoreServiceImpl implements VectorStoreService {

    private static final int DEFAULT_TOP_K = 5;

    private final VectorStore vectorStore;

    public VectorStoreServiceImpl(VectorStore vectorStore) {
        this.vectorStore = vectorStore;
    }

    @Override
    public String insert(String id, String text, Map<String, Object> metadata) {
        try {
            Document.Builder builder = Document.builder()
                    .text(text)
                    .metadata(metadata == null ? Map.of() : metadata);
            if (id != null && !id.isBlank()) {
                builder.id(id);
            }
            Document document = builder.build();
            vectorStore.add(List.of(document));
            return document.getId();
        } catch (Exception ex) {
            throw new AiServiceException("Vector store insert failed", ex);
        }
    }

    @Override
    public void update(String id, String text, Map<String, Object> metadata) {
        try {
            Document document = Document.builder()
                    .id(id)
                    .text(text)
                    .metadata(metadata == null ? Map.of() : metadata)
                    .build();
            vectorStore.add(List.of(document));
        } catch (Exception ex) {
            throw new AiServiceException("Vector store update failed for id=" + id, ex);
        }
    }

    @Override
    public void delete(String id) {
        try {
            vectorStore.delete(List.of(id));
        } catch (Exception ex) {
            throw new AiServiceException("Vector store delete failed for id=" + id, ex);
        }
    }

    @Override
    public List<VectorSearchResult> search(
            String query, int topK, Double similarityThreshold, Map<String, Object> filters) {
        try {
            SearchRequest.Builder builder = SearchRequest.builder()
                    .query(query)
                    .topK(topK <= 0 ? DEFAULT_TOP_K : topK);
            if (similarityThreshold != null) {
                builder.similarityThreshold(similarityThreshold);
            }
            if (filters != null && !filters.isEmpty()) {
                builder.filterExpression(toFilterExpression(filters));
            }

            return vectorStore.similaritySearch(builder.build()).stream()
                    .map(d -> new VectorSearchResult(d.getId(), d.getText(), d.getMetadata(), d.getScore()))
                    .toList();
        } catch (Exception ex) {
            throw new AiServiceException("Vector store search failed", ex);
        }
    }

    /**
     * Equality filters ANDed together - enough to demonstrate metadata filtering without
     * exposing a full filter-expression DSL over REST.
     */
    private Filter.Expression toFilterExpression(Map<String, Object> filters) {
        FilterExpressionBuilder b = new FilterExpressionBuilder();
        FilterExpressionBuilder.Op combined = null;
        for (Map.Entry<String, Object> entry : filters.entrySet()) {
            FilterExpressionBuilder.Op clause = b.eq(entry.getKey(), entry.getValue());
            combined = (combined == null) ? clause : b.and(combined, clause);
        }
        return combined.build();
    }
}
