import type { APIResponse, StreamHistoryItem, StreamStatus, User } from "../types.ts";
import { API_URL, apiFetch } from "./client.ts";

const getStreamStatus = async (): Promise<boolean> => {
    try {
        const result = await apiFetch<APIResponse>(API_URL + '/api/v1/stream/current');
        return result.status === 'success' && result.data?.isStreaming === true;
    } catch {
        return false;
    }
};

const getCurrentStream = async (): Promise<StreamStatus> => {
    const result = await apiFetch<APIResponse>(API_URL + '/api/v1/stream/current');
    if (result.status === 'error') throw new Error(`Failed to fetch stream status: ${result.message}`);

    return result.data;
};

const getStreamHistory = async (userId: number): Promise<StreamHistoryItem[]> => {
    const result = await apiFetch<APIResponse>(API_URL + `/api/v1/stream/history/${userId}`);
    if (result.status === 'error') throw new Error(`Failed to fetch stream history: ${result.message}`);

    return result.data;
};

/**
 * Replaces the current user's stream key with a new random one; the old key
 * stops working at once. The server refuses (409) while the user is live, and
 * its error message is thrown as-is so it can be shown to the user.
 */
const rotateStreamKey = async (): Promise<User> => {
    const result = await apiFetch<APIResponse>(API_URL + '/api/v1/stream/key', { method: 'POST' });
    if (result.status === 'error') throw new Error(result.message);

    return result.data;
};

export { getStreamStatus, getCurrentStream, getStreamHistory, rotateStreamKey };
