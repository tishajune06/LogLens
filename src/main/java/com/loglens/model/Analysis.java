package com.loglens.model;

import java.util.List;
import java.util.Map;

/** Everything the dashboard needs for one file, computed in a single call. */
public record Analysis(
        LogFile file,
        long total,
        long errors,
        long warnings,
        double errorRate,
        int healthScore,
        String healthLabel,
        String firstTime,
        String lastTime,
        String bucket,
        Map<String, Long> levels,
        List<Point> timeline,
        List<Count> topErrors,
        List<Count> topSources,
        List<Count> topIps,
        List<Count> topPaths,
        List<Count> statusCodes,
        List<Anomaly> anomalies) {

    public record Count(String key, long count) {}
    public record Point(String time, long total, long errors, long warnings) {}
    public record Anomaly(String severity, String title, String detail) {}
}
