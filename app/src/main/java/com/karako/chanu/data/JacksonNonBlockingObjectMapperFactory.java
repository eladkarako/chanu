package com.karako.chanu.data;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.deser.std.NumberDeserializers;
import com.fasterxml.jackson.databind.deser.std.StringDeserializer;

import java.io.IOException;
import java.util.Date;

/**
 * Lenient deserializers for the 4chan API. The API occasionally changes a field between a
 * number and a boolean/string; these deserializers keep older cached payloads readable.
 */
public class JacksonNonBlockingObjectMapperFactory {

    public JacksonNonBlockingObjectMapperFactory() {
    }

    public static class NonBlockingIntegerDeserializer extends JsonDeserializer<Integer> {
        private final JsonDeserializer<?> delegate = new NumberDeserializers.IntegerDeserializer(Integer.class, 0);

        @Override
        public Integer deserialize(JsonParser jp, DeserializationContext ctxt)
                throws IOException, JsonProcessingException {
            try {
                return (Integer) delegate.deserialize(jp, ctxt);
            } catch (JsonMappingException e) {
                try {
                    return jp.getBooleanValue() ? 1 : 0;
                } catch (Exception e2) {
                    return (Integer) delegate.getNullValue(ctxt);
                }
            } catch (Exception e) {
                return (Integer) delegate.getNullValue(ctxt);
            }
        }
    }

    public static class NonBlockingLongDeserializer extends JsonDeserializer<Long> {
        private final JsonDeserializer<?> delegate = new NumberDeserializers.LongDeserializer(Long.class, 0L);

        @Override
        public Long deserialize(JsonParser jp, DeserializationContext ctxt)
                throws IOException, JsonProcessingException {
            try {
                return (Long) delegate.deserialize(jp, ctxt);
            } catch (Exception e) {
                try {
                    return Long.parseLong(jp.getText().trim());
                } catch (Exception e2) {
                    return (Long) delegate.getNullValue(ctxt);
                }
            }
        }
    }

    public static class NonBlockingBooleanDeserializer extends JsonDeserializer<Boolean> {
        private final JsonDeserializer<?> delegate = new NumberDeserializers.BooleanDeserializer(Boolean.class, false);

        @Override
        public Boolean deserialize(JsonParser jp, DeserializationContext ctxt)
                throws IOException, JsonProcessingException {
            try {
                return (Boolean) delegate.deserialize(jp, ctxt);
            } catch (Exception e) {
                try {
                    return jp.getIntValue() != 0;
                } catch (Exception e2) {
                    return (Boolean) delegate.getNullValue(ctxt);
                }
            }
        }
    }

    public static class NonBlockingStringDeserializer extends JsonDeserializer<String> {
        private final JsonDeserializer<?> delegate = new StringDeserializer();

        @Override
        public String deserialize(JsonParser jp, DeserializationContext ctxt)
                throws IOException, JsonProcessingException {
            try {
                return (String) delegate.deserialize(jp, ctxt);
            } catch (Exception e) {
                try {
                    return jp.getText();
                } catch (Exception e2) {
                    return (String) delegate.getNullValue(ctxt);
                }
            }
        }
    }

    public static class NonBlockingDateDeserializer extends JsonDeserializer<Date> {
        @Override
        public Date deserialize(JsonParser jp, DeserializationContext ctxt)
                throws IOException, JsonProcessingException {
            try {
                if (jp.currentToken() == JsonToken.VALUE_NUMBER_INT
                        || jp.currentToken() == JsonToken.VALUE_NUMBER_FLOAT) {
                    long value = jp.getLongValue();
                    return new Date(value > 100_000_000_000L ? value : value * 1000L);
                }
                String text = jp.getText();
                if (text == null || text.trim().isEmpty()) {
                    return null;
                }
                long value = Long.parseLong(text.trim());
                return new Date(value > 100_000_000_000L ? value : value * 1000L);
            } catch (Exception e) {
                return null;
            }
        }
    }

    public ObjectMapper createObjectMapper() {
        return new ObjectMapper();
    }
}
