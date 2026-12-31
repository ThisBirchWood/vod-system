package com.ddf.vodsystem.vod;

import com.ddf.vodsystem.auth.ForbiddenException;
import com.ddf.vodsystem.auth.AuthGuard;
import com.ddf.vodsystem.common.properties.MediaProperties;
import com.ddf.vodsystem.media.VideoMetadata;
import com.ddf.vodsystem.common.exceptions.StorageException;
import com.ddf.vodsystem.media.command.FFMPEGException;
import com.ddf.vodsystem.common.services.DirectoryService;
import com.ddf.vodsystem.user.User;
import com.ddf.vodsystem.media.MetadataService;
import com.ddf.vodsystem.media.ThumbnailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.ExecutionException;

@Service
public class VodService {
    private static final Logger logger = LoggerFactory.getLogger(VodService.class);

    private final VodRepository vodRepository;
    private final DirectoryService directoryService;
    private final MetadataService metadataService;
    private final ThumbnailService thumbnailService;

    private final Clock clock;
    private final MediaProperties mediaProperties;

    public VodService(VodRepository vodRepository,
                      DirectoryService directoryService,
                      MetadataService metadataService,
                      ThumbnailService thumbnailService,
                      MediaProperties mediaProperties,
                      Clock clock) {
        this.vodRepository = vodRepository;
        this.directoryService = directoryService;
        this.metadataService = metadataService;
        this.thumbnailService = thumbnailService;
        this.mediaProperties = mediaProperties;
        this.clock = clock;
    }

    /**
     * Returns the VoD with the given ID if {@code user} may view it: anyone may view an active
     * public VoD, while private or soft-deleted VoDs are only visible to their owner.
     * <p>
     * Private and soft-deleted VoDs are reported as not found to everyone except their owner,
     * so their existence is not revealed.
     *
     * @param id   the ID of the VoD to retrieve
     * @param user the user requesting the VoD, or {@code null} if anonymous
     * @return the matching {@link Vod} entity
     * @throws VodNotFoundException if no VoD with {@code id} exists, or it is private or
     *                              soft-deleted and {@code user} is not its owner
     */
    public Vod getVodById(Long id, User user) {
        Vod vod = findVod(id);

        if ((vod.getDeletedAt() != null || !vod.isPublic()) && !isOwner(vod, user)) {
            throw vodNotFound(id);
        }

        return vod;
    }

    // Private or soft-deleted VoDs 404 for non-owners so their existence isn't revealed; active public ones 403.
    private Vod getOwnedVod(Long id, User user) {
        AuthGuard.requireUser(user);
        Vod vod = getVodById(id, user);

        if (!isOwner(vod, user)) {
            throw new ForbiddenException("You are not authorized to modify this VoD");
        }

        return vod;
    }

    private Vod findVod(Long id) {
        return vodRepository.findById(id).orElseThrow(() -> vodNotFound(id));
    }

    private static boolean isOwner(Vod vod, User user) {
        return user != null && user.getId().equals(vod.getUser().getId());
    }

    private static VodNotFoundException vodNotFound(Long id) {
        return new VodNotFoundException("Vod ID " + id + " does not exist");
    }

    /**
     * Returns all active (non-deleted) VoDs belonging to the given user.
     *
     * @param user the owner of the VoDs
     * @return list of active VoDs owned by {@code user}, in repository order
     */
    public List<Vod> getUserVods(User user) {
        AuthGuard.requireUser(user);
        return vodRepository.findByUser(user);
    }

    /**
     * Returns all soft-deleted VoDs belonging to the given user.
     *
     * @param user the owner of the VoDs
     * @return list of VoDs currently in {@code user}'s recycling bin
     */
    public List<Vod> getDeletedVodsByUser(User user) {
        AuthGuard.requireUser(user);
        return vodRepository.findDeletedByUser(user);
    }

