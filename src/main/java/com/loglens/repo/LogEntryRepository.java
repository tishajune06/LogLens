package com.loglens.repo;

import com.loglens.model.LogEntry;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface LogEntryRepository extends JpaRepository<LogEntry, Long> {

    List<LogEntry> findByFileId(Long fileId);

    String FILTER = "select e from LogEntry e where e.fileId = :fid "
            + "and (:level = '' or e.level = :level) "
            + "and (:q = '' or lower(e.message) like concat('%', lower(:q), '%')) "
            + "order by e.lineNumber";

    @Query(FILTER)
    Page<LogEntry> search(@Param("fid") Long fid, @Param("level") String level,
                          @Param("q") String q, Pageable pageable);

    @Query(FILTER)
    List<LogEntry> searchAll(@Param("fid") Long fid, @Param("level") String level, @Param("q") String q);

    @Modifying
    @Query("delete from LogEntry e where e.fileId = :fid")
    void deleteByFileId(@Param("fid") Long fid);
}
