package com.rajeshkawali.ai.tools;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Explicitly named bean: Module 8 has its own {@code CurrentTimeTool} in a different package
 * (proof-of-mechanism there vs. part of the full library here) - same simple class name, so
 * Spring's default component-scan naming (lowercase simple name) collides without this.
 */
@Component("toolLibraryCurrentTimeTool")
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
