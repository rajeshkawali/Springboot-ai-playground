package com.rajeshkawali.ai.springai;

public interface SpringAiFeaturesService {

    /**
     * Sends {@code userMessage} to the model with {@link CurrentTimeTool} registered -
     * proves the tool-calling round trip (schema derivation, model-initiated invocation,
     * result injection, final answer) end to end.
     */
    String toolCallingDemo(String userMessage);
}
