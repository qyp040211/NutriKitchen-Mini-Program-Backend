package org.example.back.service.impl;

import lombok.RequiredArgsConstructor;
import org.example.back.common.ResultCode;
import org.example.back.common.exception.BizException;
import org.example.back.domain.entity.Blog;
import org.example.back.domain.entity.Comment;
import org.example.back.domain.entity.CommentLike;
import org.example.back.domain.enums.NotificationTargetType;
import org.example.back.domain.enums.NotificationType;
import org.example.back.event.NotificationEvent;
import org.example.back.repository.BlogRepository;
import org.example.back.repository.CommentLikeRepository;
import org.example.back.repository.CommentRepository;
import org.example.back.service.BlogSearchService;
import org.example.back.service.CommentService;
import org.example.back.service.NotificationService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class CommentServiceImpl implements CommentService {

    private static final Pattern NUMBER_PATTERN = Pattern.compile("\\d+");

    private final CommentRepository commentRepository;
    private final CommentLikeRepository commentLikeRepository;
    private final BlogRepository blogRepository;
    private final NotificationService notificationService;
    private final BlogSearchService blogSearchService;

    @Override
    @Transactional
    public Comment create(Long userId, Long blogId, Long rootCommentId, Long parentCommentId, String content, String mentionUserIdsJson) {
        Blog blog = blogRepository.findById(blogId).orElseThrow(() -> new BizException(ResultCode.NOT_FOUND, "blog 不存在"));
        Comment comment = new Comment();
        comment.setBlogId(blogId);
        comment.setAuthorId(userId);
        comment.setRootCommentId(rootCommentId);
        comment.setParentCommentId(parentCommentId);
        comment.setContent(content);
        comment.setMentionUserIdsJson(mentionUserIdsJson);
        Comment saved = commentRepository.save(comment);
        blog.setCommentCount(blog.getCommentCount() + 1);
        blogRepository.save(blog);
        blogSearchService.sync(blog);

        if (parentCommentId == null) {
            if (!userId.equals(blog.getAuthorId())) {
                notificationService.createByEvent(new NotificationEvent(
                        userId,
                        blog.getAuthorId(),
                        NotificationType.COMMENT_BLOG,
                        NotificationTargetType.BLOG,
                        blogId,
                        null,
                        "评论了你的博客：" + content,
                        "COMMENT_BLOG:" + blogId + ":" + userId + ":" + saved.getId()
                ));
            }
        } else {
            Comment parentComment = getById(parentCommentId);
            if (!userId.equals(parentComment.getAuthorId())) {
                notificationService.createByEvent(new NotificationEvent(
                        userId,
                        parentComment.getAuthorId(),
                        NotificationType.REPLY_COMMENT,
                        NotificationTargetType.COMMENT,
                        parentCommentId,
                        blogId,
                        "回复了你：" + content,
                        "REPLY_COMMENT:" + parentCommentId + ":" + userId + ":" + saved.getId()
                ));
            }
        }

        Set<Long> mentionIds = parseMentionSet(mentionUserIdsJson);
        for (Long mentionUserId : mentionIds) {
            if (mentionUserId.equals(userId)) {
                continue;
            }
            notificationService.createByEvent(new NotificationEvent(
                    userId,
                    mentionUserId,
                    NotificationType.MENTION,
                    NotificationTargetType.COMMENT,
                    saved.getId(),
                    blogId,
                    "@了你：" + content,
                    "MENTION:" + saved.getId() + ":" + userId + ":" + mentionUserId
            ));
        }
        return saved;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Comment> listByBlog(Long blogId, int page, int size) {
        return commentRepository.findByBlogIdAndStatusOrderByCreatedAtAsc(blogId, 1, PageRequest.of(page, size));
    }

    @Override
    @Transactional
    public void like(Long userId, Long commentId) {
        Comment comment = getById(commentId);
        if (commentLikeRepository.findByCommentIdAndUserId(commentId, userId).isPresent()) {
            return;
        }
        CommentLike like = new CommentLike();
        like.setCommentId(commentId);
        like.setUserId(userId);
        CommentLike savedLike;
        try {
            savedLike = commentLikeRepository.save(like);
        } catch (DataIntegrityViolationException ignored) {
            return;
        }
        comment.setLikeCount(comment.getLikeCount() + 1);
        commentRepository.save(comment);
        if (!userId.equals(comment.getAuthorId())) {
            notificationService.createByEvent(new NotificationEvent(
                    userId,
                    comment.getAuthorId(),
                    NotificationType.LIKE_COMMENT,
                    NotificationTargetType.COMMENT,
                    commentId,
                    comment.getBlogId(),
                    "点赞了你的评论：" + comment.getContent(),
                    "LIKE_COMMENT:" + commentId + ":" + userId + ":" + savedLike.getId()
            ));
        }
    }

    @Override
    @Transactional
    public void unlike(Long userId, Long commentId) {
        Comment comment = getById(commentId);
        commentLikeRepository.findByCommentIdAndUserId(commentId, userId).ifPresent(like -> {
            commentLikeRepository.delete(like);
            comment.setLikeCount(Math.max(0, comment.getLikeCount() - 1));
            commentRepository.save(comment);
        });
    }

    private Comment getById(Long commentId) {
        return commentRepository.findById(commentId).orElseThrow(() -> new BizException(ResultCode.NOT_FOUND, "评论不存在"));
    }

    private Set<Long> parseMentionSet(String mentionUserIdsJson) {
        if (mentionUserIdsJson == null || mentionUserIdsJson.isBlank()) {
            return Set.of();
        }
        Set<Long> ids = new LinkedHashSet<>();
        Matcher matcher = NUMBER_PATTERN.matcher(mentionUserIdsJson);
        while (matcher.find()) {
            try {
                long id = Long.parseLong(matcher.group());
                if (id > 0) {
                    ids.add(id);
                }
            } catch (NumberFormatException ignored) {
                // ignore invalid number
            }
        }
        return ids;
    }
}
