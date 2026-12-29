package com.claimflow.batch.settlement;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface PaymentMapper {

    void insert(@Param("claimId") long claimId, @Param("amount") BigDecimal amount,
                @Param("paidAt") LocalDateTime paidAt, @Param("batchJobId") long batchJobId);
}
