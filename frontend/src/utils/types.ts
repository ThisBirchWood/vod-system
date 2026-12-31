type VideoMetadata = {
    title: string,
    description: string,
    startPoint: number,
    duration: number,
    fps: number,
    width: number,
    height: number,
    fileSize: number
}

type APIResponse = {
    status: string,
    data: any,
    message: string
}

type User = {
    id: number,
    name: string,
    username: string,
    email: string,
    profilePictureUrl: string,
    streamKey: string,
    createdAt: string,
    usernameChangedAt: string | null,
}

type Uploader = {
    username: string,
    profilePictureUrl: string | null,
}

type Clip = {
    id: number,
    userId: number,
    title: string,
    description: string,
    duration: number,
    createdAt: string,
    isPublic: boolean,
    deletedAt: string | null,
    uploader: Uploader,
}

type Vod = {
    id: number,
    userId: number,
    title: string,
    description: string,
    duration: number,
    createdAt: string,
    isPublic: boolean,
    deletedAt: string | null,
    uploader: Uploader,
}

type RecyclingBin = {
    clips: Clip[],
    vods: Vod[],
}

type JobResponse = {
    uuid: string,
    progress: number,
    isComplete: boolean,
    state: 'READY' | 'PROCESSING' | 'SUCCEEDED' | 'FAILED',
    errorOutput: string | null,
    createdAt: string,
};

type StreamStatus = {
    isStreaming: boolean,
    id: number | null,
}

type StreamHistoryItem = {
    id: number,
    startDate: string | null,
    endDate: string | null,
    lastSeen: string | null,
}

type Marker = {
    id: number,
    userId: number,
    streamId: number,
    message: string,
    timestamp: string,
}

// One end of a section to save. A marker click seeds `time` and records the
// marker in `markerId`; the time may then be edited freely, or typed with no
// marker at all (markerId null).
type SectionBound = {
    time: Date | null,
    markerId: number | null,
}

export type {
    APIResponse,
    VideoMetadata,
    User,
    Uploader,
    Clip,
    Vod,
    RecyclingBin,
    JobResponse,
    StreamStatus,
    StreamHistoryItem,
    Marker,
    SectionBound
}