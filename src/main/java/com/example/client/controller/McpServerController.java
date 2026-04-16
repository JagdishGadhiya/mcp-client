package com.example.client.controller;

import com.example.client.dto.McpServerRequest;
import com.example.client.dto.McpServerResponse;
import com.example.client.entity.McpServerConfig;
import com.example.client.repository.McpServerRepository;
import com.example.client.service.McpServerRegistry;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

// controller/McpServerController.java
@RestController
@RequestMapping("/api/mcp-servers")
@Validated
@Slf4j
public class McpServerController {

    private final McpServerRegistry registry;
    private final McpServerRepository repository;

    public McpServerController(McpServerRegistry registry,
                               McpServerRepository repository) {
        this.registry   = registry;
        this.repository = repository;
    }

    // GET /api/mcp-servers — list all servers for user
    @GetMapping
    public List<McpServerResponse> listServers(@RequestHeader("X-User-Id") String userId) {
        return repository.findByUserId(userId).stream()
                .map(config -> McpServerResponse.from(
                        config,
                        registry.getToolsForServer(userId, config.getName())
                ))
                .collect(Collectors.toList());
    }

    // GET /api/mcp-servers/{id} — get single server
    @GetMapping("/{id}")
    public McpServerResponse getServer(@RequestHeader("X-User-Id") String userId,
                                       @PathVariable String id) {
        McpServerConfig config = repository.findById(id)
                .filter(c -> c.getUserId().equals(userId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));

        return McpServerResponse.from(config,
                registry.getToolsForServer(userId, config.getName()));
    }

    // POST /api/mcp-servers — add new server
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public McpServerResponse addServer(@RequestHeader("X-User-Id") String userId,
                                       @RequestBody @Valid McpServerRequest request) {
        McpServerConfig saved = registry.addServer(userId, request);
        return McpServerResponse.from(saved,
                registry.getToolsForServer(userId, saved.getName()));
    }

    // PUT /api/mcp-servers/{id} — update server config
    @PutMapping("/{id}")
    public McpServerResponse updateServer(@RequestHeader("X-User-Id") String userId,
                                          @PathVariable String id,
                                          @RequestBody @Valid McpServerRequest request) {
        McpServerConfig updated = registry.updateServer(userId, id, request);
        return McpServerResponse.from(updated,
                registry.getToolsForServer(userId, updated.getName()));
    }

    // PATCH /api/mcp-servers/{id}/toggle — enable or disable
    @PatchMapping("/{id}/toggle")
    public ResponseEntity<String> toggleServer(@RequestHeader("X-User-Id") String userId,
                                               @PathVariable String id,
                                               @RequestParam boolean enable) {
        registry.toggleServer(userId, id, enable);
        return ResponseEntity.ok(enable ? "Server enabled" : "Server disabled");
    }

    // DELETE /api/mcp-servers/{id} — remove server
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteServer(@RequestHeader("X-User-Id") String userId,
                             @PathVariable String id) {
        registry.deleteServer(userId, id);
    }

    // POST /api/mcp-servers/test — test connection before saving
    @PostMapping("/test")
    public ResponseEntity<?> testConnection(@RequestBody @Valid McpServerRequest request) {
        try {
            List<String> tools = registry.testConnection(request);
            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "toolsDiscovered", tools.size(),
                    "tools", tools
            ));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(Map.of(
                    "success", false,
                    "error", e.getMessage()
            ));
        }
    }
}