package com.rajeshkawali.ai.document;

import com.rajeshkawali.dto.document.ProcessedDocument;
import org.springframework.web.multipart.MultipartFile;

/**
 * Module 7 - Document Processing. Unlike Module 6's generic Tika-based extraction (good
 * enough for "give me some text to chunk and embed"), each format here is parsed with a
 * library that understands its actual structure - pages, paragraphs/tables, rows/columns,
 * headings, nested keys - and that structure is returned alongside the text, not discarded.
 */
public interface DocumentProcessingService {

    ProcessedDocument process(MultipartFile file);
}
