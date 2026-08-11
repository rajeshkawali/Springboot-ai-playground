package com.rajeshkawali.dto.workflows;

/**
 * One step of inter-agent communication - the actual mechanism by which "agents talk to each
 * other" is visible: each step's {@code content} is literally the next step's input.
 */
public record AgentMessage(String fromAgent, String toAgent, String content) {
}
