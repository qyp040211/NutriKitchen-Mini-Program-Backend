package org.example.back.service;

import org.example.back.domain.entity.User;

import java.util.List;

public interface UserService {

    UserProfile getMe(Long userId);

    User updateMe(Long userId, String nickname, String avatarUrl, String bio);

    User getById(Long userId);

    void follow(Long userId, Long targetUserId);

    void unfollow(Long userId, Long targetUserId);

    List<User> myFollowing(Long userId, int page, int size);

    List<User> myFollowers(Long userId, int page, int size);

    record UserProfile(
            User user,
            long myRecipeCount,
            long myBlogCount,
            long favoriteCount,
            long followerCount,
            long followingCount
    ) {
    }
}
