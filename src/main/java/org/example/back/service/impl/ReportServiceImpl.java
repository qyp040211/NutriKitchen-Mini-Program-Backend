package org.example.back.service.impl;

import lombok.RequiredArgsConstructor;
import org.example.back.domain.entity.Report;
import org.example.back.repository.ReportRepository;
import org.example.back.service.ReportService;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ReportServiceImpl implements ReportService {

    private final ReportRepository reportRepository;

    @Override
    @Transactional
    public Report create(Long userId, String targetType, Long targetId, String reasonType, String description, String evidenceJson) {

        if (evidenceJson == null || evidenceJson.trim().isEmpty()) {
            evidenceJson = null;
        }
    
        Report report = new Report();
        report.setReporterId(userId);
        report.setTargetType(targetType);
        report.setTargetId(targetId);
        report.setReasonType(reasonType);
        report.setDescription(description);
        report.setEvidenceJson(evidenceJson);
        report.setStatus(0);
        return reportRepository.save(report);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Report> myReports(Long userId, int page, int size) {
        return reportRepository.findByReporterIdOrderByCreatedAtDesc(userId, PageRequest.of(page, size));
    }
}
