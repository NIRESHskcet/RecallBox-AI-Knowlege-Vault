package com.recallbox.repository;

import com.recallbox.entity.Tag;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TagRepository extends JpaRepository<Tag, UUID> {
    Optional<Tag> findByUserIdAndNormalizedName(UUID userId, String normalizedName);
    Optional<Tag> findByIdAndUserId(UUID id, UUID userId);
    List<Tag> findByUserIdOrderByNameAsc(UUID userId);
}
