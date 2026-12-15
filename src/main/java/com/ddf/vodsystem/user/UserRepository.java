package com.ddf.vodsystem.user;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import jakarta.persistence.LockModeType;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    /**
     * Finds a user by their Google account ID.
     *
     * @param googleId the Google subject identifier
     * @return the matching user, or empty if none
     */
    @Query("SELECT u FROM User u WHERE u.googleId = ?1")
    Optional<User> findByGoogleId(String googleId);

    /**
     * Finds a user by their stream key.
     *
     * @param streamKey the stream key to match
     * @return the matching user, or empty if none
     */
    @Query("SELECT u FROM User u WHERE u.streamKey = ?1")
    Optional<User> findByStreamKey(String streamKey);

    /**
     * Checks whether any user has the given username (exact match).
     *
     * @param username the username to check
     * @return {@code true} if the username is taken
     */
    boolean existsByUsername(String username);

    /**
     * Fetches a user by ID using optimistic locking.
     *
     * @param id of user to fetch
     * @return the matching user
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM User u WHERE u.id = ?1")
    Optional<User> findByIdForUpdate(long id);
}
