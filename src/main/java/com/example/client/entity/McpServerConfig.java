package com.example.client.entity;

import java.time.LocalDateTime;

// entity/McpServerConfig.java
@Entity
@Table(name = "mcp_server_configs")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class McpServerConfig {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @Column(nullable = false)
    private String userId;           // which user added this server

    @Column(nullable = false, unique = true)
    private String name;             // e.g. "my-gmail", "team-slack"

    @Column(nullable = false)
    private String displayName;      // e.g. "Gmail - Work Account"

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TransportType transportType; // HTTP_SSE or STDIO

    // For HTTP_SSE servers
    private String serverUrl;

    // For STDIO servers
    private String command;          // e.g. "npx"
    private String args;             // JSON array: ["-y", "my-mcp-server"]

    @Column(columnDefinition = "TEXT")
    private String headersJson;      // JSON: { "Authorization": "Bearer xyz" }

    @Enumerated(EnumType.STRING)
    private ServerStatus status;     // ACTIVE, INACTIVE, ERROR

    private String lastError;

    @Column(nullable = false)
    private Boolean enabled = true;

    @CreationTimestamp
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;

    public enum TransportType { HTTP_SSE, STDIO }
    public enum ServerStatus  { ACTIVE, INACTIVE, ERROR, CONNECTING }
}