package com.ddf.vodsystem.clip;

public record ClipUpdateRequestDTO (
        String title,
        String description,
        Boolean isPublic
) {}
