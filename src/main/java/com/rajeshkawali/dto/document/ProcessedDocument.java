package com.rajeshkawali.dto.document;

import java.util.Map;

/**
 * @param format    one of PDF, WORD, MARKDOWN, CSV, EXCEL, HTML, JSON
 * @param structure format-specific structural summary (page/row/sheet counts, headers, etc.)
 * @param text      extracted text, truncated for response size
 */
public record ProcessedDocument(String filename, String format, Map<String, Object> structure, String text) {
}
