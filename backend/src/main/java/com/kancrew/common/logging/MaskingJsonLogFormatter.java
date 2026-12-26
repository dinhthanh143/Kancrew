package com.kancrew.common.logging;

import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kancrew.common.TraceIdFilter;
import org.springframework.boot.logging.structured.StructuredLogFormatter;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

public class MaskingJsonLogFormatter implements StructuredLogFormatter<ILoggingEvent> {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Override
    public String format(ILoggingEvent event) {
        Map<String, Object> record = new LinkedHashMap<>();
        record.put("timestamp", Instant.ofEpochMilli(event.getTimeStamp()).toString());
        record.put("level", event.getLevel() != null ? event.getLevel().toString() : "INFO");
        record.put("service", "kancrew-backend");
        record.put("logger", event.getLoggerName());
        record.put("thread", event.getThreadName());

        Map<String, String> mdc = event.getMDCPropertyMap();
        if (mdc != null && !mdc.isEmpty()) {
            String traceId = mdc.get(TraceIdFilter.TRACE_ID_KEY);
            if (traceId != null && !traceId.isBlank()) {
                record.put("traceId", traceId);
            }
        }

        record.put("message", LogMaskingUtil.mask(event.getFormattedMessage()));

        IThrowableProxy throwable = event.getThrowableProxy();
        if (throwable != null) {
            record.put("exception", LogMaskingUtil.mask(ThrowableProxyUtil.asString(throwable)));
        }

        try {
            return OBJECT_MAPPER.writeValueAsString(record) + System.lineSeparator();
        } catch (JsonProcessingException ex) {
            return "{\"level\":\"ERROR\",\"service\":\"kancrew-backend\",\"message\":\"Log serialization error\"}"
                    + System.lineSeparator();
        }
    }
}
