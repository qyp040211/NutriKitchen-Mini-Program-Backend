package org.example.back.service.impl;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.ElasticsearchException;
import co.elastic.clients.elasticsearch._types.query_dsl.Query;
import co.elastic.clients.elasticsearch.core.BulkRequest;
import co.elastic.clients.elasticsearch.core.DeleteRequest;
import co.elastic.clients.elasticsearch.core.GetRequest;
import co.elastic.clients.elasticsearch.core.IndexRequest;
import co.elastic.clients.elasticsearch.core.SearchRequest;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import co.elastic.clients.elasticsearch.core.bulk.BulkOperation;
import co.elastic.clients.elasticsearch.core.bulk.IndexOperation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.back.domain.entity.Blog;
import org.example.back.domain.es.BlogDoc;
import org.example.back.repository.BlogRepository;
import org.example.back.service.BlogSearchService;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Service
@RequiredArgsConstructor
public class BlogSearchServiceImpl implements BlogSearchService {

    private static final int REBUILD_BATCH_SIZE = 200;
    private static final String BLOG_INDEX = "blog";
    private static final DateTimeFormatter CREATED_AT_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS");
    private static final Pattern URL_PATTERN = Pattern.compile("\"url\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern ARRAY_STRING_PATTERN = Pattern.compile("\\[\\s*\"([^\"]+)\"");

    private final BlogRepository blogRepository;
    private final ElasticsearchClient elasticsearchClient;

    @Override
    public void sync(Blog blog) {
        if (blog == null || blog.getId() == null) {
            return;
        }
        try {
            if (blog.getStatus() != null && blog.getStatus() == 1) {
                IndexRequest<BlogDoc> request = IndexRequest.of(i -> i
                        .index(BLOG_INDEX)
                        .id(String.valueOf(blog.getId()))
                        .document(toDoc(blog))
                );
                elasticsearchClient.index(request);
                return;
            }
            DeleteRequest request = DeleteRequest.of(d -> d.index(BLOG_INDEX).id(String.valueOf(blog.getId())));
            elasticsearchClient.delete(request);
        } catch (Exception ex) {
            log.error("sync blog to es failed: blogId={}", blog.getId(), ex);
        }
    }

    @Override
    public void delete(Long id) {
        if (id == null) {
            return;
        }
        try {
            DeleteRequest request = DeleteRequest.of(d -> d.index(BLOG_INDEX).id(String.valueOf(id)));
            elasticsearchClient.delete(request);
        } catch (Exception ex) {
            log.error("delete blog doc failed: blogId={}", id, ex);
        }
    }

    @Override
    public List<BlogDoc> search(String keyword, Integer categoryId, int page, int size) {
        String kw = keyword == null ? "" : keyword.trim();
        if (kw.isBlank()) {
            return List.of();
        }
        int safePage = Math.max(page, 0);
        int safeSize = Math.max(size, 1);
        int from = safePage * safeSize;

        Query query = Query.of(q -> q.bool(b -> {
            b.must(m -> m.multiMatch(mm -> mm
                    .query(kw)
                    .fields("title^3", "title.ngram^2", "content", "content.ngram")
            ));
            b.filter(f -> f.term(t -> t.field("status").value(1)));
            if (categoryId != null) {
                b.filter(f -> f.term(t -> t.field("categoryId").value(categoryId)));
            }
            return b;
        }));

        SearchRequest request = SearchRequest.of(s -> s
                .index(BLOG_INDEX)
                .from(from)
                .size(safeSize)
                .query(query)
        );
        try {
            SearchResponse<BlogDoc> resp = elasticsearchClient.search(request, BlogDoc.class);
            return resp.hits().hits().stream()
                    .map(h -> h.source())
                    .filter(d -> d != null)
                    .toList();
        } catch (Exception ex) {
            log.error("search blog from es failed: keyword={}, categoryId={}", kw, categoryId, ex);
            return List.of();
        }
    }

    @Override
    public Optional<BlogDoc> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        GetRequest request = GetRequest.of(g -> g.index(BLOG_INDEX).id(String.valueOf(id)));
        try {
            return Optional.ofNullable(elasticsearchClient.get(request, BlogDoc.class).source());
        } catch (ElasticsearchException ex) {
            return Optional.empty();
        } catch (IOException ex) {
            log.error("get blog doc from es failed: blogId={}", id, ex);
            return Optional.empty();
        }
    }

    @Override
    public long rebuildPublishedBlogs() {
        long total = 0;
        int page = 0;
        while (true) {
            List<Blog> list = blogRepository.findByStatusOrderByCreatedAtDesc(1, PageRequest.of(page, REBUILD_BATCH_SIZE));
            if (list.isEmpty()) {
                break;
            }
            BulkRequest.Builder bulk = new BulkRequest.Builder();
            for (Blog blog : list) {
                BlogDoc doc = toDoc(blog);
                IndexOperation<BlogDoc> idx = new IndexOperation.Builder<BlogDoc>()
                        .index(BLOG_INDEX)
                        .id(String.valueOf(doc.getId()))
                        .document(doc)
                        .build();
                BulkOperation op = new BulkOperation.Builder().index(idx).build();
                bulk.operations(op);
            }
            try {
                elasticsearchClient.bulk(bulk.build());
                total += list.size();
            } catch (Exception ex) {
                log.error("bulk rebuild blog index failed: page={}", page, ex);
            }
            if (list.size() < REBUILD_BATCH_SIZE) {
                break;
            }
            page++;
        }
        return total;
    }

    private BlogDoc toDoc(Blog blog) {
        return BlogDoc.builder()
                .id(blog.getId())
                .title(blog.getTitle())
                .content(blog.getContent())
                .coverUrl(extractCoverUrl(blog.getMediaJson()))
                .authorId(blog.getAuthorId())
                .recipeId(blog.getRecipeId())
                .categoryId(blog.getCategoryId())
                .status(blog.getStatus())
                .likeCount(blog.getLikeCount())
                .commentCount(blog.getCommentCount())
                .favoriteCount(blog.getFavoriteCount())
                .createdAt(formatCreatedAt(blog.getCreatedAt()))
                .build();
    }

    private String formatCreatedAt(LocalDateTime createdAt) {
        if (createdAt == null) {
            return null;
        }
        return CREATED_AT_FORMATTER.format(createdAt);
    }

    private String extractCoverUrl(String mediaJson) {
        if (mediaJson == null || mediaJson.isBlank()) {
            return null;
        }
        String normalized = mediaJson.trim();

        // Most data is a string array like ["https://.../xx.png"]
        Matcher arrayStringMatcher = ARRAY_STRING_PATTERN.matcher(normalized);
        if (arrayStringMatcher.find()) {
            String url = arrayStringMatcher.group(1);
            if (url != null) {
                url = url.replace("\\/", "/");
            }
            if (url != null && !url.isBlank()) {
                return url;
            }
        }

        Matcher directMatcher = URL_PATTERN.matcher(normalized);
        if (directMatcher.find()) {
            String url = directMatcher.group(1);
            return url == null || url.isBlank() ? null : url;
        }

        // Some historical data stores escaped JSON text like [{\"url\":\"...\"}]
        String unescaped = normalized.replace("\\\"", "\"");
        Matcher escapedMatcher = URL_PATTERN.matcher(unescaped);
        if (escapedMatcher.find()) {
            String url = escapedMatcher.group(1);
            return url == null || url.isBlank() ? null : url;
        }
        return null;
    }
}
