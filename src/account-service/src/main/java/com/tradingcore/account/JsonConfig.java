package com.tradingcore.account;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.cfg.CoercionAction;
import com.fasterxml.jackson.databind.cfg.CoercionInputShape;
import com.fasterxml.jackson.databind.deser.std.StdScalarDeserializer;
import com.fasterxml.jackson.databind.type.LogicalType;
import com.tradingcore.account.model.ApiUuid;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.util.UUID;

@Configuration
class JsonConfig {

    @Bean
    Jackson2ObjectMapperBuilderCustomizer enforceOpenApiTypes() {
        return builder -> {
            builder.postConfigurer(mapper -> mapper.coercionConfigFor(LogicalType.Float)
                    .setCoercion(CoercionInputShape.String, CoercionAction.Fail));
            builder.deserializerByType(UUID.class, new StdScalarDeserializer<UUID>(UUID.class) {
                @Override
                public UUID deserialize(JsonParser parser, DeserializationContext context) throws IOException {
                    String value = parser.getValueAsString();
                    if (value == null) {
                        return (UUID) context.handleUnexpectedToken(UUID.class, parser);
                    }
                    try {
                        return ApiUuid.parse(value);
                    } catch (IllegalArgumentException ex) {
                        throw context.weirdStringException(value, UUID.class, ex.getMessage());
                    }
                }
            });
        };
    }
}
