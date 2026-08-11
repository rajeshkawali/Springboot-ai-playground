package com.rajeshkawali.ai.observability;

import com.rajeshkawali.dto.observability.AiCallRecord;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.observation.ChatModelObservationContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentLinkedDeque;

/**
 * Implementing {@link ObservationHandler} and being a Spring bean is the entire integration -
 * Boot's {@code ObservationAutoConfiguration} collects every {@code ObservationHandler} bean
 * and registers it on the shared {@code ObservationRegistry} automatically. Since Spring AI's
 * {@code ChatModelObservationContext} already fires for every {@code ChatModel} call across
 * every other module (confirmed active by default in Module 8), this one handler gets
 * prompt/response/latency/token visibility into the entire application with no changes to any
 * of those modules' code.
 */
@Component
public class AiCallObservationHandler implements ObservationHandler<ChatModelObservationContext> {

    private static final Logger log = LoggerFactory.getLogger(AiCallObservationHandler.class);

    private static final String START_NANOS_KEY = "aiCallStartNanos";
    private static final int MAX_RECORDS = 200;
    private static final int PREVIEW_LENGTH = 200;

    // Rough public Claude Sonnet pricing, USD per million tokens - update if pricing changes.
    // Ollama runs locally, so its estimated cost is always 0.
    private static final double CLAUDE_INPUT_PER_MILLION = 3.0;
    private static final double CLAUDE_OUTPUT_PER_MILLION = 15.0;

    private final String activeProvider;
    private final Deque<AiCallRecord> recentCalls = new ConcurrentLinkedDeque<>();

    public AiCallObservationHandler(@Value("${spring.ai.model.chat:anthropic}") String activeProvider) {
        this.activeProvider = activeProvider;
    }

    @Override
    public boolean supportsContext(Observation.Context context) {
        return context instanceof ChatModelObservationContext;
    }

    @Override
    public void onStart(ChatModelObservationContext context) {
        context.put(START_NANOS_KEY, System.nanoTime());
    }

    @Override
    public void onStop(ChatModelObservationContext context) {
        Long startNanos = context.get(START_NANOS_KEY);
        long latencyMs = startNanos == null ? -1 : (System.nanoTime() - startNanos) / 1_000_000;

        ChatResponse response = context.getResponse();
        String model = (response != null && response.getMetadata() != null)
                ? response.getMetadata().getModel() : "unknown";
        Usage usage = (response != null && response.getMetadata() != null) ? response.getMetadata().getUsage() : null;
        Integer inputTokens = usage == null ? null : usage.getPromptTokens();
        Integer outputTokens = usage == null ? null : usage.getCompletionTokens();
        double estimatedCostUsd = estimateCostUsd(inputTokens, outputTokens);

        String promptPreview = preview(context.getRequest() == null ? "" : context.getRequest().getContents());
        String responsePreview = preview(
                (response == null || response.getResult() == null) ? "" : response.getResult().getOutput().getText());

        log.info("AI call: provider={} model={} latencyMs={} inputTokens={} outputTokens={} estimatedCostUsd={}",
                activeProvider, model, latencyMs, inputTokens, outputTokens,
                String.format(Locale.ROOT, "%.6f", estimatedCostUsd));
        log.debug("Prompt: {}", promptPreview);
        log.debug("Response: {}", responsePreview);

        AiCallRecord record = new AiCallRecord(Instant.now(), activeProvider, model, latencyMs,
                inputTokens, outputTokens, estimatedCostUsd, promptPreview, responsePreview);
        recentCalls.addFirst(record);
        while (recentCalls.size() > MAX_RECORDS) {
            recentCalls.removeLast();
        }
    }

    private double estimateCostUsd(Integer inputTokens, Integer outputTokens) {
        if (!"anthropic".equalsIgnoreCase(activeProvider) || inputTokens == null || outputTokens == null) {
            return 0.0;
        }
        return (inputTokens / 1_000_000.0) * CLAUDE_INPUT_PER_MILLION
                + (outputTokens / 1_000_000.0) * CLAUDE_OUTPUT_PER_MILLION;
    }

    private static String preview(String text) {
        if (text == null) {
            return "";
        }
        return text.length() <= PREVIEW_LENGTH ? text : text.substring(0, PREVIEW_LENGTH) + "...";
    }

    public List<AiCallRecord> recentCalls() {
        return List.copyOf(recentCalls);
    }
}
