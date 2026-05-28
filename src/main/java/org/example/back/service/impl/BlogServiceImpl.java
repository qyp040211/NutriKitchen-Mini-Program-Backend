package org.example.back.service.impl;

import lombok.RequiredArgsConstructor;
import org.example.back.common.ResultCode;
import org.example.back.common.exception.BizException;
import org.example.back.domain.entity.Blog;
import org.example.back.domain.entity.BlogCategory;
import org.example.back.domain.entity.BlogFavorite;
import org.example.back.domain.entity.BlogLike;
import org.example.back.domain.enums.NotificationTargetType;
import org.example.back.domain.enums.NotificationType;
import org.example.back.event.NotificationEvent;
import org.example.back.repository.BlogCategoryRepository;
import org.example.back.repository.BlogFavoriteRepository;
import org.example.back.repository.BlogLikeRepository;
import org.example.back.repository.BlogRepository;
import org.example.back.repository.RecipeRepository;
import org.example.back.service.BlogService;
import org.example.back.service.BlogSearchService;
import org.example.back.service.NotificationService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class BlogServiceImpl implements BlogService {

    private final BlogRepository blogRepository;
    private final RecipeRepository recipeRepository;
    private final BlogCategoryRepository blogCategoryRepository;
    private final BlogLikeRepository blogLikeRepository;
    private final BlogFavoriteRepository blogFavoriteRepository;
    private final NotificationService notificationService;
    private final BlogSearchService blogSearchService;

    @Override
    @Transactional
    public Blog create(Long userId, String title, String content, String mediaJson, Long recipeId, Integer categoryId) {
        if (!recipeRepository.existsByIdAndAuthorId(recipeId, userId)) {
            throw new BizException(ResultCode.PARAM_ERROR, "recipe_id 必须关联当前用户自己的食谱");
        }
        Blog blog = new Blog();
        blog.setAuthorId(userId);
        blog.setTitle(title);
        blog.setContent(content);
        blog.setMediaJson(mediaJson);
        blog.setRecipeId(recipeId);
        blog.setCategoryId(resolveCategoryId(categoryId));
        blog.setStatus(0);
        Blog saved = blogRepository.save(blog);
        blogSearchService.sync(saved);
        return saved;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Blog> listApproved(Integer categoryId, int page, int size) {
        if (categoryId != null) {
            return blogRepository.findByStatusAndCategoryIdOrderByCreatedAtDesc(1, categoryId, PageRequest.of(page, size));
        }
        return blogRepository.findByStatusOrderByCreatedAtDesc(1, PageRequest.of(page, size));
    }

    @Override
    @Transactional(readOnly = true)
    public Blog detail(Long blogId, Long currentUserId) {
        Blog blog = getById(blogId);
        if (blog.getStatus() != 1 && (currentUserId == null || !currentUserId.equals(blog.getAuthorId()))) {
            throw new BizException(ResultCode.NOT_FOUND, "blog 不可见");
        }
        return blog;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Blog> myBlogs(Long userId, Integer categoryId, int page, int size) {
        if (categoryId != null) {
            return blogRepository.findByAuthorIdAndCategoryIdOrderByCreatedAtDesc(userId, categoryId, PageRequest.of(page, size));
        }
        return blogRepository.findByAuthorIdOrderByCreatedAtDesc(userId, PageRequest.of(page, size));
    }

    @Override
    @Transactional(readOnly = true)
    public List<BlogCategory> listCategories() {
        return blogCategoryRepository.findByIsShowOrderBySortOrderAscIdAsc(1);
    }

    @Override
    @Transactional
    public void like(Long userId, Long blogId) {
        Blog blog = getById(blogId);
        if (blogLikeRepository.findByBlogIdAndUserId(blogId, userId).isPresent()) {
            return;
        }
        BlogLike like = new BlogLike();
        like.setBlogId(blogId);
        like.setUserId(userId);
        BlogLike savedLike;
        try {
            savedLike = blogLikeRepository.save(like);
        } catch (DataIntegrityViolationException ignored) {
            return;
        }
        blog.setLikeCount(blog.getLikeCount() + 1);
        blogRepository.save(blog);
        blogSearchService.sync(blog);
        if (!userId.equals(blog.getAuthorId())) {
            notificationService.createByEvent(new NotificationEvent(
                    userId,
                    blog.getAuthorId(),
                    NotificationType.LIKE_BLOG,
                    NotificationTargetType.BLOG,
                    blogId,
                    null,
                    "点赞了你的博客《" + blog.getTitle() + "》",
                    "LIKE_BLOG:" + blogId + ":" + userId + ":" + savedLike.getId()
            ));
        }
    }

    @Override
    @Transactional
    public void unlike(Long userId, Long blogId) {
        Blog blog = getById(blogId);
        blogLikeRepository.findByBlogIdAndUserId(blogId, userId).ifPresent(like -> {
            blogLikeRepository.delete(like);
            blog.setLikeCount(Math.max(0, blog.getLikeCount() - 1));
            blogRepository.save(blog);
            blogSearchService.sync(blog);
        });
    }

    @Override
    @Transactional
    public void favorite(Long userId, Long blogId) {
        Blog blog = getById(blogId);
        if (blog.getStatus() == null || blog.getStatus() != 1) {
            throw new BizException(ResultCode.NOT_FOUND, "blog 不可见");
        }
        if (blog.getAuthorId() != null && blog.getAuthorId().equals(userId)) {
            throw new BizException(ResultCode.PARAM_ERROR, "不能收藏自己的blog");
        }
        if (blogFavoriteRepository.findByBlogIdAndUserId(blogId, userId).isPresent()) {
            return;
        }
        BlogFavorite favorite = new BlogFavorite();
        favorite.setBlogId(blogId);
        favorite.setUserId(userId);
        try {
            blogFavoriteRepository.save(favorite);
        } catch (DataIntegrityViolationException ignored) {
            return;
        }
        blog.setFavoriteCount(blog.getFavoriteCount() + 1);
        blogRepository.save(blog);
        blogSearchService.sync(blog);
    }

    @Override
    @Transactional
    public void unfavorite(Long userId, Long blogId) {
        blogFavoriteRepository.findByBlogIdAndUserId(blogId, userId).ifPresent(favorite -> {
            blogFavoriteRepository.delete(favorite);
            Blog blog = getById(blogId);
            blog.setFavoriteCount(Math.max(0, blog.getFavoriteCount() - 1));
            blogRepository.save(blog);
            blogSearchService.sync(blog);
        });
    }

    @Override
    @Transactional(readOnly = true)
    public List<Blog> myFavorites(Long userId, int page, int size) {
        List<BlogFavorite> favorites = blogFavoriteRepository.findByUserIdOrderByCreatedAtDesc(userId, PageRequest.of(page, size));
        if (favorites.isEmpty()) {
            return Collections.emptyList();
        }
        List<Long> blogIds = favorites.stream().map(BlogFavorite::getBlogId).toList();
        Map<Long, Blog> map = blogRepository.findAllById(blogIds)
                .stream()
                .collect(Collectors.toMap(Blog::getId, Function.identity()));
        return blogIds.stream()
                .map(map::get)
                .filter(b -> b != null && b.getStatus() != null && b.getStatus() == 1)
                .toList();
    }

    private Blog getById(Long blogId) {
        return blogRepository.findById(blogId).orElseThrow(() -> new BizException(ResultCode.NOT_FOUND, "blog 不存在"));
    }

    private Integer resolveCategoryId(Integer categoryId) {
        if (categoryId != null) {
            return blogCategoryRepository.findByIdAndIsShow(categoryId, 1)
                    .map(BlogCategory::getId)
                    .orElseThrow(() -> new BizException(ResultCode.PARAM_ERROR, "blog 分类不存在或不可用"));
        }
        return blogCategoryRepository.findFirstByIsDefaultAndIsShowOrderBySortOrderAscIdAsc(1, 1)
                .map(BlogCategory::getId)
                .orElseThrow(() -> new BizException(ResultCode.PARAM_ERROR, "未配置默认 blog 分类"));
    }
}
