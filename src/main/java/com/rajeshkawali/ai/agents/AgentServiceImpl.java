package com.rajeshkawali.ai.agents;

import com.rajeshkawali.ai.tools.*;
import com.rajeshkawali.dto.agents.*;
import com.rajeshkawali.exception.AiServiceException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Collectors;

@Service
public class AgentServiceImpl implements AgentService {

    private static final Logger log = LoggerFactory.getLogger(AgentServiceImpl.class);

    private static final String SIMPLE_AGENT_SYSTEM =
            "You are an autonomous agent. Use the tools available to you to accomplish the goal, then report the outcome.";

    private static final String PLANNER_SYSTEM = """
            You are a planning agent. Break the given goal down into 2-5 concrete, \
            sequential steps that, together, achieve it. Be specific and actionable.""";

    private static final String EXECUTOR_SYSTEM =
            "You are an execution agent carrying out one step of a larger plan. Use tools if useful. Be concise.";

    private static final String SYNTHESIS_SYSTEM =
            "Synthesize the results of every completed step into one coherent final answer to the original goal.";

    private static final String REFLECTION_SYSTEM = """
            You are a critical reviewer. Examine the given answer for factual errors, gaps, \
            or unclear reasoning. If it is already correct and complete, respond with exactly: \
            NO ISSUES FOUND. Otherwise, list the specific issues concisely.""";

    private static final String NO_ISSUES_MARKER = "NO ISSUES FOUND";

    private static final String REVISION_SYSTEM =
            "Revise the answer below to address the reviewer's critique. Return only the improved answer.";

    private static final String RESEARCH_DECOMPOSE_SYSTEM = """
            You are a research planning agent. Break the given topic down into exactly 3 \
            focused sub-questions that, together, cover it well.""";

    private static final String RESEARCH_SYNTHESIS_SYSTEM =
            "Synthesize these research findings into one coherent summary of the overall topic.";

    private final ChatClient chatClient;
    private final Object[] tools;

    public AgentServiceImpl(
            ChatClient.Builder chatClientBuilder,
            CalculatorTool calculatorTool,
            WeatherTool weatherTool,
            DatabaseTool databaseTool,
            RestApiTool restApiTool,
            FilesystemTool filesystemTool,
            CurrentTimeTool currentTimeTool,
            TextUtilsTool textUtilsTool,
            EmbeddingSimilarityTool embeddingSimilarityTool) {
        this.chatClient = chatClientBuilder.build();
        this.tools = new Object[]{
                calculatorTool, weatherTool, databaseTool, restApiTool,
                filesystemTool, currentTimeTool, textUtilsTool, embeddingSimilarityTool
        };
    }

    @Override
    public String runSimpleAgent(String goal) {
        try {
            return chatClient.prompt()
                    .system(SIMPLE_AGENT_SYSTEM)
                    .user(goal)
                    .tools(tools)
                    .call()
                    .content();
        } catch (Exception ex) {
            throw new AiServiceException("Simple agent run failed", ex);
        }
    }

    @Override
    public PlanAndExecuteResult runPlanAndExecuteAgent(String goal) {
        try {
            log.debug("Planning for goal: {}", goal);
            Plan plan = chatClient.prompt()
                    .system(PLANNER_SYSTEM)
                    .user(goal)
                    .call()
                    .entity(Plan.class);

            List<AgentStep> steps = new ArrayList<>();
            for (int i = 0; i < plan.steps().size(); i++) {
                String stepDescription = plan.steps().get(i);
                log.debug("Executing step {}: {}", i + 1, stepDescription);
                String stepResult = chatClient.prompt()
                        .system(EXECUTOR_SYSTEM)
                        .user("Goal: " + goal + "\nStep to carry out: " + stepDescription)
                        .tools(tools)
                        .call()
                        .content();
                steps.add(new AgentStep(i + 1, stepDescription, stepResult));
            }

            String stepsSummary = steps.stream()
                    .map(s -> s.index() + ". " + s.description() + " -> " + s.result())
                    .collect(Collectors.joining("\n"));
            String finalAnswer = chatClient.prompt()
                    .system(SYNTHESIS_SYSTEM)
                    .user("Goal: " + goal + "\n\nCompleted steps:\n" + stepsSummary)
                    .call()
                    .content();

            return new PlanAndExecuteResult(goal, plan.steps(), steps, finalAnswer);
        } catch (Exception ex) {
            throw new AiServiceException("Plan-and-execute agent run failed", ex);
        }
    }

    @Override
    public ReflectionResult runReflectiveAgent(String question) {
        try {
            String draft = chatClient.prompt().user(question).call().content();

            String critique = chatClient.prompt()
                    .system(REFLECTION_SYSTEM)
                    .user("Question: " + question + "\n\nAnswer to review:\n" + draft)
                    .call()
                    .content();

            boolean hasIssues = !critique.strip().equalsIgnoreCase(NO_ISSUES_MARKER);
            String finalAnswer = draft;
            if (hasIssues) {
                finalAnswer = chatClient.prompt()
                        .system(REVISION_SYSTEM)
                        .user("Question: " + question + "\n\nOriginal answer:\n" + draft + "\n\nCritique:\n" + critique)
                        .call()
                        .content();
            }

            return new ReflectionResult(question, draft, critique, finalAnswer, hasIssues);
        } catch (Exception ex) {
            throw new AiServiceException("Reflective agent run failed", ex);
        }
    }

    @Override
    public ResearchResult runResearchAgent(String topic) {
        try {
            SubQuestions subQuestions = chatClient.prompt()
                    .system(RESEARCH_DECOMPOSE_SYSTEM)
                    .user(topic)
                    .call()
                    .entity(SubQuestions.class);

            List<ResearchFinding> findings = answerConcurrently(subQuestions.questions());

            String findingsSummary = findings.stream()
                    .map(f -> "- " + f.subQuestion() + "\n  " + f.answer())
                    .collect(Collectors.joining("\n"));
            String summary = chatClient.prompt()
                    .system(RESEARCH_SYNTHESIS_SYSTEM)
                    .user("Topic: " + topic + "\n\nFindings:\n" + findingsSummary)
                    .call()
                    .content();

            return new ResearchResult(topic, findings, summary);
        } catch (Exception ex) {
            throw new AiServiceException("Research agent run failed", ex);
        }
    }

    /**
     * Answers every sub-question concurrently on virtual threads. Java 25's structured
     * concurrency ({@code StructuredTaskScope}) would be the more idiomatic fit for exactly
     * this fan-out/fan-in shape, but it's still a preview API in this JDK build - confirmed
     * directly with {@code javac}, which refuses to compile against it without
     * {@code --enable-preview}. Turning that on is a project-wide commitment (every compiled
     * class becomes preview-flagged, and the packaged jar can then only run with
     * {@code --enable-preview} set on the JVM too) that isn't worth making for one method in
     * one agent. A plain {@link ExecutorService} backed by virtual threads gets the same
     * "many concurrent LLM calls, cheap threads" benefit from a stable Java 21+ API instead.
     */
    private List<ResearchFinding> answerConcurrently(List<String> subQuestions) {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<ResearchFinding>> futures = subQuestions.stream()
                    .map(question -> executor.submit(() -> new ResearchFinding(
                            question,
                            chatClient.prompt().user(question).call().content())))
                    .toList();
            List<ResearchFinding> findings = new ArrayList<>();
            for (Future<ResearchFinding> future : futures) {
                findings.add(future.get());
            }
            return findings;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new AiServiceException("Research agent interrupted", ex);
        } catch (ExecutionException ex) {
            throw new AiServiceException("Research sub-question failed", ex.getCause());
        }
    }
}
