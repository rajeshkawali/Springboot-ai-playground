package com.rajeshkawali.controller;

import com.rajeshkawali.ai.springai.SpringAiFeaturesService;
import com.rajeshkawali.dto.springai.ToolDemoRequest;
import com.rajeshkawali.dto.springai.ToolDemoResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Module 8 - Spring AI Features REST API. Most of the 11 features this module covers
 * (ChatClient, ChatModel, EmbeddingModel, VectorStore, PromptTemplate, ChatMemory, Advisors,
 * Structured Output, Streaming, Observability) are already demonstrated by real endpoints in
 * Modules 1-6 - see docs/module-08-spring-ai-features for the full map. This controller adds
 * the one feature not yet demonstrated anywhere: tool calling.
 */
@Tag(name = "Spring AI Features", description = "Module 8 - tool-calling demo; see module docs for where the other 10 features live")
@RestController
@RequestMapping("/api/v1/spring-ai")
public class SpringAiFeaturesController {

    private final SpringAiFeaturesService springAiFeaturesService;

    public SpringAiFeaturesController(SpringAiFeaturesService springAiFeaturesService) {
        this.springAiFeaturesService = springAiFeaturesService;
    }

    @Operation(summary = "Tool calling: the model decides whether to invoke CurrentTimeTool while answering")
    @PostMapping("/tool-demo")
    public ToolDemoResponse toolDemo(@Valid @RequestBody ToolDemoRequest request) {
        return new ToolDemoResponse(springAiFeaturesService.toolCallingDemo(request.message()));
    }
}
