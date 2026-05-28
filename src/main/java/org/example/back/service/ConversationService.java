package org.example.back.service;

import org.example.back.domain.entity.Conversation;

import java.util.List;

public interface ConversationService {

    Conversation getOrCreateConversation(Long userId1, Long userId2);

    Conversation getByIdForUser(Long conversationId, Long userId);

    List<Conversation> listMyConversations(Long userId);

    int getUnreadCount(Long userId);

    void markRead(Long conversationId, Long userId);
}

