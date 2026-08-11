package com.rajeshkawali.dto.structuredoutput;

import java.util.List;

public record TaskItem(String title, Priority priority, List<String> tags) {
}
