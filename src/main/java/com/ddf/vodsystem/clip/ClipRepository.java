package com.ddf.vodsystem.clip;

import com.ddf.vodsystem.user.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public interface ClipRepository extends JpaRepository<Clip, Long> {
    /**
     * Finds all active (non-deleted) clips owned by the given user.
     *
     * @param user the owning user
     * @return the user's active clips
     */
    @Query("SELECT c FROM Clip c WHERE c.user = ?1 AND c.deletedAt IS NULL")
    List<Clip> findByUser(User user);

    /**
     * Finds all soft-deleted clips owned by the given user.
     *
     * @param user the owning user
     * @return the user's clips currently in the recycling bin
     */
    @Query("SELECT c FROM Clip c WHERE c.user = ?1 AND c.deletedAt IS NOT NULL")
    List<Clip> findDeletedByUser(User user);

    /**
     * Finds all soft-deleted clips whose {@code deletedAt} timestamp is strictly before {@code cutoff}.
     *
     * @param cutoff exclusive upper bound for {@code deletedAt}
     * @return expired clips eligible for permanent deletion
     */
    List<Clip> findByDeletedAtBefore(Instant cutoff);
}
