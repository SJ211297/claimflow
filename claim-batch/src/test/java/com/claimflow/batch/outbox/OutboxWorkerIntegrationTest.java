package com.claimflow.batch.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.claimflow.batch.OracleTestConfig;
import com.claimflow.claim.domain.DocumentType;
import com.claimflow.claim.outbox.HospitalDocumentRequested;
import com.claimflow.claim.outbox.OutboxEvent;

import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;

/** 실제 Oracle과 가짜 병원 서버로 워커를 검증한다. 기다리지 않도록 재시도 시각은 DB에서 당긴다. */
@Tag("integration")
@SpringBootTest(properties = {"outbox.scheduling-enabled=false", "outbox.max-attempts=3", "hospital.read-timeout=500ms"})
@ActiveProfiles("worker")
@Import(OracleTestConfig.class)
class OutboxWorkerIntegrationTest {

    private static final MockWebServer hospital = new MockWebServer();
    private static final List<String> requestIds = new CopyOnWriteArrayList<>();
    private static volatile Function<String, MockResponse> behavior;

    @Autowired
    OutboxWorker worker;
    @Autowired
    OutboxEventStore store;
    @Autowired
    JdbcClient jdbcClient;

    @BeforeAll
    static void startHospital() throws IOException {
        hospital.setDispatcher(new Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) {
                requestIds.add(request.getHeader("X-Request-Id"));
                String claimNo = request.getBody().readUtf8().replaceAll(".*\"claimNo\":\"([^\"]+)\".*", "$1");
                return behavior.apply(claimNo);
            }
        });
        hospital.start();
    }

    @AfterAll
    static void stopHospital() throws IOException {
        hospital.shutdown();
    }

    @DynamicPropertySource
    static void hospitalUrl(DynamicPropertyRegistry registry) {
        registry.add("hospital.base-url", () -> "http://localhost:" + hospital.getPort());
    }

    @BeforeEach
    void clear() {
        for (String table : List.of("outbox_event", "claim_document", "claim")) {
            jdbcClient.sql("DELETE FROM " + table).update();
        }
        requestIds.clear();
        behavior = HospitalClientTest::json;
    }

    @ParameterizedTest
    @CsvSource({"RECEIVED, 1", "DOC_REQUESTED, 1", "UNDER_REVIEW, 1", "APPROVED, 0", "REJECTED, 0", "PAID, 0"})
    void 서류를_받으면_완료하고_심사가_끝난_청구에는_저장하지_않는다(String claimStatus, int documents) {
        insertClaimWithEvent("CL-1", claimStatus);

        worker.poll();

        assertThat(event("CL-1").status()).isEqualTo("DONE");
        assertThat(hospitalDocuments()).isEqualTo(documents);
    }

    @Test
    void 실패하면_기다렸다가_같은_요청_ID로_재시도해_성공한다() {
        insertClaimWithEvent("CL-1", "RECEIVED");
        behavior = claimNo -> new MockResponse().setResponseCode(503);

        worker.poll();
        assertThat(event("CL-1").status()).isEqualTo("PENDING");
        assertThat(event("CL-1").retryCount()).isEqualTo(1);
        assertThat(event("CL-1").lastError()).contains("503");

        behavior = HospitalClientTest::json;
        worker.poll(); // 아직 재시도할 때가 아니므로 병원을 부르지 않는다.
        assertThat(requestIds).hasSize(1);

        makeDue();
        worker.poll();
        assertThat(event("CL-1").status()).isEqualTo("DONE");
        assertThat(hospitalDocuments()).isEqualTo(1);
        assertThat(requestIds).hasSize(2).containsOnly(requestIds.get(0));
    }

    @Test
    void 응답이_늦으면_실패로_단정하지_않고_재시도한다() {
        insertClaimWithEvent("CL-1", "RECEIVED");
        behavior = claimNo -> HospitalClientTest.json(claimNo).setHeadersDelay(3, TimeUnit.SECONDS);

        worker.poll();

        assertThat(event("CL-1").status()).isEqualTo("PENDING");
        assertThat(event("CL-1").retryCount()).isEqualTo(1);
        assertThat(hospitalDocuments()).isZero();
    }

    @Test
    void 계속_실패하면_FAILED로_남기고_더는_요청하지_않는다() {
        insertClaimWithEvent("CL-1", "RECEIVED");
        behavior = claimNo -> new MockResponse().setResponseCode(503);

        for (int i = 0; i < 5; i++) {
            worker.poll();
            makeDue();
        }

        assertThat(event("CL-1").status()).isEqualTo("FAILED");
        assertThat(event("CL-1").failureType()).isEqualTo("EXHAUSTED");
        assertThat(event("CL-1").retryCount()).isEqualTo(3);
        assertThat(requestIds).hasSize(3);
    }

    @Test
    void 잘못된_요청은_바로_FAILED가_되고_다른_이벤트는_계속_처리한다() {
        insertClaimWithEvent("CL-BAD", "RECEIVED");
        insertClaimWithEvent("CL-GOOD", "RECEIVED");
        behavior = claimNo -> claimNo.equals("CL-BAD")
                ? new MockResponse().setResponseCode(422) : HospitalClientTest.json(claimNo);

        worker.poll();

        assertThat(event("CL-BAD").status()).isEqualTo("FAILED");
        assertThat(event("CL-BAD").failureType()).isEqualTo("REJECTED");
        assertThat(event("CL-GOOD").status()).isEqualTo("DONE");
    }

    @Test
    void 워커_두_개가_동시에_돌아도_이벤트마다_한_번만_요청한다() throws Exception {
        for (int i = 0; i < 10; i++) {
            insertClaimWithEvent("CL-" + i, "RECEIVED");
        }
        CyclicBarrier barrier = new CyclicBarrier(2);

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            List<Future<?>> workers = List.of(executor.submit(() -> pollTogether(barrier)),
                    executor.submit(() -> pollTogether(barrier)));
            for (Future<?> future : workers) {
                future.get();
            }
        }

        assertThat(requestIds).hasSize(10).doesNotHaveDuplicates();
        assertThat(hospitalDocuments()).isEqualTo(10);
    }

    @Test
    void 맡은_시간이_지나_다른_워커가_가져가면_늦은_결과는_저장하지_않는다() {
        insertClaimWithEvent("CL-1", "RECEIVED");
        OutboxEvent slow = store.findDue().get(0);
        assertThat(store.acquire(slow)).isTrue();
        assertThat(store.findDue()).isEmpty();

        makeDue(); // 맡은 시간이 지난 상황
        worker.poll();
        assertThat(event("CL-1").status()).isEqualTo("DONE");

        assertThatThrownBy(() -> store.complete(slow.acquired(),
                new HospitalDocumentRequested("CL-1", DocumentType.DIAGNOSIS))).isInstanceOf(LeaseLostException.class);
        assertThat(hospitalDocuments()).isEqualTo(1);
    }

    private Void pollTogether(CyclicBarrier barrier) throws Exception {
        barrier.await();
        worker.poll();
        return null;
    }

    private void insertClaimWithEvent(String claimNo, String status) {
        jdbcClient.sql("""
                        INSERT INTO claim (claim_no, policy_id, status, claim_amount, approved_amount)
                        VALUES (:claimNo, 1, :status, 500000, 450000)
                        """)
                .param("claimNo", claimNo).param("status", status).update();
        jdbcClient.sql("""
                        INSERT INTO outbox_event (request_id, aggregate_id, event_type, payload)
                        SELECT :requestId, id, 'HOSPITAL_DOCUMENT_REQUESTED', :payload FROM claim WHERE claim_no = :claimNo
                        """)
                .param("requestId", UUID.randomUUID().toString())
                .param("payload", "{\"claimNo\":\"%s\",\"docType\":\"DIAGNOSIS\"}".formatted(claimNo))
                .param("claimNo", claimNo).update();
    }

    private void makeDue() {
        jdbcClient.sql("UPDATE outbox_event SET next_retry_at = TIMESTAMP '2000-01-01 00:00:00'").update();
    }

    private EventRow event(String claimNo) {
        return jdbcClient.sql("""
                        SELECT e.status, e.failure_type, e.retry_count, e.last_error
                        FROM outbox_event e JOIN claim c ON c.id = e.aggregate_id WHERE c.claim_no = :claimNo
                        """)
                .param("claimNo", claimNo).query(EventRow.class).single();
    }

    private int hospitalDocuments() {
        return jdbcClient.sql("SELECT COUNT(*) FROM claim_document WHERE source = 'HOSPITAL'")
                .query(Integer.class).single();
    }

    record EventRow(String status, String failureType, int retryCount, String lastError) {
    }
}
