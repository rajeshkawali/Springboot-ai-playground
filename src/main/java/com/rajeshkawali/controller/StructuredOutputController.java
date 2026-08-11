package com.rajeshkawali.controller;

import com.rajeshkawali.ai.structuredoutput.StructuredOutputService;
import com.rajeshkawali.dto.structuredoutput.ExtractRequest;
import com.rajeshkawali.dto.structuredoutput.ProjectPlan;
import com.rajeshkawali.dto.structuredoutput.SchemaResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Module 16 - Structured Output REST API.
 */
@Tag(name = "Structured Output", description = "Module 16 - records, enums, nested objects, and lists extracted in one call, plus the derived JSON schema")
@RestController
@RequestMapping("/api/v1/structured-output")
public class StructuredOutputController {

    private final StructuredOutputService structuredOutputService;

    public StructuredOutputController(StructuredOutputService structuredOutputService) {
        this.structuredOutputService = structuredOutputService;
    }

    @Operation(summary = "Extract a ProjectPlan (nested object + enum + lists of records/primitives) from free text")
    @PostMapping("/extract")
    public ProjectPlan extract(@Valid @RequestBody ExtractRequest request) {
        return structuredOutputService.extractProjectPlan(request.description());
    }

    @Operation(summary = "The JSON schema Spring AI derives from the ProjectPlan record")
    @GetMapping("/schema")
    public SchemaResponse schema() {
        return new SchemaResponse(structuredOutputService.getJsonSchema());
    }
}
