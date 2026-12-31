package com.ddf.vodsystem.media;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.ddf.vodsystem.auth.NotAuthenticatedException;
import com.ddf.vodsystem.clip.Clip;
import com.ddf.vodsystem.clip.ClipService;
import com.ddf.vodsystem.common.services.DirectoryService;
import com.ddf.vodsystem.job.JobRegistryService;
import com.ddf.vodsystem.marker.MarkerService;
import com.ddf.vodsystem.user.User;
import com.ddf.vodsystem.vod.Vod;
import com.ddf.vodsystem.vod.VodService;

@ExtendWith(MockitoExtension.class)
class MediaServiceTest {
    @Mock private JobRegistryService jobRegistryService;
    @Mock private DirectoryService directoryService;
    @Mock private CompressionService compressionService;
    @Mock private ClipService clipService;
    @Mock private StreamActionsService streamActionsService;
    @Mock private VodService vodService;
    @Mock private MarkerService markerService;

    private MediaService mediaService;
    private User owner;

    @BeforeEach
    void setUp() {
        mediaService = new MediaService(
                jobRegistryService,
                directoryService,
                compressionService,
                clipService,
                streamActionsService,
                vodService,
                markerService
        );

        owner = new User();
        owner.setId(1L);
        owner.setUsername("owner");
    }

    @Nested
    @DisplayName("getRecyclingBin()")
    class GetRecyclingBin {
        @Test
        void returnsDeletedClipsAndVods() {
            Instant deletedAt = Instant.parse("2026-01-01T00:00:00Z");

            Clip clip = new Clip();
            clip.setId(10L);
            clip.setUser(owner);
            clip.setTitle("Deleted clip");
            clip.setDeletedAt(deletedAt);

            Vod vod = new Vod();
            vod.setId(20L);
            vod.setUser(owner);
            vod.setTitle("Deleted vod");
            vod.setDeletedAt(deletedAt);

            when(clipService.getDeletedClipsByUser(owner)).thenReturn(List.of(clip));
            when(vodService.getDeletedVodsByUser(owner)).thenReturn(List.of(vod));

            RecyclingBinResponseDTO bin = mediaService.getRecyclingBin(owner);

            assertEquals(1, bin.clips().size());
            assertEquals(10L, bin.clips().getFirst().id());
            assertEquals(deletedAt, bin.clips().getFirst().deletedAt());

            assertEquals(1, bin.vods().size());
            assertEquals(20L, bin.vods().getFirst().id());
            assertEquals(deletedAt, bin.vods().getFirst().deletedAt());
        }

        @Test
        void unauthenticatedThrowsNotAuthenticated() {
            assertThrows(NotAuthenticatedException.class, () -> mediaService.getRecyclingBin(null));
            verifyNoInteractions(clipService, vodService);
        }
    }
}
