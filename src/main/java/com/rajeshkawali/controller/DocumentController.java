package com.rajeshkawali.controller;

import com.rajeshkawali.ai.document.DocumentProcessingService;
import com.rajeshkawali.dto.document.ProcessedDocument;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Module 7 - Document Processing REST API.
 */
@Tag(name = "Document Processing", description = "Module 7 - format-specific structural extraction: PDF, Word, Markdown, CSV, Excel, HTML, JSON")
@RestController
@RequestMapping("/api/v1/document")
public class DocumentController {

    private final DocumentProcessingService documentProcessingService;

    public DocumentController(DocumentProcessingService documentProcessingService) {
        this.documentProcessingService = documentProcessingService;
    }

    @Operation(summary = "Parse an uploaded document and return its structure alongside its text")
    @PostMapping(value = "/process", consumes = "multipart/form-data")
    public ProcessedDocument process(@RequestParam("file") MultipartFile file) {
        return documentProcessingService.process(file);
    }
}
