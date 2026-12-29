package com.claimflow.hospital;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

/** 처리는 끝났는데 응답이 늦어 요청한 쪽이 포기하는 상황. 타임아웃이 "실패"가 아니라 "결과 모름"인 이유다. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = {"hospital.failure-rate=0", "hospital.delay-rate=1", "hospital.delay=2s"})
class DelayTest {

    @LocalServerPort
    int port;
    @Autowired
    RestTemplateBuilder restTemplateBuilder;
    @Autowired
    DocumentService documentService;

    @Test
    void 타임아웃이_나도_이미_발급됐고_같은_ID로_재시도하면_중복되지_않는다() {
        assertThatThrownBy(() -> request(Duration.ofMillis(500))).isInstanceOf(ResourceAccessException.class);
        assertThat(documentService.issuedCount()).isEqualTo(1);

        IssuedDocument document = request(Duration.ofSeconds(10));

        assertThat(document.documentNo()).isEqualTo("DOC-000001");
        assertThat(documentService.issuedCount()).isEqualTo(1);
    }

    private IssuedDocument request(Duration readTimeout) {
        RestTemplate client = restTemplateBuilder.readTimeout(readTimeout).build();
        return client.postForObject("http://localhost:" + port + "/hospital/v1/documents",
                DocumentApiTest.entity("delay-1", "CL-TEST-1"), IssuedDocument.class);
    }
}
