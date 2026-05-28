package org.example.back.service;

import org.example.back.domain.entity.Message;

import java.util.List;

public interface MessageService {

    SavedMessage saveChatMessage(Long senderId, Long receiverId, String content, Integer type, String clientMsgId);

    List<Message> listHistory(Long conversationId, Long userId, Long lastId, int size);

    record SavedMessage(Long conversationId, Message message, boolean receiverIsOnlineCandidate) {
    }
}

