package com.ddf.vodsystem.user;

import java.time.Instant;

/**
 * The authenticated user's own profile. Only ever returned to that user, so it carries their
 * email and stream key, but never internal fields such as the Google ID or role.
 */
public record UserResponseDTO(
        Long id,
        String username,
        String name,
        String email,
        String profilePictureUrl,
        String streamKey,
        Instant createdAt,
        Instant usernameChangedAt
) {
    public static UserResponseDTO from(User user) {
        return new UserResponseDTO(
                user.getId(),
                user.getUsername(),
                user.getName(),
                user.getEmail(),
                user.getProfilePictureUrl(),
                user.getStreamKey(),
                user.getCreatedAt(),
                user.getUsernameChangedAt()
        );
    }
}
