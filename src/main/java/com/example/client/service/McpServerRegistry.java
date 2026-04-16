package com.example.client.service;

import com.example.client.dto.McpServerRequest;
import com.example.client.entity.McpServerConfig;
import com.example.client.repository.McpServerRepository;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.ServerParameters;
import io.modelcontextprotocol.client.transport.StdioClientTransport;
import jakarta.annotation.PostConstruct;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import tools.jackson.databind.ObjectMapper;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

// service/McpServerRegistry.java
@Service
@Slf4j
public class McpServerRegistry {

    private final McpServerRepository repository;
    private final ObjectMapper objectMapper;

    // In-memory registry: userId -> { serverName -> (client, toolCallbacks) }
    private final Map<String, Map<String, McpClientEntry>> userClientMap
            = new ConcurrentHashMap<>();

    @Autowired
    public McpServerRegistry(McpServerRepository repository, ObjectMapper objectMapper) {
        this.repository     = repository;
        this.objectMapper   = objectMapper;
    }

    // ─── Called on app startup — reload all active configs from DB ────────────
    @PostConstruct
    public void reloadAllFromDb() {
        repository.findAll().stream()
                .filter(McpServerConfig::getEnabled)
                .forEach(config -> {
                    try {
                        connectAndRegister(config);
                    } catch (Exception e) {
                        log.error("Failed to reconnect MCP server {} on startup: {}",
                                config.getName(), e.getMessage());
                        markError(config, e.getMessage());
                    }
                });
    }

    // ─── Add a new MCP server ─────────────────────────────────────────────────
    public McpServerConfig addServer(String userId, McpServerRequest request) {

        if (repository.existsByUserIdAndName(userId, request.getName())) {
            throw new IllegalArgumentException(
                    "MCP server with name '" + request.getName() + "' already exists"
            );
        }

        // Persist to DB
        McpServerConfig config = McpServerConfig.builder()
                .userId(userId)
                .name(request.getName())
                .displayName(request.getDisplayName())
                .transportType(request.getTransportType())
                .serverUrl(request.getServerUrl())
                .command(request.getCommand())
                .args(toJson(request.getArgs()))
                .headersJson(toJson(request.getHeaders()))
                .status(McpServerConfig.ServerStatus.CONNECTING)
                .enabled(true)
                .build();

        config = repository.save(config);

        // Connect live
        connectAndRegister(config);

        return config;
    }

    // ─── Update existing server ───────────────────────────────────────────────
    public McpServerConfig updateServer(String userId, String serverId,
                                        McpServerRequest request) {
        McpServerConfig config = repository.findById(serverId)
                .filter(c -> c.getUserId().equals(userId))
                .orElseThrow(() -> new NoSuchElementException("Server not found"));

        // Disconnect old client
        disconnectServer(userId, config.getName());

        // Update DB
        config.setDisplayName(request.getDisplayName());
        config.setServerUrl(request.getServerUrl());
        config.setCommand(request.getCommand());
        config.setArgs(toJson(request.getArgs()));
        config.setHeadersJson(toJson(request.getHeaders()));
        config.setStatus(McpServerConfig.ServerStatus.CONNECTING);
        config = repository.save(config);

        // Reconnect with new config
        connectAndRegister(config);

        return config;
    }

    // ─── Enable / disable a server ────────────────────────────────────────────
    public void toggleServer(String userId, String serverId, boolean enable) {
        McpServerConfig config = repository.findById(serverId)
                .filter(c -> c.getUserId().equals(userId))
                .orElseThrow(() -> new NoSuchElementException("Server not found"));

        config.setEnabled(enable);
        repository.save(config);

        if (enable) {
            connectAndRegister(config);
        } else {
            disconnectServer(userId, config.getName());
        }
    }

    // ─── Delete a server ──────────────────────────────────────────────────────
    public void deleteServer(String userId, String serverId) {
        McpServerConfig config = repository.findById(serverId)
                .filter(c -> c.getUserId().equals(userId))
                .orElseThrow(() -> new NoSuchElementException("Server not found"));

        disconnectServer(userId, config.getName());
        repository.delete(config);
    }

