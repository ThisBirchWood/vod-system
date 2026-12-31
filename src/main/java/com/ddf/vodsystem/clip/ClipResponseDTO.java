package com.ddf.vodsystem.clip;

import com.ddf.vodsystem.user.UploaderDTO;

import java.time.Instant;

public record ClipResponseDTO(
        Long id,
        Long userId,
        String title,
        String description,
        Float duration,
        Instant createdAt,
        boolean isPublic,
        Instant deletedAt,
        UploaderDTO uploader
) {
    public static ClipResponseDTO from(Clip clip) {
        return new ClipResponseDTO(
                clip.getId(),
                clip.getUser().getId(),
                clip.getTitle(),
                clip.getDescription(),
                clip.getDuration(),
                clip.getCreatedAt(),
                clip.isPublic(),
                clip.getDeletedAt(),
                UploaderDTO.from(clip.getUser())
        );
    }
}