package com.rajeshkawali.controller;

import com.rajeshkawali.ai.memory.MemoryService;
import com.rajeshkawali.ai.memory.MemoryStrategy;
import com.rajeshkawali.dto.chat.ConversationHistoryResponse;
import com.rajeshkawali.dto.memory.MemoryChatRequest;
import com.rajeshkawali.dto.memory.MemoryChatResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Module 3 - Chat Memory REST API. {@code strategy} is one of:
 * {@code in-memory}, {@code window}, {@code redis}, {@code jdbc}, {@code summary}.
 */
@Tag(name = "Memory", description = "Module 3 - Chat Memory: in-memory, window, Redis, JDBC-persistent, and summary strategies")
@RestController
@RequestMapping("/api/v1/memory")
public class MemoryController {

    private final MemoryService memoryService;

    public MemoryController(MemoryService memoryService) {
        this.memoryService = memoryService;
    }

    @Operation(summary = "Send a conversation turn using the given memory strategy")
    @PostMapping("/{strategy}")
    public MemoryChatResponse converse(@PathVariable String strategy, @Valid @RequestBody MemoryChatRequest request) {
        return memoryService.converse(MemoryStrategy.fromValue(strategy), request.conversationId(), request.message());
    }

    @Operation(summary = "Inspect what a memory strategy has stored for a conversation")
    @GetMapping("/{strategy}/{conversationId}")
    public ConversationHistoryResponse history(@PathVariable String strategy, @PathVariable String conversationId) {
        return memoryService.history(MemoryStrategy.fromValue(strategy), conversationId);
    }

    @Operation(summary = "Clear a conversation under the given memory strategy")
    @DeleteMapping("/{strategy}/{conversationId}")
    public ResponseEntity<Void> clear(@PathVariable String strategy, @PathVariable String conversationId) {
        memoryService.clear(MemoryStrategy.fromValue(strategy), conversationId);
        return ResponseEntity.noContent().build();
    }
}
