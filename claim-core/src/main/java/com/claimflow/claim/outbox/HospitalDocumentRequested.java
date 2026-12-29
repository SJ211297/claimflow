package com.claimflow.claim.outbox;

import com.claimflow.claim.domain.DocumentType;

/** HOSPITAL_DOCUMENT_REQUESTED 이벤트의 내용. claim-api가 쓰고 claim-batch가 읽으므로 함께 쓰는 모듈에 둔다. */
public record HospitalDocumentRequested(String claimNo, DocumentType docType) {
}
