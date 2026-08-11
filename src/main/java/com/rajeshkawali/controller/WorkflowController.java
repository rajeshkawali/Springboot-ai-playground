package com.rajeshkawali.controller;

import com.rajeshkawali.ai.workflows.MultiAgentWorkflowService;
import com.rajeshkawali.dto.workflows.WorkflowRequest;
import com.rajeshkawali.dto.workflows.WorkflowResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Module 13 - Multi-Agent Workflow REST API.
 */
@Tag(name = "Multi-Agent Workflow", description = "Module 13 - Research/Writer/Critic/Reviewer agents collaborating on one task")
@RestController
@RequestMapping("/api/v1/agents/workflow")
public class WorkflowController {

    private final MultiAgentWorkflowService workflowService;

    public WorkflowController(MultiAgentWorkflowService workflowService) {
        this.workflowService = workflowService;
    }

    @Operation(summary = "Run the Research -> Write -> Critique -> Review (-> Revise) content pipeline")
    @PostMapping
    public WorkflowResult run(@Valid @RequestBody WorkflowRequest request) {
        return workflowService.runContentPipeline(request.topic());
    }
}
