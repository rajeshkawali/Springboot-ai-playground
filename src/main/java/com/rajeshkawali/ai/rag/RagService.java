package com.rajeshkawali.ai.rag;

import com.rajeshkawali.dto.rag.IngestResult;
import com.rajeshkawali.dto.rag.RagAnswer;
import org.springframework.web.multipart.MultipartFile;

/**
 * Module 6 - Complete RAG. Ties together every module built so far: extraction and chunking
 * are new to this module, embedding and storage reuse Module 5's {@code VectorStore}, and
 * answer generation reuses the {@code ChatClient} infrastructure from Module 1.
 * <p>
 * Pipeline: upload -&gt; extract text -&gt; clean text -&gt; recursive chunk (with overlap) -&gt;
 * embed + store in pgvector -&gt; (on query) semantic search top-K -&gt; pass retrieved chunks
 * as context -&gt; generate a cited answer.
 */
public interface RagService {

    IngestResult ingest(MultipartFile file, String source);

    RagAnswer query(String question, int topK);
}
