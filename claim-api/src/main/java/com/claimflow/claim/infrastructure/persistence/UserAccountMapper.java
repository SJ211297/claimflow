package com.claimflow.claim.infrastructure.persistence;

import java.util.List;
import java.util.Optional;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface UserAccountMapper {

    Optional<UserAccount> findByUsername(@Param("username") String username);

    List<String> findUsernamesWithoutPassword();

    int fillPasswordIfAbsent(@Param("username") String username, @Param("passwordHash") String passwordHash);
}
