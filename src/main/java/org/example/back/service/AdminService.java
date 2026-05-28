package org.example.back.service;

import org.example.back.domain.entity.Report;

import java.util.List;

public interface AdminService {

    List<Object> pendingAudits(String type, int page, int size);

    void approve(String type, Long id, Long operatorId);

    void reject(String type, Long id, Long operatorId, String note);

    void hide(String type, Long id, Long operatorId, String note);

    List<Report> pendingReports(int page, int size);

    void resolveReport(Long reportId, Long operatorId, String note);

    void rejectReport(Long reportId, Long operatorId, String note);
}
