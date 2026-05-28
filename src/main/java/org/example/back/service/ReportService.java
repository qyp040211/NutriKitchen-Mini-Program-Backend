package org.example.back.service;

import org.example.back.domain.entity.Report;

import java.util.List;

public interface ReportService {

    Report create(Long userId, String targetType, Long targetId, String reasonType, String description, String evidenceJson);

    List<Report> myReports(Long userId, int page, int size);
}
