import type { APIResponse, User } from "../types.ts";
import { API_URL, apiFetch } from "./client.ts";

// These deliberately use fetch directly rather than apiFetch: they run when
// there may be no session at all, and apiFetch's refresh-and-retry on 401
// would either loop or log the user out from under the auth provider.

/**
 * Exchanges a Google credential for a session. The tokens are set as HttpOnly
 * cookies; only the access token lifetime is returned.
 *
 * @returns seconds until the access token expires
 */
const login = async (googleToken: string): Promise<number> => {
    const response = await fetch(API_URL + '/api/v1/users/login', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ token: googleToken }),
        credentials: 'include',
    });

    if (!response.ok) throw new Error(`Login failed: ${response.status}`);

    const result: APIResponse = await response.json();
    if (result.status === 'error') throw new Error(`Login failed: ${result.message}`);

    return result.data.accessTokenExpiresIn;
};

/** Revokes the session and clears the auth cookies. */
const logout = async (): Promise<void> => {
    const response = await fetch(API_URL + '/api/v1/users/logout', {
        method: 'POST',
        credentials: 'include',
    });

    if (!response.ok) throw new Error(`Logout failed: ${response.status}`);
};

const getUser = async (): Promise<User | null> => {
    const response = await fetch(API_URL + '/api/v1/users/me', { credentials: 'include' });
    if (!response.ok) return null;

    const result: APIResponse = await response.json();
    if (result.status === 'error') return null;

    return result.data;
};

/**
 * Changes the current user's username. The server lowercases it and enforces
 * the format, reserved names, uniqueness and the change cooldown; its error
 * message is thrown as-is so it can be shown to the user.
 */
const updateUsername = async (username: string): Promise<User> => {
    const result = await apiFetch<APIResponse>(API_URL + '/api/v1/users/me', {
        method: 'PATCH',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ username }),
    });

    if (result.status === 'error') throw new Error(result.message);

    return result.data;
};

export { login, logout, getUser, updateUsername };
