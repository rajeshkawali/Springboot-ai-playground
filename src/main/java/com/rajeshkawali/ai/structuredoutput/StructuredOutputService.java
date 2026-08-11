package com.rajeshkawali.ai.structuredoutput;

import com.rajeshkawali.dto.structuredoutput.ProjectPlan;

public interface StructuredOutputService {

    ProjectPlan extractProjectPlan(String description);

    String getJsonSchema();
}
