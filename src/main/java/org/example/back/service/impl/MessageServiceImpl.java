package org.example.back.service.impl;

import lombok.RequiredArgsConstructor;
import org.example.back.common.ResultCode;
import org.example.back.common.exception.BizException;
import org.example.back.domain.entity.Conversation;
import org.example.back.domain.entity.Message;
import org.example.back.repository.ConversationRepository;
import org.example.back.repository.MessageRepository;
import org.example.back.service.ConversationService;
import org.example.back.service.MessageService;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class MessageServiceImpl implements MessageService {

    private final ConversationService conversationService;
    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;

    @Override
    @Transactional
    public SavedMessage saveChatMessage(Long senderId, Long receiverId, String content, Integer type, String clientMsgId) {
        if (senderId == null || receiverId == null) {
            throw new BizException(ResultCode.PARAM_ERROR, "用户不能为空");
        }
        if (content == null || content.isBlank()) {
            throw new BizException(ResultCode.PARAM_ERROR, "content 不能为空");
        }
        if (clientMsgId == null || clientMsgId.isBlank()) {
            throw new BizException(ResultCode.PARAM_ERROR, "clientMsgId 不能为空");
        }
        if (clientMsgId.length() > 64) {
            throw new BizException(ResultCode.PARAM_ERROR, "clientMsgId 过长");
        }
        Integer safeType = (type == null ? 1 : type);

        Message existed = messageRepository.findBySenderIdAndClientMsgId(senderId, clientMsgId).orElse(null);
        if (existed != null) {
            return new SavedMessage(existed.getConversationId(), existed, true);
        }

        Conversation conversation = conversationService.getOrCreateConversation(senderId, receiverId);

        Message m = new Message();
        m.setConversationId(conversation.getId());
        m.setClientMsgId(clientMsgId);
        m.setSenderId(senderId);
        m.setReceiverId(receiverId);
        m.setContent(content);
        m.setType(safeType);
        m.setReadStatus(0);
        m = messageRepository.save(m);

        String lastContent = truncate(content, 255);
        boolean receiverIsUser1 = receiverId.equals(conversation.getUser1Id());
        if (receiverIsUser1) {
            conversationRepository.updateAfterNewMessageToUser1(conversation.getId(), m.getId(), lastContent);
        } else {
            conversationRepository.updateAfterNewMessageToUser2(conversation.getId(), m.getId(), lastContent);
        }

        return new SavedMessage(conversation.getId(), m, true);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Message> listHistory(Long conversationId, Long userId, Long lastId, int size) {
        Conversation c = conversationService.getByIdForUser(conversationId, userId);
        int safeSize = Math.max(1, Math.min(size, 200));
        if (lastId == null || lastId <= 0) {
            return messageRepository.findLatestByConversation(c.getId(), userId, PageRequest.of(0, safeSize));
        }
        return messageRepository.findHistoryByConversation(c.getId(), userId, lastId, PageRequest.of(0, safeSize));
    }

    private String truncate(String s, int maxLen) {
        if (s == null) {
            return null;
        }
        if (s.length() <= maxLen) {
            return s;
        }
        return s.substring(0, maxLen);
    }
}

