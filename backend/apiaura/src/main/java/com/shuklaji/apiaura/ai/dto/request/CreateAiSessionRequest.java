package com.shuklaji.apiaura.ai.dto.request;

import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
public class CreateAiSessionRequest {

    @Size(max = 200, message = "Title must not exceed 200 characters")
    private String title;

    private UUID environmentId;
}
