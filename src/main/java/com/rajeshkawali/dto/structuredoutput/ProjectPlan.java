package com.rajeshkawali.dto.structuredoutput;

import java.util.List;

/**
 * One structured-output target combining every shape the spec calls out: a nested object
 * ({@link Address}), an enum ({@link Priority}, nested inside a list of {@link TaskItem}
 * records), a list of records ({@code tasks}), and a list of primitives ({@code tags} on each
 * task) - extracted from free text with a single {@code ChatClient...entity(ProjectPlan.class)}
 * call, no manual JSON parsing anywhere.
 */
public record ProjectPlan(String projectName, Address teamLocation, List<TaskItem> tasks, int estimatedDays) {
}
