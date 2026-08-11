package com.rajeshkawali.ai.workflows;

import com.rajeshkawali.dto.workflows.AgentMessage;
import com.rajeshkawali.dto.workflows.WorkflowResult;
import com.rajeshkawali.exception.AiServiceException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * A fixed content-production pipeline (Manager delegates -&gt; Research -&gt; Write -&gt;
 * Critique -&gt; Review -&gt; optional revision) rather than a dynamically-planned one -
 * Module 12's Planner Agent already covers dynamic step planning; this module's subject is
 * multiple specialized agents communicating, which a fixed, clearly-staged pipeline
 * demonstrates more legibly than a planner deciding it anew each run.
 * <p>
 * "Manager Agent" and "Coordinator Agent" are treated as the same orchestrating role, not two
 * separate ones - most multi-agent architectures use the two terms interchangeably for
 * "whatever decides the sequence and hands off between the specialists," and building two
 * identical roles under different names would just be redundant labeling.
 */
@Service
public class MultiAgentWorkflowServiceImpl implements MultiAgentWorkflowService {

    private static final Logger log = LoggerFactory.getLogger(MultiAgentWorkflowServiceImpl.class);

    private static final String RESEARCH_SYSTEM =
            "You are a Research Agent. Gather and summarize the key facts about the given topic as a concise bulleted list.";

    private static final String WRITER_SYSTEM =
            "You are a Writer Agent. Using the research notes provided, write a clear, engaging short article (3-4 paragraphs) on the topic.";

    private static final String CRITIC_SYSTEM = """
            You are a Critic Agent. Critically review the draft article for clarity, accuracy \
            against the research notes, and engagement. List specific issues concisely, or \
            respond with exactly NO ISSUES FOUND if there are none.""";

    private static final String REVIEWER_SYSTEM = """
            You are a Reviewer Agent making the final publish decision. Given the critic's \
            feedback, respond with exactly APPROVED if it found no significant issues, or \
            NEEDS_REVISION otherwise, followed by a one-sentence reason.""";

    private static final String REVISION_SYSTEM =
            "You are a Writer Agent revising your article based on the critic's feedback. Return only the improved article.";

    private final ChatClient chatClient;

    public MultiAgentWorkflowServiceImpl(ChatClient.Builder chatClientBuilder) {
        this.chatClient = chatClientBuilder.build();
    }

    @Override
    public WorkflowResult runContentPipeline(String topic) {
        try {
            List<AgentMessage> conversation = new ArrayList<>();

            conversation.add(new AgentMessage("Manager", "Research Agent", topic));
            String research = call(RESEARCH_SYSTEM, "Topic: " + topic);
            conversation.add(new AgentMessage("Research Agent", "Writer Agent", research));

            String draft = call(WRITER_SYSTEM, "Topic: " + topic + "\n\nResearch notes:\n" + research);
            conversation.add(new AgentMessage("Writer Agent", "Critic Agent", draft));

            String critique = call(CRITIC_SYSTEM, "Research notes:\n" + research + "\n\nDraft article:\n" + draft);
            conversation.add(new AgentMessage("Critic Agent", "Reviewer Agent", critique));

            String reviewDecision = call(REVIEWER_SYSTEM, "Critic's feedback:\n" + critique);
            conversation.add(new AgentMessage("Reviewer Agent", "Manager", reviewDecision));

            String finalContent = draft;
            if (reviewDecision.toUpperCase(Locale.ROOT).contains("NEEDS_REVISION")) {
                log.debug("Reviewer requested revision: {}", reviewDecision);
                conversation.add(new AgentMessage("Manager", "Writer Agent", "Please revise based on: " + critique));
                finalContent = call(REVISION_SYSTEM, "Original article:\n" + draft + "\n\nCritique:\n" + critique);
                conversation.add(new AgentMessage("Writer Agent", "Manager", finalContent));
            } else {
                conversation.add(new AgentMessage("Manager", "Manager", "Approved without revision."));
            }

            return new WorkflowResult(topic, conversation, finalContent, reviewDecision);
        } catch (Exception ex) {
            throw new AiServiceException("Multi-agent workflow failed", ex);
        }
    }

    private String call(String system, String user) {
        return chatClient.prompt().system(system).user(user).call().content();
    }
}
