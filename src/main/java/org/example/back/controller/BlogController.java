package org.example.back.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.example.back.common.Result;
import org.example.back.common.ResultCode;
import org.example.back.common.exception.BizException;
import org.example.back.domain.entity.Blog;
import org.example.back.domain.entity.BlogCategory;
import org.example.back.domain.entity.Report;
import org.example.back.repository.BlogFavoriteRepository;
import org.example.back.repository.BlogLikeRepository;
import org.example.back.repository.BlogRepository;
import org.example.back.service.BlogService;
import org.example.back.service.ReportService;
import org.example.back.util.AuthContext;
import org.springframework.data.domain.PageRequest;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/blogs")
@RequiredArgsConstructor
@Validated
public class BlogController {

    private static final Integer APPROVED_STATUS = 1;

    private final BlogService blogService;
    private final BlogFavoriteRepository blogFavoriteRepository;
    private final BlogLikeRepository blogLikeRepository;
    private final BlogRepository blogRepository;
    private final ReportService reportService;

    @PostMapping
    public Result<BlogDto> create(HttpServletRequest request, @Valid @RequestBody CreateBlogReq req) {
        Long userId = AuthContext.requireUserId(request);
        Blog blog = blogService.create(userId, req.getTitle(), req.getContent(), req.getMediaJson(), req.getRecipeId(), req.getCategoryId());
        return Result.ok(toDto(blog));
    }

    @GetMapping("/categories")
    public Result<List<BlogCategoryDto>> categories() {
        return Result.ok(blogService.listCategories().stream().map(this::toCategoryDto).toList());
    }

    @GetMapping
    public Result<List<BlogDto>> list(
            @RequestParam(required = false) @Min(1) Integer categoryId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(1000) int size
    ) {
        return Result.ok(blogService.listApproved(categoryId, page, size).stream().map(this::toDto).toList());
    }

    @GetMapping("/authors/{authorId}")
    public Result<List<BlogDto>> listByAuthor(
            @PathVariable @Min(1) Long authorId,
            @RequestParam(required = false) @Min(1) Integer categoryId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(1000) int size
    ) {
        PageRequest pageable = PageRequest.of(page, size);
        List<Blog> blogs = (categoryId == null)
                ? blogRepository.findByAuthorIdAndStatusOrderByCreatedAtDesc(authorId, APPROVED_STATUS, pageable)
                : blogRepository.findByAuthorIdAndStatusAndCategoryIdOrderByCreatedAtDesc(authorId, APPROVED_STATUS, categoryId, pageable);
        return Result.ok(blogs.stream().map(this::toDto).toList());
    }

    @GetMapping("/{id}")
    public Result<BlogDto> detail(HttpServletRequest request, @PathVariable Long id) {
        Long userId = AuthContext.requireUserId(request);
        Blog blog = blogService.detail(id, userId);
        boolean isFavorited = blogFavoriteRepository.existsByBlogIdAndUserId(id, userId);
        boolean isLiked = blogLikeRepository.existsByBlogIdAndUserId(id, userId);
        return Result.ok(toDto(blog, isFavorited, isLiked));
    }

    @PostMapping("/{id}/report")
    public Result<ReportController.ReportDto> report(HttpServletRequest request, @PathVariable Long id, @Valid @RequestBody ReportReq req) {
        Long userId = AuthContext.requireUserId(request);
        Report report = reportService.create(userId, "BLOG", id, req.getReasonType(), req.getDescription(), req.getEvidenceJson());
        return Result.ok(ReportController.ReportDto.builder()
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
                .build());
    }

    @PostMapping("/{id}/like")
    public Result<LikeStatusDto> like(HttpServletRequest request, @PathVariable Long id) {
        Long userId = AuthContext.requireUserId(request);
        blogService.like(userId, id);
        Blog blog = blogRepository.findById(id).orElseThrow(() -> new BizException(ResultCode.NOT_FOUND, "blog 不存在"));
        boolean isLiked = blogLikeRepository.existsByBlogIdAndUserId(id, userId);
        return Result.ok(LikeStatusDto.builder()
                .likeCount(blog.getLikeCount())
                .isLiked(isLiked)
                .build());
    }

    @DeleteMapping("/{id}/like")
    public Result<LikeStatusDto> unlike(HttpServletRequest request, @PathVariable Long id) {
        Long userId = AuthContext.requireUserId(request);
        blogService.unlike(userId, id);
        Blog blog = blogRepository.findById(id).orElseThrow(() -> new BizException(ResultCode.NOT_FOUND, "blog 不存在"));
        boolean isLiked = blogLikeRepository.existsByBlogIdAndUserId(id, userId);
        return Result.ok(LikeStatusDto.builder()
                .likeCount(blog.getLikeCount())
                .isLiked(isLiked)
                .build());
    }

