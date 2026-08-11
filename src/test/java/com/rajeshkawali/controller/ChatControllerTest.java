package com.rajeshkawali.controller;

import com.rajeshkawali.ai.chat.ChatService;
import com.rajeshkawali.dto.chat.ChatMessageDto;
import com.rajeshkawali.dto.chat.ChatResponse;
import com.rajeshkawali.dto.chat.ConversationHistoryResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import reactor.core.publisher.Flux;

import java.time.Instant;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ChatController.class)
class ChatControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ChatService chatService;

    @Test
    void chat_returnsOkWithModelPayload() throws Exception {
        when(chatService.chat("hello"))
                .thenReturn(new ChatResponse(null, "anthropic", "claude-sonnet-4-5", "hi there", Instant.now()));

        mockMvc.perform(post("/api/v1/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"hello\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("hi there"))
                .andExpect(jsonPath("$.provider").value("anthropic"));
    }

    @Test
    void chat_blankMessage_returnsBadRequest() throws Exception {
        mockMvc.perform(post("/api/v1/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void converse_returnsConversationIdFromService() throws Exception {
        when(chatService.converse("conv-1", "hi"))
                .thenReturn(new ChatResponse("conv-1", "anthropic", "claude-sonnet-4-5", "hello", Instant.now()));

        mockMvc.perform(post("/api/v1/chat/conversation")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"hi\",\"conversationId\":\"conv-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversationId").value("conv-1"));
    }

    @Test
    void getMemory_returnsStoredHistory() throws Exception {
        when(chatService.history("conv-1"))
                .thenReturn(new ConversationHistoryResponse("conv-1", List.of(new ChatMessageDto("user", "hi"))));

        mockMvc.perform(get("/api/v1/chat/memory/conv-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messages[0].role").value("user"))
                .andExpect(jsonPath("$.messages[0].content").value("hi"));
    }

    @Test
    void clearMemory_returnsNoContentAndDelegatesToService() throws Exception {
        mockMvc.perform(delete("/api/v1/chat/memory/conv-1"))
                .andExpect(status().isNoContent());

        verify(chatService).clearHistory("conv-1");
    }

    @Test
    void stream_emitsServerSentEventsFromService() throws Exception {
        when(chatService.streamConverse(null, "hi")).thenReturn(Flux.just("Hel", "lo"));

        MvcResult result = mockMvc.perform(get("/api/v1/chat/stream").param("message", "hi"))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM))
                .andExpect(content().string(containsString("Hel")))
                .andExpect(content().string(containsString("lo")));
    }
}
