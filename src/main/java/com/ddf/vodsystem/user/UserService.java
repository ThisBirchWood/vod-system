package com.ddf.vodsystem.user;

import com.ddf.vodsystem.token.TokenPackage;
import com.ddf.vodsystem.auth.NotAuthenticatedException;
import com.ddf.vodsystem.auth.GoogleUser;
import com.ddf.vodsystem.auth.GoogleVerifierService;
import com.ddf.vodsystem.auth.JwtService;
import com.ddf.vodsystem.token.TokenService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

@Service
public class UserService {
    private static final Logger logger = LoggerFactory.getLogger(UserService.class);

    private final GoogleVerifierService googleVerifierService;
    private final UserRepository userRepository;
    private final JwtService jwtService;

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private final TokenService tokenService;
    private final Clock clock;

    private static final int STREAM_KEY_BYTES = 24;

    public static final Duration USERNAME_CHANGE_COOLDOWN = Duration.ofDays(30);

    private static final Pattern USERNAME_PATTERN = Pattern.compile("^[a-z0-9_]{3,30}$");

    private static final Set<String> RESERVED_USERNAMES = Set.of(
            "admin", "administrator", "root", "support", "api", "system",
            "moderator", "mod", "null", "undefined", "me", "settings", "login", "logout"
    );

    private static final String DEFAULT_USERNAME_PREFIX = "user_";
    private static final String BASE36 = "0123456789abcdefghijklmnopqrstuvwxyz";
    private static final int DEFAULT_USERNAME_SUFFIX_LENGTH = 8;
    private static final int DEFAULT_USERNAME_ATTEMPTS = 5;

    public UserService(UserRepository userRepository,
                       JwtService jwtService,
                       GoogleVerifierService googleVerifierService,
                       TokenService tokenService,
                       Clock clock) {
        this.userRepository = userRepository;
        this.googleVerifierService = googleVerifierService;
        this.jwtService = jwtService;
        this.tokenService = tokenService;
        this.clock = clock;
    }

    /**
     * Looks up a user by their database ID.
     *
     * @param userId the ID of the user to find
     * @return the matching {@link User}, or empty if none exists
     */
    public Optional<User> getUserById(Long userId) {
        return userRepository.findById(userId);
    }

    /**
     * Verifies a Google ID token, creates or updates the matching user, and starts a new session.
     * <p>
     * A new user gets a random {@code user_xxxxxxxx} username, the default role and a random stream key.
     * Email, name and profile picture are refreshed from Google on every login.
     *
     * @param idToken the Google ID token to verify
     * @return a new refresh token and a signed JWT access token for the user
     * @throws NotAuthenticatedException if the ID token is invalid, has no subject, or its email is unverified
     */
    @Transactional
    public TokenPackage login(String idToken) {
        GoogleUser googleUser = googleVerifierService.verify(idToken);
        User user = createOrUpdateGoogleUser(googleUser);

        String refreshToken = tokenService.createSession(user);
        String jwt = jwtService.generateToken(user.getId());

        logger.debug("Access and Refresh tokens issued for User ID {}", user.getId());

        return new TokenPackage(refreshToken, jwt);
    }

    /**
     * Rotates a refresh token and issues a new JWT access token for its owner.
     *
     * @param refreshToken the raw refresh token as a hex string
     * @return the new refresh token and a signed JWT access token
     * @throws NotAuthenticatedException if the refresh token is rejected; see {@link TokenService#rotate(String)}
     */
    public TokenPackage refresh(String refreshToken) {
        TokenService.Rotation rotation = tokenService.rotate(refreshToken);
        String jwt = jwtService.generateToken(rotation.userId());

        logger.debug("New refresh and access token issued for user ID {}", rotation.userId());

        return new TokenPackage(rotation.newRefreshToken(), jwt);
    }

    /**
     * Ends the session tied to a refresh token by revoking its token family.
     * Already-issued JWT access tokens stay valid until they expire.
     *
     * Does nothing if the token is missing, malformed or unknown.
     *
     * @param refreshToken the raw refresh token as a hex string, may be {@code null}
     */
    public void logout(String refreshToken) {
        try {
            tokenService.revoke(refreshToken);
        } catch (NotAuthenticatedException e) {
            logger.info("Malformed or missing token on logout()");
        }
    }

    /**
     * Looks up a user by their stream key.
     *
     * @param streamKey the stream key to match
     * @return the matching {@link User}, or empty if none exists
     */
    public Optional<User> getUserByStreamKey(String streamKey) {
        return userRepository.findByStreamKey(streamKey);
    }

