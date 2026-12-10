package com.corpu.lnd.dto;

import java.time.LocalDateTime;

public record ComplianceItem(String courseCode, String courseTitle, ComplianceItemStatus status,
                             Integer score, LocalDateTime completedAt, LocalDateTime expiredAt,
                             Long enrollmentId) {
}