package com.ddf.vodsystem.integration;

import com.ddf.vodsystem.user.User;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@code PATCH /users/me} through the real filter chain and database. Validation edge cases are
 * covered by {@code UserServiceTest}; this class checks status codes and persistence.
 */
class UsernameIT extends BaseIntegrationTest {

    private static final String ME = "/api/v1/users/me";

    @Test
    void changesUsernameAndPersistsIt() throws Exception {
        User user = createUser("user_aaaaaaaa");

        mockMvc.perform(rename("New_Name").with(authenticatedAs(user)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username", is("new_name")))
                .andExpect(jsonPath("$.data.usernameChangedAt", notNullValue()));

        User saved = userRepository.findById(user.getId()).orElseThrow();
        assertThat(saved.getUsername()).isEqualTo("new_name");
        assertThat(saved.getUsernameChangedAt()).isNotNull();
    }

    @Test
    void anonymousIsUnauthorized() throws Exception {
        mockMvc.perform(rename("anyone")).andExpect(status().isUnauthorized());
    }

    @Test
    void invalidOrReservedIsBadRequest() throws Exception {
        User user = createUser();

        mockMvc.perform(rename("no spaces").with(authenticatedAs(user))).andExpect(status().isBadRequest());
        mockMvc.perform(rename("admin").with(authenticatedAs(user))).andExpect(status().isBadRequest());
    }

    @Test
    void takenIsConflictIgnoringCase() throws Exception {
        createUser("taken_name");
        User user = createUser();

        mockMvc.perform(rename("Taken_Name").with(authenticatedAs(user)))
                .andExpect(status().isConflict());
    }

    @Test
    void secondChangeWithinCooldownIsTooManyRequests() throws Exception {
        User user = createUser();
        user.setUsernameChangedAt(Instant.now().minus(Duration.ofDays(1)));
        userRepository.save(user);

        mockMvc.perform(rename("another_name").with(authenticatedAs(user)))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER));

        assertThat(userRepository.findById(user.getId()).orElseThrow().getUsername())
                .isEqualTo(user.getUsername());
    }

    @Test
    void oldUsernameIsFreedImmediately() throws Exception {
        User first = createUser("user_aaaaaaaa");
        User second = createUser("user_bbbbbbbb");

        mockMvc.perform(rename("fresh_name").with(authenticatedAs(first))).andExpect(status().isOk());
        mockMvc.perform(rename("user_aaaaaaaa").with(authenticatedAs(second))).andExpect(status().isOk());
    }

    @Test
    void responsesOmitInternalUserFields() throws Exception {
        User user = createUser("user_aaaaaaaa");

        mockMvc.perform(get(ME).with(authenticatedAs(user)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.streamKey", is(user.getStreamKey())))
                .andExpect(jsonPath("$.data.googleId").doesNotExist())
                .andExpect(jsonPath("$.data.role").doesNotExist());
        mockMvc.perform(rename("new_name").with(authenticatedAs(user)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.googleId").doesNotExist())
                .andExpect(jsonPath("$.data.role").doesNotExist());
    }

    private MockHttpServletRequestBuilder rename(String username) throws Exception {
        return patch(ME)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(java.util.Map.of("username", username)));
    }
}
