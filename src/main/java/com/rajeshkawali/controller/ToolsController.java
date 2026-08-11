package com.rajeshkawali.controller;

import com.rajeshkawali.ai.tools.ToolsService;
import com.rajeshkawali.dto.tools.ToolChatRequest;
import com.rajeshkawali.dto.tools.ToolChatResponse;
import com.rajeshkawali.dto.tools.ToolInfo;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Module 10 - AI Tools REST API.
 */
@Tag(name = "Tools", description = "Module 10 - a library of callable tools: calculator, weather, database, REST API, filesystem, time, text utils, embedding similarity")
@RestController
@RequestMapping("/api/v1/tools")
public class ToolsController {

    private final ToolsService toolsService;

    public ToolsController(ToolsService toolsService) {
        this.toolsService = toolsService;
    }

    @Operation(summary = "List every tool available to the model, with its description")
    @GetMapping
    public List<ToolInfo> list() {
        return toolsService.listTools();
    }

    @Operation(summary = "Chat with every tool in the library available for the model to call")
    @PostMapping("/chat")
    public ToolChatResponse chat(@Valid @RequestBody ToolChatRequest request) {
        return new ToolChatResponse(toolsService.chat(request.message()));
    }
}
