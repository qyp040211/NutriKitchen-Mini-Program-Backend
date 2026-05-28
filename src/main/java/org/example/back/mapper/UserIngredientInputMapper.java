package org.example.back.mapper;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class UserIngredientInputMapper {

    private final JdbcTemplate jdbcTemplate;

    public int upsertIncrement(String inputText, String normalizedText) {
        if (normalizedText == null || normalizedText.isBlank()) {
            return 0;
        }
        String safeInput = inputText == null ? "" : inputText.trim();
        if (safeInput.length() > 32) {
            safeInput = safeInput.substring(0, 32);
        }
        String safeNormalized = normalizedText.trim();
        if (safeNormalized.length() > 32) {
            safeNormalized = safeNormalized.substring(0, 32);
        }
        return jdbcTemplate.update(
                "INSERT INTO t_user_ingredient_input (input_text, normalized_text, hit_count, status) " +
                        "VALUES (?, ?, 1, 0) " +
                        "ON DUPLICATE KEY UPDATE hit_count = hit_count + 1, input_text = VALUES(input_text)",
                safeInput,
                safeNormalized
        );
    }
}

