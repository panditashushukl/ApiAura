package com.shuklaji.apiaura.ai.dto.response;

import com.shuklaji.apiaura.ai.enums.AiSessionStatus;
import lombok.Builder;
import lombok.Getter;

import java.util.List;

@Getter
@Builder
public class AiChatTurnResponse {
    private AiSessionStatus sessionStatus;
    private AiMessageResponse userMessage;
    private AiMessageResponse assistantMessage;
    private List<AiActionResponse> actions;
    private boolean awaitingConfirmation;
    private String interruptionNode;
}
