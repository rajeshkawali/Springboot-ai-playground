package com.rajeshkawali.ai.document;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rajeshkawali.dto.document.ProcessedDocument;
import com.rajeshkawali.exception.DocumentProcessingException;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.jsoup.Jsoup;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.markdown.MarkdownDocumentReader;
import org.springframework.ai.reader.markdown.config.MarkdownDocumentReaderConfig;
import org.springframework.ai.reader.pdf.PagePdfDocumentReader;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class DocumentProcessingServiceImpl implements DocumentProcessingService {

    private static final int MAX_TEXT_LENGTH = 5000;
    private static final int SAMPLE_ROW_LIMIT = 5;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public ProcessedDocument process(MultipartFile file) {
        String filename = file.getOriginalFilename();
        String lower = filename == null ? "" : filename.toLowerCase(Locale.ROOT);
        try {
            if (lower.endsWith(".pdf")) {
                return processPdf(file, filename);
            }
            if (lower.endsWith(".docx")) {
                return processWord(file, filename);
            }
            if (lower.endsWith(".md") || lower.endsWith(".markdown")) {
                return processMarkdown(file, filename);
            }
            if (lower.endsWith(".csv")) {
                return processCsv(file, filename);
            }
            if (lower.endsWith(".xlsx")) {
                return processExcel(file, filename);
            }
            if (lower.endsWith(".html") || lower.endsWith(".htm")) {
                return processHtml(file, filename);
            }
            if (lower.endsWith(".json")) {
                return processJson(file, filename);
            }
            throw new IllegalArgumentException(
                    "Unsupported file type for " + filename
                    + " (expected one of: pdf, docx, md, csv, xlsx, html, json)");
        } catch (IllegalArgumentException | DocumentProcessingException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new DocumentProcessingException("Failed to process " + filename, ex);
        }
    }

    private ProcessedDocument processPdf(MultipartFile file, String filename) throws IOException {
        List<Document> pages = new PagePdfDocumentReader(file.getResource()).get();
        String text = pages.stream().map(Document::getText).collect(Collectors.joining("\n\n"));
        Map<String, Object> structure = Map.of("pageCount", pages.size());
        return new ProcessedDocument(filename, "PDF", structure, truncate(text));
    }

    private ProcessedDocument processWord(MultipartFile file, String filename) throws IOException {
        try (InputStream in = file.getInputStream(); XWPFDocument doc = new XWPFDocument(in)) {
            List<XWPFParagraph> paragraphs = doc.getParagraphs();
            int tableCount = doc.getTables().size();
            String text = paragraphs.stream().map(XWPFParagraph::getText).collect(Collectors.joining("\n"));
            Map<String, Object> structure = Map.of("paragraphCount", paragraphs.size(), "tableCount", tableCount);
            return new ProcessedDocument(filename, "WORD", structure, truncate(text));
        }
    }

    private ProcessedDocument processMarkdown(MultipartFile file, String filename) throws IOException {
        List<Document> sections =
                new MarkdownDocumentReader(file.getResource(), MarkdownDocumentReaderConfig.defaultConfig()).get();
        String text = sections.stream().map(Document::getText).collect(Collectors.joining("\n\n"));
        Map<String, Object> structure = Map.of("sectionCount", sections.size());
        return new ProcessedDocument(filename, "MARKDOWN", structure, truncate(text));
    }

    private ProcessedDocument processCsv(MultipartFile file, String filename) throws IOException {
        try (InputStream in = file.getInputStream();
             InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8);
             CSVParser parser = CSVFormat.DEFAULT.builder()
                     .setHeader()
                     .setSkipHeaderRecord(true)
                     .get()
                     .parse(reader)) {

            List<String> headers = parser.getHeaderNames();
            List<CSVRecord> records = parser.getRecords();
            List<Map<String, String>> sample = records.stream()
                    .limit(SAMPLE_ROW_LIMIT)
                    .map(record -> {
                        Map<String, String> row = new LinkedHashMap<>();
                        headers.forEach(h -> row.put(h, record.get(h)));
                        return row;
                    })
                    .toList();

            Map<String, Object> structure = Map.of(
                    "headers", headers, "rowCount", records.size(), "sampleRows", sample);
            String text = "CSV with " + records.size() + " rows, columns: " + String.join(", ", headers);
            return new ProcessedDocument(filename, "CSV", structure, text);
        }
    }

    private ProcessedDocument processExcel(MultipartFile file, String filename) throws IOException {
        try (InputStream in = file.getInputStream(); Workbook workbook = new XSSFWorkbook(in)) {
            List<Map<String, Object>> sheets = new ArrayList<>();
            for (int i = 0; i < workbook.getNumberOfSheets(); i++) {
                Sheet sheet = workbook.getSheetAt(i);
                sheets.add(Map.of("name", sheet.getSheetName(), "rowCount", sheet.getPhysicalNumberOfRows()));
            }
            Map<String, Object> structure = Map.of("sheetCount", workbook.getNumberOfSheets(), "sheets", sheets);
            String text = "Workbook with " + workbook.getNumberOfSheets() + " sheet(s): "
                    + sheets.stream().map(s -> String.valueOf(s.get("name"))).collect(Collectors.joining(", "));
            return new ProcessedDocument(filename, "EXCEL", structure, text);
        }
    }

    private ProcessedDocument processHtml(MultipartFile file, String filename) throws IOException {
        try (InputStream in = file.getInputStream()) {
            org.jsoup.nodes.Document doc = Jsoup.parse(in, null, "");
            List<String> headings = doc.select("h1,h2,h3").eachText();
            int linkCount = doc.select("a[href]").size();
            String text = doc.body() != null ? doc.body().text() : doc.text();

            Map<String, Object> structure = Map.of(
                    "title", doc.title(), "headingCount", headings.size(), "headings", headings,
                    "linkCount", linkCount);
            return new ProcessedDocument(filename, "HTML", structure, truncate(text));
        }
    }

    private ProcessedDocument processJson(MultipartFile file, String filename) throws IOException {
        try (InputStream in = file.getInputStream()) {
            JsonNode root = objectMapper.readTree(in);
            List<String> flattened = new ArrayList<>();
            flatten("$", root, flattened);

            Map<String, Object> structure = Map.of(
                    "nodeType", root.getNodeType().toString(), "fieldCount", flattened.size());
            return new ProcessedDocument(filename, "JSON", structure, truncate(String.join("\n", flattened)));
        }
    }

    /**
     * Turns a nested JSON tree into flat {@code "$.path: value"} lines - a common pattern for
     * making structured JSON embeddable/retrievable the same way as any other text document.
     */
    private void flatten(String path, JsonNode node, List<String> out) {
        if (node.isObject()) {
            node.properties().forEach(entry -> flatten(path + "." + entry.getKey(), entry.getValue(), out));
        } else if (node.isArray()) {
            for (int i = 0; i < node.size(); i++) {
                flatten(path + "[" + i + "]", node.get(i), out);
            }
        } else {
            out.add(path + ": " + node.asText());
        }
    }

    private static String truncate(String text) {
        return text.length() <= MAX_TEXT_LENGTH ? text : text.substring(0, MAX_TEXT_LENGTH) + "... [truncated]";
    }
}