    /**
     * Applies a partial update to an existing VoD's metadata.
     * <p>
     * Only non-null fields in {@code newFields} are written; null fields are left unchanged.
     *
     * @param id        the ID of the VoD to update
     * @param newFields fields to overwrite; any null field is ignored
     * @param user      the user requesting the update
     * @return the updated VoD as persisted in the database
     * @throws VodNotFoundException      if no VoD with {@code id} exists, or it is private or soft-deleted and not owned by {@code user}
     * @throws ForbiddenException        if the VoD is active and public but not owned by {@code user}
     */
    public Vod updateVod(Long id, VodUpdateRequestDTO newFields, User user) {
        Vod vod = getOwnedVod(id, user);

        if (newFields.title() != null) {
            vod.setTitle(newFields.title());
        }

        if (newFields.description() != null) {
            vod.setDescription(newFields.description());
        }

        if (newFields.isPublic() != null) {
            vod.setPublic(newFields.isPublic());
        }

        return vodRepository.saveAndFlush(vod);
    }

    /**
     * Soft-deletes a VoD by setting {@code deletedAt} to the current time, moving it to the
     * recycling bin without removing its files from disk. Calling this on an already soft-deleted
     * VoD is a no-op and preserves the original {@code deletedAt} timestamp.
     *
     * @param id   the ID of the VoD to delete
     * @param user the user requesting the deletion
     * @return the soft-deleted VoD
     * @throws VodNotFoundException      if no VoD with {@code id} exists, or it is private or soft-deleted and not owned by {@code user}
     * @throws ForbiddenException        if the VoD is active and public but not owned by {@code user}
     */
    public Vod deleteVod(Long id, User user) {
        Vod vod = getOwnedVod(id, user);
        if (vod.getDeletedAt() != null) {
            return vod;
        }
        vod.setDeletedAt(Instant.now(clock));
        return vodRepository.save(vod);
    }

    /**
     * Restores a soft-deleted VoD from the recycling bin by clearing {@code deletedAt}.
     *
     * @param id   the ID of the VoD to restore
     * @param user the user requesting the restore
     * @return the restored VoD
     * @throws VodNotFoundException if no VoD with {@code id} exists, or it is hidden from {@code user}
     * @throws ForbiddenException   if the VoD is active and public but not owned by {@code user}
     */
    public Vod restoreVod(Long id, User user) {
        Vod vod = getOwnedVod(id, user);
        if (vod.getDeletedAt() == null) {
            return vod;
        }
        vod.setDeletedAt(null);
        return vodRepository.save(vod);
    }

    /**
     * Returns a streamable resource for the VoD's video file.
     *
     * @param id   the ID of the VoD to download
     * @param user the user requesting the download, or {@code null} if anonymous
     * @return a {@link Resource} pointing to the VoD's video file on disk
     * @throws VodNotFoundException      if no VoD with {@code id} exists, it is private or soft-deleted and not owned by
     *                                   {@code user}, or the video file is missing on disk
     */
    public Resource downloadVod(Long id, User user) {
        Vod vod = getVodById(id, user);
        Path file = directoryService.resolvePath(vod.getVideoPath());

        if (!Files.exists(file)) {
            throw new VodNotFoundException("Vod file not found for ID: " + id);
        }

        if (!Files.isReadable(file)) {
            throw new VodMediaUnavailableException(id, "Vod file is not readable");
        }

        return new FileSystemResource(file);
    }

    /**
     * Returns a streamable resource for the VoD's thumbnail image.
     *
     * @param id   the ID of the VoD whose thumbnail to download
     * @param user the user requesting the thumbnail, or {@code null} if anonymous
     * @return a {@link Resource} pointing to the thumbnail file on disk
     * @throws VodNotFoundException      if no VoD with {@code id} exists, it is private or soft-deleted and not owned by
     *                                   {@code user}, or the thumbnail file is missing on disk
     */
    public Resource downloadThumbnail(Long id, User user) {
        Vod vod = getVodById(id, user);
        Path file = directoryService.resolvePath(vod.getThumbnailPath());

        if (!Files.exists(file)) {
            throw new VodNotFoundException("Thumbnail file not found for vod ID: " + id);
        }

        return new FileSystemResource(file);
    }

