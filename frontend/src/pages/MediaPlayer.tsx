import { useCallback, useEffect, useRef, useState } from "react";
import { useNavigate, useParams } from "react-router-dom";
import { ArrowLeft, Check, Link as LinkIcon, Lock, Maximize, Minimize, Pause, Pencil, Play, Volume1, Volume2, VolumeX } from "lucide-react";
import { AuthError } from "../utils/api/client.ts";
import { useAuth } from "../auth/useAuth.ts";
import Box from "../components/Box.tsx";
import VisibilityToggle from "../components/VisibilityToggle.tsx";
import type { Uploader } from "../utils/types.ts";
import { dateToTimeAgo, formatTime, stringToDate } from "../utils/utils.ts";

// Both VoDs and clips share the same on-screen shape.
type MediaItem = {
    userId: number,
    title: string,
    description: string,
    createdAt: string,
    isPublic: boolean,
    uploader: Uploader,
};

type MediaUpdate = { title?: string, isPublic?: boolean };

type MediaPlayerProps = {
    /** Human-readable name for the media, e.g. "VoD" or "clip". Used in messages. */
    noun: string,
    /** Builds the raw media stream URL for the given id. Loaded directly by the
     *  <video> element so the browser can issue HTTP Range requests. */
    getMediaUrl: (id: string) => string,
    /** Fetches the media metadata for the given id. */
    fetchDetails: (id: string) => Promise<MediaItem | null>,
    /** Persists a partial update (title and/or visibility) and returns the updated media. */
    update: (id: number, fields: MediaUpdate) => Promise<MediaItem>,
};

// Matches the length of the `title` column on the backend.
const MAX_TITLE_LENGTH = 255;

