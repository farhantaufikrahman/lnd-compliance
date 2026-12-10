package com.corpu.lnd.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "audit_logs")
@Getter
@NoArgsConstructor
public class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "entity_name", nullable = false, length = 50)
    private String entityName;

    @Column(name = "entity_id", length = 50)
    private String entityId;

    @Column(nullable = false, length = 50)
    private String action;

    @Column(name = "performed_by", nullable = false, length = 20)
    private String performedBy;

    @Column(name = "old_value", length = 1000)
    private String oldValue;

    @Column(name = "new_value", length = 1000)
    private String newValue;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime timestamp;

    public static AuditLog of(String entityName, String entityId, String action,
                              String performedBy, String oldValue, String newValue) {
        AuditLog log = new AuditLog();
        log.entityName = entityName;
        log.entityId = entityId;
        log.action = action;
        log.performedBy = performedBy;
        log.oldValue = oldValue;
        log.newValue = newValue;
        log.timestamp = LocalDateTime.now();
        return log;
    }
}