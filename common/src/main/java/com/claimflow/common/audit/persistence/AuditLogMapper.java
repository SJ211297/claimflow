package com.claimflow.common.audit.persistence;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.claimflow.common.audit.AuditLog;

/** 감사 로그는 고치거나 지우면 안 되므로 추가와 조회만 둔다. */
@Mapper
public interface AuditLogMapper {

    void insert(AuditLog auditLog);

    /** 최신순. beforeId보다 오래된 것만 돌려주며, null이면 처음부터다. */
    List<AuditLog> findBefore(@Param("beforeId") Long beforeId, @Param("limit") int limit);
}
