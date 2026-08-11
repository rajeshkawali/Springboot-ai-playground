package com.rajeshkawali.dto.rag;

public record Citation(String source, int chunkIndex, String snippet, double score) {
}
