package com.rajeshkawali.dto.workflows;

import java.util.List;

public record WorkflowResult(
        String topic, List<AgentMessage> conversation, String finalContent, String reviewDecision) {
}
