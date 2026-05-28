package org.example.back.repository;

import org.example.back.domain.entity.User;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByOpenid(String openid);

    List<User> findByNicknameContainingOrderByCreatedAtDesc(String nickname, Pageable pageable);
}
