package com.ddf.vodsystem.clip;

import com.ddf.vodsystem.auth.ForbiddenException;
import com.ddf.vodsystem.auth.NotAuthenticatedException;
import com.ddf.vodsystem.common.services.DirectoryService;
import com.ddf.vodsystem.media.MetadataService;
import com.ddf.vodsystem.media.ThumbnailService;
import com.ddf.vodsystem.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Visibility and ownership rules of {@link ClipService}. {@code VodService} applies the same rules. */
@ExtendWith(MockitoExtension.class)
class ClipServiceTest {
    @Mock private ClipRepository clipRepository;
    @Mock private DirectoryService directoryService;
    @Mock private MetadataService metadataService;
    @Mock private ThumbnailService thumbnailService;

    private ClipService clipService;
    private final User owner = user(1L);
    private final User stranger = user(2L);

    @BeforeEach
    void setUp() {
        clipService = new ClipService(clipRepository, directoryService, metadataService, thumbnailService);
    }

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
    void ownerCanChangeVisibilityWithoutTouchingOtherFields() {
        Clip clip = stored(false);
        when(clipRepository.saveAndFlush(clip)).thenReturn(clip);

        clipService.updateClip(clip.getId(), new ClipUpdateRequestDTO(null, null, true), owner);

        assertTrue(clip.isPublic());
        assertEquals("title", clip.getTitle());
    }

    @Test
    void nonOwnerCannotModifyAClip() {
        Clip publicClip = stored(true);
        Clip privateClip = stored(false);
        ClipUpdateRequestDTO update = new ClipUpdateRequestDTO("hijacked", null, null);

        assertThrows(NotAuthenticatedException.class, () -> clipService.updateClip(publicClip.getId(), update, null));
        assertThrows(ForbiddenException.class, () -> clipService.updateClip(publicClip.getId(), update, stranger));
        assertThrows(ClipNotFoundException.class, () -> clipService.deleteClip(privateClip.getId(), stranger));
        verify(clipRepository, never()).saveAndFlush(any());
        verify(clipRepository, never()).delete(any());
    }

    private Clip stored(boolean isPublic) {
        Clip clip = new Clip();
        clip.setId(isPublic ? 10L : 20L);
        clip.setUser(owner);
        clip.setTitle("title");
        clip.setPublic(isPublic);
        when(clipRepository.findById(clip.getId())).thenReturn(Optional.of(clip));
        return clip;
    }

    private static User user(Long id) {
        User user = new User();
        user.setId(id);
        return user;
    }
}