    @PostMapping("/{id}/favorite")
    public Result<FavoriteStatusDto> favorite(HttpServletRequest request, @PathVariable Long id) {
        Long userId = AuthContext.requireUserId(request);
        blogService.favorite(userId, id);
        Blog blog = blogRepository.findById(id).orElseThrow(() -> new BizException(ResultCode.NOT_FOUND, "blog 不存在"));
        boolean isFavorited = blogFavoriteRepository.existsByBlogIdAndUserId(id, userId);
        return Result.ok(FavoriteStatusDto.builder()
                .favoriteCount(blog.getFavoriteCount())
                .isFavorited(isFavorited)
                .build());
    }

    @DeleteMapping("/{id}/favorite")
    public Result<FavoriteStatusDto> unfavorite(HttpServletRequest request, @PathVariable Long id) {
        Long userId = AuthContext.requireUserId(request);
        blogService.unfavorite(userId, id);
        Blog blog = blogRepository.findById(id).orElseThrow(() -> new BizException(ResultCode.NOT_FOUND, "blog 不存在"));
        boolean isFavorited = blogFavoriteRepository.existsByBlogIdAndUserId(id, userId);
        return Result.ok(FavoriteStatusDto.builder()
                .favoriteCount(blog.getFavoriteCount())
                .isFavorited(isFavorited)
                .build());
    }

    @GetMapping("/me")
    public Result<List<BlogDto>> myBlogs(
            HttpServletRequest request,
            @RequestParam(required = false) @Min(1) Integer categoryId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(1000) int size
    ) {
        Long userId = AuthContext.requireUserId(request);
        return Result.ok(blogService.myBlogs(userId, categoryId, page, size).stream().map(this::toDto).toList());
    }

    @GetMapping("/me/favorites")
    public Result<List<BlogDto>> myFavorites(
            HttpServletRequest request,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(1000) int size
    ) {
        Long userId = AuthContext.requireUserId(request);
        return Result.ok(blogService.myFavorites(userId, page, size).stream().map(b -> toDto(b, true)).toList());
    }

    private BlogDto toDto(Blog blog) {
        return toDto(blog, false, false);
    }

    private BlogDto toDto(Blog blog, boolean isFavorited) {
        return toDto(blog, isFavorited, false);
    }

    private BlogDto toDto(Blog blog, boolean isFavorited, boolean isLiked) {
        return BlogDto.builder()
                .id(blog.getId())
                .authorId(blog.getAuthorId())
                .title(blog.getTitle())
                .content(blog.getContent())
                .mediaJson(blog.getMediaJson())
                .recipeId(blog.getRecipeId())
                .categoryId(blog.getCategoryId())
                .status(blog.getStatus())
                .statusReason(blog.getStatusReason())
                .likeCount(blog.getLikeCount())
                .isLiked(isLiked)
                .favoriteCount(blog.getFavoriteCount())
                .isFavorited(isFavorited)
                .commentCount(blog.getCommentCount())
                .createdAt(blog.getCreatedAt())
                .updatedAt(blog.getUpdatedAt())
                .build();
    }

    private BlogCategoryDto toCategoryDto(BlogCategory category) {
        return BlogCategoryDto.builder()
                .id(category.getId())
                .name(category.getName())
                .icon(category.getIcon())
                .sortOrder(category.getSortOrder())
                .isDefault(category.getIsDefault())
                .build();
    }

    @Getter
    @Setter
    public static class CreateBlogReq {
        @NotBlank
        private String title;
        @NotBlank
        private String content;
        private String mediaJson;
        @NotNull
        @Min(1)
        private Long recipeId;
        @NotNull
        @Min(1)
        private Integer categoryId;
    }

    @Getter
    @Setter
    public static class ReportReq {
        @NotBlank
        private String reasonType;
        private String description;
        private String evidenceJson;
    }

    @Getter
    @Builder
    public static class BlogDto {
        private Long id;
        private Long authorId;
        private String title;
        private String content;
        private String mediaJson;
        private Long recipeId;
        private Integer categoryId;
        private Integer status;
        private String statusReason;
        private Integer likeCount;
        private Boolean isLiked;
        private Integer favoriteCount;
        private Boolean isFavorited;
        private Integer commentCount;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
    }

    @Getter
    @Builder
    public static class BlogCategoryDto {
        private Integer id;
        private String name;
        private String icon;
        private Integer sortOrder;
        private Integer isDefault;
    }

    @Getter
    @Builder
    public static class FavoriteStatusDto {
        private Integer favoriteCount;
        private Boolean isFavorited;
    }

    @Getter
    @Builder
    public static class LikeStatusDto {
        private Integer likeCount;
        private Boolean isLiked;
    }
}
