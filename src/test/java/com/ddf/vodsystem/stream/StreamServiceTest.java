package com.ddf.vodsystem.stream;

import com.ddf.vodsystem.auth.NotAuthenticatedException;
import com.ddf.vodsystem.user.User;
import com.ddf.vodsystem.user.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StreamServiceTest {
    @Mock private StreamRepository streamRepository;
    @Mock private UserService userService;

    StreamService streamService;

    User createUser(Long id, String streamKey) {
        User user = new User();
        user.setId(id);
        user.setUsername("user_abc12345");
        user.setStreamKey(streamKey);
        return user;
    }

    @BeforeEach
    void setUp() {
        streamService = new StreamService(streamRepository, userService);
    }

    @Nested
    @DisplayName("rotateStreamKey()")
    class rotateStreamKey {
        private static final long USER_ID = 1L;
        private User user;

        @BeforeEach
        void setUp() {
            user = createUser(USER_ID, "a".repeat(48));
        }

        @Test
        void notStreaming_regeneratesKeyAndReturnsUpdatedUser() {
            User updated = createUser(USER_ID, "b".repeat(48));
            when(streamRepository.findByUserAndEndDateIsNull(user)).thenReturn(Optional.empty());
            when(userService.regenerateStreamKey(USER_ID)).thenReturn(updated);

            User result = streamService.rotateStreamKey(user);

            assertSame(updated, result);
            verify(userService).regenerateStreamKey(USER_ID);
        }

        @Test
        void streaming_throwsAlreadyStreamingAndKeepsKey() {
            Stream active = new Stream();
            active.setUser(user);
            when(streamRepository.findByUserAndEndDateIsNull(user)).thenReturn(Optional.of(active));

            assertThrows(AlreadyStreamingException.class, () -> streamService.rotateStreamKey(user));

            verify(userService, never()).regenerateStreamKey(anyLong());
            assertEquals("a".repeat(48), user.getStreamKey());
        }

        @Test
        void nullUser_throwsNotAuthenticated() {
            assertThrows(NotAuthenticatedException.class, () -> streamService.rotateStreamKey(null));

            verifyNoInteractions(streamRepository, userService);
        }
    }
}
