package org.example.back.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.back.common.ResultCode;
import org.example.back.common.exception.BizException;
import org.example.back.controller.dto.DevLoginResp;
import org.example.back.domain.entity.User;
import org.example.back.repository.UserRepository;
import org.example.back.service.AuthService;
import org.example.back.service.UserSearchService;
import org.example.back.util.JwtUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final UserRepository userRepository;
    private final JwtUtil jwtUtil;
    private final UserSearchService userSearchService;

    @Value("${auth.virtual-openid.prefix}")
    private String virtualOpenidPrefix;

    @Override
    @Transactional
    public DevLoginResp devLogin(String virtualOpenid) {
        validateVirtualOpenid(virtualOpenid);

        User user = userRepository.findByOpenid(virtualOpenid)
                .orElseGet(() -> createUser(virtualOpenid));

        String token = jwtUtil.generateToken(user.getId(), user.getOpenid(), user.getRole());
        log.info("devLogin success: userId={}, openid={}", user.getId(), virtualOpenid);

        return DevLoginResp.builder()
                .token(token)
                .user(toUserInfo(user))
                .build();
    }

    private void validateVirtualOpenid(String openid) {
        if (openid == null || !openid.startsWith(virtualOpenidPrefix) || openid.length() > 64) {
            throw new BizException(ResultCode.AUTH_INVALID_OPENID,
                    "virtualOpenid 必须以 " + virtualOpenidPrefix + " 开头且长度不超过64");
        }
    }

    private User createUser(String openid) {
        User user = new User();
        user.setOpenid(openid);
        user.setNickname("用户_" + openid.substring(Math.min(openid.length(), 4)));
        user.setRole(0);
        user.setFollowerCount(0);
        user.setFollowingCount(0);
        User saved = userRepository.save(user);
        userSearchService.sync(saved);
        log.info("New user created: userId={}, openid={}", saved.getId(), openid);
        return saved;
    }

    private DevLoginResp.UserInfo toUserInfo(User user) {
        return DevLoginResp.UserInfo.builder()
                .id(user.getId())
                .openid(user.getOpenid())
                .nickname(user.getNickname())
                .avatarUrl(user.getAvatarUrl())
                .bio(user.getBio())
                .role(user.getRole())
                .followerCount(user.getFollowerCount())
                .followingCount(user.getFollowingCount())
                .createdAt(user.getCreatedAt())
                .build();
    }
}
