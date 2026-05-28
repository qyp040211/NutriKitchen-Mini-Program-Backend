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
import org.example.back.common.ResultCode;
import org.example.back.common.exception.BizException;
import org.example.back.domain.entity.Comment;
import org.example.back.repository.CommentLikeRepository;
import org.example.back.repository.CommentRepository;
import org.example.back.service.CommentService;
import org.example.back.util.AuthContext;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@RestController
@RequiredArgsConstructor
@Validated
public class CommentController {

    private final CommentService commentService;
    private final CommentRepository commentRepository;
    private final CommentLikeRepository commentLikeRepository;

    @PostMapping("/api/blogs/{blogId}/comments")
    public Result<CommentDto> create(
            HttpServletRequest request,
            @PathVariable Long blogId,
            @Valid @RequestBody CreateCommentReq req
    ) {
        Long userId = AuthContext.requireUserId(request);
        Comment comment = commentService.create(userId, blogId, req.getRootCommentId(), req.getParentCommentId(), req.getContent(), req.getMentionUserIdsJson());
        return Result.ok(toDto(comment));
    }

    @GetMapping("/api/blogs/{blogId}/comments")
    public Result<List<CommentDto>> list(
            HttpServletRequest request,
            @PathVariable Long blogId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size
    ) {
        Long userId = AuthContext.requireUserId(request);
        List<Comment> list = commentService.listByBlog(blogId, page, size);
        if (list.isEmpty()) {
            return Result.ok(List.of());
        }
        List<Long> commentIds = list.stream().map(Comment::getId).toList();
        Set<Long> likedCommentIds = new HashSet<>(commentLikeRepository.findByUserIdAndCommentIdIn(userId, commentIds)
                .stream()
                .map(like -> like.getCommentId())
                .toList());
        return Result.ok(list.stream().map(c -> toDto(c, likedCommentIds.contains(c.getId()))).toList());
    }

    @PostMapping("/api/comments/{id}/like")
    public Result<LikeStatusDto> like(HttpServletRequest request, @PathVariable Long id) {
        Long userId = AuthContext.requireUserId(request);
        commentService.like(userId, id);
        Comment comment = commentRepository.findById(id).orElseThrow(() -> new BizException(ResultCode.NOT_FOUND, "评论不存在"));
        boolean isLiked = commentLikeRepository.existsByCommentIdAndUserId(id, userId);
        return Result.ok(LikeStatusDto.builder()
                .likeCount(comment.getLikeCount())
                .isLiked(isLiked)
                .build());
    }

    @DeleteMapping("/api/comments/{id}/like")
    public Result<LikeStatusDto> unlike(HttpServletRequest request, @PathVariable Long id) {
        Long userId = AuthContext.requireUserId(request);
        commentService.unlike(userId, id);
        Comment comment = commentRepository.findById(id).orElseThrow(() -> new BizException(ResultCode.NOT_FOUND, "评论不存在"));
        boolean isLiked = commentLikeRepository.existsByCommentIdAndUserId(id, userId);
        return Result.ok(LikeStatusDto.builder()
                .likeCount(comment.getLikeCount())
                .isLiked(isLiked)
                .build());
    }

    private CommentDto toDto(Comment comment) {
        return toDto(comment, false);
    }

    private CommentDto toDto(Comment comment, boolean isLiked) {
        return CommentDto.builder()
                .id(comment.getId())
                .blogId(comment.getBlogId())
                .authorId(comment.getAuthorId())
                .rootCommentId(comment.getRootCommentId())
                .parentCommentId(comment.getParentCommentId())
                .content(comment.getContent())
                .mentionUserIdsJson(comment.getMentionUserIdsJson())
                .likeCount(comment.getLikeCount())
                .isLiked(isLiked)
                .status(comment.getStatus())
                .createdAt(comment.getCreatedAt())
                .updatedAt(comment.getUpdatedAt())
                .build();
    }

    @Getter
    @Setter
    public static class CreateCommentReq {
        private Long rootCommentId;
        private Long parentCommentId;
        @NotBlank
        private String content;
        private String mentionUserIdsJson;
    }

    @Getter
    @Builder
    public static class CommentDto {
        private Long id;
        private Long blogId;
        private Long authorId;
        private Long rootCommentId;
        private Long parentCommentId;
        private String content;
        private String mentionUserIdsJson;
        private Integer likeCount;
        private Boolean isLiked;
        private Integer status;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
    }

    @Getter
    @Builder
    public static class LikeStatusDto {
        private Integer likeCount;
        private Boolean isLiked;
    }
}
