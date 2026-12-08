package com.loglens;

import com.loglens.model.LogEntry;
import com.loglens.service.LogParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LogParserTest {

    private final LogParser parser = new LogParser();

    @Test
    void parsesApplicationLog() {
        LogEntry e = parser.parseLine(
                "2026-03-04 10:15:32,123 ERROR [http-nio-8080-exec-1] com.shop.OrderService - Payment failed for order 4521", 7).orElseThrow();
        assertEquals("ERROR", e.getLevel());
        assertEquals("com.shop.OrderService", e.getSource());
        assertEquals("Payment failed for order 4521", e.getMessage());
        assertEquals(10, e.getTimestamp().getHour());
        assertEquals(7, e.getLineNumber());
    }

    @Test
    void normalisesWarningLevel() {
        LogEntry e = parser.parseLine("2026-03-04 10:15:32 WARNING Disk almost full", 1).orElseThrow();
        assertEquals("WARN", e.getLevel());
    }

    @Test
    void parsesAccessLogAndDerivesLevelFromStatus() {
        String line = "203.0.113.9 - - [04/Mar/2026:10:15:32 +0530] \"POST /login HTTP/1.1\" 401 512 \"-\" \"curl/8.0\"";
        LogEntry e = parser.parseLine(line, 3).orElseThrow();
        assertEquals("203.0.113.9", e.getIp());
        assertEquals(401, e.getStatusCode());
        assertEquals("WARN", e.getLevel());
        assertEquals("/login", e.getPath());

        LogEntry err = parser.parseLine(line.replace("401", "503"), 4).orElseThrow();
        assertEquals("ERROR", err.getLevel());
    }

    @Test
    void ignoresUnknownLines() {
        assertTrue(parser.parseLine("\tat com.shop.OrderService.pay(OrderService.java:42)", 1).isEmpty());
    }

    @Test
    void appendsContinuationLines() {
        LogEntry e = parser.parseLine("2026-03-04 10:15:32 ERROR boom", 1).orElseThrow();
        e.appendContinuation("\tat Foo.bar(Foo.java:1)");
        assertTrue(e.getMessage().contains("Foo.bar"));
    }
}
