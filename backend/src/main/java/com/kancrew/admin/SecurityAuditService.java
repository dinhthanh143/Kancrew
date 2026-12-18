package com.kancrew.admin;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

@Service
public class SecurityAuditService {

    private final SecurityAuditLogRepository repository;

    public SecurityAuditService(SecurityAuditLogRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public void record(
            UUID actorUserId,
            String action,
            String targetType,
            String targetId,
            Map<String, Object> metadata,
            String ipAddress
    ) {
        SecurityAuditLog entry = new SecurityAuditLog();
        entry.setActorUserId(actorUserId);
        entry.setAction(action);
        entry.setTargetType(targetType);
        entry.setTargetId(targetId);
        entry.setMetadataJson(metadata);
        entry.setIpAddress(ipAddress);
        repository.save(entry);
    }
}
