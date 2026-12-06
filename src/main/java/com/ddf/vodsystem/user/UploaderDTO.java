package com.ddf.vodsystem.user;

/**
 * The public face of a user shown alongside media they uploaded. Deliberately excludes the
 * Google display name and email, since it is served to anonymous viewers of public media.
 */
public record UploaderDTO(
        String username,
        String profilePictureUrl
) {
    public static UploaderDTO from(User user) {
        return new UploaderDTO(user.getUsername(), user.getProfilePictureUrl());
    }
}
