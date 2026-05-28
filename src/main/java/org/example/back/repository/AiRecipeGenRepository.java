package org.example.back.repository;

import org.example.back.domain.entity.AiRecipeGen;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AiRecipeGenRepository extends JpaRepository<AiRecipeGen, Long> {

    Optional<AiRecipeGen> findByIdAndUserId(Long id, Long userId);
}
