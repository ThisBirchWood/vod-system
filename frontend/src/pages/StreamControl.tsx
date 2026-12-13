import { useEffect, useState } from "react";
import { Radio, Scissors, Film, Activity, History } from "lucide-react";
import { Link } from "react-router-dom";
import clsx from "clsx";
import Box from "../components/Box.tsx";
import CardHeader from "../components/CardHeader.tsx";
import MarkerList from "../components/stream/MarkerList.tsx";
import SectionTimeField from "../components/stream/SectionTimeField.tsx";
import JobStatus from "../components/stream/JobStatus.tsx";
import PrimaryButton from "../components/buttons/PrimaryButton.tsx";
import { useAuth } from "../auth/useAuth.ts";
import useCurrentStream from "../hooks/useCurrentStream.ts";
import useJobTracker from "../hooks/useJobTracker.ts";
import { getMarkers, createMarker, deleteMarker } from "../utils/api/markers.ts";
import { saveSection, clipSection } from "../utils/api/media.ts";
import { CLIP_PRESETS, clipPresetClass } from "../utils/clipPresets.ts";
import type { Marker, SectionBound } from "../utils/types.ts";
import { datePrefix, formatLocalDate, formatTime, resolveClockTime, stringToDate } from "../utils/utils.ts";

const inputClass = "border border-hairline bg-fields rounded-md w-full p-2 text-sm focus:outline-none focus:ring-2 focus:ring-muted transition-colors";
const labelClass = "font-data text-[11px] text-muted uppercase tracking-[0.12em]";

const EMPTY_BOUND: SectionBound = { time: null, markerId: null };

