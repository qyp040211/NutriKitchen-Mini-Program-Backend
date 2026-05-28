package org.example.back.service.impl;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.ElasticsearchException;
import co.elastic.clients.elasticsearch._types.query_dsl.Operator;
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
import org.example.back.domain.entity.User;
import org.example.back.domain.es.UserDoc;
import org.example.back.repository.UserRepository;
import org.example.back.service.UserSearchService;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserSearchServiceImpl implements UserSearchService {

    private static final int REBUILD_BATCH_SIZE = 200;
    private static final String USER_INDEX = "user";

    private final UserRepository userRepository;
    private final ElasticsearchClient elasticsearchClient;

    @Override
    public void sync(User user) {
        if (user == null || user.getId() == null) {
            return;
        }
        try {
            IndexRequest<UserDoc> request = IndexRequest.of(i -> i
                    .index(USER_INDEX)
                    .id(String.valueOf(user.getId()))
                    .document(toDoc(user))
            );
            elasticsearchClient.index(request);
        } catch (Exception ex) {
            log.error("sync user to es failed: userId={}", user.getId(), ex);
        }
    }

    @Override
    public void delete(Long id) {
        if (id == null) {
            return;
        }
        try {
            DeleteRequest request = DeleteRequest.of(d -> d.index(USER_INDEX).id(String.valueOf(id)));
            elasticsearchClient.delete(request);
        } catch (Exception ex) {
            log.error("delete user doc failed: userId={}", id, ex);
        }
    }

    @Override
    public List<UserDoc> searchByNickname(String keyword, int page, int size) {
        String kw = keyword == null ? "" : keyword.trim();
        int safePage = Math.max(page, 0);
        int safeSize = Math.max(size, 1);
        int from = safePage * safeSize;

        Query query = Query.of(q -> q.bool(b -> b
                .must(m -> m.multiMatch(mm -> mm
                        .query(kw)
                        .fields("nickname^3", "bio")
                        .operator(Operator.And)
                ))
        ));

        SearchRequest request = SearchRequest.of(s -> s
                .index(USER_INDEX)
                .from(from)
                .size(safeSize)
                .query(query)
        );
        try {
            SearchResponse<UserDoc> resp = elasticsearchClient.search(request, UserDoc.class);
            return resp.hits().hits().stream()
                    .map(h -> h.source())
                    .filter(d -> d != null)
                    .toList();
        } catch (Exception ex) {
            log.error("search user from es failed: keyword={}", kw, ex);
            return List.of();
        }
    }

    @Override
    public Optional<UserDoc> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        GetRequest request = GetRequest.of(g -> g.index(USER_INDEX).id(String.valueOf(id)));
        try {
            return Optional.ofNullable(elasticsearchClient.get(request, UserDoc.class).source());
        } catch (ElasticsearchException ex) {
            return Optional.empty();
        } catch (IOException ex) {
            log.error("get user doc from es failed: userId={}", id, ex);
            return Optional.empty();
        }
    }

    @Override
    public long rebuildAllUsers() {
        long total = 0;
        int page = 0;
        while (true) {
            List<User> list = userRepository.findAll(PageRequest.of(page, REBUILD_BATCH_SIZE)).getContent();
            if (list.isEmpty()) {
                break;
            }
            BulkRequest.Builder bulk = new BulkRequest.Builder();
            for (User user : list) {
                UserDoc doc = toDoc(user);
                IndexOperation<UserDoc> idx = new IndexOperation.Builder<UserDoc>()
                        .index(USER_INDEX)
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
                log.error("bulk rebuild user index failed: page={}", page, ex);
            }
            if (list.size() < REBUILD_BATCH_SIZE) {
                break;
            }
            page++;
        }
        return total;
    }

    private UserDoc toDoc(User user) {
        return UserDoc.builder()
                .id(user.getId())
                .nickname(user.getNickname())
                .avatarUrl(user.getAvatarUrl())
                .bio(user.getBio())
                .followerCount(user.getFollowerCount())
                .build();
    }
}
