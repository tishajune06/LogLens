package com.loglens.service;

import com.loglens.model.Analysis;
import com.loglens.model.Analysis.Anomaly;
import com.loglens.model.Analysis.Count;
import com.loglens.model.Analysis.Point;
import com.loglens.model.LogEntry;
import com.loglens.model.LogFile;
import com.loglens.repo.LogEntryRepository;
import com.loglens.repo.LogFileRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
public class LogService {

    private static final List<String> LEVELS = List.of("TRACE", "DEBUG", "INFO", "WARN", "ERROR", "FATAL");
    private static final int BATCH = 1000;

    private final LogEntryRepository entries;
    private final LogFileRepository files;
    private final LogParser parser;

    public LogService(LogEntryRepository entries, LogFileRepository files, LogParser parser) {
        this.entries = entries;
        this.files = files;
        this.parser = parser;
    }

    // ---------------------------------------------------------------- ingestion

    @Transactional
    public LogFile ingest(String name, InputStream in) throws IOException {
        LogFile lf = files.save(new LogFile(name == null || name.isBlank() ? "upload.log" : name));
        List<LogEntry> batch = new ArrayList<>();
        LogEntry pending = null;
        int total = 0, parsed = 0;
        boolean access = false;

        try (BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                total++;
                if (line.isBlank()) continue;
                Optional<LogEntry> parsedLine = parser.parseLine(line, total);
                if (parsedLine.isPresent()) {
                    if (pending != null) batch.add(pending);
                    pending = parsedLine.get();
                    pending.setFileId(lf.getId());
                    if (pending.getIp() != null) access = true;
                    parsed++;
                    if (batch.size() >= BATCH) { entries.saveAll(batch); batch.clear(); }
                } else if (pending != null) {
                    pending.appendContinuation(line.stripTrailing()); // stack traces etc.
                }
            }
        }
        if (parsed == 0) throw new IllegalArgumentException(
                "No recognisable log lines found. Supported: Log4j/Logback style and Apache/Nginx access logs.");
        if (pending != null) batch.add(pending);
        entries.saveAll(batch);

