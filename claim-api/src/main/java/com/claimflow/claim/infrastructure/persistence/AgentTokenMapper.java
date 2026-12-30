package com.claimflow.claim.infrastructure.persistence;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface AgentTokenMapper {

    void insert(@Param("username") String username, @Param("name") String name, @Param("tokenHash") String tokenHash,
                @Param("createdAt") LocalDateTime createdAt, @Param("expiresAt") LocalDateTime expiresAt);

    /** 폐기되거나 만료된 토큰은 나오지 않는다. */
    List<AgentToken> findUsable(@Param("username") String username, @Param("now") LocalDateTime now);

    Optional<AgentTokenOwner> findUsableOwner(@Param("tokenHash") String tokenHash, @Param("now") LocalDateTime now);

    int revoke(@Param("username") String username, @Param("id") long id, @Param("now") LocalDateTime now);

    void touch(@Param("id") long id, @Param("now") LocalDateTime now, @Param("staleBefore") LocalDateTime staleBefore);
}
