package com.rajeshkawali.dto.structuredoutput;

/**
 * A nested object within {@link ProjectPlan} - Spring AI derives a nested JSON schema object
 * for this automatically from the record structure.
 */
public record Address(String street, String city, String country) {
}
