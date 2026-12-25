package com.recallbox.repository;

import com.recallbox.entity.Message;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MessageRepository extends JpaRepository<Message, UUID> {
    List<Message> findByConversationIdOrderByCreatedAtAsc(UUID conversationId);
    /** Pass PageRequest.of(0, n, Sort.by(DESC, "createdAt")) to get the n most recent messages. */
    List<Message> findByConversationId(UUID conversationId, Pageable pageable);
}
