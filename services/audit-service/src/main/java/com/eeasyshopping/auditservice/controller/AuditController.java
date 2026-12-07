package com.eeasyshopping.auditservice.controller;

import com.eeasyshopping.auditservice.dto.AuditEventRequest;
import com.eeasyshopping.auditservice.dto.AuditLogResponse;
import com.eeasyshopping.auditservice.service.AuditService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/audit")
public class AuditController {

    private final AuditService auditService;

    public AuditController(AuditService auditService) {
        this.auditService = auditService;
    }

    @PostMapping("/events")
    public ResponseEntity<AuditLogResponse> ingestEvent(@Valid @RequestBody AuditEventRequest request) {
        AuditLogResponse response = auditService.recordEvent(request);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(response);
    }

    @GetMapping("/logs")
    public ResponseEntity<Page<AuditLogResponse>> getAuditLogs(
            @RequestParam(required = false) String eventType,
            @RequestParam(required = false) String actorId,
            @RequestParam(required = false) String targetType,
            @RequestParam(required = false) String targetId,
            @RequestParam(required = false) String correlationId,
            @RequestParam(required = false) String sourceService,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        Page<AuditLogResponse> result = auditService.searchLogs(
                eventType, actorId, targetType, targetId, correlationId, sourceService, page, size
        );
        return ResponseEntity.ok(result);
    }
}
