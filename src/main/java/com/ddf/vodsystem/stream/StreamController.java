package com.ddf.vodsystem.stream;

import com.ddf.vodsystem.common.dto.APIResponse;
import com.ddf.vodsystem.user.User;
import com.ddf.vodsystem.user.UserResponseDTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Optional;

@RestController
@RequestMapping("/api/v1/stream")
public class StreamController {
    private static final Logger logger = LoggerFactory.getLogger(StreamController.class);
    private static final String SUCCESS = "success";

    private final StreamService streamService;

    public StreamController(StreamService streamService) {
        this.streamService = streamService;
    }

    /**
     * Starts a new stream for the user owning the given stream key.
     * <p>
     * Called by nginx via its {@code on_publish} RTMP callback when a broadcast begins.
     *
     * @param streamKey the RTMP stream key identifying the broadcasting user
     * @return {@code 200 OK} wrapping the newly started stream as a {@link StreamHistoryResponseDTO}
     */
    // Called by nginx on_publish
    @PostMapping("/start")
    public ResponseEntity<APIResponse<StreamHistoryResponseDTO>> startStream(@RequestParam("name") String streamKey) {
        logger.info("Stream start callback for key: {}", streamKey);
        Stream stream = streamService.startStream(streamKey);
        return ResponseEntity.ok(new APIResponse<>(SUCCESS, "Stream started", StreamHistoryResponseDTO.from(stream)));
    }

    /**
     * Ends the active stream for the user owning the given stream key.
     * <p>
     * Called by nginx via its {@code on_publish_done} RTMP callback when a broadcast stops.
     *
     * @param streamKey the RTMP stream key identifying the broadcasting user
     * @return {@code 200 OK} confirming the stream was ended
     */
    // Called by nginx on_publish_done
    @PostMapping("/stop")
    public ResponseEntity<APIResponse<Void>> stopStream(@RequestParam("name") String streamKey) {
        logger.info("Stream stop callback for key: {}", streamKey);
        streamService.endStream(streamKey);
        return ResponseEntity.ok(new APIResponse<>(SUCCESS, "Stream ended", null));
    }

    /**
     * Records a liveness heartbeat for the active stream, keeping it from being reaped as stale.
     * <p>
     * Called periodically by nginx via its {@code on_update} RTMP callback.
     *
     * @param streamKey the RTMP stream key identifying the broadcasting user
     * @return {@code 200 OK} confirming the heartbeat was recorded
     */
    // Called by nginx on_update
    @PostMapping("/heartbeat")
    public ResponseEntity<APIResponse<Void>> heartbeat(@RequestParam("name") String streamKey) {
        streamService.heartbeatStream(streamKey);
        return ResponseEntity.ok(new APIResponse<>(SUCCESS, "Heartbeat recorded", null));
    }

    /**
     * Retrieves the stream history for the given user.
     *
     * @param userId the ID of the user whose stream history to retrieve; must be the authenticated user
     * @return {@code 200 OK} wrapping the user's past and current streams as {@link StreamHistoryResponseDTO}s
     */
    @GetMapping("/history/{userId}")
    public ResponseEntity<APIResponse<List<StreamHistoryResponseDTO>>> getStreamHistory(@PathVariable Long userId,
                                                                                      @AuthenticationPrincipal User user) {
        List<StreamHistoryResponseDTO> history = streamService.getStreamHistory(userId, user).stream()
                .map(StreamHistoryResponseDTO::from)
                .toList();
        return ResponseEntity.ok(new APIResponse<>(SUCCESS, "Stream history retrieved", history));
    }

    /**
     * Reports whether the authenticated user is currently streaming.
     *
     * @return {@code 200 OK} wrapping a {@link StreamResponseDTO} indicating the live status and, if live,
     *         the active stream's ID
     */
    @GetMapping("/current")
    public ResponseEntity<APIResponse<StreamResponseDTO>> getCurrentStream(@AuthenticationPrincipal User user) {
        Optional<Stream> stream = streamService.getActiveStream(user);
        return stream.map(value -> ResponseEntity.ok(new APIResponse<>(SUCCESS,
                "Streaming status retrieved",
                new StreamResponseDTO(true, value.getId())))).orElseGet(() -> ResponseEntity.ok(new APIResponse<>(SUCCESS,
                "Streaming status retrieved",
                new StreamResponseDTO(false, null))));
    }

    /**
     * Replaces the authenticated user's stream key with a new random one. The old key stops working at once.
     *
     * @param user the authenticated user
     * @return {@code 200 OK} wrapping the updated user as a {@link UserResponseDTO}, carrying the new key;
     *         {@code 409} if the user is currently streaming
     */
    @PostMapping("/key")
    public ResponseEntity<APIResponse<UserResponseDTO>> rotateStreamKey(@AuthenticationPrincipal User user) {
        User updated = streamService.rotateStreamKey(user);
        return ResponseEntity.ok(new APIResponse<>(SUCCESS, "Stream key rotated successfully",
                UserResponseDTO.from(updated)));
    }
}
