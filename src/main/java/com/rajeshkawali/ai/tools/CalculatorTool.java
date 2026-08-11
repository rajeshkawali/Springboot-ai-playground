package com.rajeshkawali.ai.tools;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

@Component
public class CalculatorTool {

    @Tool(description = "Add two numbers")
    public double add(@ToolParam(description = "first addend") double a, @ToolParam(description = "second addend") double b) {
        return a + b;
    }

    @Tool(description = "Subtract the second number from the first")
    public double subtract(@ToolParam(description = "minuend") double a, @ToolParam(description = "subtrahend") double b) {
        return a - b;
    }

    @Tool(description = "Multiply two numbers")
    public double multiply(@ToolParam(description = "first factor") double a, @ToolParam(description = "second factor") double b) {
        return a * b;
    }

    @Tool(description = "Divide the first number by the second")
    public double divide(@ToolParam(description = "dividend") double a, @ToolParam(description = "divisor") double b) {
        if (b == 0) {
            throw new IllegalArgumentException("Cannot divide by zero");
        }
        return a / b;
    }
}
