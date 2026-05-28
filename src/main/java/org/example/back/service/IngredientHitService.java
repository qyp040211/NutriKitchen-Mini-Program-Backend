package org.example.back.service;

public interface IngredientHitService {

    void batchIncrement(String ingredientsText);

    void batchIncrementFromJson(String ingredientsJson);
}
