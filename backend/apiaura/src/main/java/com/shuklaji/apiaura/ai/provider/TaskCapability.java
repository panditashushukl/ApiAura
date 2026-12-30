package com.shuklaji.apiaura.ai.provider;

/**
 * Semantic task capabilities used by the intelligent model router to pick the optimal
 * Groq or Google Gemini model for each LangGraph4j node turn.
 */
public enum TaskCapability {
    SIMPLE_CLASSIFICATION,
    INTENT_DETECTION,
    SUMMARIZATION,
    CODE_EXPLANATION,
    CODE_ANALYSIS,
    CODE_GENERATION,
    SECURITY_ANALYSIS,
    TEST_GENERATION,
    API_ANALYSIS,
    TOOL_CALLING,
    FINAL_SYNTHESIS,
    COMPLEX_REASONING
}
