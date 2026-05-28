package org.example.back.service;

import org.example.back.domain.entity.Blog;
import org.example.back.domain.es.BlogDoc;

import java.util.List;
import java.util.Optional;

public interface BlogSearchService {

    void sync(Blog blog);

    void delete(Long id);

    List<BlogDoc> search(String keyword, Integer categoryId, int page, int size);

    Optional<BlogDoc> findById(Long id);

    long rebuildPublishedBlogs();
}
