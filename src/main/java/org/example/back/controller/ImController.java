package org.example.back.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Builder;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.example.back.common.Result;
import org.example.back.domain.entity.Conversation;
import org.example.back.domain.entity.Message;
import org.example.back.domain.entity.User;
import org.example.back.repository.UserRepository;
import org.example.back.service.ConversationService;
import org.example.back.service.MessageService;
import org.example.back.util.AuthContext;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/im")
@RequiredArgsConstructor
@Validated
public class ImController {

    private final ConversationService conversationService;
    private final MessageService messageService;
    private final UserRepository userRepository;

    @GetMapping("/conversations")
    public Result<List<ConversationDto>> myConversations(HttpServletRequest request) {
        Long userId = AuthContext.requireUserId(request);
        List<Conversation> conversations = conversationService.listMyConversations(userId);
        Set<Long> peerIds = conversations.stream()
                .map(c -> c.getUser1Id().equals(userId) ? c.getUser2Id() : c.getUser1Id())
                .collect(Collectors.toSet());
        Map<Long, User> userMap = userRepository.findAllById(peerIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        return Result.ok(conversations.stream().map(c -> {
            long peerId = c.getUser1Id().equals(userId) ? c.getUser2Id() : c.getUser1Id();
            return toDto(c, userId, userMap.get(peerId));
        }).toList());
    }

    @GetMapping("/conversations/{id}/messages")
    public Result<List<MessageDto>> history(
            HttpServletRequest request,
            @PathVariable Long id,
            @RequestParam(required = false) @Min(1) Long lastId,
            @RequestParam(defaultValue = "20") @Min(1) @Max(200) int size
    ) {
        Long userId = AuthContext.requireUserId(request);
        List<Message> list = messageService.listHistory(id, userId, lastId, size);
        return Result.ok(list.stream().map(m -> toMessageDto(m, userId)).toList());
    }

    @PostMapping("/conversations/{id}/read")
    public Result<Void> read(HttpServletRequest request, @PathVariable Long id) {
        Long userId = AuthContext.requireUserId(request);
        conversationService.markRead(id, userId);
        return Result.ok();
    }

    private ConversationDto toDto(Conversation c, Long currentUserId, User peerUser) {
        long peerId = c.getUser1Id().equals(currentUserId) ? c.getUser2Id() : c.getUser1Id();
        int unread = c.getUser1Id().equals(currentUserId) ? c.getUser1Unread() : c.getUser2Unread();
        return ConversationDto.builder()
                .id(c.getId())
                .peerId(peerId)
                .peerNickname(peerUser == null ? null : peerUser.getNickname())
                .peerAvatarUrl(peerUser == null ? null : peerUser.getAvatarUrl())
                .lastMessageId(c.getLastMessageId())
                .lastMessageContent(c.getLastMessageContent())
                .unreadCount(unread)
                .updatedAt(c.getUpdatedAt())
                .build();
    }

    private MessageDto toMessageDto(Message m, Long currentUserId) {
        return MessageDto.builder()
                .id(m.getId())
                .conversationId(m.getConversationId())
                .senderId(m.getSenderId())
                .receiverId(m.getReceiverId())
                .content(m.getContent())
                .type(m.getType())
                .readStatus(m.getReadStatus())
                .createdAt(m.getCreatedAt())
                .isSelf(m.getSenderId().equals(currentUserId))
                .build();
    }

    @Getter
    @Builder
    public static class ConversationDto {
        private Long id;
        private Long peerId;
        private String peerNickname;
        private String peerAvatarUrl;
        private Long lastMessageId;
        private String lastMessageContent;
        private Integer unreadCount;
        private LocalDateTime updatedAt;
    }

    @Getter
    @Builder
    public static class MessageDto {
        private Long id;
        private Long conversationId;
        private Long senderId;
        private Long receiverId;
        private String content;
        private Integer type;
        private Integer readStatus;
        private LocalDateTime createdAt;
        private Boolean isSelf;
    }
}
