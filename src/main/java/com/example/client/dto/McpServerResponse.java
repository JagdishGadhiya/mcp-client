package com.example.client.dto;

import com.example.client.entity.McpServerConfig;

import java.time.LocalDateTime;
import java.util.List;

// dto/McpServerResponse.java
@Data
@Builder
public class McpServerResponse {
    private String id;
    private String name;
    private String displayName;
    private McpServerConfig.TransportType transportType;
    private String serverUrl;
    private McpServerConfig.ServerStatus status;
    private List<String> availableTools;  // tool names discovered from server
    private String lastError;
    private boolean enabled;
    private LocalDateTime createdAt;

    public static McpServerResponse from(McpServerConfig config, List<String> tools) {
        return McpServerResponse.builder()
                .id(config.getId())
                .name(config.getName())
                .displayName(config.getDisplayName())
                .transportType(config.getTransportType())
                .serverUrl(config.getServerUrl())
                .status(config.getStatus())
                .availableTools(tools)
                .lastError(config.getLastError())
                .enabled(config.getEnabled())
                .createdAt(config.getCreatedAt())
                .build();
    }
}