package com.rajeshkawali.ai.workflows;

import com.rajeshkawali.dto.workflows.WorkflowResult;

/**
 * Module 13 - Multi-Agent Workflow: several role-specific agents (Research, Writer, Critic,
 * Reviewer) collaborating on one task, each one's output feeding the next one's input,
 * orchestrated by a Manager/Coordinator role - as opposed to Module 12's single agent acting
 * alone.
 */
public interface MultiAgentWorkflowService {

    WorkflowResult runContentPipeline(String topic);
}
