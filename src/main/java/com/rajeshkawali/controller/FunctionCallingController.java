package com.rajeshkawali.controller;

import com.rajeshkawali.ai.tools.FunctionCallingService;
import com.rajeshkawali.dto.functioncalling.FunctionCallRequest;
import com.rajeshkawali.dto.functioncalling.FunctionCallResult;
import com.rajeshkawali.dto.functioncalling.ToolSchemaInfo;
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
 * Module 11 - Function Calling REST API. Same 8 tools as Module 10, exposed here to make the
 * underlying mechanics (JSON schema, automatic selection, Java-method mapping) observable.
 */
@Tag(name = "Function Calling", description = "Module 11 - JSON schema, automatic tool selection, and Java method mapping made visible")
@RestController
@RequestMapping("/api/v1/function-calling")
public class FunctionCallingController {

    private final FunctionCallingService functionCallingService;

    public FunctionCallingController(FunctionCallingService functionCallingService) {
        this.functionCallingService = functionCallingService;
    }

    @Operation(summary = "The exact JSON schema Spring AI derived from each tool's Java method signature")
    @GetMapping("/schemas")
    public List<ToolSchemaInfo> schemas() {
        return functionCallingService.describeSchemas();
    }

    @Operation(summary = "Chat with tool access; the response lists exactly which tool(s) the model chose to call")
    @PostMapping("/chat")
    public FunctionCallResult chat(@Valid @RequestBody FunctionCallRequest request) {
        return functionCallingService.chat(request.message());
    }
}
