package com.recallbox.repository;

import com.recallbox.entity.MessageSource;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MessageSourceRepository extends JpaRepository<MessageSource, UUID> {
    List<MessageSource> findByMessageIdIn(Collection<UUID> messageIds);
}
