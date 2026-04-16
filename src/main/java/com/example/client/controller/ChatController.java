package com.example.client.controller;

import com.example.client.service.McpServerRegistry;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;

import java.util.Map;

// controller/ChatController.java
@RestController
@RequestMapping("/api/chat")
public class ChatController {

    private final ChatClient.Builder chatClientBuilder;
    private final McpServerRegistry registry;

    public ChatController(ChatClient.Builder chatClientBuilder,
                          McpServerRegistry registry) {
        this.chatClientBuilder = chatClientBuilder;
        this.registry          = registry;
    }

    @PostMapping
    public ResponseEntity<Map<String, String>> chat(
            @RequestHeader("X-User-Id") String userId,
            @RequestBody Map<String, String> body) {

        // Dynamically fetch tools for THIS user at request time
        ToolCallback[] userTools = registry.getToolCallbacksForUser(userId);

        ChatClient client = chatClientBuilder
                .defaultToolCallbacks(userTools)
                .build();

        String reply = client.prompt()
                .user(body.get("message"))
                .call()
                .content();

        return ResponseEntity.ok(Map.of("reply", reply));
    }

    // Streaming
    @PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> stream(@RequestHeader("X-User-Id") String userId,
                               @RequestBody Map<String, String> body) {

        ToolCallback[] userTools = registry.getToolCallbacksForUser(userId);

        return chatClientBuilder
                .defaultToolCallbacks(userTools)
                .build()
                .prompt()
                .user(body.get("message"))
                .stream()
                .content();
    }
}