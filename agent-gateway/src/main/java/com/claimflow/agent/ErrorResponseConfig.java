package com.claimflow.agent;

import java.io.IOException;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.Module;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.module.SimpleModule;

/**
 * MCP 라이브러리는 요청 형식이 깨져 있으면 예외 객체를 그대로 JSON으로 바꿔 응답한다.
 * 그러면 내부 클래스 이름과 스택 트레이스가 밖으로 나가므로, 예외는 항상 정해진 문장으로만 내보낸다. 자세한 원인은 로그에 남는다.
 */
@Configuration
class ErrorResponseConfig {

    @Bean
    Module hideExceptionDetails() {
        return new SimpleModule("hide-exception-details").addSerializer(Throwable.class, new JsonSerializer<>() {
            @Override
            public void serialize(Throwable value, JsonGenerator json, SerializerProvider serializers) throws IOException {
                json.writeStartObject();
                json.writeStringField("error", "요청을 처리할 수 없습니다. 요청 형식을 확인해 주세요.");
                json.writeEndObject();
            }
        });
    }
}
