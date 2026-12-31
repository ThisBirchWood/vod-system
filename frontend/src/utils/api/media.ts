import type { APIResponse, RecyclingBin, VideoMetadata } from "../types.ts";
import { API_URL, apiFetch } from "./client.ts";

const compress = async (file: File, options: VideoMetadata): Promise<string> => {
    const formData = new FormData();
    formData.append('file', file);
    formData.append('title', options.title);
    if (options.description) formData.append('description', options.description);
    formData.append('startPoint', options.startPoint.toString());
    formData.append('duration', options.duration.toString());
    if (options.fps) formData.append('fps', options.fps.toString());
    if (options.width) formData.append('width', options.width.toString());
    if (options.height) formData.append('height', options.height.toString());
    if (options.fileSize) formData.append('fileSize', options.fileSize.toString());

    const result = await apiFetch<APIResponse>(API_URL + '/api/v1/media/compress', {
        method: 'POST',
        body: formData,
    });

    if (result.status === 'error') throw new Error(`Compression failed: ${result.message}`);

    return result.data.uuid;
};

const saveSection = async (startTime: string, endTime: string, title?: string, description?: string): Promise<string> => {
    const result = await apiFetch<APIResponse>(API_URL + '/api/v1/media/save', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ startTime, endTime, title, description }),
    });

    if (result.status === 'error') throw new Error(`Failed to save section: ${result.message}`);

    return result.data.uuid;
};

const saveSectionByMarkers = async (startMarkerId: number, endMarkerId: number, title?: string, description?: string): Promise<string> => {
    const result = await apiFetch<APIResponse>(API_URL + '/api/v1/media/save/markers', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ startMarkerId, endMarkerId, title, description }),
    });

    if (result.status === 'error') throw new Error(`Failed to save section: ${result.message}`);

    return result.data.uuid;
};

const clipSection = async (duration: number, title?: string, description?: string): Promise<string> => {
    const result = await apiFetch<APIResponse>(API_URL + '/api/v1/media/clip', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ duration, title, description }),
    });

    if (result.status === 'error') throw new Error(`Failed to clip section: ${result.message}`);

    return result.data.uuid;
};

const getRecyclingBin = async (): Promise<RecyclingBin> => {
    const result = await apiFetch<APIResponse>(API_URL + '/api/v1/media/recycling-bin');
    if (result.status === 'error') throw new Error(`Failed to fetch recycling bin: ${result.message}`);

    return result.data;
};

export { compress, saveSection, saveSectionByMarkers, clipSection, getRecyclingBin };
