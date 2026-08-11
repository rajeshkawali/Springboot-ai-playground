package com.rajeshkawali.ai.tools;

import com.rajeshkawali.dto.functioncalling.FunctionCallResult;
import com.rajeshkawali.dto.functioncalling.ToolSchemaInfo;

import java.util.List;

/**
 * Module 11 - Function Calling. Reuses the same 8 tools Module 10 built, but makes the
 * mechanics Spring AI normally hides visible: the exact JSON schema derived from each Java
 * method ({@link #describeSchemas()}), and which tool(s) the model actually chose to call for
 * a given prompt, with what arguments and results ({@link #chat(String)}).
 */
public interface FunctionCallingService {

    List<ToolSchemaInfo> describeSchemas();

    FunctionCallResult chat(String message);
}
