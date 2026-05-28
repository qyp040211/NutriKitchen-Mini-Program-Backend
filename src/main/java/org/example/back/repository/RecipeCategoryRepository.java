package org.example.back.repository;

import org.example.back.domain.entity.RecipeCategory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RecipeCategoryRepository extends JpaRepository<RecipeCategory, Integer> {

    List<RecipeCategory> findByIsShowOrderBySortOrderAscIdAsc(Integer isShow);

    Optional<RecipeCategory> findByIdAndIsShow(Integer id, Integer isShow);

    Optional<RecipeCategory> findFirstByIsShowOrderBySortOrderAscIdAsc(Integer isShow);
}
