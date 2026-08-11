package com.rajeshkawali.ai.tools;

import com.rajeshkawali.dto.tools.ToolInfo;
import com.rajeshkawali.exception.AiServiceException;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Service;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

@Service
public class ToolsServiceImpl implements ToolsService {

    private final ChatClient chatClient;
    private final Object[] tools;

    public ToolsServiceImpl(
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
    public String chat(String message) {
        try {
            return chatClient.prompt()
                    .user(message)
                    .tools(tools)
                    .call()
                    .content();
        } catch (Exception ex) {
            throw new AiServiceException("Tool-enabled chat failed", ex);
        }
    }

    @Override
    public List<ToolInfo> listTools() {
        List<ToolInfo> result = new ArrayList<>();
        for (Object tool : tools) {
            for (Method method : tool.getClass().getDeclaredMethods()) {
                Tool annotation = method.getAnnotation(Tool.class);
                if (annotation != null) {
                    String name = annotation.name().isBlank() ? method.getName() : annotation.name();
                    result.add(new ToolInfo(name, annotation.description()));
                }
            }
        }
        return result;
    }
}
