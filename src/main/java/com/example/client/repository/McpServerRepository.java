package com.example.client.repository;

import com.example.client.entity.McpServerConfig;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

// repository/McpServerRepository.java
@Repository
public interface McpServerRepository extends JpaRepository<McpServerConfig, String> {

    List<McpServerConfig> findByUserIdAndEnabledTrue(String userId);
    List<McpServerConfig> findByUserId(String userId);
    Optional<McpServerConfig> findByUserIdAndName(String userId, String name);
    boolean existsByUserIdAndName(String userId, String name);
    void deleteByUserIdAndId(String userId, String id);
}