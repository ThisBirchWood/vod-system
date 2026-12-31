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
        Instant deletedAt,
        UploaderDTO uploader
) {
    public static VodResponseDTO from(Vod vod) {
        return new VodResponseDTO(
                vod.getId(),
                vod.getUser().getId(),
                vod.getTitle(),
                vod.getDescription(),
                vod.getDuration(),
                vod.getCreatedAt(),
                vod.isPublic(),
                vod.getDeletedAt(),
                UploaderDTO.from(vod.getUser())
        );
    }
}
