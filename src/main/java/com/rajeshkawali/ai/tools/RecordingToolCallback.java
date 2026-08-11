package com.rajeshkawali.ai.tools;

import com.rajeshkawali.dto.functioncalling.ToolInvocation;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

import java.util.List;

/**
 * Wraps a real {@link ToolCallback}, recording every invocation (name, raw JSON arguments,
 * raw JSON result) into a caller-supplied list before delegating - the mechanism Module 11
 * uses to make "the model automatically chose to call this tool" an observable fact instead
 * of an assumption.
 */
final class RecordingToolCallback implements ToolCallback {

    private final ToolCallback delegate;
    private final List<ToolInvocation> invocations;

    RecordingToolCallback(ToolCallback delegate, List<ToolInvocation> invocations) {
        this.delegate = delegate;
        this.invocations = invocations;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return delegate.getToolDefinition();
    }

    @Override
    public String call(String toolInput) {
        String result = delegate.call(toolInput);
        invocations.add(new ToolInvocation(delegate.getToolDefinition().name(), toolInput, result));
        return result;
    }

    @Override
    public String call(String toolInput, ToolContext toolContext) {
        String result = delegate.call(toolInput, toolContext);
        invocations.add(new ToolInvocation(delegate.getToolDefinition().name(), toolInput, result));
        return result;
    }
}
