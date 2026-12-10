package com.corpu.lnd.service;

import com.corpu.lnd.entity.AuditLog;
import com.corpu.lnd.repository.AuditLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuditService {

    private final AuditLogRepository auditLogRepository;
    // Sengaja tanpa try/catch: kegagalan audit harus membatalkan transaksi pemanggil (submit-score)
    public void record(String entityName, String entityId, String action,
                       String performedBy, String oldValue, String newValue) {
        auditLogRepository.save(AuditLog.of(entityName, entityId, action, performedBy, oldValue, newValue));
    }
}