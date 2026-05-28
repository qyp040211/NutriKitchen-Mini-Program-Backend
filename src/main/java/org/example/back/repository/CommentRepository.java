package org.example.back.repository;

import org.example.back.domain.entity.Comment;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CommentRepository extends JpaRepository<Comment, Long> {

    List<Comment> findByBlogIdAndStatusOrderByCreatedAtAsc(Long blogId, Integer status, Pageable pageable);
}
