package com.procureflow.common;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Writes in the caller's transaction, so an action and its audit row commit or roll back together. */
@Service
@RequiredArgsConstructor
public class AuditService {
    private final AuditLogRepository repository;

    public record Entry(Long userId, String action, String details, java.time.Instant at) {}

    public void record(Long userId, String action, String entityType, Long entityId, String details) {
        AuditLog log = new AuditLog();
        log.setUserId(userId);
        log.setAction(action);
        log.setEntityType(entityType);
        log.setEntityId(entityId);
        log.setDetails(details == null || details.length() <= 1000 ? details : details.substring(0, 1000));
        repository.save(log);
    }

    public List<Entry> history(String entityType, Long entityId) {
        return repository.findByEntityTypeAndEntityIdOrderByIdAsc(entityType, entityId).stream()
                .map(a -> new Entry(a.getUserId(), a.getAction(), a.getDetails(), a.getCreatedAt())).toList();
    }
}
