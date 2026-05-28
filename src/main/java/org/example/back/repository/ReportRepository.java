package org.example.back.repository;

import org.example.back.domain.entity.Report;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ReportRepository extends JpaRepository<Report, Long> {

    List<Report> findByReporterIdOrderByCreatedAtDesc(Long reporterId, Pageable pageable);

    List<Report> findByStatusOrderByCreatedAtDesc(Integer status, Pageable pageable);
}
