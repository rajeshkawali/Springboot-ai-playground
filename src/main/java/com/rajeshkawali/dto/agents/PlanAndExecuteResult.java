package com.rajeshkawali.dto.agents;

import java.util.List;

public record PlanAndExecuteResult(String goal, List<String> plan, List<AgentStep> steps, String finalAnswer) {
}
