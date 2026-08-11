package com.rajeshkawali.controller;

import com.rajeshkawali.ai.chat.ChatService;
import com.rajeshkawali.dto.chat.ChatRequest;
import com.rajeshkawali.dto.chat.ChatResponse;
import com.rajeshkawali.dto.chat.ConversationHistoryResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;

/**
 * Module 1 - Basic Chat REST API.
 */
@Tag(name = "Chat", description = "Module 1 - Basic Chat: single-turn, multi-turn, and streaming completions")
@RestController
@RequestMapping("/api/v1/chat")
public class ChatController {

    private final ChatService chatService;

    public ChatController(ChatService chatService) {
        this.chatService = chatService;
    }

    @Operation(summary = "Stateless single-turn chat completion")
    @PostMapping
    public ChatResponse chat(@Valid @RequestBody ChatRequest request) {
        return chatService.chat(request.message());
    }

    @Operation(summary = "Multi-turn conversation turn, replaying prior history for conversationId")
    @PostMapping("/conversation")
    public ChatResponse converse(@Valid @RequestBody ChatRequest request) {
        return chatService.converse(request.conversationId(), request.message());
    }

    @Operation(summary = "Streamed multi-turn conversation turn via Server-Sent Events")
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> stream(
            @RequestParam String message,
            @RequestParam(required = false) String conversationId) {
        return chatService.streamConverse(conversationId, message);
    }

    @Operation(summary = "Fetch the stored message history for a conversation")
    @GetMapping("/memory/{conversationId}")
    public ConversationHistoryResponse getMemory(@PathVariable String conversationId) {
        return chatService.history(conversationId);
    }

    @Operation(summary = "Clear the stored message history for a conversation")
    @DeleteMapping("/memory/{conversationId}")
    public ResponseEntity<Void> clearMemory(@PathVariable String conversationId) {
        chatService.clearHistory(conversationId);
        return ResponseEntity.noContent().build();
    }
}
