package org.example.back.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.example.back.common.Result;
import org.example.back.domain.entity.User;
import org.example.back.domain.es.UserDoc;
import org.example.back.service.UserService;
import org.example.back.service.UserSearchService;
import org.example.back.service.SearchLogService;
import org.example.back.util.AuthContext;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
@Validated
public class UserController {

    private final UserService userService;
    private final UserSearchService userSearchService;
    private final SearchLogService searchLogService;

    @GetMapping("/me")
    public Result<MeDto> me(HttpServletRequest request) {
        Long userId = AuthContext.requireUserId(request);
        return Result.ok(toMeDto(userService.getMe(userId)));
    }

    @PutMapping("/me")
    public Result<UserDto> updateMe(HttpServletRequest request, @Valid @RequestBody UpdateMeReq req) {
        Long userId = AuthContext.requireUserId(request);
        return Result.ok(toDto(userService.updateMe(userId, req.getNickname(), req.getAvatarUrl(), req.getBio())));
    }

    @GetMapping("/{userId}")
    public Result<UserDto> user(@PathVariable Long userId) {
        return Result.ok(toDto(userService.getById(userId)));
    }

    @PostMapping("/{userId}/follow")
    public Result<Void> follow(HttpServletRequest request, @PathVariable Long userId) {
        userService.follow(AuthContext.requireUserId(request), userId);
        return Result.ok();
    }

    @DeleteMapping("/{userId}/follow")
    public Result<Void> unfollow(HttpServletRequest request, @PathVariable Long userId) {
        userService.unfollow(AuthContext.requireUserId(request), userId);
        return Result.ok();
    }

    @GetMapping("/me/following")
    public Result<List<UserDto>> myFollowing(
            HttpServletRequest request,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(1000) int size
    ) {
        Long userId = AuthContext.requireUserId(request);
        return Result.ok(userService.myFollowing(userId, page, size).stream().map(this::toDto).toList());
    }

    @GetMapping("/me/followers")
    public Result<List<UserDto>> myFollowers(
            HttpServletRequest request,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(1000) int size
    ) {
        Long userId = AuthContext.requireUserId(request);
        return Result.ok(userService.myFollowers(userId, page, size).stream().map(this::toDto).toList());
    }

    @GetMapping("/search")
    public Result<List<UserDoc>> searchUsers(
            HttpServletRequest request,
            @RequestParam @NotBlank String keyword,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size
    ) {
        List<UserDoc> list = userSearchService.searchByNickname(keyword, page, size);
        searchLogService.recordSearch(AuthContext.requireUserId(request), keyword, 1);
        return Result.ok(list);
    }

    @PostMapping("/search/rebuild")
    public Result<RebuildResp> rebuildUserIndex(HttpServletRequest request) {
        AuthContext.requireAdmin(request);
        return Result.ok(RebuildResp.builder().synced(userSearchService.rebuildAllUsers()).build());
    }

    private UserDto toDto(User user) {
        return UserDto.builder()
                .id(user.getId())
                .openid(user.getOpenid())
                .nickname(user.getNickname())
                .avatarUrl(user.getAvatarUrl())
                .bio(user.getBio())
                .role(user.getRole())
                .followerCount(user.getFollowerCount())
                .followingCount(user.getFollowingCount())
                .createdAt(user.getCreatedAt())
                .updatedAt(user.getUpdatedAt())
                .build();
    }

    private MeDto toMeDto(UserService.UserProfile profile) {
        User user = profile.user();
        return MeDto.builder()
                .id(user.getId())
                .openid(user.getOpenid())
                .nickname(user.getNickname())
                .avatarUrl(user.getAvatarUrl())
                .bio(user.getBio())
                .role(user.getRole())
                .followerCount(profile.followerCount())
                .followingCount(profile.followingCount())
                .myRecipeCount(profile.myRecipeCount())
                .myBlogCount(profile.myBlogCount())
                .favoriteCount(profile.favoriteCount())
                .createdAt(user.getCreatedAt())
                .updatedAt(user.getUpdatedAt())
                .build();
    }

    @Getter
    @Setter
    public static class UpdateMeReq {
        private String nickname;
        private String avatarUrl;
        private String bio;
    }

    @Getter
    @lombok.Builder
    public static class UserDto {
        private Long id;
        private String openid;
        private String nickname;
        private String avatarUrl;
        private String bio;
        private Integer role;
        private Integer followerCount;
        private Integer followingCount;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
    }

    @Getter
    @lombok.Builder
    public static class MeDto {
        private Long id;
        private String openid;
        private String nickname;
        private String avatarUrl;
        private String bio;
        private Integer role;
        private Long myRecipeCount;
        private Long myBlogCount;
        private Long favoriteCount;
        private Long followerCount;
        private Long followingCount;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
    }

    @Getter
    @lombok.Builder
    public static class RebuildResp {
        private Long synced;
    }
}
