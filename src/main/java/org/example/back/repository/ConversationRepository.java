package org.example.back.repository;

import org.example.back.domain.entity.Conversation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ConversationRepository extends JpaRepository<Conversation, Long> {

    Optional<Conversation> findByUser1IdAndUser2Id(Long user1Id, Long user2Id);

    List<Conversation> findByUser1IdOrUser2IdOrderByUpdatedAtDesc(Long user1Id, Long user2Id);

    @Query("""
            select
              coalesce(sum(case when c.user1Id = :userId then c.user1Unread else 0 end), 0)
              + coalesce(sum(case when c.user2Id = :userId then c.user2Unread else 0 end), 0)
            from Conversation c
            where c.user1Id = :userId or c.user2Id = :userId
            """)
    Long sumUnreadByUserId(@Param("userId") Long userId);

    @Modifying
    @Query("""
            update Conversation c
            set c.lastMessageId = :messageId,
                c.lastMessageContent = :content,
                c.user1Unread = c.user1Unread + 1
            where c.id = :conversationId
            """)
    int updateAfterNewMessageToUser1(@Param("conversationId") Long conversationId,
                                    @Param("messageId") Long messageId,
                                    @Param("content") String content);

    @Modifying
    @Query("""
            update Conversation c
            set c.lastMessageId = :messageId,
                c.lastMessageContent = :content,
                c.user2Unread = c.user2Unread + 1
            where c.id = :conversationId
            """)
    int updateAfterNewMessageToUser2(@Param("conversationId") Long conversationId,
                                    @Param("messageId") Long messageId,
                                    @Param("content") String content);

    @Modifying
    @Query("update Conversation c set c.user1Unread = 0 where c.id = :conversationId")
    int resetUser1Unread(@Param("conversationId") Long conversationId);

    @Modifying
    @Query("update Conversation c set c.user2Unread = 0 where c.id = :conversationId")
    int resetUser2Unread(@Param("conversationId") Long conversationId);
}

