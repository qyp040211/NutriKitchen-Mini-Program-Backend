package org.example.back.repository;

import org.example.back.domain.entity.IngredientCategory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface IngredientCategoryRepository extends JpaRepository<IngredientCategory, Integer> {

    List<IngredientCategory> findByIsShowOrderBySortOrderAscIdAsc(Integer isShow);
}