    /**
     * Changes a user's username.
     * <p>
     * The requested name is trimmed and lowercased, then must be 3–30 characters of {@code a-z},
     * {@code 0-9} and {@code _}, not reserved and not taken. A user may change their username once
     * every {@link #USERNAME_CHANGE_COOLDOWN}; their first change is free. Requesting the current
     * username is a no-op and does not start the cooldown. The old username is free to claim at once.
     *
     * @param userId             the id of the user whose username to change
     * @param requestedUsername the new username, as typed
     * @return the updated {@link User}
     * @throws IllegalArgumentException        if the username is missing, malformed or reserved
     * @throws UsernameChangeCooldownException if the user changed their username too recently
     * @throws UsernameTakenException          if another user already has the username
     */
    @Transactional
    public User changeUsername(long userId, String requestedUsername) {
        if (requestedUsername == null) {
            throw new IllegalArgumentException("Username is required");
        }

        String username = requestedUsername.trim().toLowerCase(Locale.ROOT);

        if (!USERNAME_PATTERN.matcher(username).matches()) {
            throw new IllegalArgumentException(
                    "Username must be 3-30 characters of lowercase letters, numbers and underscores");
        }
        if (RESERVED_USERNAMES.contains(username)) {
            throw new IllegalArgumentException("Username '" + username + "' is reserved");
        }

        // Load user obj with locking, since otherwise a race condition can occur where the
        // username changed col is not updated yet from another request and a double change
        // can occur.
        User user = userRepository.findByIdForUpdate(userId).orElseThrow();

        if (username.equals(user.getUsername())) {
            return user;
        }

        Instant now = clock.instant();
        Instant lastChanged = user.getUsernameChangedAt();
        if (lastChanged != null) {
            Instant nextAllowedAt = lastChanged.plus(USERNAME_CHANGE_COOLDOWN);
            if (now.isBefore(nextAllowedAt)) {
                throw new UsernameChangeCooldownException(nextAllowedAt);
            }
        }

        if (userRepository.existsByUsername(username)) {
            throw new UsernameTakenException(username);
        }

        user.setUsername(username);
        user.setUsernameChangedAt(now);

        try {
            User saved = userRepository.saveAndFlush(user);
            logger.debug("User ID {} changed their username", user.getId());
            return saved;
        } catch (DataIntegrityViolationException e) {
            throw new UsernameTakenException(username);
        }
    }

    /**
     * Replaces a user's stream key with a new random one. The old key stops working at once.
     * <p>
     * Does not check whether the user is live; callers should use {@code StreamService#rotateStreamKey}.
     *
     * @param userId the id of the user whose stream key to replace
     * @return the updated {@link User}, carrying the new key
     */
    @Transactional
    public User regenerateStreamKey(long userId) {
        // Lock the row so two concurrent rotations cannot interleave
        User user = userRepository.findByIdForUpdate(userId).orElseThrow();

        user.setStreamKey(generateStreamKey());
        User saved = userRepository.saveAndFlush(user);
        logger.info("User ID {} rotated their stream key", user.getId());
        return saved;
    }

    private User createOrUpdateGoogleUser(GoogleUser googleUser) {
        Optional<User> existingUser = userRepository.findByGoogleId(googleUser.googleId());
        User user;

        if (existingUser.isEmpty()) {
            user = new User();
            user.setGoogleId(googleUser.googleId());
            user.setUsername(generateDefaultUsername());
            user.setRole(0);
            user.setCreatedAt(Instant.now());
            user.setStreamKey(generateStreamKey());
        } else {
            user = existingUser.get();
        }

        user.setEmail(googleUser.email());
        user.setName(googleUser.name());
        user.setProfilePictureUrl(googleUser.profilePictureUrl());
        return userRepository.save(user);
    }

    private String generateDefaultUsername() {
        for (int attempt = 0; attempt < DEFAULT_USERNAME_ATTEMPTS; attempt++) {
            StringBuilder username = new StringBuilder(DEFAULT_USERNAME_PREFIX);
            for (int i = 0; i < DEFAULT_USERNAME_SUFFIX_LENGTH; i++) {
                username.append(BASE36.charAt(SECURE_RANDOM.nextInt(BASE36.length())));
            }
            if (!userRepository.existsByUsername(username.toString())) {
                return username.toString();
            }
        }
        throw new IllegalStateException("Could not generate a unique default username");
    }

    private String generateStreamKey() {
        return HexFormat.of().formatHex(generateRandomBytes(STREAM_KEY_BYTES));
    }

    private byte[] generateRandomBytes(int length) {
        byte[] bytes = new byte[length];
        SECURE_RANDOM.nextBytes(bytes);
        return bytes;
    }
}
