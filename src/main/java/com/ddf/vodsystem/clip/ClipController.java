package com.ddf.vodsystem.clip;

import com.ddf.vodsystem.common.dto.APIResponse;
import com.ddf.vodsystem.user.User;
import org.springframework.core.io.Resource;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.TimeUnit;

@RestController
@RequestMapping("/api/v1/clips")
public class ClipController {
    private final ClipService clipService;
    private static final String SUCCESS = "success";
    private static final String FILENAME_HEADER = "inline; filename=\"%s\"";

    public ClipController(ClipService clipService) {
        this.clipService = clipService;
    }

    /**
     * Lists all active (non-deleted) clips belonging to the authenticated user.
     *
     * @return {@code 200 OK} wrapping the user's active clips as {@link ClipResponseDTO} DTOs
     */
    @GetMapping("")
    public ResponseEntity<APIResponse<List<ClipResponseDTO>>> getClips(@AuthenticationPrincipal User user) {
        List<Clip> clips = clipService.getClipsByUser(user);
        List<ClipResponseDTO> clipDTOs = clips.stream()
                .map(ClipResponseDTO::from)
                .toList();

        return ResponseEntity.ok(
                new APIResponse<>(SUCCESS,
                        "Clips retrieved successfully",
                        clipDTOs
                )
        );
    }

    /**
     * Retrieves a single clip: any active public one, or a private or soft-deleted one owned by
     * the authenticated user.
     *
     * @param id the ID of the clip to retrieve
     * @return {@code 200 OK} wrapping the clip as a {@link ClipResponseDTO} DTO
     */
    @GetMapping("/{id}")
    public ResponseEntity<APIResponse<ClipResponseDTO>> getClipById(@PathVariable Long id,
                                                               @AuthenticationPrincipal User user) {
        Clip clip = clipService.getClipById(id, user);
        ClipResponseDTO clipDTO = ClipResponseDTO.from(clip);

        return ResponseEntity.ok(
                new APIResponse<>(SUCCESS,
                        "Clip retrieved successfully",
                        clipDTO
                )
        );
    }

    /**
     * Applies a partial update to a clip's metadata; null fields are left unchanged.
     *
     * @param id           the ID of the clip to update
     * @param updateFields the title, description and/or visibility to overwrite
     * @return {@code 200 OK} wrapping the updated clip as a {@link ClipResponseDTO} DTO
     */
    @PatchMapping("/{id}")
    public ResponseEntity<APIResponse<ClipResponseDTO>> updateClip(@PathVariable Long id,
                                                           @RequestBody ClipUpdateRequestDTO updateFields,
                                                           @AuthenticationPrincipal User user) {
        Clip clip = clipService.updateClip(id, updateFields, user);
        ClipResponseDTO clipDTO = ClipResponseDTO.from(clip);

        return ResponseEntity.ok(
                new APIResponse<>(SUCCESS, "Clip updated successfully", clipDTO)
        );
    }

    /**
     * Soft-deletes a clip, moving it to the authenticated user's recycling bin.
     *
     * @param id the ID of the clip to delete
     * @return {@code 200 OK} with a confirmation message
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<APIResponse<String>> deleteClip(@PathVariable Long id,
                                                          @AuthenticationPrincipal User user) {
        clipService.deleteClip(id, user);

        return ResponseEntity.ok(
                new APIResponse<>(
                        SUCCESS,
                        "Clip deleted successfully",
                        "Clip with ID " + id + " has been deleted"
                )
        );
    }

    /**
     * Restores a soft-deleted clip from the recycling bin.
     *
     * @param id the ID of the clip to restore
     * @return {@code 200 OK} wrapping the restored clip as a {@link ClipResponseDTO} DTO
     */
    @PostMapping("/{id}/restore")
    public ResponseEntity<APIResponse<ClipResponseDTO>> restoreClip(@PathVariable Long id,
                                                                    @AuthenticationPrincipal User user) {
        Clip clip = clipService.restoreClip(id, user);

        return ResponseEntity.ok(
                new APIResponse<>(SUCCESS, "Clip restored successfully", ClipResponseDTO.from(clip))
        );
    }

    /**
     * Streams the clip's video file inline, supporting HTTP range requests.
     *
     * @param id the ID of the clip to download
     * @return {@code 200 OK} with the video resource, or {@code 404 Not Found} if the file is missing
     * @throws IOException if the resource's content length cannot be read
     */
    @GetMapping(value = "/{id}/media", produces = MediaType.ALL_VALUE)
    public ResponseEntity<Resource> downloadClip(@PathVariable Long id,
                                                 @AuthenticationPrincipal User user) throws IOException {
        Resource resource = clipService.downloadClip(id, user);

        if (resource == null || !resource.exists()) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        String.format(FILENAME_HEADER, resource.getFilename()))
                .contentType(MediaTypeFactory.getMediaType(resource)
                        .orElse(MediaType.APPLICATION_OCTET_STREAM))
                .contentLength(resource.contentLength())
                .body(resource);
    }

    /**
     * Streams the clip's thumbnail image with a private (browser-only) cache policy.
     *
     * @param id the ID of the clip whose thumbnail to download
     * @return {@code 200 OK} with the thumbnail resource, or {@code 404 Not Found} if the file is missing
     * @throws IOException if the resource's last-modified time cannot be read
     */
    @GetMapping("/{id}/thumbnail")
    public ResponseEntity<Resource> downloadThumbnail(@PathVariable Long id,
                                                      @AuthenticationPrincipal User user) throws IOException {
        Resource resource = clipService.downloadThumbnail(id, user);

        if (resource == null || !resource.exists()) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.ok()
                // private: visibility can change, so shared caches must not keep serving it
                .cacheControl(CacheControl.maxAge(2, TimeUnit.DAYS).cachePrivate())
                .lastModified(resource.lastModified())
                .header(HttpHeaders.CONTENT_DISPOSITION, String.format(FILENAME_HEADER, resource.getFilename()))
                .contentType(MediaTypeFactory.getMediaType(resource).orElse(MediaType.APPLICATION_OCTET_STREAM))
                .body(resource);
    }
}
