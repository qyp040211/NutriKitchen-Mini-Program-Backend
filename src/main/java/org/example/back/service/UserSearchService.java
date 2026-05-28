package org.example.back.service;

import org.example.back.domain.entity.User;
import org.example.back.domain.es.UserDoc;

import java.util.List;
import java.util.Optional;

public interface UserSearchService {

    void sync(User user);

    void delete(Long id);

    List<UserDoc> searchByNickname(String keyword, int page, int size);

    Optional<UserDoc> findById(Long id);

    long rebuildAllUsers();
}
