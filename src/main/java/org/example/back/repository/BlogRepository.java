package org.example.back.repository;

import org.example.back.domain.entity.Blog;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BlogRepository extends JpaRepository<Blog, Long> {

    List<Blog> findByStatusOrderByCreatedAtDesc(Integer status, Pageable pageable);

    List<Blog> findByStatusAndCategoryIdOrderByCreatedAtDesc(Integer status, Integer categoryId, Pageable pageable);

    List<Blog> findByAuthorIdOrderByCreatedAtDesc(Long authorId, Pageable pageable);

    long countByAuthorId(Long authorId);

    List<Blog> findByAuthorIdAndCategoryIdOrderByCreatedAtDesc(Long authorId, Integer categoryId, Pageable pageable);

    List<Blog> findByAuthorIdAndStatusOrderByCreatedAtDesc(Long authorId, Integer status, Pageable pageable);

    List<Blog> findByAuthorIdAndStatusAndCategoryIdOrderByCreatedAtDesc(Long authorId, Integer status, Integer categoryId, Pageable pageable);

    List<Blog> findByTitleContainingAndStatusOrderByCreatedAtDesc(String title, Integer status, Pageable pageable);

    List<Blog> findByRecipeId(Long recipeId);
}
