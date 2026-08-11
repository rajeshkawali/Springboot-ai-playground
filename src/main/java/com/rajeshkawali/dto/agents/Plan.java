package com.rajeshkawali.dto.agents;

import java.util.List;

/**
 * Structured-output target the Planner step parses the model's plan into directly - see
 * Module 2 for the general "Structured Output" technique this reuses.
 */
public record Plan(List<String> steps) {
}
