package org.example.back.service.impl;

import lombok.RequiredArgsConstructor;
import org.example.back.common.ResultCode;
import org.example.back.common.exception.BizException;
import org.example.back.domain.entity.Conversation;
import org.example.back.repository.ConversationRepository;
import org.example.back.repository.MessageRepository;
import org.example.back.service.ConversationService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ConversationServiceImpl implements ConversationService {

    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;

    @Override
    @Transactional
    public Conversation getOrCreateConversation(Long userId1, Long userId2) {
        if (userId1 == null || userId2 == null) {
            throw new BizException(ResultCode.PARAM_ERROR, "用户不能为空");
        }
        long user1 = Math.min(userId1, userId2);
        long user2 = Math.max(userId1, userId2);
        return conversationRepository.findByUser1IdAndUser2Id(user1, user2).orElseGet(() -> {
            Conversation c = new Conversation();
            c.setUser1Id(user1);
            c.setUser2Id(user2);
            try {
                return conversationRepository.save(c);
            } catch (DataIntegrityViolationException e) {
                return conversationRepository.findByUser1IdAndUser2Id(user1, user2)
                        .orElseThrow(() -> new BizException(ResultCode.SERVER_ERROR, "会话创建失败"));
            }
        });
    }

    @Override
    @Transactional(readOnly = true)
    public Conversation getByIdForUser(Long conversationId, Long userId) {
        Conversation c = conversationRepository.findById(conversationId)
                .orElseThrow(() -> new BizException(ResultCode.NOT_FOUND, "会话不存在"));
        if (!userId.equals(c.getUser1Id()) && !userId.equals(c.getUser2Id())) {
            throw new BizException(ResultCode.AUTH_FORBIDDEN);
        }
        return c;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Conversation> listMyConversations(Long userId) {
        return conversationRepository.findByUser1IdOrUser2IdOrderByUpdatedAtDesc(userId, userId);
    }

    @Override
    @Transactional(readOnly = true)
    public int getUnreadCount(Long userId) {
        Long sum = conversationRepository.sumUnreadByUserId(userId);
        if (sum == null) {
            return 0;
        }
        if (sum > Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        return sum.intValue();
    }

    @Override
    @Transactional
    public void markRead(Long conversationId, Long userId) {
        Conversation c = getByIdForUser(conversationId, userId);
        if (userId.equals(c.getUser1Id())) {
            conversationRepository.resetUser1Unread(conversationId);
        } else {
            conversationRepository.resetUser2Unread(conversationId);
        }
        messageRepository.markRead(conversationId, userId);
    }
}

