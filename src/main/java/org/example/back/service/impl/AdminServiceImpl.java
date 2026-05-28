package org.example.back.service.impl;

import lombok.RequiredArgsConstructor;
import org.example.back.common.ResultCode;
import org.example.back.common.exception.BizException;
import org.example.back.domain.entity.AuditLog;
import org.example.back.domain.entity.Blog;
import org.example.back.domain.entity.Recipe;
import org.example.back.domain.entity.Report;
import org.example.back.repository.AuditLogRepository;
import org.example.back.repository.BlogRepository;
import org.example.back.repository.RecipeRepository;
import org.example.back.repository.ReportRepository;
import org.example.back.service.AdminService;
import org.example.back.service.BlogSearchService;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AdminServiceImpl implements AdminService {

    private final BlogRepository blogRepository;
    private final RecipeRepository recipeRepository;
    private final ReportRepository reportRepository;
    private final AuditLogRepository auditLogRepository;
    private final BlogSearchService blogSearchService;

    @Override
    @Transactional(readOnly = true)
    public List<Object> pendingAudits(String type, int page, int size) {
        if ("RECIPE".equalsIgnoreCase(type)) {
            return recipeRepository.findByStatusOrderByCreatedAtDesc(0, PageRequest.of(page, size)).stream().map(x -> (Object) x).toList();
        }
        return blogRepository.findByStatusOrderByCreatedAtDesc(0, PageRequest.of(page, size)).stream().map(x -> (Object) x).toList();
    }

    @Override
    @Transactional
    public void approve(String type, Long id, Long operatorId) {
        updateStatus(type, id, operatorId, 1, "APPROVE", null);
    }

    @Override
    @Transactional
    public void reject(String type, Long id, Long operatorId, String note) {
        updateStatus(type, id, operatorId, 2, "REJECT", note);
    }

    @Override
    @Transactional
    public void hide(String type, Long id, Long operatorId, String note) {
        updateStatus(type, id, operatorId, 3, "HIDE", note);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Report> pendingReports(int page, int size) {
        return reportRepository.findByStatusOrderByCreatedAtDesc(0, PageRequest.of(page, size));
    }

    @Override
    @Transactional
    public void resolveReport(Long reportId, Long operatorId, String note) {
        Report report = reportRepository.findById(reportId).orElseThrow(() -> new BizException(ResultCode.NOT_FOUND, "举报不存在"));
        report.setStatus(2);
        report.setHandledBy(operatorId);
        report.setHandleNote(note);
        report.setHandledAt(LocalDateTime.now());
        reportRepository.save(report);
    }

    @Override
    @Transactional
    public void rejectReport(Long reportId, Long operatorId, String note) {
        Report report = reportRepository.findById(reportId).orElseThrow(() -> new BizException(ResultCode.NOT_FOUND, "举报不存在"));
        report.setStatus(1);
        report.setHandledBy(operatorId);
        report.setHandleNote(note);
        report.setHandledAt(LocalDateTime.now());
        reportRepository.save(report);
    }

    private void updateStatus(String type, Long id, Long operatorId, int targetStatus, String action, String note) {
        if ("RECIPE".equalsIgnoreCase(type)) {
            Recipe recipe = recipeRepository.findById(id).orElseThrow(() -> new BizException(ResultCode.NOT_FOUND, "食谱不存在"));
            recipe.setStatus(targetStatus);
            recipe.setStatusReason(note);
            recipeRepository.save(recipe);
            saveAudit(type, id, operatorId, action, note);
            return;
        }
        Blog blog = blogRepository.findById(id).orElseThrow(() -> new BizException(ResultCode.NOT_FOUND, "blog 不存在"));
        blog.setStatus(targetStatus);
        blog.setStatusReason(note);
        blogRepository.save(blog);
        blogSearchService.sync(blog);
        saveAudit(type, id, operatorId, action, note);
    }

    private void saveAudit(String type, Long id, Long operatorId, String action, String note) {
        AuditLog log = new AuditLog();
        log.setTargetType(type.toUpperCase());
        log.setTargetId(id);
        log.setOperatorId(operatorId);
        log.setAction(action);
        log.setNote(note);
        auditLogRepository.save(log);
    }
}
