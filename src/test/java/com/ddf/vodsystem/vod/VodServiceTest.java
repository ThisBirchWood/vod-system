package com.ddf.vodsystem.vod;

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

@ExtendWith(MockitoExtension.class)
class VodServiceTest {
    @Mock private VodRepository vodRepository;
    @Mock private DirectoryService directoryService;
    @Mock private MetadataService metadataService;
    @Mock private ThumbnailService thumbnailService;

    MutableClock clock;
    MediaProperties mediaProperties;

    private VodService vodService;
    private final User owner = user(1L);
    private final User stranger = user(2L);

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2026-01-01T00:00:00Z"));
        mediaProperties = new MediaProperties(Duration.ofSeconds(5));

        vodService = new VodService(
            vodRepository,
            directoryService,
            metadataService,
            thumbnailService,
            mediaProperties,
            clock);
    }

    @Nested
    @DisplayName("getVodById()")
    class GetVodById {
        @Test
        void anyoneCanViewAPublicVod() {
            Vod vod = stored(true);

            assertSame(vod, vodService.getVodById(vod.getId(), null));
            assertSame(vod, vodService.getVodById(vod.getId(), stranger));
        }

        @Test
        void privateVodIsNotFoundForAnyoneButItsOwner() {
            Vod vod = stored(false);

            assertThrows(VodNotFoundException.class, () -> vodService.getVodById(vod.getId(), null));
            assertThrows(VodNotFoundException.class, () -> vodService.getVodById(vod.getId(), stranger));
            assertSame(vod, vodService.getVodById(vod.getId(), owner));
        }

        @Test
        void deletedPublicVodIsNotFoundForNonOwners() {
            Vod vod = stored(true);
            vod.setDeletedAt(Instant.now(clock));

            assertThrows(VodNotFoundException.class, () -> vodService.getVodById(vod.getId(), null));
            assertThrows(VodNotFoundException.class, () -> vodService.getVodById(vod.getId(), stranger));
            assertSame(vod, vodService.getVodById(vod.getId(), owner));
        }
    }

    @Nested
    @DisplayName("getDeletedVodsByUser()")
    class GetDeletedVodsByUser {
        @Test
        void returnsUsersDeletedVods() {
            Vod deletedVod = expiredVod(1L, "video1.mp4", "thumb1.png");
            when(vodRepository.findDeletedByUser(owner)).thenReturn(List.of(deletedVod));

            List<Vod> result = vodService.getDeletedVodsByUser(owner);

            assertEquals(List.of(deletedVod), result);
        }

        @Test
        void unauthenticatedThrowsNotAuthenticated() {
            assertThrows(NotAuthenticatedException.class, () -> vodService.getDeletedVodsByUser(null));
            verifyNoInteractions(vodRepository);
        }
    }

    @Nested
    @DisplayName("updateVod()")
    class UpdateVod {
        @Test
        void ownerCanChangeVisibilityWithoutTouchingOtherFields() {
            Vod vod = stored(false);
            when(vodRepository.saveAndFlush(vod)).thenReturn(vod);

            vodService.updateVod(vod.getId(), new VodUpdateRequestDTO(null, null, true), owner);

            assertTrue(vod.isPublic());
            assertEquals("title", vod.getTitle());
        }

        @Test
        void nonOwnerCannotUpdateAVod() {
            Vod publicVod = stored(true);
            VodUpdateRequestDTO update = new VodUpdateRequestDTO("hijacked", null, null);

            assertThrows(NotAuthenticatedException.class, () -> vodService.updateVod(publicVod.getId(), update, null));
            assertThrows(ForbiddenException.class, () -> vodService.updateVod(publicVod.getId(), update, stranger));
            verify(vodRepository, never()).saveAndFlush(any());
        }
    }

    @Nested
    @DisplayName("deleteVod()")
    class DeleteVod {
        @Test
        void deleteVod_setsDeletedAt(@TempDir Path tempDir) throws IOException {
            Vod vod = stored(false);
            when(vodRepository.save(vod)).thenReturn(vod);

            Path video = Files.createFile(tempDir.resolve("video"));
            Path thumbnail = Files.createFile(tempDir.resolve("thumbnail"));

            vod.setVideoPath(video.toString());
            vod.setThumbnailPath(thumbnail.toString());

            Vod deleted = vodService.deleteVod(vod.getId(), owner);

            assertNotNull(deleted.getDeletedAt());
            assertEquals(Instant.now(clock), vod.getDeletedAt());
        }

        @Test
        void deleteVod_doesNotRemoveFromDatabase() {
            Vod vod = stored(false);
            when(vodRepository.save(vod)).thenReturn(vod);

            vodService.deleteVod(vod.getId(), owner);

            verify(vodRepository).save(vod);
            verify(vodRepository, never()).delete(any());
            verify(vodRepository, never()).deleteById(any());
        }

        @Test
        void deleteVod_filesStayIntact(@TempDir Path tempDir) throws IOException {
            Vod vod = stored(false);

            Path video = Files.createFile(tempDir.resolve("video"));
            Path thumbnail = Files.createFile(tempDir.resolve("thumbnail"));

            vod.setVideoPath(video.toString());
            vod.setThumbnailPath(thumbnail.toString());

            vodService.deleteVod(vod.getId(), owner);

            assertTrue(Files.exists(video));
            assertTrue(Files.exists(thumbnail));
        }

        @Test
        void deleteVod_alreadyDeletedKeepsOriginalDeletedAt() {
            Vod vod = stored(false);
            Instant originalDeletedAt = Instant.now(clock);
            vod.setDeletedAt(originalDeletedAt);

            clock.advance(Duration.ofSeconds(10));

            Vod result = vodService.deleteVod(vod.getId(), owner);

            assertEquals(originalDeletedAt, result.getDeletedAt());
            verify(vodRepository, never()).save(any());
        }

        @Test
        void deleteVod_unauthenticatedThrowsNotAuthenticated() {
            assertThrows(NotAuthenticatedException.class, () -> vodService.deleteVod(20L, null));
            verifyNoInteractions(vodRepository);
        }

        @Test
        void deleteVod_strangerCannotDeletePrivateVod() {
            Vod privateVod = stored(false);

            assertThrows(VodNotFoundException.class, () -> vodService.deleteVod(privateVod.getId(), stranger));
            verify(vodRepository, never()).save(any());
            verify(vodRepository, never()).delete(any());
        }
    }

    @Nested
    @DisplayName("restoreVod()")
    class RestoreVod {
        @Test
        void restoreVod_clearsDeletedAt() {
            Vod vod = stored(false);
            vod.setDeletedAt(Instant.now(clock));
            when(vodRepository.save(vod)).thenReturn(vod);

            Vod restored = vodService.restoreVod(vod.getId(), owner);

            assertNull(restored.getDeletedAt());
            verify(vodRepository).save(vod);
        }

        @Test
        void restoreVod_notDeletedDoesNotSave() {
            Vod vod = stored(false);

            Vod result = vodService.restoreVod(vod.getId(), owner);

            assertNull(result.getDeletedAt());
            verify(vodRepository, never()).save(any());
        }

        @Test
        void restoreVod_unauthenticatedThrowsNotAuthenticated() {
            assertThrows(NotAuthenticatedException.class, () -> vodService.restoreVod(20L, null));
            verifyNoInteractions(vodRepository);
        }

        @Test
        void restoreVod_strangerCannotRestoreDeletedVod() {
            Vod deletedPublicVod = stored(true);
            deletedPublicVod.setDeletedAt(Instant.now(clock));

            assertThrows(VodNotFoundException.class, () -> vodService.restoreVod(deletedPublicVod.getId(), stranger));
            verify(vodRepository, never()).save(any());
        }
    }

    @Nested
    @DisplayName("deleteExpiredVods()")
    class DeleteExpiredVods {
        @Test
        void deleteExpiredVods_queriesWithRetentionCutoff() {
            clock.advance(Duration.ofSeconds(30));
            Instant expectedCutoff = Instant.now(clock).minus(mediaProperties.recyclingBinRetention());
            when(vodRepository.findByDeletedAtBefore(expectedCutoff)).thenReturn(List.of());

            vodService.deleteExpiredVods();

            verify(vodRepository).findByDeletedAtBefore(expectedCutoff);
        }

        @Test
        void deleteExpiredVods_deletesExpiredVodIdsFromDatabase(@TempDir Path tempDir) {
            Vod vod1 = expiredVod(1L, "video1.mp4", "thumb1.png");
            Vod vod2 = expiredVod(2L, "video2.mp4", "thumb2.png");
            when(vodRepository.findByDeletedAtBefore(any())).thenReturn(List.of(vod1, vod2));
            when(directoryService.resolvePath(anyString())).thenAnswer(inv -> tempDir.resolve((String) inv.getArgument(0)));

            vodService.deleteExpiredVods();

            verify(vodRepository).deleteAllById(List.of(1L, 2L));
        }

        @Test
        void deleteExpiredVods_deletesVideoAndThumbnailFiles(@TempDir Path tempDir) throws IOException {
            Path video1 = Files.createFile(tempDir.resolve("video1.mp4"));
            Path thumb1 = Files.createFile(tempDir.resolve("thumb1.png"));
            Path video2 = Files.createFile(tempDir.resolve("video2.mp4"));
            Path thumb2 = Files.createFile(tempDir.resolve("thumb2.png"));

            Vod vod1 = expiredVod(1L, "video1.mp4", "thumb1.png");
            Vod vod2 = expiredVod(2L, "video2.mp4", "thumb2.png");
            when(vodRepository.findByDeletedAtBefore(any())).thenReturn(List.of(vod1, vod2));
            when(directoryService.resolvePath(anyString())).thenAnswer(inv -> tempDir.resolve((String) inv.getArgument(0)));

            vodService.deleteExpiredVods();

            assertFalse(Files.exists(video1));
            assertFalse(Files.exists(thumb1));
            assertFalse(Files.exists(video2));
            assertFalse(Files.exists(thumb2));
        }

        @Test
        void deleteExpiredVods_whenNoneExpiredDoesNothing() {
            when(vodRepository.findByDeletedAtBefore(any())).thenReturn(List.of());

            vodService.deleteExpiredVods();

            verify(vodRepository, never()).deleteAllById(any());
            verifyNoInteractions(directoryService);
        }

        @Test
        void deleteExpiredVods_missingFilesDoNotFailJob(@TempDir Path tempDir) throws IOException {
            Path thumb = Files.createFile(tempDir.resolve("thumb1.png"));
            Vod vod = expiredVod(1L, "missing-video.mp4", "thumb1.png");
            when(vodRepository.findByDeletedAtBefore(any())).thenReturn(List.of(vod));
            when(directoryService.resolvePath(anyString())).thenAnswer(inv -> tempDir.resolve((String) inv.getArgument(0)));

            assertDoesNotThrow(() -> vodService.deleteExpiredVods());

            verify(vodRepository).deleteAllById(List.of(1L));
            assertFalse(Files.exists(thumb));
        }

        @Test
        void deleteExpiredVods_ioExceptionDoesNotAbortRemainingVods(@TempDir Path tempDir) throws IOException {
            Path nonEmptyDir = Files.createDirectories(tempDir.resolve("unremovable-dir"));
            Files.createFile(nonEmptyDir.resolve("child"));
            Path video2 = Files.createFile(tempDir.resolve("video2.mp4"));
            Path thumb2 = Files.createFile(tempDir.resolve("thumb2.png"));

            Vod failingVod = expiredVod(1L, "unremovable-dir", "thumb1.png");
            Vod healthyVod = expiredVod(2L, "video2.mp4", "thumb2.png");
            when(vodRepository.findByDeletedAtBefore(any())).thenReturn(List.of(failingVod, healthyVod));
            when(directoryService.resolvePath(anyString())).thenAnswer(inv -> tempDir.resolve((String) inv.getArgument(0)));

            assertDoesNotThrow(() -> vodService.deleteExpiredVods());

            verify(vodRepository).deleteAllById(List.of(1L, 2L));
            assertFalse(Files.exists(video2));
            assertFalse(Files.exists(thumb2));
        }
    }

    private Vod expiredVod(Long id, String videoPath, String thumbnailPath) {
        Vod vod = new Vod();
        vod.setId(id);
        vod.setUser(owner);
        vod.setVideoPath(videoPath);
        vod.setThumbnailPath(thumbnailPath);
        vod.setDeletedAt(Instant.now(clock).minus(mediaProperties.recyclingBinRetention()).minusSeconds(1));
        return vod;
    }

    private Vod stored(boolean isPublic) {
        Vod vod = new Vod();
        vod.setId(isPublic ? 10L : 20L);
        vod.setUser(owner);
        vod.setTitle("title");
        vod.setPublic(isPublic);
        vod.setDeletedAt(null);
        when(vodRepository.findById(vod.getId())).thenReturn(Optional.of(vod));
        return vod;
    }

    private static User user(Long id) {
        User user = new User();
        user.setId(id);
        return user;
    }
}