const StreamControl = () => {
    const { user } = useAuth();
    const { status: streamStatus, details: streamDetails, isStreaming } = useCurrentStream();

    const [markers, setMarkers] = useState<Marker[]>([]);
    const [markerError, setMarkerError] = useState<string | null>(null);

    const [clipDuration, setClipDuration] = useState(30);
    const [clipTitle, setClipTitle] = useState("");
    const [clipDescription, setClipDescription] = useState("");
    const [clipError, setClipError] = useState<string | null>(null);
    // Which clip request is in flight: a preset's seconds, "custom" for the
    // duration field, or null when idle.
    const [clipBusy, setClipBusy] = useState<number | "custom" | null>(null);

    const [start, setStart] = useState<SectionBound>(EMPTY_BOUND);
    const [end, setEnd] = useState<SectionBound>(EMPTY_BOUND);
    const [markerSaveTitle, setMarkerSaveTitle] = useState(() => datePrefix());
    const [markerSaveDescription, setMarkerSaveDescription] = useState("");
    const [markerSaveError, setMarkerSaveError] = useState<string | null>(null);

    const { jobs, addJob } = useJobTracker();

    const refreshMarkers = () => {
        getMarkers()
            .then((data) => setMarkers(data
                .sort((a, b) => stringToDate(b.timestamp).getTime() - stringToDate(a.timestamp).getTime())))
            .catch(() => {});
    };

    useEffect(() => {
        if (!isStreaming) {
            setMarkers([]);
            return;
        }
        refreshMarkers();
        const interval = setInterval(refreshMarkers, 5000);
        return () => clearInterval(interval);
    }, [isStreaming, streamStatus?.id]);

    const handleAddMarker = async (message: string) => {
        setMarkerError(null);
        try {
            await createMarker(message);
            refreshMarkers();
            return true;
        } catch (err) {
            setMarkerError(err instanceof Error ? err.message : "Failed to add marker");
            return false;
        }
    };

    const handleClip = async (seconds: number, label: string, busyKey: number | "custom") => {
        setClipError(null);
        setClipBusy(busyKey);
        try {
            const title = clipTitle.trim();
            const uuid = await clipSection(seconds, title || undefined, clipDescription.trim() || undefined);
            addJob(uuid, title ? `“${title}”` : `Clip (last ${label})`);
            setClipTitle("");
            setClipDescription("");
        } catch (err) {
            setClipError(err instanceof Error ? err.message : "Failed to clip section");
        } finally {
            setClipBusy(null);
        }
    };

    const rangeBackwards = start.time !== null && end.time !== null && start.time >= end.time;

    const handleSaveSection = async () => {
        setMarkerSaveError(null);
        if (!start.time || !end.time) {
            setMarkerSaveError("Set a start and an end time — tap a marker or type one");
            return;
        }
        if (rangeBackwards) return;
        try {
            const uuid = await saveSection(
                start.time.toISOString(),
                end.time.toISOString(),
                markerSaveTitle || undefined,
                markerSaveDescription || undefined
            );
            addJob(uuid, "Save section");
            setStart(EMPTY_BOUND);
            setEnd(EMPTY_BOUND);
            setMarkerSaveTitle(datePrefix());
            setMarkerSaveDescription("");
        } catch (err) {
            setMarkerSaveError(err instanceof Error ? err.message : "Failed to save section");
        }
    };

    const handleDeleteMarker = async (id: number) => {
        try {
            await deleteMarker(id);
            // Keep the time — it may have been adjusted — but it no longer has a source.
            if (start.markerId === id) setStart((b) => ({ ...b, markerId: null }));
            if (end.markerId === id) setEnd((b) => ({ ...b, markerId: null }));
            refreshMarkers();
        } catch (err) {
            setMarkerError(err instanceof Error ? err.message : "Failed to delete marker");
        }
    };

    // Same cycle as before: fill start, then end, then keep replacing end; tapping
    // a source marker again clears its slot. A tap overwrites any edited time.
    const handleSelectMarker = (id: number) => {
        setMarkerSaveError(null);
        const marker = markers.find((m) => m.id === id);
        if (!marker) return;
        if (start.markerId === id) { setStart(EMPTY_BOUND); return; }
        if (end.markerId === id) { setEnd(EMPTY_BOUND); return; }
        const bound = { time: stringToDate(marker.timestamp), markerId: id };
        if (!start.time) setStart(bound);
        else setEnd(bound);
    };

    const handleTypeTime = (bound: SectionBound, setBound: (b: SectionBound) => void) => (value: string) => {
        setMarkerSaveError(null);
        if (!value) { setBound(EMPTY_BOUND); return; }
        const streamStart = streamDetails?.startDate ? stringToDate(streamDetails.startDate) : null;
        const time = resolveClockTime(value, bound.time ?? new Date(), streamStart, new Date());
        if (time) setBound({ ...bound, time });
    };

    const handleNudge = (bound: SectionBound, setBound: (b: SectionBound) => void) => (seconds: number) => {
        if (!bound.time) return;
        setMarkerSaveError(null);
        setBound({ ...bound, time: new Date(bound.time.getTime() + seconds * 1000) });
    };

    if (!user) {
        return (
            <div className="flex justify-center items-center h-full text-muted text-base">
                Please log in to control your stream.
            </div>
        );
    }

    const startMarker = markers.find((m) => m.id === start.markerId);
    const endMarker = markers.find((m) => m.id === end.markerId);

    return (
        <div className="px-8 py-10 max-w-5xl mx-auto flex flex-col gap-5">
            <div className="flex items-end justify-between gap-4">
                <h1 className="text-4xl font-heading text-text-primary">Stream Control</h1>
                <Link to="/stream/history" className="flex items-center gap-1.5 text-sm text-text-secondary hover:text-text-strong transition-colors">
                    <History size={15} />
                    History
                </Link>
            </div>

            {/* Hero status bar */}
            <Box className={clsx(
                "p-6 flex items-center justify-between gap-6 border-l-4",
                isStreaming ? "border-l-live" : "border-l-hairline"
            )}>
                <div className="flex items-center gap-3.5">
                    <span className="relative flex h-3.5 w-3.5">
                        {isStreaming && <span className="animate-ping absolute inline-flex h-full w-full rounded-full bg-live opacity-75" />}
                        <span className={clsx("relative inline-flex rounded-full h-3.5 w-3.5", isStreaming ? "bg-live" : "bg-inactive-strong")} />
                    </span>
                    <div>
                        <p className="text-2xl font-heading text-text-primary leading-tight">{isStreaming ? "Live" : "Offline"}</p>
                        {isStreaming && streamDetails?.startDate ? (
                            <p className="text-sm text-text-secondary">Started {formatLocalDate(streamDetails.startDate)}</p>
                        ) : !isStreaming ? (
                            <p className="text-sm text-text-secondary">Point OBS at your stream key (see Profile) to go live.</p>
                        ) : null}
                    </div>
                </div>

                <Radio size={28} className={isStreaming ? "text-live" : "text-inactive"} />
            </Box>

            {isStreaming && (
                <div className="grid grid-cols-1 lg:grid-cols-[minmax(0,1fr)_20rem] gap-5 items-start">
                    {/* Marker timeline. First on narrow screens, where marking
                        something as it happens beats the action forms for urgency. */}
                    <MarkerList
                        className="lg:order-last lg:sticky lg:top-6"
                        markers={markers}
                        start={start}
                        end={end}
                        error={markerError}
                        onAdd={handleAddMarker}
                        onSelect={handleSelectMarker}
                        onDelete={handleDeleteMarker}
                    />

                    {/* Forefront actions */}
                    <div className="flex flex-col gap-5">
                        <Box className="p-6 flex flex-col gap-3">
                            <CardHeader icon={Film} title="Save a section" accent="accent" />
                            <SectionTimeField
                                label="Start"
                                bound={start}
                                marker={startMarker}
                                onType={handleTypeTime(start, setStart)}
                                onNudge={handleNudge(start, setStart)}
                                onClear={() => setStart(EMPTY_BOUND)}
                            />
                            <SectionTimeField
                                label="End"
                                bound={end}
                                marker={endMarker}
                                onType={handleTypeTime(end, setEnd)}
                                onNudge={handleNudge(end, setEnd)}
                                onClear={() => setEnd(EMPTY_BOUND)}
                            />
                            {start.time && end.time && (
                                rangeBackwards
                                    ? <p className="text-sm text-error">Start must be before end</p>
                                    : <p className="font-data text-[11px] text-muted uppercase tracking-[0.12em] tabular-nums">
                                        Length {formatTime((end.time.getTime() - start.time.getTime()) / 1000)}
                                    </p>
                            )}
                            <input type="text" placeholder="Title" value={markerSaveTitle} onChange={(e) => setMarkerSaveTitle(e.target.value)} className={inputClass} />
                            <textarea placeholder="Description" value={markerSaveDescription} onChange={(e) => setMarkerSaveDescription(e.target.value)} rows={2} className={inputClass + " resize-none"} />
                            {markerSaveError && <p className="text-sm text-error">{markerSaveError}</p>}
                            <PrimaryButton onClick={handleSaveSection} disabled={rangeBackwards} className="self-start mt-auto">Save</PrimaryButton>
                        </Box>

                        <Box className="p-6 flex flex-col gap-3">
                            <CardHeader icon={Scissors} title="Clip the last few seconds" />
                            <input type="text" placeholder="Title" value={clipTitle} onChange={(e) => setClipTitle(e.target.value)} className={inputClass} />
                            <textarea placeholder="Description" value={clipDescription} onChange={(e) => setClipDescription(e.target.value)} rows={2} className={inputClass + " resize-none"} />
                            {/* One tap clips straight away, with the title and description above. */}
                            <div className="grid grid-cols-3 gap-2">
                                {CLIP_PRESETS.map(({ seconds, label }) => (
                                    <button
                                        key={seconds}
                                        onClick={() => handleClip(seconds, label, seconds)}
                                        disabled={clipBusy !== null}
                                        className={clipPresetClass}
                                    >
                                        {clipBusy === seconds ? "…" : label}
                                    </button>
                                ))}
                            </div>
                            <div className="flex flex-col gap-1.5">
                                <label className={labelClass}>Or a custom length (seconds)</label>
                                <div className="flex gap-2">
                                    <input
                                        type="number"
                                        min={1}
                                        value={clipDuration}
                                        onChange={(e) => setClipDuration(Number(e.target.value))}
                                        className={inputClass}
                                    />
                                    <PrimaryButton
                                        onClick={() => handleClip(clipDuration, `${clipDuration}s`, "custom")}
                                        disabled={clipBusy !== null}
                                        className="whitespace-nowrap"
                                    >
                                        {clipBusy === "custom" ? "Clipping…" : "Clip"}
                                    </PrimaryButton>
                                </div>
                            </div>
                            {clipError && <p className="text-sm text-error">{clipError}</p>}
                        </Box>

                        <Box className="p-5 flex flex-col gap-3">
                            <CardHeader icon={Activity} title="Recent actions" />
                            {jobs.length === 0 ? (
                                <p className="text-sm text-muted">Clip and save actions will show up here.</p>
                            ) : (
                                <div className="flex flex-col gap-3">
                                    {jobs.map((job) => <JobStatus key={job.uuid} job={job} />)}
                                </div>
                            )}
                        </Box>
                    </div>
                </div>
            )}
        </div>
    );
};

export default StreamControl;
