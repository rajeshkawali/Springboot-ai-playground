package com.rajeshkawali.ai.memory;

/**
 * The five chat-memory strategies this module demonstrates. {@link #value()} doubles as
 * the Spring bean name of the corresponding {@code ChatMemory} bean defined in
 * {@link ChatMemoryConfig}, and as the {@code {strategy}} path segment in the REST API.
 */
public enum MemoryStrategy {

    IN_MEMORY("in-memory"),
    WINDOW("window"),
    REDIS("redis"),
    JDBC("jdbc"),
    SUMMARY("summary");

    private final String value;

    MemoryStrategy(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }

    public static MemoryStrategy fromValue(String value) {
        for (MemoryStrategy strategy : values()) {
            if (strategy.value.equalsIgnoreCase(value)) {
                return strategy;
            }
        }
        throw new IllegalArgumentException(
                "Unknown memory strategy '" + value + "' (expected one of: in-memory, window, redis, jdbc, summary)");
    }
}
