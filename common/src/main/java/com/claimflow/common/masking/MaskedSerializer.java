package com.claimflow.common.masking;

import java.io.IOException;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.BeanProperty;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.ser.ContextualSerializer;
import com.fasterxml.jackson.databind.ser.std.StdSerializer;

/** @Masked 필드를 가려서 쓴다. Jackson이 필드마다 createContextual을 불러 주므로 그때 마스킹 종류를 알아낸다. */
class MaskedSerializer extends StdSerializer<String> implements ContextualSerializer {

    private final MaskType type;

    MaskedSerializer() {
        this(null);
    }

    private MaskedSerializer(MaskType type) {
        super(String.class);
        this.type = type;
    }

    @Override
    public JsonSerializer<?> createContextual(SerializerProvider provider, BeanProperty property)
            throws JsonMappingException {
        Masked masked = property == null ? null : property.getAnnotation(Masked.class);
        if (masked == null) {
            // 종류를 모른 채 원본을 내보내지 않고 오류로 끝낸다.
            return provider.reportBadDefinition(String.class, "@Masked의 종류를 찾을 수 없습니다.");
        }
        return new MaskedSerializer(masked.type());
    }

    @Override
    public void serialize(String value, JsonGenerator generator, SerializerProvider provider) throws IOException {
        generator.writeString(type.mask(value));
    }
}
