package com.claimflow.claim.demo;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
interface DemoDataMapper {

    String currentDatabaseUser();

    List<Long> lockAllClaims();

    void deletePayments();

    void deleteDocuments();

    void deleteHistories();

    void deleteIdempotencyKeys();

    void deleteOutboxEvents();

    void deleteAgentTokens();

    void deleteClaims();

    List<Long> findActivePolicyIds();

    void insertPayment(@Param("claimId") Long claimId, @Param("amount") BigDecimal amount,
                       @Param("paidAt") LocalDateTime paidAt);

    void updatePassword(@Param("username") String username, @Param("passwordHash") String passwordHash);
}
