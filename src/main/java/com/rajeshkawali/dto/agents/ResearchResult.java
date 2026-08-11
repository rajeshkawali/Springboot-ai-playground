package com.rajeshkawali.dto.agents;

import java.util.List;

public record ResearchResult(String topic, List<ResearchFinding> findings, String summary) {
}
