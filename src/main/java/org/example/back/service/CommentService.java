package org.example.back.service;

import org.example.back.domain.entity.Comment;

import java.util.List;

public interface CommentService {

    Comment create(Long userId, Long blogId, Long rootCommentId, Long parentCommentId, String content, String mentionUserIdsJson);

    List<Comment> listByBlog(Long blogId, int page, int size);

    void like(Long userId, Long commentId);

    void unlike(Long userId, Long commentId);
}
