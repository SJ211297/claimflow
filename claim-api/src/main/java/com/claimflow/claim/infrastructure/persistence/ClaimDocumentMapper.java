package com.claimflow.claim.infrastructure.persistence;

import org.apache.ibatis.annotations.Mapper;

import com.claimflow.claim.domain.ClaimDocument;

@Mapper
public interface ClaimDocumentMapper {

    void insert(ClaimDocument document);
}
