# LogLens – Log Analyzer

A Spring Boot web application that ingests application and web-server logs, analyses them, and shows the result on a live dashboard.

## Features
- Upload (drag and drop) or load built-in demo logs
- Two formats: Log4j/Logback/Spring Boot lines and Apache/Nginx combined access logs
- Stack traces are attached to the error that produced them
- Severity breakdown, timeline with adaptive bucket size (minute / hour / day)
- Repeating errors grouped by signature (numbers and UUIDs collapsed)
- Anomaly detection: error spikes (mean + 2 standard deviations), brute-force logins, path scanning, high error rate, dominant failure
- Health score (0-100) per file
- Log explorer: filter by level, search text, pagination, CSV export
- Data persisted in an H2 file database, so uploads survive restarts

## Tech stack
Java 17, Spring Boot 3.2 (Web, Data JPA), H2, Maven, JUnit 5, plain HTML/CSS/JS, Chart.js, Canvas animation.

## Run
```
mvn spring-boot:run
```
Open http://localhost:8080 and click "Load application log" for an instant demo.
Run tests with `mvn test`. Build a jar with `mvn clean package` then `java -jar target/loglens-1.0.0.jar`.

## Architecture
```
Browser (index.html, app.js, Chart.js)
   |  REST / JSON
LogController  ->  LogService  ->  LogParser (regex, 2 formats)
                       |
        LogEntryRepository / LogFileRepository (Spring Data JPA)  ->  H2
```

## REST API
| Method | Endpoint | Purpose |
|---|---|---|
| POST | /api/files | upload a log file (multipart `file`) |
| POST | /api/samples/{application\|access} | load a built-in sample |
| GET | /api/files | list uploaded files |
| DELETE | /api/files/{id} | delete file and entries |
| GET | /api/files/{id}/analysis | full analysis (KPIs, timeline, rankings, anomalies) |
| GET | /api/files/{id}/logs?level=&q=&page=&size= | filtered, paginated entries |
| GET | /api/files/{id}/export?level=&q= | CSV export |

## Anomaly rules
| Rule | Condition |
|---|---|
| Error spike | bucket errors >= 5 and > mean + 2 sigma |
| Brute force | >= 10 responses with 401/403 from one IP |
| Path scanning | >= 20 responses with 404 from one IP |
| High error rate | errors >= 10% of entries |
| Dominant failure | one error signature >= 40% of errors |

Health = 100 - 2.5 x error% - 0.4 x warn% - 6 per HIGH anomaly - 2 per other anomaly.

## Possible future work
Real-time tail via WebSocket, more formats (JSON logs, syslog), user accounts, alert e-mails.
