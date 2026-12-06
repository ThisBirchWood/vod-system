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
        UploaderDTO uploader
) {}