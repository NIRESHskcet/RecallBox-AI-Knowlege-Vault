package com.recallbox.dto;

import com.recallbox.entity.User;
import java.time.Instant;
import java.util.UUID;

public record UserResponse(UUID id, String email, String displayName, String avatarUrl, Instant createdAt) {
    public static UserResponse from(User u) {
        return new UserResponse(u.getId(), u.getEmail(), u.getDisplayName(), u.getAvatarUrl(), u.getCreatedAt());
    }
}
