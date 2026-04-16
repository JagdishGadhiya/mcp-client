package com.example.client.dto;

import com.example.client.entity.McpServerConfig;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

// dto/McpServerRequest.java
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class McpServerRequest {

    @NotBlank
    private String name;                 // unique key e.g. "my-slack"

    @NotBlank
    private String displayName;

    @NotNull
    private McpServerConfig.TransportType transportType;

    // HTTP_SSE fields
    private String serverUrl;

    // STDIO fields
    private String command;
    private List<String> args;

    // Optional auth headers
    private Map<String, String> headers; // { "Authorization": "Bearer token" }
}