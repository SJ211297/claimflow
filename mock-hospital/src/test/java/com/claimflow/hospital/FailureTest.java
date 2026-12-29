package com.claimflow.hospital;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;

@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = {"hospital.failure-rate=1", "hospital.delay-rate=0"})
class FailureTest {

    @Autowired
    TestRestTemplate restTemplate;
    @Autowired
    DocumentService documentService;

    @Test
    void 장애가_나면_503이고_서류를_발급하지_않는다() {
        var response = restTemplate.postForEntity(
                "/hospital/v1/documents", DocumentApiTest.entity("fail-1", "CL-TEST-1"), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(documentService.issuedCount()).isZero();
    }
}
