package com.loglens.web;

import com.loglens.model.Analysis;
import com.loglens.model.LogEntry;
import com.loglens.model.LogFile;
import com.loglens.service.LogService;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

@RestController
@RequestMapping("/api")
public class LogController {

    private static final Map<String, String> SAMPLES = Map.of(
            "application", "samples/application.log",
            "access", "samples/access.log");

    private final LogService service;

    public LogController(LogService service) { this.service = service; }

    public record PageResult(List<LogEntry> content, long total, int page, int pages) {}

    @PostMapping("/files")
    public LogFile upload(@RequestParam("file") MultipartFile file) throws IOException {
        if (file.isEmpty()) throw new IllegalArgumentException("The uploaded file is empty.");
        return service.ingest(file.getOriginalFilename(), file.getInputStream());
    }

    @PostMapping("/samples/{name}")
    public LogFile loadSample(@PathVariable String name) throws IOException {
        String path = SAMPLES.get(name);
        if (path == null) throw new NoSuchElementException("Unknown sample: " + name);
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            return service.ingest(name + "-sample.log", in);
        }
    }

    @GetMapping("/files")
    public List<LogFile> files() { return service.listFiles(); }

    @DeleteMapping("/files/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/files/{id}/analysis")
    public Analysis analysis(@PathVariable Long id) { return service.analyze(id); }

    @GetMapping("/files/{id}/logs")
    public PageResult logs(@PathVariable Long id,
                           @RequestParam(defaultValue = "") String level,
                           @RequestParam(defaultValue = "") String q,
                           @RequestParam(defaultValue = "0") int page,
                           @RequestParam(defaultValue = "25") int size) {
        service.getFile(id);
        Page<LogEntry> p = service.search(id, level, q, page, size);
        return new PageResult(p.getContent(), p.getTotalElements(), p.getNumber(), p.getTotalPages());
    }

    @GetMapping("/files/{id}/export")
    public ResponseEntity<String> export(@PathVariable Long id,
                                         @RequestParam(defaultValue = "") String level,
                                         @RequestParam(defaultValue = "") String q) {
        LogFile f = service.getFile(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + f.getName() + ".csv\"")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(service.exportCsv(id, level, q));
    }
}
