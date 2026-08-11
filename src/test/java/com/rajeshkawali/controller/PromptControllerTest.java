package com.rajeshkawali.controller;

import com.rajeshkawali.ai.prompt.PromptService;
import com.rajeshkawali.dto.prompt.ChainPromptResponse;
import com.rajeshkawali.dto.prompt.FewShotExample;
import com.rajeshkawali.dto.prompt.PromptResponse;
import com.rajeshkawali.dto.prompt.ProductReview;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PromptController.class)
class PromptControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PromptService promptService;

    @Test
    void roles_returnsOk() throws Exception {
        when(promptService.rolePrompt("be terse", "hi", null))
                .thenReturn(new PromptResponse("SYSTEM: be terse\n\nUSER: hi", "Hi."));

        mockMvc.perform(post("/api/v1/prompts/roles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"system\":\"be terse\",\"user\":\"hi\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("Hi."));
    }

    @Test
    void roles_blankUser_returnsBadRequest() throws Exception {
        mockMvc.perform(post("/api/v1/prompts/roles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"system\":\"be terse\",\"user\":\"\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void template_returnsRenderedPromptAndContent() throws Exception {
        when(promptService.templatePrompt(eq("Translate '{text}' into {language}."), anyMap()))
                .thenReturn(new PromptResponse("Translate 'hi' into French.", "Salut"));

        mockMvc.perform(post("/api/v1/prompts/template")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"template\":\"Translate '{text}' into {language}.\",\"variables\":{\"text\":\"hi\",\"language\":\"French\"}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.renderedPrompt").value("Translate 'hi' into French."))
                .andExpect(jsonPath("$.content").value("Salut"));
    }

    @Test
    void fewShot_returnsOk() throws Exception {
        when(promptService.fewShotPrompt(any(), anyList(), eq("It's fine I guess")))
                .thenReturn(new PromptResponse("rendered", "neutral"));

        mockMvc.perform(post("/api/v1/prompts/few-shot")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"instruction":"Classify sentiment.","examples":[{"input":"I love it","output":"positive"}],"question":"It's fine I guess"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("neutral"));
    }

    @Test
    void fewShot_emptyExamples_returnsBadRequest() throws Exception {
        mockMvc.perform(post("/api/v1/prompts/few-shot")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"examples\":[],\"question\":\"hi\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void structured_returnsProductReviewJson() throws Exception {
        when(promptService.structuredPrompt(anyString()))
                .thenReturn(new ProductReview("Widget", 4, "positive", List.of("durable"), List.of("pricey")));

        mockMvc.perform(post("/api/v1/prompts/structured")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"The widget is durable but pricey, 4/5.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.productName").value("Widget"))
                .andExpect(jsonPath("$.rating").value(4))
                .andExpect(jsonPath("$.pros[0]").value("durable"));
    }

    @Test
    void chain_returnsAllStages() throws Exception {
        when(promptService.chainPrompt("a long article"))
                .thenReturn(new ChainPromptResponse("a long article", "- point one", "summary"));

        mockMvc.perform(post("/api/v1/prompts/chain")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"a long article\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keyPoints").value("- point one"))
                .andExpect(jsonPath("$.finalSummary").value("summary"));
    }
}
