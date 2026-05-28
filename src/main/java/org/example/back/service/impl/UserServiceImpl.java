package org.example.back.service.impl;

import lombok.RequiredArgsConstructor;
import org.example.back.common.ResultCode;
import org.example.back.common.exception.BizException;
import org.example.back.domain.entity.Follow;
import org.example.back.domain.entity.User;
import org.example.back.domain.enums.NotificationTargetType;
import org.example.back.domain.enums.NotificationType;
import org.example.back.event.NotificationEvent;
import org.example.back.repository.BlogFavoriteRepository;
import org.example.back.repository.BlogRepository;
import org.example.back.repository.FollowRepository;
import org.example.back.repository.RecipeRepository;
import org.example.back.repository.UserRepository;
import org.example.back.service.NotificationService;
import org.example.back.service.UserSearchService;
import org.example.back.service.UserService;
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
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;
    private final FollowRepository followRepository;
    private final RecipeRepository recipeRepository;
    private final BlogRepository blogRepository;
    private final BlogFavoriteRepository blogFavoriteRepository;
    private final NotificationService notificationService;
    private final UserSearchService userSearchService;

    @Override
    @Transactional(readOnly = true)
    public UserProfile getMe(Long userId) {
        User user = getById(userId);
        return new UserProfile(
                user,
                recipeRepository.countByAuthorIdAndStatusNot(userId, 3),
                blogRepository.countByAuthorId(userId),
                blogFavoriteRepository.countByUserId(userId),
                followRepository.countByFolloweeId(userId),
                followRepository.countByFollowerId(userId)
        );
    }

    @Override
    @Transactional
    public User updateMe(Long userId, String nickname, String avatarUrl, String bio) {
        User user = getById(userId);
        user.setNickname(nickname);
        user.setAvatarUrl(avatarUrl);
        user.setBio(bio);
        User saved = userRepository.save(user);
        userSearchService.sync(saved);
        return saved;
    }

    @Override
    @Transactional(readOnly = true)
    public User getById(Long userId) {
        return userRepository.findById(userId).orElseThrow(() -> new BizException(ResultCode.NOT_FOUND, "用户不存在"));
    }

    @Override
    @Transactional
    public void follow(Long userId, Long targetUserId) {
        if (userId.equals(targetUserId)) {
            throw new BizException(ResultCode.PARAM_ERROR, "不能关注自己");
        }
        getById(targetUserId);
        if (followRepository.findByFollowerIdAndFolloweeId(userId, targetUserId).isPresent()) {
            return;
        }
        Follow follow = new Follow();
        follow.setFollowerId(userId);
        follow.setFolloweeId(targetUserId);
        Follow savedFollow;
        try {
            savedFollow = followRepository.save(follow);
        } catch (DataIntegrityViolationException ignored) {
            return;
        }
        User me = getById(userId);
        User target = getById(targetUserId);
        me.setFollowingCount(me.getFollowingCount() + 1);
        target.setFollowerCount(target.getFollowerCount() + 1);
        User savedMe = userRepository.save(me);
        User savedTarget = userRepository.save(target);
        userSearchService.sync(savedMe);
        userSearchService.sync(savedTarget);
        notificationService.createByEvent(new NotificationEvent(
                userId,
                targetUserId,
                NotificationType.FOLLOW,
                NotificationTargetType.USER,
                userId,
                null,
                "关注了你",
                "FOLLOW:" + targetUserId + ":" + userId + ":" + savedFollow.getId()
        ));
    }

    @Override
    @Transactional
    public void unfollow(Long userId, Long targetUserId) {
        followRepository.findByFollowerIdAndFolloweeId(userId, targetUserId).ifPresent(follow -> {
            followRepository.delete(follow);
            User me = getById(userId);
            User target = getById(targetUserId);
            me.setFollowingCount(Math.max(0, me.getFollowingCount() - 1));
            target.setFollowerCount(Math.max(0, target.getFollowerCount() - 1));
            User savedMe = userRepository.save(me);
            User savedTarget = userRepository.save(target);
            userSearchService.sync(savedMe);
            userSearchService.sync(savedTarget);
        });
    }

    @Override
    @Transactional(readOnly = true)
    public List<User> myFollowing(Long userId, int page, int size) {
        List<Follow> follows = followRepository.findByFollowerIdOrderByCreatedAtDesc(userId, PageRequest.of(page, size));
        return mapTargetUsers(follows, Follow::getFolloweeId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<User> myFollowers(Long userId, int page, int size) {
        List<Follow> follows = followRepository.findByFolloweeIdOrderByCreatedAtDesc(userId, PageRequest.of(page, size));
        return mapTargetUsers(follows, Follow::getFollowerId);
    }

    private List<User> mapTargetUsers(List<Follow> follows, Function<Follow, Long> userIdExtractor) {
        if (follows.isEmpty()) {
            return Collections.emptyList();
        }
        List<Long> userIds = follows.stream().map(userIdExtractor).toList();
        Map<Long, User> map = userRepository.findAllById(userIds)
                .stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        return userIds.stream().map(map::get).filter(u -> u != null).toList();
    }
}
