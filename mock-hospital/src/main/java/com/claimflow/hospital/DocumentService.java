package com.claimflow.hospital;

import java.time.LocalDateTime;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicLong;

import org.springframework.stereotype.Service;

/**
 * 서류 발급. 요청 ID 하나에 서류를 한 번만 발급하고, 같은 ID가 다시 오면 처음 발급한 서류를 돌려준다.
 * 타임아웃 뒤의 재시도로 서류가 중복 발급되지 않게 하기 위함이다.
 * 가상 서버라 메모리에만 저장하며, 재시작하면 기록이 사라진다.
 */
@Service
public class DocumentService {

    private final ConcurrentMap<String, IssuedDocument> issuedByRequestId = new ConcurrentHashMap<>();
    private final AtomicLong sequence = new AtomicLong();

    public IssuedDocument issue(String requestId, DocumentRequest request) {
        // computeIfAbsent는 같은 키를 한 번만 계산하므로, 같은 ID가 동시에 와도 서류는 하나만 만들어진다.
        IssuedDocument document = issuedByRequestId.computeIfAbsent(requestId, id -> new IssuedDocument(
                "DOC-%06d".formatted(sequence.incrementAndGet()),
                request.claimNo(), request.docType(), LocalDateTime.now()));
        if (!document.claimNo().equals(request.claimNo()) || !document.docType().equals(request.docType())) {
            throw new RequestIdReusedException();
        }
        return document;
    }

    public int issuedCount() {
        return issuedByRequestId.size();
    }
}
