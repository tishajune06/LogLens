package com.loglens.service;

import com.loglens.model.LogEntry;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns raw text lines into {@link LogEntry} objects.
 * Supports two formats: application logs (Log4j / Logback / Spring style)
 * and HTTP access logs (Apache / Nginx combined format).
 */
@Component
public class LogParser {

    private static final Pattern APP = Pattern.compile(
            "^(\\d{4}-\\d{2}-\\d{2})[ T](\\d{2}:\\d{2}:\\d{2})(?:[.,]\\d+)?(?:Z|[+-]\\d{2}:?\\d{2})?\\s+"
                    + "(TRACE|DEBUG|INFO|WARN|WARNING|ERROR|FATAL)\\s+"
                    + "(?:\\[[^\\]]*\\]\\s+)?(?:([\\w.$]+)\\s+[-:]\\s+)?(.*)$");

    private static final Pattern ACCESS = Pattern.compile(
            "^(\\S+)\\s+\\S+\\s+\\S+\\s+\\[([^\\]]+)\\]\\s+\"(\\S+)\\s+(\\S+)(?:\\s+[^\"]*)?\"\\s+(\\d{3})\\s+(\\S+).*$");

    private static final DateTimeFormatter ACCESS_TIME =
            DateTimeFormatter.ofPattern("dd/MMM/yyyy:HH:mm:ss Z", Locale.ENGLISH);

    public Optional<LogEntry> parseLine(String line, int lineNumber) {
        Matcher m = APP.matcher(line);
        if (m.matches()) {
            LogEntry e = new LogEntry();
            e.setLineNumber(lineNumber);
            e.setTimestamp(LocalDateTime.parse(m.group(1) + "T" + m.group(2)));
            String level = m.group(3);
            e.setLevel(level.equals("WARNING") ? "WARN" : level);
            e.setSource(m.group(4));
            e.setMessage(m.group(5));
            return Optional.of(e);
        }
        m = ACCESS.matcher(line);
        if (m.matches()) {
            try {
                int status = Integer.parseInt(m.group(5));
                LogEntry e = new LogEntry();
                e.setLineNumber(lineNumber);
                e.setTimestamp(OffsetDateTime.parse(m.group(2), ACCESS_TIME).toLocalDateTime());
                e.setIp(m.group(1));
                e.setMethod(m.group(3));
                e.setPath(m.group(4).length() > 500 ? m.group(4).substring(0, 500) : m.group(4));
                e.setStatusCode(status);
                e.setLevel(status >= 500 ? "ERROR" : status >= 400 ? "WARN" : "INFO");
                e.setSource(null);
                e.setMessage(m.group(3) + " " + m.group(4) + " -> " + status);
                return Optional.of(e);
            } catch (RuntimeException ex) {
                return Optional.empty();
            }
        }
        return Optional.empty();
    }
}
