package org.example.back.repository;

import org.example.back.domain.entity.Ingredient;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface IngredientRepository extends JpaRepository<Ingredient, Long> {

    List<Ingredient> findByStatusOrderByHitCountDescIdDesc(Integer status);

    List<Ingredient> findByCategoryIdAndStatusOrderByHitCountDescIdDesc(Integer categoryId, Integer status);
}
