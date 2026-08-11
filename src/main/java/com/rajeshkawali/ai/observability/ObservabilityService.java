package com.rajeshkawali.ai.observability;

import com.rajeshkawali.dto.observability.AiCallRecord;
import com.rajeshkawali.dto.observability.ObservabilityStats;

import java.util.List;

public interface ObservabilityService {

    List<AiCallRecord> recentCalls(int limit);

    ObservabilityStats stats();
}
