package com.claimflow.agent;

import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** claim-api의 조회 API 두 개만 부른다. 고객 이름과 연락처는 응답에 있어도 읽지 않는다. */
@Component
class ClaimApiClient {

    private static final Logger log = LoggerFactory.getLogger(ClaimApiClient.class);
    private static final String UNAVAILABLE = "지금은 청구 정보를 조회할 수 없습니다. 잠시 뒤 다시 시도해 주세요.";

    private final RestClient restClient;

    ClaimApiClient(RestClient.Builder builder, ClaimApiProperties properties) {
        // 제한 시간이 없으면 claim-api가 응답하지 않을 때 이 서버도 함께 멈춘다.
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(properties.connectTimeout())
                .build());
        requestFactory.setReadTimeout(properties.readTimeout());
        this.restClient = builder.baseUrl(properties.baseUrl()).requestFactory(requestFactory).build();
    }

    ClaimPage findClaims(String authorization, int page) {
        return get(authorization, new ParameterizedTypeReference<>() { }, "/api/v1/claims?page={page}", page);
    }

    ClaimDetail findClaim(String authorization, String claimNo) {
        return get(authorization, new ParameterizedTypeReference<>() { }, "/api/v1/claims/{claimNo}", claimNo);
    }

    private <T> T get(String authorization, ParameterizedTypeReference<Envelope<T>> type, String uri, Object variable) {
        try {
            Envelope<T> body = restClient.get().uri(uri, variable)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .retrieve()
                    .body(type);
            if (body == null || body.data() == null) {
                throw new RestClientException("응답 본문이 비어 있습니다.");
            }
            return body.data();
        } catch (HttpClientErrorException e) {
            throw new ClaimApiException(switch (e.getStatusCode().value()) {
                case 401 -> "토큰이 만료되었거나 폐기되었습니다. ClaimFlow 화면에서 새 토큰을 발급해 연결해 주세요.";
                case 404 -> "청구를 찾을 수 없습니다. get_my_claims로 청구번호를 확인해 주세요.";
                case 429 -> "조회를 너무 많이 했습니다. 1분 뒤에 다시 시도해 주세요.";
                default -> unavailable(e);
            });
        } catch (RestClientException e) {
            throw new ClaimApiException(unavailable(e));
        }
    }

    /** 내부 사정은 AI에게 알리지 않고 로그에만 남긴다. */
    private static String unavailable(RestClientException e) {
        log.error("claim-api를 조회하지 못했습니다.", e);
        return UNAVAILABLE;
    }

    private record Envelope<T>(T data) {
    }

    record ClaimPage(List<Claim> items, int page, boolean hasNext) {
    }

    record Claim(String claimNo, String status, BigDecimal claimAmount, BigDecimal approvedAmount, String createdAt) {
    }

    record ClaimDetail(String claimNo, String status, BigDecimal claimAmount, BigDecimal approvedAmount,
                       String createdAt, boolean canSubmitDocument, List<Document> documents, List<Progress> history) {
    }

    record Document(String docType, String receivedAt) {
    }

    record Progress(String status, String reason, String changedAt) {
    }
}
