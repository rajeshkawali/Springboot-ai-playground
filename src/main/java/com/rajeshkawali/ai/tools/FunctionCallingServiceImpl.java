package com.rajeshkawali.ai.tools;

import com.rajeshkawali.dto.functioncalling.FunctionCallResult;
import com.rajeshkawali.dto.functioncalling.ToolInvocation;
import com.rajeshkawali.dto.functioncalling.ToolSchemaInfo;
import com.rajeshkawali.exception.AiServiceException;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

@Service
public class FunctionCallingServiceImpl implements FunctionCallingService {

    private final ChatClient chatClient;
    private final Object[] tools;

    public FunctionCallingServiceImpl(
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
    public List<ToolSchemaInfo> describeSchemas() {
        return Arrays.stream(ToolCallbacks.from(tools))
                .map(cb -> new ToolSchemaInfo(
                        cb.getToolDefinition().name(),
                        cb.getToolDefinition().description(),
                        cb.getToolDefinition().inputSchema()))
                .toList();
    }

    @Override
    public FunctionCallResult chat(String message) {
        List<ToolInvocation> invocations = new CopyOnWriteArrayList<>();
        List<ToolCallback> recordingCallbacks = Arrays.stream(ToolCallbacks.from(tools))
                .map(cb -> (ToolCallback) new RecordingToolCallback(cb, invocations))
                .toList();
        try {
            String content = chatClient.prompt()
                    .user(message)
                    .toolCallbacks(recordingCallbacks)
                    .call()
                    .content();
            return new FunctionCallResult(content, invocations);
        } catch (Exception ex) {
            throw new AiServiceException("Function-calling chat failed", ex);
        }
    }
}
