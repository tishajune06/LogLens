package com.loglens;

import com.loglens.model.Analysis;
import com.loglens.model.LogFile;
import com.loglens.service.LogService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;

import java.io.InputStream;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:testdb")
class LogServiceTest {

    @Autowired LogService service;

    @Test
    void ingestsApplicationSampleAndDetectsSpike() throws Exception {
        try (InputStream in = new ClassPathResource("samples/application.log").getInputStream()) {
            LogFile f = service.ingest("app.log", in);
            assertTrue(f.getParsedLines() > 100);
            Analysis a = service.analyze(f.getId());
            assertEquals(f.getParsedLines(), a.total());
            assertTrue(a.errors() > 0);
            assertTrue(a.anomalies().stream().anyMatch(x -> x.title().startsWith("Error spike")));
        }
    }

    @Test
    void detectsBruteForceInAccessSample() throws Exception {
        try (InputStream in = new ClassPathResource("samples/access.log").getInputStream()) {
            LogFile f = service.ingest("access.log", in);
            Analysis a = service.analyze(f.getId());
            assertEquals("HTTP access log", f.getFormat());
            assertTrue(a.anomalies().stream().anyMatch(x -> x.title().contains("brute-force")));
        }
    }

    @Test
    void rejectsGarbage() {
        assertThrows(IllegalArgumentException.class,
                () -> service.ingest("x.txt", new java.io.ByteArrayInputStream("hello\nworld".getBytes())));
    }
}
