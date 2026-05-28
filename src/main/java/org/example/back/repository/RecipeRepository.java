package org.example.back.repository;

import org.example.back.domain.entity.Recipe;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RecipeRepository extends JpaRepository<Recipe, Long> {

    List<Recipe> findByStatusOrderByCreatedAtDesc(Integer status, Pageable pageable);

    List<Recipe> findByAuthorIdOrderByCreatedAtDesc(Long authorId, Pageable pageable);

    List<Recipe> findByAuthorIdAndCategoryIdOrderByCreatedAtDesc(Long authorId, Integer categoryId, Pageable pageable);

    List<Recipe> findByAuthorIdAndStatusOrderByCreatedAtDesc(Long authorId, Integer status, Pageable pageable);

    List<Recipe> findByAuthorIdAndStatusAndCategoryIdOrderByCreatedAtDesc(Long authorId, Integer status, Integer categoryId, Pageable pageable);

    boolean existsByIdAndAuthorId(Long id, Long authorId);

    long countByAuthorId(Long authorId);

    long countByAuthorIdAndStatusNot(Long authorId, Integer status);

    List<Recipe> findByNameContainingAndStatusOrderByCreatedAtDesc(String name, Integer status, Pageable pageable);
}
