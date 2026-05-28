package org.example.back.repository;

import org.example.back.domain.entity.Message;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface MessageRepository extends JpaRepository<Message, Long> {

    Optional<Message> findBySenderIdAndClientMsgId(Long senderId, String clientMsgId);

    @Query("""
            select m from Message m
            where m.conversationId = :conversationId
              and ((m.senderId = :userId and m.deletedBySender = 0) or (m.receiverId = :userId and m.deletedByReceiver = 0))
            order by m.id desc
            """)
    List<Message> findLatestByConversation(@Param("conversationId") Long conversationId, @Param("userId") Long userId, Pageable pageable);

    @Query("""
            select m from Message m
            where m.conversationId = :conversationId
              and m.id < :lastId
              and ((m.senderId = :userId and m.deletedBySender = 0) or (m.receiverId = :userId and m.deletedByReceiver = 0))
            order by m.id desc
            """)
    List<Message> findHistoryByConversation(@Param("conversationId") Long conversationId, @Param("userId") Long userId, @Param("lastId") Long lastId, Pageable pageable);

    @Modifying
    @Query("""
            update Message m
            set m.readStatus = 1
            where m.conversationId = :conversationId
              and m.receiverId = :userId
              and m.readStatus = 0
            """)
    int markRead(@Param("conversationId") Long conversationId, @Param("userId") Long userId);
}

