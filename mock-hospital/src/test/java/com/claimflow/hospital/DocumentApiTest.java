package com.claimflow.hospital;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/** 장애를 끈 상태의 정상 동작과 중복 요청 처리. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = {"hospital.failure-rate=0", "hospital.delay-rate=0"})
class DocumentApiTest {

    @Autowired
    TestRestTemplate restTemplate;

    @Test
    void 서류를_요청하면_발급하고_같은_요청_ID에는_같은_서류를_돌려준다() {
        String requestId = UUID.randomUUID().toString();

        ResponseEntity<IssuedDocument> first = request(requestId, "CL-TEST-1");
        ResponseEntity<IssuedDocument> again = request(requestId, "CL-TEST-1");
        ResponseEntity<IssuedDocument> other = request(UUID.randomUUID().toString(), "CL-TEST-1");

        assertThat(first.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(first.getBody().claimNo()).isEqualTo("CL-TEST-1");
        assertThat(first.getBody().docType()).isEqualTo("DIAGNOSIS");
        assertThat(again.getBody()).isEqualTo(first.getBody());
        assertThat(other.getBody().documentNo()).isNotEqualTo(first.getBody().documentNo());
    }

    @Test
    void 같은_요청_ID가_동시에_와도_서류는_하나만_발급한다() throws Exception {
        String requestId = UUID.randomUUID().toString();
        List<Callable<String>> calls = IntStream.range(0, 10)
                .<Callable<String>>mapToObj(i -> () -> request(requestId, "CL-TEST-2").getBody().documentNo())
                .toList();

        try (ExecutorService executor = Executors.newFixedThreadPool(10)) {
            List<Future<String>> results = executor.invokeAll(calls);
            assertThat(results).extracting(Future::get).hasSize(10).containsOnly(results.get(0).get());
        }
    }

    @Test
    void 같은_요청_ID로_다른_청구를_요청하면_422다() {
        String requestId = UUID.randomUUID().toString();
        request(requestId, "CL-TEST-3");

        assertThat(requestAsText(requestId, "CL-TEST-4").getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    }

    @Test
    void 요청_ID나_청구번호가_없으면_400이다() {
        assertThat(requestAsText(null, "CL-TEST-5").getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(requestAsText(" ", "CL-TEST-5").getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(requestAsText("id-1", "").getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    private ResponseEntity<IssuedDocument> request(String requestId, String claimNo) {
        return restTemplate.postForEntity("/hospital/v1/documents", entity(requestId, claimNo), IssuedDocument.class);
    }

    private ResponseEntity<String> requestAsText(String requestId, String claimNo) {
        return restTemplate.postForEntity("/hospital/v1/documents", entity(requestId, claimNo), String.class);
    }

    static HttpEntity<String> entity(String requestId, String claimNo) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (requestId != null) {
            headers.set("X-Request-Id", requestId);
        }
        return new HttpEntity<>("{\"claimNo\": \"%s\", \"docType\": \"DIAGNOSIS\"}".formatted(claimNo), headers);
    }
}
