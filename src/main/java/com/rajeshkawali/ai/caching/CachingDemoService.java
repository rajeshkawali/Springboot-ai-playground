package com.rajeshkawali.ai.caching;

import org.springframework.ai.chat.model.ChatResponse;

public interface CachingDemoService {

    float[] embed(String text);

    String chat(String prompt);

    ChatResponse promptCacheChat(String question);
}
