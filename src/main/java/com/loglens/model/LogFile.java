package com.loglens.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** One uploaded log file and its ingestion summary. */
@Entity
@Table(name = "log_file")
public class LogFile {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String name;
    private String format;
    private LocalDateTime uploadedAt = LocalDateTime.now();
    private int totalLines;
    private int parsedLines;

    public LogFile() {}
    public LogFile(String name) { this.name = name; }

    public Long getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getFormat() { return format; }
    public void setFormat(String format) { this.format = format; }
    public LocalDateTime getUploadedAt() { return uploadedAt; }
    public int getTotalLines() { return totalLines; }
    public void setTotalLines(int totalLines) { this.totalLines = totalLines; }
    public int getParsedLines() { return parsedLines; }
    public void setParsedLines(int parsedLines) { this.parsedLines = parsedLines; }
}
