package com.rajeshkawali.dto.embeddings;

import java.util.List;

public record BatchEmbedResponse(List<float[]> embeddings, int dimensions) {
}