const MediaPlayer = ({ noun, getMediaUrl, fetchDetails, update }: MediaPlayerProps) => {
    const { id } = useParams();
    const navigate = useNavigate();
    const { user } = useAuth();

    const videoRef = useRef<HTMLVideoElement>(null);
    const containerRef = useRef<HTMLDivElement>(null);
    const progressRef = useRef<HTMLDivElement>(null);
    const hideTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null);

    // Data
    const mediaUrl = id ? getMediaUrl(id) : undefined;
    const [mediaLoaded, setMediaLoaded] = useState(false);
    const [error, setError] = useState<string | null>(null);
    const [notAuthenticated, setNotAuthenticated] = useState(false);
    const [item, setItem] = useState<MediaItem | null>(null);
    const [timeAgo, setTimeAgo] = useState("");

    // Playback
    const [isPlaying, setIsPlaying] = useState(false);
    const [currentTime, setCurrentTime] = useState(0);
    const [duration, setDuration] = useState(0);
    const [bufferedPct, setBufferedPct] = useState(0);
    const [isWaiting, setIsWaiting] = useState(false);

    // Volume
    const [volume, setVolume] = useState(1);
    const [isMuted, setIsMuted] = useState(false);

    // UI
    const [isFullscreen, setIsFullscreen] = useState(false);
    const [controlsVisible, setControlsVisible] = useState(true);
    const [isDragging, setIsDragging] = useState(false);

    // Renaming
    const [isRenaming, setIsRenaming] = useState(false);
    const [titleDraft, setTitleDraft] = useState("");
    const [isSavingTitle, setIsSavingTitle] = useState(false);
    const [renameError, setRenameError] = useState<string | null>(null);
    // Guards against the input's blur re-triggering a save after Enter/Escape
    // has already ended the edit (the input blurs as it unmounts).
    const renamingRef = useRef(false);
    const isOwner = !!item && !!user && user.id === item.userId;

    const [isSavingVisibility, setIsSavingVisibility] = useState(false);
    const [visibilityError, setVisibilityError] = useState<string | null>(null);
    const [linkCopied, setLinkCopied] = useState(false);

    // ── Data loading ────────────────────────────────────────────────────────
    // The video stream itself is loaded by the <video> element from `mediaUrl`,
    // which lets the browser fetch it incrementally via Range requests. We only
    // need to fetch the metadata here; private items 404 for non-owners.
    useEffect(() => {
        if (!id) { setError(`${noun} ID is required.`); return; }

        fetchDetails(id)
            .then(setItem)
            .catch((e) => {
                if (e instanceof AuthError) setNotAuthenticated(true);
                else setError(`Couldn't load this ${noun.toLowerCase()}. It may not exist, or it may be private.`);
            });
    }, [id, noun, fetchDetails]);

    useEffect(() => {
        if (!item?.createdAt) return;
        const update = () => setTimeAgo(dateToTimeAgo(stringToDate(item.createdAt)));
        update();
        const interval = setInterval(update, 1000);
        return () => clearInterval(interval);
    }, [item]);

    // ── Controls visibility ─────────────────────────────────────────────────
    const scheduleHide = useCallback(() => {
        if (hideTimerRef.current) clearTimeout(hideTimerRef.current);
        hideTimerRef.current = setTimeout(() => setControlsVisible(false), 3000);
    }, []);

    const showControls = useCallback(() => {
        setControlsVisible(true);
        scheduleHide();
    }, [scheduleHide]);

    // ── Fullscreen ──────────────────────────────────────────────────────────
    useEffect(() => {
        const onChange = () => setIsFullscreen(!!document.fullscreenElement);
        document.addEventListener('fullscreenchange', onChange);
        return () => document.removeEventListener('fullscreenchange', onChange);
    }, []);

    const toggleFullscreen = useCallback(() => {
        if (!containerRef.current) return;
        document.fullscreenElement
            ? document.exitFullscreen()
            : containerRef.current.requestFullscreen();
    }, []);

    // ── Keyboard shortcuts ──────────────────────────────────────────────────
    useEffect(() => {
        const onKey = (e: KeyboardEvent) => {
            if (e.target instanceof HTMLInputElement || e.target instanceof HTMLTextAreaElement) return;
            const video = videoRef.current;
            if (!video) return;

            switch (e.code) {
                case 'Space': case 'KeyK':
                    e.preventDefault();
                    video.paused ? video.play() : video.pause();
                    showControls();
                    break;
                case 'ArrowLeft':
                    e.preventDefault();
                    video.currentTime = Math.max(0, video.currentTime - 5);
                    showControls();
                    break;
                case 'ArrowRight':
                    e.preventDefault();
                    video.currentTime = Math.min(video.duration, video.currentTime + 5);
                    showControls();
                    break;
                case 'KeyM':
                    video.muted = !video.muted;
                    setIsMuted(video.muted);
                    break;
                case 'KeyF':
                    toggleFullscreen();
                    break;
            }
        };
        document.addEventListener('keydown', onKey);
        return () => document.removeEventListener('keydown', onKey);
    }, [showControls, toggleFullscreen]);

    // ── Progress bar seeking ────────────────────────────────────────────────
    const seekTo = useCallback((clientX: number) => {
        const rect = progressRef.current?.getBoundingClientRect();
        const video = videoRef.current;
        if (!rect || !video || !duration) return;
        const ratio = Math.max(0, Math.min(1, (clientX - rect.left) / rect.width));
        video.currentTime = ratio * duration;
        setCurrentTime(ratio * duration);
    }, [duration]);

    useEffect(() => {
        if (!isDragging) return;
        const onMove = (e: MouseEvent) => seekTo(e.clientX);
        const onUp = () => setIsDragging(false);
        document.addEventListener('mousemove', onMove);
        document.addEventListener('mouseup', onUp);
        return () => {
            document.removeEventListener('mousemove', onMove);
            document.removeEventListener('mouseup', onUp);
        };
    }, [isDragging, seekTo]);

    // ── Video element event handlers ────────────────────────────────────────
    const handleTimeUpdate = () => {
        const video = videoRef.current;
        if (!video) return;
        setCurrentTime(video.currentTime);
        if (video.buffered.length > 0) {
            setBufferedPct((video.buffered.end(video.buffered.length - 1) / video.duration) * 100);
        }
    };

    const handleVolumeChange = (e: React.ChangeEvent<HTMLInputElement>) => {
        const v = parseFloat(e.target.value);
        setVolume(v);
        setIsMuted(v === 0);
        if (videoRef.current) {
            videoRef.current.volume = v;
            videoRef.current.muted = v === 0;
        }
    };

    const toggleMute = () => {
        const video = videoRef.current;
        if (!video) return;
        video.muted = !video.muted;
        setIsMuted(video.muted);
    };

    const togglePlay = () => {
        const video = videoRef.current;
        if (!video) return;
        video.paused ? video.play() : video.pause();
        showControls();
    };

    // ── Renaming ────────────────────────────────────────────────────────────
    const startRename = () => {
        if (!item) return;
        setTitleDraft(item.title ?? "");
        setRenameError(null);
        renamingRef.current = true;
        setIsRenaming(true);
    };

    const cancelRename = () => {
        renamingRef.current = false;
        setIsRenaming(false);
        setRenameError(null);
    };

    const commitRename = async () => {
        if (!id || !item || !renamingRef.current || isSavingTitle) return;
        const title = titleDraft.trim();

        // Nothing to do; blank titles are rejected rather than saved.
        if (!title || title === item.title) {
            cancelRename();
            return;
        }

        setIsSavingTitle(true);
        setRenameError(null);
        try {
            const updated = await update(Number(id), { title });
            setItem(prev => prev ? { ...prev, title: updated.title } : updated);
            renamingRef.current = false;
            setIsRenaming(false);
        } catch (err) {
            setRenameError(err instanceof Error ? err.message : `Failed to rename ${noun.toLowerCase()}.`);
        } finally {
            setIsSavingTitle(false);
        }
    };

    // ── Visibility & sharing ────────────────────────────────────────────────
    const changeVisibility = async (isPublic: boolean) => {
        if (!id || isSavingVisibility) return;
        setIsSavingVisibility(true);
        setVisibilityError(null);
        try {
            const updated = await update(Number(id), { isPublic });
            setItem(prev => prev ? { ...prev, isPublic: updated.isPublic } : updated);
        } catch (err) {
            setVisibilityError(err instanceof Error ? err.message : "Failed to change visibility.");
        } finally {
            setIsSavingVisibility(false);
        }
    };

    const copyLink = async () => {
        try {
            await navigator.clipboard.writeText(window.location.href);
            setLinkCopied(true);
            setTimeout(() => setLinkCopied(false), 2000);
        } catch {
            setVisibilityError("Couldn't copy the link. Copy it from the address bar instead.");
        }
    };

    const progressPct = duration > 0 ? (currentTime / duration) * 100 : 0;
    const effectiveVolume = isMuted ? 0 : volume;
    const VolumeIcon = effectiveVolume === 0 ? VolumeX : effectiveVolume < 0.5 ? Volume1 : Volume2;

    if (notAuthenticated) {
        return (
            <div className="h-full flex flex-col items-center justify-center gap-4 text-center p-8">
                <div className="w-14 h-14 rounded-full bg-fields flex items-center justify-center">
                    <Lock size={24} className="text-muted" />
                </div>
                <div>
                    <p className="text-2xl font-heading text-text-primary">Sign in required</p>
                    <p className="text-sm text-text-secondary mt-1">Your session has expired. Sign in again to view this {noun.toLowerCase()}.</p>
                </div>
                <button
                    onClick={() => navigate(-1)}
                    className="flex items-center gap-1.5 text-sm text-text-secondary hover:text-text-primary transition-colors duration-150"
                >
                    <ArrowLeft size={16} />
                    Go back
                </button>
            </div>
        );
    }

    return (
        <div className="h-full flex flex-col p-4 gap-3">
            <button
                onClick={() => navigate(-1)}
                className="flex items-center gap-1.5 text-sm text-text-secondary hover:text-text-primary flex-shrink-0 transition-colors duration-150"
            >
                <ArrowLeft size={16} />
                Back
            </button>

            {/* Player */}
            <div
                ref={containerRef}
                className="relative bg-media-backdrop rounded-xl overflow-hidden flex-1 min-h-0 select-none"
                onMouseMove={showControls}
                onMouseLeave={() => isPlaying && setControlsVisible(false)}
                onClick={togglePlay}
                style={{ cursor: controlsVisible ? 'default' : 'none' }}
            >
                <video
                    ref={videoRef}
                    className="w-full h-full object-contain"
                    src={item ? mediaUrl : undefined}
                    // Send auth cookies with the cross-origin Range requests.
                    crossOrigin="use-credentials"
                    preload="metadata"
                    onPlay={() => { setIsPlaying(true); scheduleHide(); }}
                    onPause={() => {
                        setIsPlaying(false);
                        setControlsVisible(true);
                        if (hideTimerRef.current) clearTimeout(hideTimerRef.current);
                    }}
                    onTimeUpdate={handleTimeUpdate}
                    onLoadedMetadata={() => {
                        if (videoRef.current) setDuration(videoRef.current.duration);
                        setMediaLoaded(true);
                    }}
                    onWaiting={() => setIsWaiting(true)}
                    onCanPlay={() => setIsWaiting(false)}
                    onError={(e) => setError(e.currentTarget.error?.message || "An error occurred.")}
                />

                {/* Buffering spinner */}
                {isWaiting && item && (
                    <div className="absolute inset-0 flex items-center justify-center pointer-events-none">
                        <div className="w-11 h-11 rounded-full border-[3px] border-on-dark/20 border-t-on-dark animate-spin" />
                    </div>
                )}

                {/* Controls overlay — pointer-events-none so video clicks pass through */}
                <div className={`absolute inset-0 flex flex-col justify-end transition-opacity duration-300 pointer-events-none ${controlsVisible ? 'opacity-100' : 'opacity-0'}`}>
                    {/* Gradient */}
                    <div className="absolute inset-0 bg-gradient-to-t from-black/75 via-black/10 to-transparent" />

                    {/* Controls bar — pointer-events-auto only here */}
                    <div
                        className="relative px-4 pb-4 pt-10 pointer-events-auto"
                        onClick={(e) => e.stopPropagation()}
                    >
                        {/* Scrub bar */}
                        <div
                            ref={progressRef}
                            className="relative h-1 rounded-full bg-on-dark/25 cursor-pointer mb-3 group/prog hover:h-1.5 transition-[height] duration-150"
                            onMouseDown={(e) => { setIsDragging(true); seekTo(e.clientX); }}
                        >
                            <div className="absolute inset-y-0 left-0 bg-on-dark/35 rounded-full" style={{ width: `${bufferedPct}%` }} />
                            <div className="absolute inset-y-0 left-0 bg-terracotta-light rounded-full" style={{ width: `${progressPct}%` }} />
                            <div
                                className="absolute top-1/2 -translate-y-1/2 w-3 h-3 bg-on-dark rounded-full shadow opacity-0 group-hover/prog:opacity-100 transition-opacity"
                                style={{ left: `calc(${progressPct}% - 6px)` }}
                            />
                        </div>

                        {/* Buttons row */}
                        <div className="flex items-center gap-3 text-on-dark">
                            <button onClick={togglePlay} className="hover:text-on-dark/70 transition-colors">
                                {isPlaying
                                    ? <Pause size={20} fill="currentColor" />
                                    : <Play size={20} fill="currentColor" />}
                            </button>

                            {/* Volume — slider expands on hover */}
                            <div className="flex items-center gap-1.5 group/vol">
                                <button onClick={toggleMute} className="hover:text-on-dark/70 transition-colors">
                                    <VolumeIcon size={18} />
                                </button>
                                <div className="overflow-hidden w-0 group-hover/vol:w-16 transition-[width] duration-200">
                                    <input
                                        type="range"
                                        min={0} max={1} step={0.02}
                                        value={effectiveVolume}
                                        onChange={handleVolumeChange}
                                        className="w-16 accent-on-dark cursor-pointer"
                                    />
                                </div>
                            </div>

                            <span className="text-xs font-data tabular-nums text-on-dark/80">
                                {formatTime(currentTime)} / {formatTime(duration)}
                            </span>

                            <div className="flex-1" />

                            <button onClick={toggleFullscreen} className="hover:text-on-dark/70 transition-colors">
                                {isFullscreen ? <Minimize size={18} /> : <Maximize size={18} />}
                            </button>
                        </div>
                    </div>
                </div>
            </div>

            {error && <div className="text-error text-sm mt-3">{error}</div>}
            {!mediaLoaded && !error && !notAuthenticated && (
                <div className="text-muted text-sm mt-3 flex items-center gap-2">
                    <div className="w-3 h-3 rounded-full border-2 border-inactive border-t-muted animate-spin" />
                    Loading video...
                </div>
            )}

            <Box className="p-4 flex-shrink-0">
                {isRenaming ? (
                    <input
                        type="text"
                        autoFocus
                        value={titleDraft}
                        maxLength={MAX_TITLE_LENGTH}
                        readOnly={isSavingTitle}
                        aria-label={`${noun} title`}
                        onChange={(e) => setTitleDraft(e.target.value)}
                        onFocus={(e) => e.currentTarget.select()}
                        onBlur={commitRename}
                        onKeyDown={(e) => {
                            if (e.key === 'Enter') { e.preventDefault(); commitRename(); }
                            else if (e.key === 'Escape') { e.preventDefault(); cancelRename(); }
                        }}
                        className="w-full text-2xl font-heading text-text-primary bg-fields border border-hairline rounded-md px-2 -mx-2 py-0.5 focus:outline-none focus:ring-2 focus:ring-muted read-only:opacity-60 transition-colors"
                    />
                ) : (
                    <div className="flex items-center gap-2 group/title min-w-0">
                        <p className="text-2xl font-heading text-text-primary truncate">{item?.title || "(No Title)"}</p>
                        {isOwner && (
                            <button
                                onClick={startRename}
                                title={`Rename ${noun.toLowerCase()}`}
                                aria-label={`Rename ${noun.toLowerCase()}`}
                                className="flex-shrink-0 text-muted hover:text-text-primary opacity-60 group-hover/title:opacity-100 focus-visible:opacity-100 transition-[color,opacity] duration-150"
                            >
                                <Pencil size={16} />
                            </button>
                        )}
                    </div>
                )}
                {renameError && <p className="text-error text-sm mt-1">{renameError}</p>}

                <div className="flex flex-wrap items-center justify-between gap-3 mt-2">
                    <div className="flex items-center gap-2 min-w-0 text-sm text-text-secondary">
                        {item?.uploader && (<>
                            {item.uploader.profilePictureUrl && (
                                <img
                                    src={item.uploader.profilePictureUrl}
                                    referrerPolicy="no-referrer"
                                    alt=""
                                    className="w-6 h-6 rounded-full flex-shrink-0"
                                />
                            )}
                            <span className="font-medium text-text-primary truncate">{item.uploader.username}</span>
                            <span aria-hidden>·</span>
                        </>)}
                        <span className="flex-shrink-0">{timeAgo}</span>
                    </div>

                    {isOwner && item && (
                        <div className="flex items-center gap-2">
                            {item.isPublic && (
                                <button
                                    type="button"
                                    onClick={copyLink}
                                    className="flex items-center gap-1.5 text-sm text-text-secondary hover:text-text-primary px-2 py-1 rounded-md hover:bg-hover transition-colors duration-150"
                                >
                                    {linkCopied ? <><Check size={14} /> Copied</> : <><LinkIcon size={14} /> Copy link</>}
                                </button>
                            )}
                            <VisibilityToggle
                                isPublic={item.isPublic}
                                onChange={changeVisibility}
                                disabled={isSavingVisibility}
                            />
                        </div>
                    )}
                </div>
                {visibilityError && <p className="text-error text-sm mt-1">{visibilityError}</p>}

                {item?.description && (
                    <p className="text-sm text-text-body mt-3 whitespace-pre-wrap break-words">{item.description}</p>
                )}
            </Box>
        </div>
    );
};

export default MediaPlayer;
