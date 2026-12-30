package com.ddf.vodsystem.common.properties;

import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

@Validated
@ConfigurationProperties(prefix = "app.media")
public record MediaProperties(
        @NotNull Duration recyclingBinRetention
) {}