        lf.setTotalLines(total);
        lf.setParsedLines(parsed);
        lf.setFormat(access ? "HTTP access log" : "Application log");
        return files.save(lf);
    }

    public List<LogFile> listFiles() { return files.findAllByOrderByUploadedAtDesc(); }

    public LogFile getFile(Long id) {
        return files.findById(id).orElseThrow(() -> new NoSuchElementException("Log file " + id + " not found"));
    }

    @Transactional
    public void delete(Long id) {
        getFile(id);
        entries.deleteByFileId(id);
        files.deleteById(id);
    }

    // ---------------------------------------------------------------- search

    @Transactional(readOnly = true)
    public Page<LogEntry> search(Long id, String level, String q, int page, int size) {
        return entries.search(id, norm(level), q == null ? "" : q.trim(),
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 200)));
    }

    @Transactional(readOnly = true)
    public String exportCsv(Long id, String level, String q) {
        StringBuilder sb = new StringBuilder("line,time,level,source,ip,status,message\n");
        for (LogEntry e : entries.searchAll(id, norm(level), q == null ? "" : q.trim())) {
            sb.append(e.getLineNumber()).append(',')
              .append(e.getTimestamp()).append(',')
              .append(e.getLevel()).append(',')
              .append(csv(e.getSource())).append(',')
              .append(csv(e.getIp())).append(',')
              .append(e.getStatusCode() == null ? "" : e.getStatusCode()).append(',')
              .append(csv(e.getMessage())).append('\n');
        }
        return sb.toString();
    }

    private static String norm(String level) { return level == null ? "" : level.trim().toUpperCase(); }

    private static String csv(String s) {
        if (s == null) return "";
        return "\"" + s.replace("\"", "\"\"").replace("\r", " ").replace("\n", " | ") + "\"";
    }

    // ---------------------------------------------------------------- analysis

    @Transactional(readOnly = true)
    public Analysis analyze(Long id) {
        LogFile lf = getFile(id);
        List<LogEntry> es = entries.findByFileId(id);
        long total = es.size();

        Map<String, Long> levels = new LinkedHashMap<>();
        LEVELS.forEach(l -> levels.put(l, 0L));
        es.forEach(e -> levels.merge(e.getLevel(), 1L, Long::sum));
        long errors = levels.get("ERROR") + levels.get("FATAL");
        long warnings = levels.get("WARN");
        double errorRate = total == 0 ? 0 : round1(errors * 100.0 / total);

        // ---- timeline, bucket size adapts to the time span of the file
        LocalDateTime min = es.stream().map(LogEntry::getTimestamp).min(Comparator.naturalOrder()).orElse(LocalDateTime.now());
        LocalDateTime max = es.stream().map(LogEntry::getTimestamp).max(Comparator.naturalOrder()).orElse(min);
        Duration span = Duration.between(min, max);
        ChronoUnit unit = span.toHours() <= 3 ? ChronoUnit.MINUTES : span.toDays() <= 3 ? ChronoUnit.HOURS : ChronoUnit.DAYS;
        TreeMap<LocalDateTime, long[]> buckets = new TreeMap<>();
        for (LogEntry e : es) {
            long[] b = buckets.computeIfAbsent(e.getTimestamp().truncatedTo(unit), k -> new long[3]);
            b[0]++;
            if (isError(e)) b[1]++; else if ("WARN".equals(e.getLevel())) b[2]++;
        }
        List<Point> timeline = buckets.entrySet().stream()
                .map(en -> new Point(en.getKey().toString(), en.getValue()[0], en.getValue()[1], en.getValue()[2]))
                .toList();

        // ---- rankings
        List<Count> topErrors = top(es.stream().filter(LogService::isError).map(e -> signature(e)), 8);
        List<Count> topSources = top(es.stream().map(LogEntry::getSource), 8);
        List<Count> topIps = top(es.stream().map(LogEntry::getIp), 8);
        List<Count> topPaths = top(es.stream().map(LogEntry::getPath).filter(Objects::nonNull)
                .map(p -> p.replaceAll("\\?.*$", "").replaceAll("/\\d+", "/{id}")), 8);
        List<Count> statusCodes = top(es.stream().map(LogEntry::getStatusCode).filter(Objects::nonNull)
                .map(String::valueOf), 8);

        List<Anomaly> anomalies = detectAnomalies(es, buckets, unit, errors, errorRate, topErrors);

        long highs = anomalies.stream().filter(a -> a.severity().equals("HIGH")).count();
        double warnRate = total == 0 ? 0 : warnings * 100.0 / total;
        int health = (int) Math.max(0, Math.round(100 - errorRate * 2.5 - warnRate * 0.4 - highs * 6
                - (anomalies.size() - highs) * 2));
        String label = health >= 85 ? "Healthy" : health >= 60 ? "Needs attention" : "Critical";

        return new Analysis(lf, total, errors, warnings, errorRate, health, label,
                min.toString(), max.toString(), unit.name().toLowerCase(),
                levels, timeline, topErrors, topSources, topIps, topPaths, statusCodes, anomalies);
    }

    private List<Anomaly> detectAnomalies(List<LogEntry> es, TreeMap<LocalDateTime, long[]> buckets,
                                          ChronoUnit unit, long errors, double errorRate, List<Count> topErrors) {
        List<Anomaly> out = new ArrayList<>();

        // 1. error spikes: bucket error count above mean + 2 standard deviations
        if (buckets.size() >= 5) {
            double mean = buckets.values().stream().mapToLong(b -> b[1]).average().orElse(0);
            double var = buckets.values().stream().mapToDouble(b -> Math.pow(b[1] - mean, 2)).average().orElse(0);
            double limit = mean + 2 * Math.sqrt(var);
            buckets.entrySet().stream()
                    .filter(en -> en.getValue()[1] >= 5 && en.getValue()[1] > limit)
                    .sorted((a, b) -> Long.compare(b.getValue()[1], a.getValue()[1]))
                    .limit(3)
                    .forEach(en -> out.add(new Anomaly("HIGH", "Error spike at " + en.getKey().toString().replace('T', ' '),
                            en.getValue()[1] + " errors in one " + unit.name().toLowerCase().replaceAll("s$", "")
                                    + " (normal is about " + Math.round(mean) + ")")));
        }

        // 2. brute force: many 401/403 from one IP
        es.stream().filter(e -> e.getIp() != null && e.getStatusCode() != null
                        && (e.getStatusCode() == 401 || e.getStatusCode() == 403))
                .collect(Collectors.groupingBy(LogEntry::getIp, Collectors.counting()))
                .entrySet().stream().filter(en -> en.getValue() >= 10)
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed()).limit(3)
                .forEach(en -> out.add(new Anomaly("HIGH", "Possible brute-force from " + en.getKey(),
                        en.getValue() + " unauthorised or forbidden responses from this address")));

        // 3. scanning: many 404 from one IP
        es.stream().filter(e -> e.getIp() != null && Objects.equals(e.getStatusCode(), 404))
                .collect(Collectors.groupingBy(LogEntry::getIp, Collectors.counting()))
                .entrySet().stream().filter(en -> en.getValue() >= 20)
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed()).limit(2)
                .forEach(en -> out.add(new Anomaly("MEDIUM", "Possible path scanning from " + en.getKey(),
                        en.getValue() + " requests for pages that do not exist")));

        // 4. overall error rate
        if (errorRate >= 10)
            out.add(new Anomaly("MEDIUM", "High error rate", errorRate + "% of all entries are errors"));

        // 5. one failure dominates
        if (!topErrors.isEmpty() && errors >= 10 && topErrors.get(0).count() * 100.0 / errors >= 40)
            out.add(new Anomaly("MEDIUM", "One failure dominates",
                    "\"" + abbreviate(topErrors.get(0).key(), 70) + "\" makes up "
                            + Math.round(topErrors.get(0).count() * 100.0 / errors) + "% of all errors"));
        return out;
    }

    // ---------------------------------------------------------------- helpers

    private static boolean isError(LogEntry e) { return "ERROR".equals(e.getLevel()) || "FATAL".equals(e.getLevel()); }

    /** Collapses numbers and ids so that similar errors group together. */
    static String signature(LogEntry e) {
        String m = e.getMessage() == null ? "(no message)" : e.getMessage().split("\n", 2)[0];
        m = m.replaceAll("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}", "<uuid>")
             .replaceAll("/\\d+", "/{id}")
             .replaceAll("\\b\\d{4,}\\b", "#");
        return abbreviate(m, 120);
    }

    private static String abbreviate(String s, int n) { return s.length() <= n ? s : s.substring(0, n - 1) + "…"; }

    private static double round1(double v) { return Math.round(v * 10.0) / 10.0; }

    private static List<Count> top(Stream<String> s, int n) {
        return s.filter(Objects::nonNull)
                .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()))
                .entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .limit(n).map(en -> new Count(en.getKey(), en.getValue())).toList();
    }
}
