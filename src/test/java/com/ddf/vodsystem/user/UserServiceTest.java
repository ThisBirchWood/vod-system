package com.ddf.vodsystem.user;

import com.ddf.vodsystem.auth.GoogleUser;
import com.ddf.vodsystem.token.TokenPackage;
import com.ddf.vodsystem.auth.NotAuthenticatedException;
import com.ddf.vodsystem.auth.GoogleVerifierService;
import com.ddf.vodsystem.auth.JwtService;
import com.ddf.vodsystem.token.TokenService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.NoSuchElementException;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {
    @Mock private GoogleVerifierService googleVerifierService;
    @Mock private JwtService jwtService;
    @Mock private UserRepository userRepository;
    @Mock private TokenService tokenService;

    @Captor ArgumentCaptor<User> userCaptor;

    private static final String ID_TOKEN = "google-id-token";
    private static final String REFRESH_TOKEN = "deadbeefdeadbeefdeadbeefdeadbeef";
    private static final String NEW_REFRESH_TOKEN = "cafebabecafebabecafebabecafebabe";
    private static final String JWT = "header.payload.signature";
    private static final String GOOGLE_ID = "google-id";

    private static final Instant NOW = Instant.parse("2026-12-14T12:00:00Z");

    UserService userService;

    User createUser(Long id, String username, String email) {
        User user = new User();
        user.setId(id);
        user.setUsername(username);
        user.setEmail(email);
        return user;
    }

    GoogleUser googleUser() {
        return new GoogleUser(
                GOOGLE_ID,
                "user@example.com",
                "My User",
                "https://lol.com/1"
        );
    }

    @BeforeEach
    void setUp() {
        userService = new UserService(
                userRepository,
                jwtService,
                googleVerifierService,
                tokenService,
                Clock.fixed(NOW, ZoneOffset.UTC)
        );
    }

    @Nested
    @DisplayName("getUserById()")
    class getUserById {
        @Test
        void existingId_returnsUser() {
            User user = createUser(1L, "user", "user@example.com");
            when(userRepository.findById(1L)).thenReturn(Optional.of(user));

            Optional<User> result = userService.getUserById(1L);

            assertTrue(result.isPresent());
            assertSame(user, result.get());
        }

        @Test
        void unknownId_returnsEmpty() {
            when(userRepository.findById(1L)).thenReturn(Optional.empty());

            assertTrue(userService.getUserById(1L).isEmpty());
        }
    }

    @Nested
    @DisplayName("login()")
    class login {
        @Test
        void newUser_savesUserToRepo() {
            when(googleVerifierService.verify(ID_TOKEN)).thenReturn(googleUser());
            when(userRepository.findByGoogleId(GOOGLE_ID)).thenReturn(Optional.empty());
            when(userRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            userService.login(ID_TOKEN);

            verify(userRepository).save(userCaptor.capture());
            User saved = userCaptor.getValue();
            assertEquals(GOOGLE_ID, saved.getGoogleId());
            assertEquals("user@example.com", saved.getEmail());
            assertTrue(saved.getUsername().matches("user_[0-9a-z]{8}"), () -> "bad default: " + saved.getUsername());
            assertNull(saved.getUsernameChangedAt());
            assertEquals("My User", saved.getName());
            assertEquals("https://lol.com/1", saved.getProfilePictureUrl());
            assertEquals(0, saved.getRole());
            assertNotNull(saved.getCreatedAt());
        }

        @Test
        void newUser_generatesHexStreamKeyOf48Characters() {
            when(googleVerifierService.verify(ID_TOKEN)).thenReturn(googleUser());
            when(userRepository.findByGoogleId(GOOGLE_ID)).thenReturn(Optional.empty());
            when(userRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            userService.login(ID_TOKEN);

            verify(userRepository).save(userCaptor.capture());
            String streamKey = userCaptor.getValue().getStreamKey();
            assertEquals(48, streamKey.length());
            assertTrue(streamKey.matches("[0-9a-f]+"), () -> "not hex: " + streamKey);
        }

        @Test
        void newUser_defaultUsernameCollision_retries() {
            when(googleVerifierService.verify(ID_TOKEN)).thenReturn(googleUser());
            when(userRepository.findByGoogleId(GOOGLE_ID)).thenReturn(Optional.empty());
            when(userRepository.existsByUsername(any())).thenReturn(true, false);
            when(userRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            userService.login(ID_TOKEN);

            verify(userRepository, times(2)).existsByUsername(any());
            verify(userRepository).save(userCaptor.capture());
            assertTrue(userCaptor.getValue().getUsername().startsWith("user_"));
        }

        @Test
        void existingUser_updatesUserInfo() {
            User existingUser = createUser(1L, "old-username", "old@example.com");
            existingUser.setGoogleId(GOOGLE_ID);
            existingUser.setName("Old Name");
            existingUser.setProfilePictureUrl("https://lol.com/old");
            existingUser.setStreamKey("123");

            when(googleVerifierService.verify(ID_TOKEN)).thenReturn(googleUser());
            when(userRepository.findByGoogleId(GOOGLE_ID)).thenReturn(Optional.of(existingUser));
            when(userRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            userService.login(ID_TOKEN);

            verify(userRepository).save(userCaptor.capture());
            User saved = userCaptor.getValue();
            assertSame(existingUser, saved);
            assertEquals(1L, saved.getId());
            assertEquals(GOOGLE_ID, saved.getGoogleId());
            assertEquals("user@example.com", saved.getEmail());
            assertEquals("My User", saved.getName());
            assertEquals("https://lol.com/1", saved.getProfilePictureUrl());
            assertEquals("old-username", saved.getUsername());
            assertEquals("123", saved.getStreamKey());
        }

        @Test
        void validToken_returnsRefreshTokenAndJwt() {
            when(googleVerifierService.verify(ID_TOKEN)).thenReturn(googleUser());
            when(userRepository.findByGoogleId(GOOGLE_ID)).thenReturn(Optional.empty());
            when(userRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
            when(tokenService.createSession(any())).thenReturn(REFRESH_TOKEN);
            when(jwtService.generateToken(any())).thenReturn(JWT);

            TokenPackage tokenPackage = userService.login(ID_TOKEN);

            assertEquals(REFRESH_TOKEN, tokenPackage.refreshToken());
            assertEquals(JWT, tokenPackage.accessToken());
        }

        @Test
        void validToken_createsSessionForSavedUser() {
            User savedUser = createUser(42L, "user@example.com", "user@example.com");

            when(googleVerifierService.verify(ID_TOKEN)).thenReturn(googleUser());
            when(userRepository.findByGoogleId(GOOGLE_ID)).thenReturn(Optional.empty());
            when(userRepository.save(any())).thenReturn(savedUser);

            userService.login(ID_TOKEN);

            verify(tokenService).createSession(savedUser);
            verify(jwtService).generateToken(42L);
        }

        @Test
        void invalidToken_throwsNotAuthenticated() {
            when(googleVerifierService.verify(ID_TOKEN))
                    .thenThrow(new NotAuthenticatedException("Invalid ID token"));

            assertThrows(
                    NotAuthenticatedException.class,
                    () -> userService.login(ID_TOKEN)
            );

            verifyNoInteractions(userRepository, tokenService, jwtService);
        }
    }

    @Nested
    @DisplayName("refresh()")
    class refresh {
        @Test
        void validToken_returnsRotatedTokenAndJwt() {
            when(tokenService.rotate(REFRESH_TOKEN))
                    .thenReturn(new TokenService.Rotation(1L, NEW_REFRESH_TOKEN));
            when(jwtService.generateToken(1L)).thenReturn(JWT);

            TokenPackage tokenPackage = userService.refresh(REFRESH_TOKEN);

            assertEquals(NEW_REFRESH_TOKEN, tokenPackage.refreshToken());
            assertEquals(JWT, tokenPackage.accessToken());
        }

        @Test
        void invalidToken_throwsNotAuthenticated() {
            when(tokenService.rotate(REFRESH_TOKEN))
                    .thenThrow(new NotAuthenticatedException("Invalid refresh token"));

            assertThrows(
                    NotAuthenticatedException.class,
                    () -> userService.refresh(REFRESH_TOKEN)
            );

            verifyNoInteractions(jwtService);
        }
    }

    @Nested
    @DisplayName("logout()")
    class logout {
        @Test
        void revokesRefreshToken() {
            userService.logout(REFRESH_TOKEN);

            verify(tokenService).revoke(REFRESH_TOKEN);
        }

        @Test
        void doesNotIssueTokens() {
            userService.logout(REFRESH_TOKEN);

            verify(tokenService, never()).createSession(any());
            verify(tokenService, never()).rotate(any());
            verifyNoInteractions(jwtService);
        }
    }

    @Nested
    @DisplayName("changeUsername()")
    class changeUsername {
        private static final long USER_ID = 1L;
        private User user;

        @BeforeEach
        void setUp() {
            user = createUser(USER_ID, "user_abc12345", "user@example.com");
            // lenient: validation failures throw before the user is loaded
            lenient().when(userRepository.findByIdForUpdate(USER_ID)).thenReturn(Optional.of(user));
        }

        @Test
        void loadsUserWithLock() {
            when(userRepository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));

            userService.changeUsername(USER_ID, "dylan_df");

            verify(userRepository).findByIdForUpdate(USER_ID);
            verify(userRepository, never()).findById(any());
        }

        @Test
        void unknownUser_throws() {
            when(userRepository.findByIdForUpdate(99L)).thenReturn(Optional.empty());

            assertThrows(NoSuchElementException.class, () -> userService.changeUsername(99L, "dylan_df"));
            verify(userRepository, never()).saveAndFlush(any());
        }

        @Test
        void firstChange_setsUsernameAndTimestamp() {
            when(userRepository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));

            User result = userService.changeUsername(USER_ID, "dylan_df");

            assertEquals("dylan_df", result.getUsername());
            assertEquals(NOW, result.getUsernameChangedAt());
        }

        @Test
        void normalisesCaseAndWhitespace() {
            when(userRepository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));

            User result = userService.changeUsername(USER_ID, "  Dylan_DF ");

            assertEquals("dylan_df", result.getUsername());
            verify(userRepository).existsByUsername("dylan_df");
        }

        @Test
        void existingEmailUsername_firstChangeIsFree() {
            user.setUsername("user@example.com");
            when(userRepository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));

            assertEquals("dylan", userService.changeUsername(USER_ID, "dylan").getUsername());
        }

        @ParameterizedTest
        @ValueSource(strings = {"", "ab", "a_name_that_is_way_too_long_xyz", "has space", "dash-name", "dot.name", "émile", "user@example.com"})
        void invalidFormat_throwsIllegalArgument(String username) {
            assertThrows(IllegalArgumentException.class, () -> userService.changeUsername(USER_ID, username));
            verify(userRepository, never()).saveAndFlush(any());
        }

        @Test
        void exactly3And30Characters_areAllowed() {
            when(userRepository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));

            assertEquals("abc", userService.changeUsername(USER_ID, "abc").getUsername());
            user.setUsernameChangedAt(null);
            String thirty = "a".repeat(30);
            assertEquals(thirty, userService.changeUsername(USER_ID, thirty).getUsername());
        }

        @Test
        void null_throwsIllegalArgument() {
            assertThrows(IllegalArgumentException.class, () -> userService.changeUsername(USER_ID, null));
        }

        @ParameterizedTest
        @ValueSource(strings = {"admin", "ROOT", "Support", "me"})
        void reserved_throwsIllegalArgument(String username) {
            assertThrows(IllegalArgumentException.class, () -> userService.changeUsername(USER_ID, username));
            verify(userRepository, never()).saveAndFlush(any());
        }

        @Test
        void taken_throwsUsernameTaken() {
            when(userRepository.existsByUsername("taken")).thenReturn(true);

            assertThrows(UsernameTakenException.class, () -> userService.changeUsername(USER_ID, "taken"));
            verify(userRepository, never()).saveAndFlush(any());
        }

        @Test
        void lostRaceOnSave_throwsUsernameTaken() {
            when(userRepository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("dup"));

            assertThrows(UsernameTakenException.class, () -> userService.changeUsername(USER_ID, "racy"));
        }

        @Test
        void withinCooldown_throwsWithNextAllowedTime() {
            Instant lastChanged = NOW.minus(Duration.ofDays(29));
            user.setUsernameChangedAt(lastChanged);

            UsernameChangeCooldownException ex = assertThrows(
                    UsernameChangeCooldownException.class,
                    () -> userService.changeUsername(USER_ID, "newname")
            );

            assertEquals(lastChanged.plus(UserService.USERNAME_CHANGE_COOLDOWN), ex.getNextAllowedAt());
            verify(userRepository, never()).saveAndFlush(any());
        }

        @Test
        void cooldownElapsed_allowsChange() {
            user.setUsernameChangedAt(NOW.minus(UserService.USERNAME_CHANGE_COOLDOWN));
            when(userRepository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));

            User result = userService.changeUsername(USER_ID, "newname");

            assertEquals("newname", result.getUsername());
            assertEquals(NOW, result.getUsernameChangedAt());
        }

        @Test
        void sameUsername_isNoOpEvenDuringCooldown() {
            Instant lastChanged = NOW.minus(Duration.ofDays(1));
            user.setUsernameChangedAt(lastChanged);

            User result = userService.changeUsername(USER_ID, "USER_abc12345");

            assertSame(user, result);
            assertEquals(lastChanged, result.getUsernameChangedAt());
            verify(userRepository).findByIdForUpdate(USER_ID);
            verifyNoMoreInteractions(userRepository);
        }
    }

    @Nested
    @DisplayName("regenerateStreamKey()")
    class regenerateStreamKey {
        private static final long USER_ID = 1L;
        private static final String OLD_KEY = "a".repeat(48);
        private User user;

        @BeforeEach
        void setUp() {
            user = createUser(USER_ID, "user_abc12345", "user@example.com");
            user.setStreamKey(OLD_KEY);
            lenient().when(userRepository.findByIdForUpdate(USER_ID)).thenReturn(Optional.of(user));
            lenient().when(userRepository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
        }

        @Test
        void loadsUserWithLock() {
            userService.regenerateStreamKey(USER_ID);

            verify(userRepository).findByIdForUpdate(USER_ID);
            verify(userRepository, never()).findById(any());
        }

        @Test
        void replacesKeyWithNew48CharHexKey() {
            User result = userService.regenerateStreamKey(USER_ID);

            String newKey = result.getStreamKey();
            assertNotEquals(OLD_KEY, newKey);
            assertEquals(48, newKey.length());
            assertTrue(newKey.matches("[0-9a-f]+"), () -> "not hex: " + newKey);
        }

        @Test
        void savesUpdatedUser() {
            User result = userService.regenerateStreamKey(USER_ID);

            verify(userRepository).saveAndFlush(userCaptor.capture());
            assertSame(user, userCaptor.getValue());
            assertEquals(result.getStreamKey(), userCaptor.getValue().getStreamKey());
        }

        @Test
        void consecutiveCalls_produceDifferentKeys() {
            String first = userService.regenerateStreamKey(USER_ID).getStreamKey();
            String second = userService.regenerateStreamKey(USER_ID).getStreamKey();

            assertNotEquals(first, second);
        }

        @Test
        void leavesOtherFieldsUntouched() {
            user.setUsernameChangedAt(NOW);

            User result = userService.regenerateStreamKey(USER_ID);

            assertEquals("user_abc12345", result.getUsername());
            assertEquals("user@example.com", result.getEmail());
            assertEquals(NOW, result.getUsernameChangedAt());
        }

        @Test
        void unknownUser_throws() {
            when(userRepository.findByIdForUpdate(99L)).thenReturn(Optional.empty());

            assertThrows(NoSuchElementException.class, () -> userService.regenerateStreamKey(99L));
            verify(userRepository, never()).saveAndFlush(any());
        }
    }
}
