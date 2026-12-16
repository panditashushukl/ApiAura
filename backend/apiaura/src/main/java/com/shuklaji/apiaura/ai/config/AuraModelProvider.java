package com.shuklaji.apiaura.ai.config;

import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.StreamingChatModel;

import java.util.Optional;

/**
 * Abstraction supplying the active LLM chat and streaming models for LangGraph4j nodes.
 */
public interface AuraModelProvider {

    Optional<ChatModel> chatModel();

    Optional<StreamingChatModel> streamingChatModel();

    String modelName();
}
