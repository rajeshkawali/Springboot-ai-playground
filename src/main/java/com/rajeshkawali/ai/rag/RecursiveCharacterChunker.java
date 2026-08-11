package com.rajeshkawali.ai.rag;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Pipeline stage 4 (Split into Chunks): recursive, overlapping character-based chunking.
 * <p>
 * Spring AI ships {@code TokenTextSplitter}, but it has no overlap parameter at all - each
 * chunk is disjoint from its neighbours, which loses context at chunk boundaries during
 * retrieval. This is a small from-scratch splitter closer to what LangChain calls
 * {@code RecursiveCharacterTextSplitter}: try splitting on paragraph breaks first, recurse
 * into single-line breaks/sentences/words only for pieces still too big, then re-merge the
 * pieces into chunks of roughly {@code chunkSize} characters, carrying the trailing
 * {@code chunkOverlap} characters of one chunk into the start of the next.
 */
final class RecursiveCharacterChunker {

    private static final List<String> SEPARATORS = List.of("\n\n", "\n", ". ", " ");

    private RecursiveCharacterChunker() {
    }

    static List<String> split(String text, int chunkSize, int chunkOverlap) {
        List<String> pieces = recursiveSplit(text, chunkSize, SEPARATORS);
        return mergeWithOverlap(pieces, chunkSize, chunkOverlap);
    }

    private static List<String> recursiveSplit(String text, int chunkSize, List<String> separators) {
        if (text.isBlank()) {
            return List.of();
        }
        if (text.length() <= chunkSize || separators.isEmpty()) {
            return List.of(text);
        }

        String separator = separators.get(0);
        List<String> remainingSeparators = separators.subList(1, separators.size());
        List<String> result = new ArrayList<>();
        for (String part : text.split(Pattern.quote(separator))) {
            if (part.isBlank()) {
                continue;
            }
            if (part.length() > chunkSize) {
                result.addAll(recursiveSplit(part, chunkSize, remainingSeparators));
            } else {
                result.add(part);
            }
        }
        return result;
    }

    private static List<String> mergeWithOverlap(List<String> pieces, int chunkSize, int chunkOverlap) {
        List<String> chunks = new ArrayList<>();
        StringBuilder current = new StringBuilder();

        for (String piece : pieces) {
            if (!current.isEmpty() && current.length() + piece.length() + 1 > chunkSize) {
                chunks.add(current.toString().strip());
                String tail = current.length() > chunkOverlap
                        ? current.substring(current.length() - chunkOverlap)
                        : current.toString();
                current = new StringBuilder(tail);
            }
            if (!current.isEmpty()) {
                current.append(' ');
            }
            current.append(piece);
        }
        if (!current.isEmpty()) {
            chunks.add(current.toString().strip());
        }
        return chunks;
    }
}
