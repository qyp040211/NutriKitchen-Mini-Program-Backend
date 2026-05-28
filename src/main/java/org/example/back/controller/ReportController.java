package org.example.back.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.Builder;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.example.back.common.Result;
import org.example.back.domain.entity.Report;
import org.example.back.service.ReportService;
import org.example.back.util.AuthContext;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/reports")
@RequiredArgsConstructor
@Validated
public class ReportController {

    private final ReportService reportService;

    @PostMapping
    public Result<ReportDto> create(HttpServletRequest request, @Valid @RequestBody CreateReportReq req) {
        Long userId = AuthContext.requireUserId(request);
        Report report = reportService.create(userId, req.getTargetType(), req.getTargetId(), req.getReasonType(), req.getDescription(), req.getEvidenceJson());
        return Result.ok(toDto(report));
    }

    @GetMapping("/me")
    public Result<List<ReportDto>> myReports(
            HttpServletRequest request,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size
    ) {
        Long userId = AuthContext.requireUserId(request);
        return Result.ok(reportService.myReports(userId, page, size).stream().map(this::toDto).toList());
    }

    private ReportDto toDto(Report report) {
        return ReportDto.builder()
                .id(report.getId())
                .reporterId(report.getReporterId())
                .targetType(report.getTargetType())
                .targetId(report.getTargetId())
                .reasonType(report.getReasonType())
                .description(report.getDescription())
                .evidenceJson(report.getEvidenceJson())
                .status(report.getStatus())
                .handledBy(report.getHandledBy())
                .handleNote(report.getHandleNote())
                .createdAt(report.getCreatedAt())
                .handledAt(report.getHandledAt())
                .build();
    }

    @Getter
    @Setter
    public static class CreateReportReq {
        @NotBlank
        private String targetType;
        private Long targetId;
        @NotBlank
        private String reasonType;
        private String description;
        private String evidenceJson;
    }

    @Getter
    @Builder
    public static class ReportDto {
        private Long id;
        private Long reporterId;
        private String targetType;
        private Long targetId;
        private String reasonType;
        private String description;
        private String evidenceJson;
        private Integer status;
        private Long handledBy;
        private String handleNote;
        private LocalDateTime createdAt;
        private LocalDateTime handledAt;
    }
}
