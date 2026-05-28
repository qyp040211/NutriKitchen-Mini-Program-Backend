package org.example.back.service.impl;

import lombok.RequiredArgsConstructor;
import org.example.back.repository.BlogRepository;
import org.example.back.repository.RecipeRepository;
import org.example.back.repository.UserRepository;
import org.example.back.service.SearchService;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class SearchServiceImpl implements SearchService {

    private final BlogRepository blogRepository;
    private final RecipeRepository recipeRepository;
    private final UserRepository userRepository;

    @Override
    public List<?> search(String q, String type, int page, int size) {
        String keyword = q == null ? "" : q;
        if ("recipe".equalsIgnoreCase(type)) {
            return recipeRepository.findByNameContainingAndStatusOrderByCreatedAtDesc(keyword, 1, PageRequest.of(page, size));
        }
        if ("user".equalsIgnoreCase(type)) {
            return userRepository.findByNicknameContainingOrderByCreatedAtDesc(keyword, PageRequest.of(page, size));
        }
        return blogRepository.findByTitleContainingAndStatusOrderByCreatedAtDesc(keyword, 1, PageRequest.of(page, size));
    }
}
