package org.example.back.controller.dto;

import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@Builder
public class DevLoginResp {

    private String token;
    private UserInfo user;

    @Getter
    @Builder
    public static class UserInfo {
        private Long id;
        private String openid;
        private String nickname;
        private String avatarUrl;
        private String bio;
        private Integer role;
        private Integer followerCount;
        private Integer followingCount;
        private LocalDateTime createdAt;
    }
}