    // ─── Get all tool callbacks for a user (for ChatClient) ──────────────────
    public ToolCallback[] getToolCallbacksForUser(String userId) {
        Map<String, McpClientEntry> entries = userClientMap.getOrDefault(
                userId, Collections.emptyMap()
        );

        return entries.values().stream()
                .flatMap(entry -> Arrays.stream(entry.toolCallbacks()))
                .toArray(ToolCallback[]::new);
    }

    // ─── Get tool names per server (for UI display) ───────────────────────────
    public List<String> getToolsForServer(String userId, String serverName) {
        McpClientEntry entry = userClientMap
                .getOrDefault(userId, Collections.emptyMap())
                .get(serverName);

        if (entry == null) return Collections.emptyList();

        return Arrays.stream(entry.toolCallbacks())
                .map(ToolCallback::getName)
                .collect(Collectors.toList());
    }

    // ─── Test connection without saving ───────────────────────────────────────
    public List<String> testConnection(McpServerRequest request) {
        McpSyncClient client = buildClient(request.getServerUrl(),
                request.getHeaders(), request.getTransportType());
        try {
            client.initialize();
            var tools = client.listTools(null);
            return tools.tools().stream()
                    .map(McpSchema.Tool::name)
                    .collect(Collectors.toList());
        } finally {
            try { client.close(); } catch (Exception ignored) {}
        }
    }

    // ─── Internal: connect and register in memory ─────────────────────────────
    private void connectAndRegister(McpServerConfig config) {
        try {
            Map<String, String> headers = fromJson(config.getHeadersJson(), Map.class);

            McpSyncClient client = buildClient(
                    config.getServerUrl(), headers, config.getTransportType()
            );
            client.initialize();

            ToolCallback[] callbacks = new SyncMcpToolCallbackProvider(client)
                    .getToolCallbacks();

            userClientMap
                    .computeIfAbsent(config.getUserId(), k -> new ConcurrentHashMap<>())
                    .put(config.getName(), new McpClientEntry(client, callbacks));

            // Mark active in DB
            config.setStatus(McpServerConfig.ServerStatus.ACTIVE);
            config.setLastError(null);
            repository.save(config);

            log.info("Connected MCP server '{}' for user '{}' — {} tools loaded",
                    config.getName(), config.getUserId(), callbacks.length);

        } catch (Exception e) {
            log.error("Failed to connect MCP server '{}': {}", config.getName(), e.getMessage());
            markError(config, e.getMessage());
        }
    }

    private void disconnectServer(String userId, String serverName) {
        Map<String, McpClientEntry> entries = userClientMap.get(userId);
        if (entries == null) return;

        McpClientEntry entry = entries.remove(serverName);
        if (entry != null) {
            try { entry.client().close(); } catch (Exception ignored) {}
        }
    }

    private McpSyncClient buildClient(String url, Map<String, String> headers,
                                      McpServerConfig.TransportType type) {
        if (type == McpServerConfig.TransportType.HTTP_SSE) {
            WebClient.Builder wb = WebClient.builder().baseUrl(url);
            if (headers != null) {
                headers.forEach(wb::defaultHeader);
            }
            return McpClient.sync(new HttpSseClientTransport(wb.build())).build();
        }
        // STDIO (local servers)
        return McpClient.sync(new StdioClientTransport(
                ServerParameters.builder("npx").args("-y", url).build()
        )).build();
    }

    private void markError(McpServerConfig config, String error) {
        config.setStatus(McpServerConfig.ServerStatus.ERROR);
        config.setLastError(error);
        repository.save(config);
    }

    private String toJson(Object obj) {
        try { return obj == null ? null : objectMapper.writeValueAsString(obj); }
        catch (Exception e) { return null; }
    }

    private <T> T fromJson(String json, Class<T> cls) {
        try { return json == null ? null : objectMapper.readValue(json, cls); }
        catch (Exception e) { return null; }
    }

    // Internal holder record
    record McpClientEntry(McpSyncClient client, ToolCallback[] toolCallbacks) {}
}