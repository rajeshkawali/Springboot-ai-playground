package com.rajeshkawali.ai.streaming;

import org.springframework.http.codec.ServerSentEvent;
import reactor.core.publisher.Flux;

public interface StreamingChatService {

    Flux<ServerSentEvent<String>> streamWithLifecycleEvents(String prompt);

    Flux<String> streamWordBuffered(String prompt);
}
