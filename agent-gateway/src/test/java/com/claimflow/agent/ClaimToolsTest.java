package com.claimflow.agent;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;

/** AI 비서와 같은 방식(공식 MCP 클라이언트)으로 접속해 확인한다. claim-api는 가짜 서버로 대신한다. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = "claim-api.read-timeout=2s")
@ExtendWith(OutputCaptureExtension.class)
class ClaimToolsTest {

    private static final String TOKEN = "cfa_test-token";
    private static final MockWebServer claimApi = new MockWebServer();

    @LocalServerPort
    int port;
    private McpSyncClient client;

    @DynamicPropertySource
    static void claimApiAddress(DynamicPropertyRegistry registry) throws IOException {
        claimApi.start();
        registry.add("claim-api.base-url", () -> "http://localhost:" + claimApi.getPort());
    }

    @AfterAll
    static void stopClaimApi() throws IOException {
        claimApi.shutdown();
    }

    @BeforeEach
    void connect() {
        client = McpClient.sync(HttpClientStreamableHttpTransport.builder("http://localhost:" + port)
                .customizeRequest(request -> request.header("Authorization", "Bearer " + TOKEN)).build()).build();
        client.initialize();
    }

    @AfterEach
    void disconnect() {
        client.close();
    }

    @Test
    void 조회_기능_두_개만_있고_모두_읽기_전용이라고_알린다() {
        assertThat(client.listTools().tools())
                .allSatisfy(tool -> {
                    assertThat(tool.annotations().readOnlyHint()).isTrue();
                    assertThat(tool.annotations().destructiveHint()).isFalse();
                })
                .extracting(tool -> tool.name()).containsExactlyInAnyOrder("get_my_claims", "get_claim_status");
        assertThat(client.getServerCapabilities().resources()).isNull();
        assertThat(client.getServerInstructions()).contains("조회만 할 수 있고");
    }

    @Test
    void 목록을_우리말로_바꾸고_받은_토큰을_그대로_전달한다() throws Exception {
        reply(200, """
                {"success": true, "data": {"items": [{"claimNo": "CL-20261230-000001", "policyId": 1,
                "status": "UNDER_REVIEW", "claimAmount": 184300, "approvedAmount": null,
                "createdAt": "2026-12-30T10:50:11.123"}], "page": 2, "size": 20, "hasNext": true}}""");

        String text = call("get_my_claims", Map.of("page", 2), false);

        assertThat(text).contains("CL-20261230-000001", "심사 중", "184300", "2026-12-30 10:50", "\"hasNextPage\":true");
        RecordedRequest sent = sentRequest();
        assertThat(sent.getMethod()).isEqualTo("GET");
        assertThat(sent.getPath()).isEqualTo("/api/v1/claims?page=2");
        assertThat(sent.getHeader("Authorization")).isEqualTo("Bearer " + TOKEN);
    }

    @Test
    void 페이지를_생략하면_첫_페이지를_조회한다() throws Exception {
        reply(200, "{\"data\": {\"items\": [], \"page\": 0, \"hasNext\": false}}");

        call("get_my_claims", Map.of(), false);

        assertThat(sentRequest().getPath()).isEqualTo("/api/v1/claims?page=0");
    }

    @Test
    void 상세는_진행_과정과_사유를_알려_주고_고객의_개인정보는_빼고_보낸다() throws Exception {
        reply(200, """
                {"success": true, "data": {"claimNo": "CL-20261230-000001", "status": "DOC_REQUESTED",
                "claimAmount": 184300, "approvedAmount": null, "createdAt": "2026-12-30T10:50:11.123",
                "customer": {"name": "김*상", "rrn": "900230-1******", "phone": "010-****-0001"},
                "canSubmitDocument": true,
                "documents": [{"docType": "DIAGNOSIS", "source": "HOSPITAL", "receivedAt": "2026-12-30T10:51:00"}],
                "history": [{"status": "RECEIVED", "reason": null, "changedAt": "2026-12-30T10:50:11.123"},
                {"status": "DOC_REQUESTED", "reason": "영수증이 필요합니다", "changedAt": "2026-12-30T11:00:00"}]}}""");

        String text = call("get_claim_status", Map.of("claimNo", " cl-20261230-000001 "), false);

        assertThat(text).contains("서류 보완 요청", "진단서", "ClaimFlow 화면에서 제출",
                "\"messageFromReviewer\":\"영수증이 필요합니다\"", "\"customerCanSubmitDocument\":true");
        assertThat(text).doesNotContain("김*상", "900230", "010-");
        assertThat(sentRequest().getPath()).isEqualTo("/api/v1/claims/CL-20261230-000001");
    }

    @ParameterizedTest
    @CsvSource({
            "401, 토큰이 만료되었거나 폐기되었습니다",
            "404, 청구를 찾을 수 없습니다",
            "429, 1분 뒤에 다시",
            "403, 지금은 청구 정보를 조회할 수 없습니다",
            "500, 지금은 청구 정보를 조회할 수 없습니다",
    })
    void 조회에_실패하면_고객에게_설명할_수_있는_이유를_알려_준다(int status, String expected) throws Exception {
        reply(status, "{\"success\": false, \"error\": {\"code\": \"X\", \"message\": \"ORA-00942 내부 정보\"}}");

        assertThat(call("get_claim_status", Map.of("claimNo", "CL-20261230-000001"), true))
                .contains(expected).doesNotContain("ORA-00942");
        sentRequest();
    }

    @Test
    void claim_api가_응답하지_않으면_기다리다_포기하고_토큰을_로그에_남기지_않는다(CapturedOutput output) throws Exception {
        claimApi.enqueue(new MockResponse().setHeadersDelay(5, TimeUnit.SECONDS));

        assertThat(call("get_my_claims", Map.of(), true)).contains("지금은 청구 정보를 조회할 수 없습니다")
                .doesNotContain("localhost");

        sentRequest();
        assertThat(output).contains("claim-api를 조회하지 못했습니다").doesNotContain(TOKEN);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "1", "CL-20261230-000001/documents", "../policies", "CL-20261230-000001?x=1"})
    void 형식이_다른_청구번호는_claim_api로_보내지_않는다(String claimNo) {
        int before = claimApi.getRequestCount();

        assertThat(call("get_claim_status", Map.of("claimNo", claimNo), true)).contains("형식입니다");

        assertThat(claimApi.getRequestCount()).isEqualTo(before);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "Basic abc", "Bearer  "})
    void 토큰이_없으면_401이다(String authorization) throws Exception {
        HttpResponse<String> response = send(authorization, "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}");

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.headers().firstValue("WWW-Authenticate")).contains("Bearer");
        assertThat(response.body()).doesNotContain("get_my_claims");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\",\"params\":{\"name\":\"get_my_claims\",\"arguments\":5}}",
            "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"server/discover\"}",
            "JSON이 아닌 요청",
            "{}",
    })
    void 형식이_깨진_요청에_내부_정보를_알려_주지_않는다(String body) throws Exception {
        HttpResponse<String> response = send("Bearer " + TOKEN, body);

        assertThat(response.statusCode()).isGreaterThanOrEqualTo(400);
        assertThat(response.body()).doesNotContain("stackTrace", "java.", "io.modelcontextprotocol", ".java");
    }

    private HttpResponse<String> send(String authorization, String body) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/mcp"))
                .header("Content-Type", "application/json").header("Accept", "application/json, text/event-stream")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (!authorization.isEmpty()) {
            request.header("Authorization", authorization);
        }
        return HttpClient.newHttpClient().send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static void reply(int status, String body) {
        claimApi.enqueue(new MockResponse().setResponseCode(status)
                .setHeader("Content-Type", "application/json").setBody(body));
    }

    private static RecordedRequest sentRequest() throws InterruptedException {
        RecordedRequest request = claimApi.takeRequest(10, TimeUnit.SECONDS);
        assertThat(request).isNotNull();
        return request;
    }

    private String call(String tool, Map<String, Object> arguments, boolean error) {
        CallToolResult result = client.callTool(new CallToolRequest(tool, arguments));
        String text = ((TextContent) result.content().get(0)).text();
        assertThat(Boolean.TRUE.equals(result.isError())).as(text).isEqualTo(error);
        return text;
    }
}
