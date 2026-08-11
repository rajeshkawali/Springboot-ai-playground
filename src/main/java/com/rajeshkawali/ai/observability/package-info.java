/**
 * Module 14 - Observability: a Micrometer ObservationHandler hooking into every ChatModel
 * call app-wide (all 13+ other modules, automatically, via Spring AI's built-in observation
 * instrumentation discovered in Module 8) for prompt/response logging, latency, token usage,
 * and estimated cost tracking.
 */
package com.rajeshkawali.ai.observability;
