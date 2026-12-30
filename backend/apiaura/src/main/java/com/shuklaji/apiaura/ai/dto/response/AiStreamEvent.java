package com.shuklaji.apiaura.ai.dto.response;

import com.shuklaji.apiaura.ai.enums.AiSessionStatus;
import lombok.Builder;
import lombok.Getter;

import java.util.List;

@Getter
@Builder
public class AiStreamEvent {
    private String type;
    private String node;
    private String token;
    private String provider;
    private String model;
    private String capability;
    private Boolean fallbackUsed;
    private AiMessageResponse message;
    private AiActionResponse action;
    private List<AiActionResponse> actions;
    private AiSessionStatus sessionStatus;
    private String error;
}
