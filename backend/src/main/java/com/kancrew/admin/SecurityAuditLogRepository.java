package com.kancrew.admin;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.UUID;

public interface SecurityAuditLogRepository
        extends JpaRepository<SecurityAuditLog, UUID>, JpaSpecificationExecutor<SecurityAuditLog> {
}
