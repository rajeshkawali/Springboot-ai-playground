package com.rajeshkawali.dto.rag;

import java.util.List;

public record RagAnswer(String answer, List<Citation> citations) {
}
