package com.rajeshkawali.ai.rag;

import com.rajeshkawali.dto.rag.Citation;
import com.rajeshkawali.dto.rag.IngestResult;
import com.rajeshkawali.dto.rag.RagAnswer;
import com.rajeshkawali.exception.AiServiceException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.vectorstore.QuestionAnswerAdvisor;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.TextReader;
import org.springframework.ai.reader.markdown.MarkdownDocumentReader;
import org.springframework.ai.reader.markdown.config.MarkdownDocumentReaderConfig;
import org.springframework.ai.reader.tika.TikaDocumentReader;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class RagServiceImpl implements RagService {

    private static final Logger log = LoggerFactory.getLogger(RagServiceImpl.class);

    private static final int CHUNK_SIZE = 800;
    private static final int CHUNK_OVERLAP = 150;
    private static final int DEFAULT_TOP_K = 4;
    private static final int SNIPPET_LENGTH = 200;

    private static final String RAG_SYSTEM_PROMPT = """
            You are a precise assistant that answers strictly from the provided context. \
            If the context doesn't contain the answer, say so plainly instead of guessing.""";

    private final VectorStore vectorStore;
    private final ChatClient chatClient;

    public RagServiceImpl(VectorStore vectorStore, ChatClient.Builder chatClientBuilder) {
        this.vectorStore = vectorStore;
        this.chatClient = chatClientBuilder.build();
    }

    @Override
    public IngestResult ingest(MultipartFile file, String source) {
        String filename = file.getOriginalFilename();
        String effectiveSource = (source == null || source.isBlank()) ? filename : source;
        try {
            List<Document> extracted = readSource(file.getResource(), filename);
            String rawText = extracted.stream().map(Document::getText).collect(Collectors.joining("\n\n"));
            String cleaned = TextCleaner.clean(rawText);
            List<String> chunks = RecursiveCharacterChunker.split(cleaned, CHUNK_SIZE, CHUNK_OVERLAP);
            log.debug("Ingesting {}: {} chars extracted -> {} chunks", effectiveSource, cleaned.length(), chunks.size());

            List<Document> chunkDocuments = new ArrayList<>();
            for (int i = 0; i < chunks.size(); i++) {
                chunkDocuments.add(Document.builder()
                        .text(chunks.get(i))
                        .metadata(Map.of(
                                "source", effectiveSource,
                                "chunkIndex", i,
                                "uploadedAt", Instant.now().toString()))
                        .build());
            }
            vectorStore.add(chunkDocuments);
            return new IngestResult(effectiveSource, chunkDocuments.size());
        } catch (Exception ex) {
            throw new AiServiceException("Document ingestion failed for " + effectiveSource, ex);
        }
    }

    @Override
    public RagAnswer query(String question, int topK) {
        try {
            QuestionAnswerAdvisor advisor = QuestionAnswerAdvisor.builder(vectorStore)
                    .searchRequest(SearchRequest.builder()
                            .topK(topK <= 0 ? DEFAULT_TOP_K : topK)
                            .build())
                    .build();

            ChatClientResponse response = chatClient.prompt()
                    .system(RAG_SYSTEM_PROMPT)
                    .user(question)
                    .advisors(advisor)
                    .call()
                    .chatClientResponse();

            String answer = response.chatResponse().getResult().getOutput().getText();
            List<Citation> citations = extractCitations(response);
            return new RagAnswer(answer, citations);
        } catch (Exception ex) {
            throw new AiServiceException("RAG query failed", ex);
        }
    }

    @SuppressWarnings("unchecked")
    private List<Citation> extractCitations(ChatClientResponse response) {
        Object raw = response.context().get(QuestionAnswerAdvisor.RETRIEVED_DOCUMENTS);
        List<Document> retrieved = raw instanceof List<?> list ? (List<Document>) list : List.of();
        return retrieved.stream()
                .map(d -> new Citation(
                        String.valueOf(d.getMetadata().getOrDefault("source", "unknown")),
                        d.getMetadata().get("chunkIndex") instanceof Integer idx ? idx : -1,
                        snippet(d.getText()),
                        d.getScore() == null ? 0.0 : d.getScore()))
                .toList();
    }

    private List<Document> readSource(Resource resource, String filename) {
        String lower = filename == null ? "" : filename.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".md") || lower.endsWith(".markdown")) {
            return new MarkdownDocumentReader(resource, MarkdownDocumentReaderConfig.defaultConfig()).get();
        }
        if (lower.endsWith(".txt")) {
            return new TextReader(resource).get();
        }
        // PDF, DOCX, HTML, and anything else Apache Tika can auto-detect
        return new TikaDocumentReader(resource).get();
    }

    private static String snippet(String text) {
        return text.length() <= SNIPPET_LENGTH ? text : text.substring(0, SNIPPET_LENGTH) + "...";
    }
}
