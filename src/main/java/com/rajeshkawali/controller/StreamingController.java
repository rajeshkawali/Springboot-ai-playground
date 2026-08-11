package com.rajeshkawali.controller;

import com.rajeshkawali.ai.streaming.StreamingChatService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

/**
 * Module 17 - Streaming REST API.
 */
@Tag(name = "Streaming", description = "Module 17 - typed SSE lifecycle events and reactive word-buffered streaming")
@RestController
@RequestMapping("/api/v1/streaming")
public class StreamingController {

    private final StreamingChatService streamingChatService;

    public StreamingController(StreamingChatService streamingChatService) {
        this.streamingChatService = streamingChatService;
    }

    @Operation(summary = "Stream a completion as named SSE events: start, token (repeated), done, or error")
    @GetMapping(value = "/sse", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> sse(@RequestParam String prompt) {
        return streamingChatService.streamWithLifecycleEvents(prompt);
    }

    @Operation(summary = "Stream a completion as whole words, buffering raw model chunks with reactive operators")
    @GetMapping(value = "/words", produces = MediaType.TEXT_PLAIN_VALUE)
    public Flux<String> words(@RequestParam String prompt) {
        return streamingChatService.streamWordBuffered(prompt);
    }
}
