package com.ddf.vodsystem.vod;

import com.ddf.vodsystem.user.UploaderDTO;

import java.time.Instant;

public record VodResponseDTO(
        Long id,
        Long userId,
        String title,
        String description,
        Float duration,
        Instant createdAt,
        boolean isPublic,
        UploaderDTO uploader
) {}
