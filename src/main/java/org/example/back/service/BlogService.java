package org.example.back.service;

import org.example.back.domain.entity.Blog;
import org.example.back.domain.entity.BlogCategory;

import java.util.List;

public interface BlogService {

    Blog create(Long userId, String title, String content, String mediaJson, Long recipeId, Integer categoryId);

    List<Blog> listApproved(Integer categoryId, int page, int size);

    Blog detail(Long blogId, Long currentUserId);

    List<Blog> myBlogs(Long userId, Integer categoryId, int page, int size);

    List<BlogCategory> listCategories();

    void like(Long userId, Long blogId);

    void unlike(Long userId, Long blogId);

    void favorite(Long userId, Long blogId);

    void unfavorite(Long userId, Long blogId);

    List<Blog> myFavorites(Long userId, int page, int size);
}
