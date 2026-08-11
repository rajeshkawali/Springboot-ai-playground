package com.rajeshkawali.controller;

import com.rajeshkawali.ai.memory.MemoryService;
import com.rajeshkawali.ai.memory.MemoryStrategy;
import com.rajeshkawali.dto.chat.ChatMessageDto;
import com.rajeshkawali.dto.chat.ConversationHistoryResponse;
import com.rajeshkawali.dto.memory.MemoryChatResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(MemoryController.class)
class MemoryControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MemoryService memoryService;

    @Test
    void converse_returnsResponseFromResolvedStrategy() throws Exception {
        when(memoryService.converse(MemoryStrategy.REDIS, "conv-1", "hi"))
                .thenReturn(new MemoryChatResponse("conv-1", "redis", "hello"));

        mockMvc.perform(post("/api/v1/memory/redis")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"hi\",\"conversationId\":\"conv-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.strategy").value("redis"))
                .andExpect(jsonPath("$.content").value("hello"));
    }

    @Test
    void converse_unknownStrategy_returnsBadRequest() throws Exception {
        mockMvc.perform(post("/api/v1/memory/not-a-strategy")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"hi\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void converse_blankMessage_returnsBadRequest() throws Exception {
        mockMvc.perform(post("/api/v1/memory/window")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void history_returnsStoredMessages() throws Exception {
        when(memoryService.history(MemoryStrategy.WINDOW, "conv-1"))
                .thenReturn(new ConversationHistoryResponse("conv-1", List.of(new ChatMessageDto("user", "hi"))));

        mockMvc.perform(get("/api/v1/memory/window/conv-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messages[0].role").value("user"));
    }

    @Test
    void clear_returnsNoContentAndDelegatesToService() throws Exception {
        mockMvc.perform(delete("/api/v1/memory/summary/conv-1"))
                .andExpect(status().isNoContent());

        verify(memoryService).clear(MemoryStrategy.SUMMARY, "conv-1");
    }
}
