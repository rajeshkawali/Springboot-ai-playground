package com.rajeshkawali.ai.tools;

import com.rajeshkawali.dto.tools.ToolInfo;

import java.util.List;

/**
 * Module 10 - AI Tools. Eight tools spanning the categories the spec calls out - pure
 * computation (Calculator), a mocked external service (Weather), a real external service
 * (REST API), a safely sandboxed local resource (Filesystem), a fixed-query database
 * integration (PostgreSQL), a stateless utility (Current Time), a plain Java method (Text
 * Utils), and an existing Spring bean wrapped as a tool (Embedding Similarity) - all
 * registered on one {@code ChatClient} so a single conversation can reach for any of them.
 */
public interface ToolsService {

    String chat(String message);

    List<ToolInfo> listTools();
}
