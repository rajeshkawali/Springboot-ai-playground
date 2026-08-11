package com.rajeshkawali.ai.embeddings;

import com.rajeshkawali.dto.embeddings.SearchResult;
import com.rajeshkawali.exception.AiServiceException;
import com.rajeshkawali.util.VectorMath;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class EmbeddingServiceImpl implements EmbeddingService {

    private final EmbeddingModel embeddingModel;
    private final Map<String, StoredEmbedding> store = new ConcurrentHashMap<>();

    public EmbeddingServiceImpl(EmbeddingModel embeddingModel) {
        this.embeddingModel = embeddingModel;
    }

    @Override
    public float[] embed(String text) {
        try {
            return embeddingModel.embed(text);
        } catch (Exception ex) {
            throw new AiServiceException("Embedding generation failed", ex);
        }
    }

    @Override
    public List<float[]> embedBatch(List<String> texts) {
        try {
            return embeddingModel.embed(texts);
        } catch (Exception ex) {
            throw new AiServiceException("Batch embedding generation failed", ex);
        }
    }

    @Override
    public double cosineSimilarity(String textA, String textB) {
        List<float[]> vectors = embedBatch(List.of(textA, textB));
        return VectorMath.cosineSimilarity(vectors.get(0), vectors.get(1));
    }

    @Override
    public void store(String id, String text) {
        store.put(id, new StoredEmbedding(text, embed(text)));
    }

    @Override
    public List<SearchResult> search(String query, int topK) {
        float[] queryVector = embed(query);
        return store.entrySet().stream()
                .map(e -> new SearchResult(
                        e.getKey(),
                        e.getValue().text(),
                        VectorMath.cosineSimilarity(queryVector, e.getValue().vector())))
                .sorted(Comparator.comparingDouble(SearchResult::score).reversed())
                .limit(topK)
                .toList();
    }

    @Override
    public void delete(String id) {
        store.remove(id);
    }

    @Override
    public List<String> listIds() {
        return List.copyOf(store.keySet());
    }

    private record StoredEmbedding(String text, float[] vector) {
    }
}
