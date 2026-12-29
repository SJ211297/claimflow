package com.claimflow.hospital;

import java.time.LocalDateTime;

public record IssuedDocument(String documentNo, String claimNo, String docType, LocalDateTime issuedAt) {
}
