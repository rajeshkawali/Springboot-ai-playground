package com.rajeshkawali.ai.streaming;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

@Service
public class StreamingChatServiceImpl implements StreamingChatService {

    private final ChatClient chatClient;

    public StreamingChatServiceImpl(ChatClient.Builder chatClientBuilder) {
        this.chatClient = chatClientBuilder.build();
    }

    @Override
    public Flux<ServerSentEvent<String>> streamWithLifecycleEvents(String prompt) {
        Flux<ServerSentEvent<String>> start = Flux.just(lifecycleEvent("start", "stream-started"));
        Flux<ServerSentEvent<String>> tokens = chatClient.prompt()
                .user(prompt)
                .stream()
                .content()
                .map(chunk -> ServerSentEvent.<String>builder(chunk).event("token").build());
        Flux<ServerSentEvent<String>> done = Flux.just(lifecycleEvent("done", "stream-complete"));

        return start.concatWith(tokens).concatWith(done)
                .onErrorResume(ex -> Flux.just(lifecycleEvent(
                        "error", ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage())));
    }

    @Override
    public Flux<String> streamWordBuffered(String prompt) {
        Flux<String> rawTokens = chatClient.prompt().user(prompt).stream().content();
        AtomicReference<StringBuilder> pending = new AtomicReference<>(new StringBuilder());

        Flux<String> words = rawTokens.concatMap(chunk -> Flux.fromIterable(drainWholeWords(pending, chunk)));
        Flux<String> trailingWord = Flux.defer(() -> {
            String remainder = pending.get().toString();
            return remainder.isBlank() ? Flux.empty() : Flux.just(remainder);
        });
        return words.concatWith(trailingWord);
    }

    private static List<String> drainWholeWords(AtomicReference<StringBuilder> pending, String chunk) {
        pending.get().append(chunk);
        String buffered = pending.get().toString();
        List<String> words = new java.util.ArrayList<>();
        int wordStart = 0;
        for (int i = 0; i < buffered.length(); i++) {
            if (Character.isWhitespace(buffered.charAt(i))) {
                words.add(buffered.substring(wordStart, i + 1));
                wordStart = i + 1;
            }
        }
        pending.set(new StringBuilder(buffered.substring(wordStart)));
        return words;
    }

    private static ServerSentEvent<String> lifecycleEvent(String event, String data) {
        return ServerSentEvent.<String>builder(data).event(event).build();
    }
}
