package com.rajeshkawali.dto.functioncalling;

/**
 * One recorded call the model chose to make during a single chat turn - proof of "automatic
 * tool selection" rather than a claim about it.
 */
public record ToolInvocation(String toolName, String arguments, String result) {
}
