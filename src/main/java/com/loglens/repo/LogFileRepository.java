package com.loglens.repo;

import com.loglens.model.LogFile;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface LogFileRepository extends JpaRepository<LogFile, Long> {
    List<LogFile> findAllByOrderByUploadedAtDesc();
}
