package com.recallbox.repository;

import com.recallbox.entity.User;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, UUID> {
    Optional<User> findByGoogleSubject(String googleSubject);
    Optional<User> findByIdAndDeletedAtIsNull(UUID id);
    List<User> findByDeletedAtBefore(Instant cutoff);
}
