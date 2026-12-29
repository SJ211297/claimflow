package com.claimflow.batch.outbox;

import java.net.http.HttpClient;

import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import com.claimflow.claim.outbox.HospitalDocumentRequested;

/** 병원 서류 API 호출. 재시도해도 되는 오류는 그대로 던지고, 소용없는 오류만 HospitalRejectedException으로 바꾼다. */
@Component
public class HospitalClient {

    private final RestClient restClient;

    public HospitalClient(RestClient.Builder builder, HospitalProperties properties) {
        // 제한 시간이 없으면 병원이 응답하지 않을 때 워커도 함께 멈춘다.
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(properties.connectTimeout())
                .build());
        requestFactory.setReadTimeout(properties.readTimeout());
        this.restClient = builder.baseUrl(properties.baseUrl()).requestFactory(requestFactory).build();
    }

    public HospitalDocument requestDocument(String requestId, HospitalDocumentRequested request) {
        try {
            HospitalDocument document = restClient.post()
                    .uri("/hospital/v1/documents")
                    .header("X-Request-Id", requestId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(HospitalDocument.class);
            if (document == null || !request.claimNo().equals(document.claimNo())
                    || !request.docType().name().equals(document.docType())) {
                throw new IllegalStateException("병원 응답이 요청한 서류와 다릅니다.");
            }
            return document;
        } catch (HttpClientErrorException e) {
            if (isTemporary(e.getStatusCode())) {
                throw e;
            }
            throw new HospitalRejectedException("병원이 요청을 거절했습니다: " + e.getStatusCode(), e);
        }
    }

    /** 4xx 중에서도 408(시간 초과)과 429(요청이 너무 많음)는 나중에 다시 보내면 성공할 수 있다. */
    private static boolean isTemporary(HttpStatusCode status) {
        return status.value() == 408 || status.value() == 429;
    }

    public record HospitalDocument(String documentNo, String claimNo, String docType) {
    }
}
