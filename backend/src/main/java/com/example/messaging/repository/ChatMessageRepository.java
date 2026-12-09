package com.example.messaging.repository;

import com.example.messaging.domain.ChatMessage;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

    @Query("""
            select m from ChatMessage m
            join fetch m.sender
            join fetch m.recipient
            where (m.sender.username = :first and m.recipient.username = :second)
               or (m.sender.username = :second and m.recipient.username = :first)
            order by m.sentAt desc, m.id desc
            """)
    List<ChatMessage> findRecentConversation(
            @Param("first") String first,
            @Param("second") String second,
            Pageable pageable
    );
}
