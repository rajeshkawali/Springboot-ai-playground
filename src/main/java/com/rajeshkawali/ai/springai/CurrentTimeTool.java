package com.rajeshkawali.ai.springai;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;

/**
 * The smallest possible tool-calling demonstration: one plain Java method, annotated and
 * handed to {@code ChatClient.prompt().tools(...)}. Spring AI derives the JSON schema from
 * the method signature and the {@link Tool}/{@link ToolParam} descriptions, decides whether
 * to call it from the model's response, invokes it, and feeds the result back for a final
 * answer - all without any manual JSON handling here. A full tool library (calculator,
 * weather, database, filesystem, ...) is Module 10/11's job, not this one's.
 */
@Component
public class CurrentTimeTool {

    @Tool(description = "Get the current date and time for a given IANA timezone")
    public String getCurrentTime(
            @ToolParam(required = false, description = "IANA timezone id, e.g. 'America/New_York'. Defaults to UTC.")
            String timezone) {
        ZoneId zone;
        try {
            zone = (timezone == null || timezone.isBlank()) ? ZoneId.of("UTC") : ZoneId.of(timezone);
        } catch (DateTimeException ex) {
            zone = ZoneId.of("UTC");
        }
        return ZonedDateTime.now(zone).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
    }
}
