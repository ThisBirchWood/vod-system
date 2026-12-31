package com.ddf.vodsystem.clip;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.ddf.vodsystem.auth.ForbiddenException;
import com.ddf.vodsystem.auth.NotAuthenticatedException;
import com.ddf.vodsystem.common.MutableClock;
import com.ddf.vodsystem.common.properties.MediaProperties;
import com.ddf.vodsystem.common.services.DirectoryService;
import com.ddf.vodsystem.media.MetadataService;
import com.ddf.vodsystem.media.ThumbnailService;
import com.ddf.vodsystem.user.User;

/** Unit tests for visibility, ownership, soft deletion, restore, and expiration rules of {@link ClipService}. */
@ExtendWith(MockitoExtension.class)
class ClipServiceTest {
    @Mock private ClipRepository clipRepository;
    @Mock private DirectoryService directoryService;
    @Mock private MetadataService metadataService;
    @Mock private ThumbnailService thumbnailService;

    MutableClock clock;
    MediaProperties mediaProperties;

    private ClipService clipService;
    private final User owner = user(1L);
    private final User stranger = user(2L);

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2026-01-01T00:00:00Z"));
        mediaProperties = new MediaProperties(Duration.ofSeconds(5));

        clipService = new ClipService(
            clipRepository,
            directoryService,
            metadataService,
            thumbnailService,
            mediaProperties,
            clock);
    }

    @Nested
    @DisplayName("getClipById()")
    class GetClipById {
        @Test
        void anyoneCanViewAPublicClip() {
            Clip clip = stored(true);

            assertSame(clip, clipService.getClipById(clip.getId(), null));
            assertSame(clip, clipService.getClipById(clip.getId(), stranger));
        }

        @Test
        void privateClipIsNotFoundForAnyoneButItsOwner() {
            Clip clip = stored(false);

            assertThrows(ClipNotFoundException.class, () -> clipService.getClipById(clip.getId(), null));
            assertThrows(ClipNotFoundException.class, () -> clipService.getClipById(clip.getId(), stranger));
            assertSame(clip, clipService.getClipById(clip.getId(), owner));
        }

        @Test
        void deletedPublicClipIsNotFoundForNonOwners() {
            Clip clip = stored(true);
            clip.setDeletedAt(Instant.now(clock));

            assertThrows(ClipNotFoundException.class, () -> clipService.getClipById(clip.getId(), null));
            assertThrows(ClipNotFoundException.class, () -> clipService.getClipById(clip.getId(), stranger));
            assertSame(clip, clipService.getClipById(clip.getId(), owner));
        }
    }

    @Nested
    @DisplayName("getDeletedClipsByUser()")
    class GetDeletedClipsByUser {
        @Test
        void returnsUsersDeletedClips() {
            Clip deletedClip = expiredClip(1L, "video1.mp4", "thumb1.png");
            when(clipRepository.findDeletedByUser(owner)).thenReturn(List.of(deletedClip));

            List<Clip> result = clipService.getDeletedClipsByUser(owner);

            assertEquals(List.of(deletedClip), result);
        }

        @Test
        void unauthenticatedThrowsNotAuthenticated() {
            assertThrows(NotAuthenticatedException.class, () -> clipService.getDeletedClipsByUser(null));
            verifyNoInteractions(clipRepository);
        }
    }

    @Nested
    @DisplayName("updateClip()")
    class UpdateClip {
        @Test
        void ownerCanChangeVisibilityWithoutTouchingOtherFields() {
            Clip clip = stored(false);
            when(clipRepository.saveAndFlush(clip)).thenReturn(clip);

            clipService.updateClip(clip.getId(), new ClipUpdateRequestDTO(null, null, true), owner);

            assertTrue(clip.isPublic());
            assertEquals("title", clip.getTitle());
        }

        @Test
        void nonOwnerCannotUpdateAClip() {
            Clip publicClip = stored(true);
            ClipUpdateRequestDTO update = new ClipUpdateRequestDTO("hijacked", null, null);

            assertThrows(NotAuthenticatedException.class, () -> clipService.updateClip(publicClip.getId(), update, null));
            assertThrows(ForbiddenException.class, () -> clipService.updateClip(publicClip.getId(), update, stranger));
            verify(clipRepository, never()).saveAndFlush(any());
        }
    }

    @Nested
    @DisplayName("deleteClip()")
    class DeleteClip {
        @Test
        void deleteClip_setsDeletedAt(@TempDir Path tempDir) throws IOException {
            Clip clip = stored(false);
            when(clipRepository.save(clip)).thenReturn(clip);

            // Create paths
            Path video = Files.createFile(tempDir.resolve("video"));
            Path thumbnail = Files.createFile(tempDir.resolve("thumbnail"));

            clip.setVideoPath(video.toString());
            clip.setThumbnailPath(thumbnail.toString());

            Clip deleted = clipService.deleteClip(clip.getId(), owner);

            // Assert
            assertNotNull(deleted.getDeletedAt());
            assertEquals(Instant.now(clock), clip.getDeletedAt());
        }

        @Test
        void deleteClip_doesNotRemoveFromDatabase() {
            Clip clip = stored(false);
            when(clipRepository.save(clip)).thenReturn(clip);

            clipService.deleteClip(clip.getId(), owner);

            verify(clipRepository).save(clip);
            verify(clipRepository, never()).delete(any());
            verify(clipRepository, never()).deleteById(any());
        }

        @Test
        void deleteClip_filesStayIntact(@TempDir Path tempDir) throws IOException {
            Clip clip = stored(false);

            // Create path
            Path video = Files.createFile(tempDir.resolve("video"));
            Path thumbnail = Files.createFile(tempDir.resolve("thumbnail"));

            clip.setVideoPath(video.toString());
            clip.setThumbnailPath(thumbnail.toString());

            clipService.deleteClip(clip.getId(), owner);

            // Assert
            assertTrue(Files.exists(video));
            assertTrue(Files.exists(thumbnail));
        }

        @Test
        void deleteClip_alreadyDeletedKeepsOriginalDeletedAt() {
            Clip clip = stored(false);
            Instant originalDeletedAt = Instant.now(clock);
            clip.setDeletedAt(originalDeletedAt);

            clock.advance(Duration.ofSeconds(10));

            Clip result = clipService.deleteClip(clip.getId(), owner);

            assertEquals(originalDeletedAt, result.getDeletedAt());
            verify(clipRepository, never()).save(any());
        }

        @Test
        void deleteClip_unauthenticatedThrowsNotAuthenticated() {
            assertThrows(NotAuthenticatedException.class, () -> clipService.deleteClip(20L, null));
            verifyNoInteractions(clipRepository);
        }

        @Test
        void deleteClip_strangerCannotDeletePrivateClip() {
            Clip privateClip = stored(false);

            assertThrows(ClipNotFoundException.class, () -> clipService.deleteClip(privateClip.getId(), stranger));
            verify(clipRepository, never()).save(any());
            verify(clipRepository, never()).delete(any());
        }
    }

    @Nested
    @DisplayName("restoreClip()")
    class RestoreClip {
        @Test
        void restoreClip_clearsDeletedAt() {
            Clip clip = stored(false);
            clip.setDeletedAt(Instant.now(clock));
            when(clipRepository.save(clip)).thenReturn(clip);

            Clip restored = clipService.restoreClip(clip.getId(), owner);

            assertNull(restored.getDeletedAt());
            verify(clipRepository).save(clip);
        }

        @Test
        void restoreClip_notDeletedDoesNotSave() {
            Clip clip = stored(false);

            Clip result = clipService.restoreClip(clip.getId(), owner);

            assertNull(result.getDeletedAt());
            verify(clipRepository, never()).save(any());
        }

        @Test
        void restoreClip_unauthenticatedThrowsNotAuthenticated() {
            assertThrows(NotAuthenticatedException.class, () -> clipService.restoreClip(20L, null));
            verifyNoInteractions(clipRepository);
        }

        @Test
        void restoreClip_strangerCannotRestoreDeletedClip() {
            Clip deletedPublicClip = stored(true);
            deletedPublicClip.setDeletedAt(Instant.now(clock));

            assertThrows(ClipNotFoundException.class, () -> clipService.restoreClip(deletedPublicClip.getId(), stranger));
            verify(clipRepository, never()).save(any());
        }
    }

    @Nested
    @DisplayName("deleteExpiredClips()")
    class DeleteExpiredClips {
        @Test
        void deleteExpiredClips_queriesWithRetentionCutoff() {
            clock.advance(Duration.ofSeconds(30));
            Instant expectedCutoff = Instant.now(clock).minus(mediaProperties.recyclingBinRetention());
            when(clipRepository.findByDeletedAtBefore(expectedCutoff)).thenReturn(List.of());

            clipService.deleteExpiredClips();

            verify(clipRepository).findByDeletedAtBefore(expectedCutoff);
        }

        @Test
        void deleteExpiredClips_deletesExpiredClipIdsFromDatabase(@TempDir Path tempDir) {
            Clip clip1 = expiredClip(1L, "video1.mp4", "thumb1.png");
            Clip clip2 = expiredClip(2L, "video2.mp4", "thumb2.png");
            when(clipRepository.findByDeletedAtBefore(any())).thenReturn(List.of(clip1, clip2));
            when(directoryService.resolvePath(anyString())).thenAnswer(inv -> tempDir.resolve((String) inv.getArgument(0)));

            clipService.deleteExpiredClips();

            verify(clipRepository).deleteAllById(List.of(1L, 2L));
        }

        @Test
        void deleteExpiredClips_deletesVideoAndThumbnailFiles(@TempDir Path tempDir) throws IOException {
            Path video1 = Files.createFile(tempDir.resolve("video1.mp4"));
            Path thumb1 = Files.createFile(tempDir.resolve("thumb1.png"));
            Path video2 = Files.createFile(tempDir.resolve("video2.mp4"));
            Path thumb2 = Files.createFile(tempDir.resolve("thumb2.png"));

            Clip clip1 = expiredClip(1L, "video1.mp4", "thumb1.png");
            Clip clip2 = expiredClip(2L, "video2.mp4", "thumb2.png");
            when(clipRepository.findByDeletedAtBefore(any())).thenReturn(List.of(clip1, clip2));
            when(directoryService.resolvePath(anyString())).thenAnswer(inv -> tempDir.resolve((String) inv.getArgument(0)));

            clipService.deleteExpiredClips();

            assertFalse(Files.exists(video1));
            assertFalse(Files.exists(thumb1));
            assertFalse(Files.exists(video2));
            assertFalse(Files.exists(thumb2));
        }

        @Test
        void deleteExpiredClips_whenNoneExpiredDoesNothing() {
            when(clipRepository.findByDeletedAtBefore(any())).thenReturn(List.of());

            clipService.deleteExpiredClips();

            verify(clipRepository, never()).deleteAllById(any());
            verifyNoInteractions(directoryService);
        }

        @Test
        void deleteExpiredClips_missingFilesDoNotFailJob(@TempDir Path tempDir) throws IOException {
            Path thumb = Files.createFile(tempDir.resolve("thumb1.png"));
            Clip clip = expiredClip(1L, "missing-video.mp4", "thumb1.png");
            when(clipRepository.findByDeletedAtBefore(any())).thenReturn(List.of(clip));
            when(directoryService.resolvePath(anyString())).thenAnswer(inv -> tempDir.resolve((String) inv.getArgument(0)));

            assertDoesNotThrow(() -> clipService.deleteExpiredClips());

            verify(clipRepository).deleteAllById(List.of(1L));
            assertFalse(Files.exists(thumb));
        }

        @Test
        void deleteExpiredClips_ioExceptionDoesNotAbortRemainingClips(@TempDir Path tempDir) throws IOException {
            Path nonEmptyDir = Files.createDirectories(tempDir.resolve("unremovable-dir"));
            Files.createFile(nonEmptyDir.resolve("child"));
            Path video2 = Files.createFile(tempDir.resolve("video2.mp4"));
            Path thumb2 = Files.createFile(tempDir.resolve("thumb2.png"));

            Clip failingClip = expiredClip(1L, "unremovable-dir", "thumb1.png");
            Clip healthyClip = expiredClip(2L, "video2.mp4", "thumb2.png");
            when(clipRepository.findByDeletedAtBefore(any())).thenReturn(List.of(failingClip, healthyClip));
            when(directoryService.resolvePath(anyString())).thenAnswer(inv -> tempDir.resolve((String) inv.getArgument(0)));

            assertDoesNotThrow(() -> clipService.deleteExpiredClips());

            verify(clipRepository).deleteAllById(List.of(1L, 2L));
            assertFalse(Files.exists(video2));
            assertFalse(Files.exists(thumb2));
        }
    }

    private Clip expiredClip(Long id, String videoPath, String thumbnailPath) {
        Clip clip = new Clip();
        clip.setId(id);
        clip.setUser(owner);
        clip.setVideoPath(videoPath);
        clip.setThumbnailPath(thumbnailPath);
        clip.setDeletedAt(Instant.now(clock).minus(mediaProperties.recyclingBinRetention()).minusSeconds(1));
        return clip;
    }

    private Clip stored(boolean isPublic) {
        Clip clip = new Clip();
        clip.setId(isPublic ? 10L : 20L);
        clip.setUser(owner);
        clip.setTitle("title");
        clip.setPublic(isPublic);
        clip.setDeletedAt(null);
        when(clipRepository.findById(clip.getId())).thenReturn(Optional.of(clip));
        return clip;
    }

    private static User user(Long id) {
        User user = new User();
        user.setId(id);
        return user;
    }
}
