package com.ddf.vodsystem.vod;

public record VodUpdateRequestDTO(
        String title,
        String description,
        Boolean isPublic
) {}
