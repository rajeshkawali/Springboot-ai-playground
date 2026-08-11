package com.rajeshkawali.controller;

import com.rajeshkawali.ai.agents.AgentService;
import com.rajeshkawali.dto.agents.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Module 12 - AI Agents REST API.
 */
@Tag(name = "Agents", description = "Module 12 - single-agent patterns: simple/tool, plan-and-execute, reflective/self-correcting, research")
@RestController
@RequestMapping("/api/v1/agents")
public class AgentController {

    private final AgentService agentService;

    public AgentController(AgentService agentService) {
        this.agentService = agentService;
    }

    @Operation(summary = "Simple Agent / Tool Agent: one tool-enabled call toward a goal")
    @PostMapping("/simple")
    public SimpleAgentResponse simple(@Valid @RequestBody SimpleAgentRequest request) {
        return new SimpleAgentResponse(request.goal(), agentService.runSimpleAgent(request.goal()));
    }

    @Operation(summary = "Planner Agent + Executor Agent: plan the goal into steps, then execute each one")
    @PostMapping("/plan-execute")
    public PlanAndExecuteResult planExecute(@Valid @RequestBody PlanExecuteRequest request) {
        return agentService.runPlanAndExecuteAgent(request.goal());
    }

    @Operation(summary = "Reflection Agent + Self Correction: draft an answer, critique it, revise if needed")
    @PostMapping("/reflect")
    public ReflectionResult reflect(@Valid @RequestBody ReflectRequest request) {
        return agentService.runReflectiveAgent(request.question());
    }

    @Operation(summary = "Research Agent: decompose a topic, research each sub-question concurrently, synthesize")
    @PostMapping("/research")
    public ResearchResult research(@Valid @RequestBody ResearchRequest request) {
        return agentService.runResearchAgent(request.topic());
    }
}
