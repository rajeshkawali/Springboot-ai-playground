package com.rajeshkawali.ai.rag;

/**
 * Pipeline stage 3 (Clean Text): normalizes whitespace noise that extraction tends to leave
 * behind - CRLF line endings, runs of blank lines, runs of spaces/tabs - before chunking.
 * Deliberately conservative: it doesn't touch punctuation or casing, since over-cleaning can
 * remove signal a chunk retriever or the LLM might actually need.
 */
final class TextCleaner {

    private TextCleaner() {
    }

    static String clean(String text) {
        if (text == null || text.isBlank()) {
            return "";
        }
        String normalizedNewlines = text.replace("\r\n", "\n").replace('\r', '\n');
        String collapsedBlankLines = normalizedNewlines.replaceAll("\n{3,}", "\n\n");
        String collapsedSpaces = collapsedBlankLines.replaceAll("[ \t]{2,}", " ");
        return collapsedSpaces.strip();
    }
}
