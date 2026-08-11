package com.rajeshkawali.dto.functioncalling;

import java.util.List;

public record FunctionCallResult(String content, List<ToolInvocation> toolInvocations) {
}
