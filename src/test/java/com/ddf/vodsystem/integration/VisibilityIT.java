package com.ddf.vodsystem.integration;

import com.ddf.vodsystem.common.services.DirectoryService;
import com.ddf.vodsystem.user.User;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Public/private visibility of clips and VoDs. Each test runs against both resources, which share
 * the same rules. Rows and files are seeded directly so no ffmpeg pipeline is needed.
 */
class VisibilityIT extends BaseIntegrationTest {

    @Autowired private DirectoryService directoryService;

    @ParameterizedTest
    @ValueSource(strings = {"clips", "vods"})
    void privateItemIsHiddenAsNotFoundFromEveryoneButItsOwner(String resource) throws Exception {
        User owner = createUser();
        User stranger = createUser();
        long id = seed(resource, owner, false);

        for (String path : itemPaths(resource, id)) {
            mockMvc.perform(get(path)).andExpect(status().isNotFound());
            mockMvc.perform(get(path).with(authenticatedAs(stranger))).andExpect(status().isNotFound());
            mockMvc.perform(get(path).with(authenticatedAs(owner))).andExpect(status().isOk());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"clips", "vods"})
    void publicItemIsViewableAnonymouslyWithUploaderButNoPrivateDetails(String resource) throws Exception {
        User owner = createUser("streamer");
        long id = seed(resource, owner, true);

        mockMvc.perform(get(base(resource) + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isPublic", is(true)))
                .andExpect(jsonPath("$.data.description", is("a description")))
                .andExpect(jsonPath("$.data.uploader.username", is("streamer")))
                .andExpect(jsonPath("$.data.uploader.email").doesNotExist())
                .andExpect(jsonPath("$.data.uploader.name").doesNotExist());
        mockMvc.perform(get(base(resource) + id + "/media")).andExpect(status().isOk());
        mockMvc.perform(get(base(resource) + id + "/thumbnail"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("private")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"clips", "vods"})
    void ownerCanToggleVisibility(String resource) throws Exception {
        User owner = createUser();
        long id = seed(resource, owner, false);

        mockMvc.perform(setPublic(resource, id, true).with(authenticatedAs(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isPublic", is(true)));
        mockMvc.perform(get(base(resource) + id)).andExpect(status().isOk());

        mockMvc.perform(setPublic(resource, id, false).with(authenticatedAs(owner)))
                .andExpect(status().isOk());
        mockMvc.perform(get(base(resource) + id)).andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @ValueSource(strings = {"clips", "vods"})
    void onlyTheOwnerCanChangeVisibility(String resource) throws Exception {
        User owner = createUser();
        User stranger = createUser();
        long publicId = seed(resource, owner, true);
        long privateId = seed(resource, owner, false);

        mockMvc.perform(setPublic(resource, publicId, false)).andExpect(status().isUnauthorized());
        mockMvc.perform(setPublic(resource, publicId, false).with(authenticatedAs(stranger)))
                .andExpect(status().isForbidden());
        // A stranger can't learn that a private item exists by trying to modify it
        mockMvc.perform(setPublic(resource, privateId, true).with(authenticatedAs(stranger)))
                .andExpect(status().isNotFound());
    }

    /** An owner whose access token expired must be told to refresh, not that their item is gone. */
    @ParameterizedTest
    @ValueSource(strings = {"clips", "vods"})
    void invalidTokenOnPrivateItemReturns401SoTheClientRefreshes(String resource) throws Exception {
        User owner = createUser();
        long privateId = seed(resource, owner, false);
        long publicId = seed(resource, owner, true);

        mockMvc.perform(get(base(resource) + privateId).header(HttpHeaders.AUTHORIZATION, "Bearer not.a.jwt"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get(base(resource) + publicId).header(HttpHeaders.AUTHORIZATION, "Bearer not.a.jwt"))
                .andExpect(status().isOk());
    }

    // Helpers

    private static String base(String resource) {
        return "/api/v1/" + resource + "/";
    }

    private static String[] itemPaths(String resource, long id) {
        String item = base(resource) + id;
        return new String[] {item, item + "/media", item + "/thumbnail"};
    }

    private MockHttpServletRequestBuilder setPublic(
            String resource, long id, boolean isPublic) throws Exception {
        return patch(base(resource) + id)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("isPublic", isPublic)));
    }

    private long seed(String resource, User owner, boolean isPublic) throws Exception {
        String name = UUID.randomUUID() + ".mp4";
        Path dir = resource.equals("clips")
                ? directoryService.getClipsDir(owner.getId())
                : directoryService.getVodsDir(owner.getId());
        Path video = Files.writeString(dir.resolve(name), "not really a video");
        Path thumbnail = Files.writeString(directoryService.getThumbnailsDir(owner.getId()).resolve(name + ".png"), "png");

        Long id = jdbcTemplate.queryForObject("""
                INSERT INTO %s (user_id, title, description, width, height, fps, duration, file_size,
                                video_path, thumbnail_path, is_public)
                VALUES (?, 'title', 'a description', 1920, 1080, 30, 10, 18, ?, ?, ?)
                RETURNING id
                """.formatted(resource),
                Long.class,
                owner.getId(),
                directoryService.relativisePath(video.toAbsolutePath()).toString(),
                directoryService.relativisePath(thumbnail.toAbsolutePath()).toString(),
                isPublic);
        return id;
    }
}
