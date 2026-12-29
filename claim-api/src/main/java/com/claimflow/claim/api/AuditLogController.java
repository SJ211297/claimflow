package com.claimflow.claim.api;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.claimflow.claim.api.dto.AuditLogPageResponse;
import com.claimflow.common.audit.persistence.AuditLogMapper;
import com.claimflow.common.response.ApiResponse;

@RestController
@RequestMapping("/api/v1/admin/audit-logs")
public class AuditLogController {

    private final AuditLogMapper auditLogMapper;

    public AuditLogController(AuditLogMapper auditLogMapper) {
        this.auditLogMapper = auditLogMapper;
    }

    /** 계속 쌓이는 데이터라 페이지 번호 대신 키셋으로 넘긴다. 뒤로 가도 느려지지 않고, 새 기록이 생겨도 밀리지 않는다. */
    @GetMapping
    public ApiResponse<AuditLogPageResponse> list(@RequestParam(required = false) Long beforeId,
                                                  @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.success(AuditLogPageResponse.of(auditLogMapper.findBefore(beforeId, size + 1), size));
    }
}
