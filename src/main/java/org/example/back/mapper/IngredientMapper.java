package org.example.back.mapper;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class IngredientMapper {

    private final JdbcTemplate jdbcTemplate;

    public int incrementHitCountByName(String name) {
        if (name == null || name.isBlank()) {
            return 0;
        }
        return jdbcTemplate.update(
                "UPDATE t_ingredient SET hit_count = hit_count + 1 WHERE name = ?",
                name
        );
    }
}
