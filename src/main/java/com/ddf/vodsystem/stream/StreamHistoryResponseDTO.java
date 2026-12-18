package com.ddf.vodsystem.stream;

import java.time.Instant;

/**
 * One past or current stream, without its owner.
 */
public record StreamHistoryResponseDTO(
        Long id,
        Instant startDate,
        Instant endDate,
        Instant lastSeen
) {
    public static StreamHistoryResponseDTO from(Stream stream) {
        return new StreamHistoryResponseDTO(
                stream.getId(),
                stream.getStartDate(),
                stream.getEndDate(),
                stream.getLastSeen()
        );
    }
}
