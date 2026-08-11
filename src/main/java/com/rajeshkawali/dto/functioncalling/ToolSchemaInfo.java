package com.rajeshkawali.dto.functioncalling;

/**
 * @param inputSchema the exact JSON schema Spring AI derived from the Java method signature -
 *                     this is literally what gets sent to the model so it knows how to call the tool
 */
public record ToolSchemaInfo(String name, String description, String inputSchema) {
}
