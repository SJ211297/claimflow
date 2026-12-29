package com.claimflow.batch.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import com.claimflow.claim.domain.DocumentType;
import com.claimflow.claim.outbox.HospitalDocumentRequested;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;

class HospitalClientTest {

    private static final HospitalDocumentRequested REQUEST =
            new HospitalDocumentRequested("CL-TEST-1", DocumentType.DIAGNOSIS);

    private final MockWebServer hospital = new MockWebServer();
    private HospitalClient client;

    @BeforeEach
    void start() throws IOException {
        hospital.start();
        // 응답 내용을 확인하는 테스트가 느린 PC나 CI에서 시간 초과로 실패하지 않게 넉넉히 기다린다.
        client = clientWithReadTimeout(Duration.ofSeconds(30));
    }

    private HospitalClient clientWithReadTimeout(Duration readTimeout) {
        return new HospitalClient(RestClient.builder(), new HospitalProperties(
                "http://localhost:" + hospital.getPort(), Duration.ofSeconds(30), readTimeout));
    }

    @AfterEach
    void stop() throws IOException {
        hospital.shutdown();
    }

    @Test
    void 요청_ID와_청구번호를_보내고_서류를_받는다() throws Exception {
        hospital.enqueue(json("CL-TEST-1"));

        assertThat(client.requestDocument("req-1", REQUEST).documentNo()).isEqualTo("DOC-1");

        RecordedRequest sent = hospital.takeRequest();
        assertThat(sent.getHeader("X-Request-Id")).isEqualTo("req-1");
        assertThat(sent.getBody().readUtf8()).contains("\"claimNo\":\"CL-TEST-1\"", "\"docType\":\"DIAGNOSIS\"");
    }

    @ParameterizedTest
    @ValueSource(ints = {400, 404, 422})
    void 요청이_잘못된_오류는_재시도_대상이_아니다(int status) {
        hospital.enqueue(new MockResponse().setResponseCode(status));

        assertThatThrownBy(() -> client.requestDocument("req-1", REQUEST)).isInstanceOf(HospitalRejectedException.class);
    }

    @ParameterizedTest
    @ValueSource(ints = {408, 429, 500, 503})
    void 일시적인_오류는_재시도할_수_있게_그대로_던진다(int status) {
        hospital.enqueue(new MockResponse().setResponseCode(status));

        assertThatThrownBy(() -> client.requestDocument("req-1", REQUEST))
                .isInstanceOf(RestClientResponseException.class);
    }

    @Test
    void 응답이_늦으면_기다리지_않고_포기한다() {
        hospital.enqueue(json("CL-TEST-1").setHeadersDelay(3, TimeUnit.SECONDS));
        HospitalClient impatient = clientWithReadTimeout(Duration.ofMillis(300));

        // 취소되는 순간에 따라 예외 종류가 달라진다. 워커는 거절(HospitalRejectedException)만 아니면 재시도한다.
        assertThatThrownBy(() -> impatient.requestDocument("req-1", REQUEST))
                .isInstanceOf(RuntimeException.class)
                .isNotInstanceOf(HospitalRejectedException.class)
                .isNotInstanceOf(IllegalStateException.class);
    }

    @Test
    void 다른_청구의_서류가_오면_받지_않는다() {
        hospital.enqueue(json("CL-OTHER"));

        assertThatThrownBy(() -> client.requestDocument("req-1", REQUEST)).isInstanceOf(IllegalStateException.class);
    }

    static MockResponse json(String claimNo) {
        return new MockResponse().setHeader("Content-Type", "application/json").setBody("""
                {"documentNo": "DOC-1", "claimNo": "%s", "docType": "DIAGNOSIS", "issuedAt": "2026-01-01T00:00:00"}
                """.formatted(claimNo));
    }
}
