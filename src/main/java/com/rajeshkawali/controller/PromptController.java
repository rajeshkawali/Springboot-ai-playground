package com.rajeshkawali.controller;

import com.rajeshkawali.ai.prompt.PromptService;
import com.rajeshkawali.dto.prompt.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Module 2 - Prompt Engineering REST API.
 */
@Tag(name = "Prompts", description = "Module 2 - Prompt Engineering: roles, templates, few-shot, structured output, chaining")
@RestController
@RequestMapping("/api/v1/prompts")
public class PromptController {

    private final PromptService promptService;

    public PromptController(PromptService promptService) {
        this.promptService = promptService;
    }

    @Operation(summary = "System / user / assistant-prefill roles as explicit messages")
    @PostMapping("/roles")
    public PromptResponse roles(@Valid @RequestBody RolePromptRequest request) {
        return promptService.rolePrompt(request.system(), request.user(), request.assistantPrefill());
    }

    @Operation(summary = "Render a {variable}-style prompt template and send it")
    @PostMapping("/template")
    public PromptResponse template(@Valid @RequestBody TemplatePromptRequest request) {
        return promptService.templatePrompt(request.template(), request.variables());
    }

    @Operation(summary = "Few-shot prompting: example input/output pairs steer the answer")
    @PostMapping("/few-shot")
    public PromptResponse fewShot(@Valid @RequestBody FewShotPromptRequest request) {
        return promptService.fewShotPrompt(request.instruction(), request.examples(), request.question());
    }

    @Operation(summary = "Structured prompting: parse free text into a typed ProductReview")
    @PostMapping("/structured")
    public ProductReview structured(@Valid @RequestBody StructuredPromptRequest request) {
        return promptService.structuredPrompt(request.text());
    }

    @Operation(summary = "Prompt chaining: extract key points, then summarize them")
    @PostMapping("/chain")
    public ChainPromptResponse chain(@Valid @RequestBody ChainPromptRequest request) {
        return promptService.chainPrompt(request.text());
    }
}
