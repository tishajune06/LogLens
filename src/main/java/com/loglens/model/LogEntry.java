package com.loglens.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** A single parsed log record (application line or HTTP access line). */
@Entity
@Table(name = "log_entry", indexes = {
        @Index(name = "idx_entry_file", columnList = "fileId"),
        @Index(name = "idx_entry_file_level", columnList = "fileId,log_level")})
public class LogEntry {
    public static final int MAX_MESSAGE = 4000;

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long fileId;
    private int lineNumber;
    @Column(name = "log_time")
    private LocalDateTime timestamp;
    @Column(name = "log_level", length = 10)
    private String level;
    @Column(name = "log_source", length = 255)
    private String source;
    @Column(length = 45)
    private String ip;
    @Column(length = 10)
    private String method;
    @Column(length = 500)
    private String path;
    private Integer statusCode;
    @Column(name = "log_message", length = MAX_MESSAGE)
    private String message;

    /** Stack-trace / continuation lines are appended to the previous entry. */
    public void appendContinuation(String line) {
        if (message == null) message = "";
        if (message.length() + line.length() + 1 < MAX_MESSAGE) message += "\n" + line;
    }

    public Long getId() { return id; }
    public Long getFileId() { return fileId; }
    public void setFileId(Long fileId) { this.fileId = fileId; }
    public int getLineNumber() { return lineNumber; }
    public void setLineNumber(int lineNumber) { this.lineNumber = lineNumber; }
    public LocalDateTime getTimestamp() { return timestamp; }
    public void setTimestamp(LocalDateTime timestamp) { this.timestamp = timestamp; }
    public String getLevel() { return level; }
    public void setLevel(String level) { this.level = level; }
    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }
    public String getIp() { return ip; }
    public void setIp(String ip) { this.ip = ip; }
    public String getMethod() { return method; }
    public void setMethod(String method) { this.method = method; }
    public String getPath() { return path; }
    public void setPath(String path) { this.path = path; }
    public Integer getStatusCode() { return statusCode; }
    public void setStatusCode(Integer statusCode) { this.statusCode = statusCode; }
    public String getMessage() { return message; }
    public void setMessage(String message) {
        this.message = message != null && message.length() > MAX_MESSAGE ? message.substring(0, MAX_MESSAGE) : message;
    }
}
