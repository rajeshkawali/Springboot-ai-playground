package com.rajeshkawali.ai.agents;

import com.rajeshkawali.dto.agents.PlanAndExecuteResult;
import com.rajeshkawali.dto.agents.ReflectionResult;
import com.rajeshkawali.dto.agents.ResearchResult;

/**
 * Module 12 - AI Agents: single-agent patterns, as opposed to Module 13's multiple agents
 * coordinating with each other. Four implementations cover the spec's seven concepts:
 * <ul>
 *     <li>{@link #runSimpleAgent} - Simple Agent + Tool Agent (one tool-enabled call)</li>
 *     <li>{@link #runPlanAndExecuteAgent} - Planner Agent + Executor Agent</li>
 *     <li>{@link #runReflectiveAgent} - Reflection Agent + Self Correction</li>
 *     <li>{@link #runResearchAgent} - Research Agent</li>
 * </ul>
 */
public interface AgentService {

    String runSimpleAgent(String goal);

    PlanAndExecuteResult runPlanAndExecuteAgent(String goal);

    ReflectionResult runReflectiveAgent(String question);

    ResearchResult runResearchAgent(String topic);
}
