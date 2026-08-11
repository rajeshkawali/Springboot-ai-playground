package com.rajeshkawali.dto.vectorstore;

import java.util.List;

public record VectorSearchResponse(List<VectorSearchResult> results) {
}