    /**
     * Copies a processed VoD file into permanent storage, generates its thumbnail, and saves
     * the VoD record to the database.
     * <p>
     * Thumbnail generation failure is non-fatal — the error is logged and the VoD is saved
     * without a thumbnail rather than aborting.
     *
     * @param title       title to assign to the VoD
     * @param description description to assign to the VoD
     * @param user        owner of the VoD
     * @param vodFile     path to the processed video file to copy into permanent storage
     * @param fileName    filename used for both the permanent video file and the thumbnail
     *                    (thumbnail is stored as {@code fileName + ".png"})
     * @throws StorageException if copying the file to the VoDs directory fails
     * @throws FFMPEGException  if reading video metadata from the copied file fails
     */
    public void persist(String title,
                        String description,
                        User user,
                        Path vodFile,
                        String fileName) {
        Path newVodFile;
        Path thumbnailFile;

        try {
            newVodFile = directoryService.getVodsDir(user.getId()).resolve(fileName);
            thumbnailFile = directoryService.getThumbnailsDir(user.getId()).resolve(fileName + ".png");
            directoryService.copyFile(vodFile, newVodFile);
        } catch (IOException e) {
            throw new StorageException("Failed to move vod from temporary directory to output directory", e);
        }

        VideoMetadata vodMetadata;
        try {
            vodMetadata = metadataService.getVideoMetadata(newVodFile).get();
        } catch (InterruptedException | ExecutionException e) {
            Thread.currentThread().interrupt();
            throw new FFMPEGException("Error retrieving video metadata for vod: " + e.getMessage());
        }

        thumbnailService.createThumbnail(newVodFile, thumbnailFile, 0.0f)
                .exceptionally(ex -> {
                    logger.error("Thumbnail job for user {} failed: {}", user.getId(), ex.toString());
                    return null;
                });

        Vod vod = saveToDb(vodMetadata, title, description, user, newVodFile, thumbnailFile);
        logger.info("Vod created successfully with ID: {}", vod.getId());
    }

    private Vod saveToDb(VideoMetadata metadata,
                         String title,
                         String description,
                         User user,
                         Path videoPath,
                         Path thumbnailPath) {
        Vod vod = new Vod();
        vod.setUser(user);
        vod.setTitle(title != null ? title : "Untitled VoD");
        vod.setDescription(description != null ? description : "");
        vod.setCreatedAt(Instant.now(clock));
        vod.setWidth(metadata.width());
        vod.setHeight(metadata.height());
        vod.setFps(metadata.fps());
        vod.setDuration(metadata.duration());
        vod.setFileSize(metadata.fileSizeBytes());
        vod.setVideoPath(directoryService.relativisePath(videoPath.toAbsolutePath()).toString());
        vod.setThumbnailPath(directoryService.relativisePath(thumbnailPath.toAbsolutePath()).toString());
        return vodRepository.save(vod);
    }

    /**
     * Permanently removes VoDs whose {@code deletedAt} timestamp is older than the configured
     * recycling bin retention period, deleting both their database records and files on disk.
     */
    @Scheduled(fixedDelay = 86_400_000)
    @Transactional
    public void deleteExpiredVods() {
        Instant cutoff = Instant.now(clock).minus(mediaProperties.recyclingBinRetention());
        List<Vod> deletedVods = vodRepository.findByDeletedAtBefore(cutoff);
        if (deletedVods.isEmpty()) {
            return;
        }

        vodRepository.deleteAllById(deletedVods.stream().map(Vod::getId).toList());

        for (Vod vod : deletedVods) {
            deleteVodFiles(vod);
        }
    }

    private void deleteVodFiles(Vod vod) {
        // Stored paths are relative to the users media root, not the working directory
        Path vodFile = directoryService.resolvePath(vod.getVideoPath());
        Path thumbnailFile = directoryService.resolvePath(vod.getThumbnailPath());

        try {
            Files.deleteIfExists(vodFile);
            Files.deleteIfExists(thumbnailFile);
        } catch (IOException e) {
            logger.error("Could not delete vod files for vod ID: {}", vod.getId());
        }
    }
}
