package com.claimflow.claim.infrastructure.persistence;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.claimflow.claim.domain.ClaimDocument;

@Mapper
public interface ClaimDocumentMapper {

    void insert(ClaimDocument document);

    List<ClaimDocument> findByClaimId(@Param("claimId") Long claimId);
}
