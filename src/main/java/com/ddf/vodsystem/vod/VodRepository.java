package com.ddf.vodsystem.vod;

import com.ddf.vodsystem.user.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public interface VodRepository extends JpaRepository<Vod, Long>
{
    /**
     * Finds all active (non-deleted) VoDs owned by the given user.
     *
     * @param user the owning user
     * @return the user's active VoDs
     */
    @Query("SELECT v FROM Vod v WHERE v.user = ?1 AND v.deletedAt IS NULL")
    List<Vod> findByUser(User user);

    /**
     * Finds all soft-deleted VoDs owned by the given user.
     *
     * @param user the owning user
     * @return the user's VoDs currently in the recycling bin
     */
    @Query("SELECT v FROM Vod v WHERE v.user = ?1 AND v.deletedAt IS NOT NULL")
    List<Vod> findDeletedByUser(User user);

    /**
     * Finds all soft-deleted VoDs whose {@code deletedAt} timestamp is strictly before {@code cutoff}.
     *
     * @param cutoff exclusive upper bound for {@code deletedAt}
     * @return expired VoDs eligible for permanent deletion
     */
    List<Vod> findByDeletedAtBefore(Instant cutoff);
}
