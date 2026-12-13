import { X } from "lucide-react";
import clsx from "clsx";
import type { Marker, SectionBound } from "../../utils/types.ts";
import { stringToDate, toClockValue } from "../../utils/utils.ts";

const nudgeClass = "h-9 px-2 rounded-md border border-hairline text-xs font-data tabular-nums text-text-secondary hover:bg-hover disabled:opacity-40 disabled:hover:bg-transparent transition-colors";

type Props = {
    label: "Start" | "End";
    bound: SectionBound;
    /** The marker this bound was seeded from, if it still exists. */
    marker: Marker | undefined;
    /** Receives the raw "HH:MM:SS" input value ("" when cleared). */
    onType: (value: string) => void;
    onNudge: (seconds: number) => void;
    onClear: () => void;
};

const SectionTimeField = ({ label, bound, marker, onType, onNudge, onClear }: Props) => {
    const isStart = label === "Start";
    const adjusted = marker !== undefined && bound.time !== null
        && bound.time.getTime() !== stringToDate(marker.timestamp).getTime();

    return (
        <div className="flex flex-col gap-1.5">
            <div className="flex items-baseline gap-2 min-w-0">
                <span className={clsx("font-data text-[11px] uppercase tracking-[0.12em]", isStart ? "text-terracotta" : "text-olive")}>
                    {label}
                </span>
                <span className="truncate text-xs text-muted">
                    {marker ? <>from “{marker.message}”{adjusted && " · adjusted"}</>
                        : bound.time ? "custom time"
                        : "tap a marker or type a time"}
                </span>
            </div>
            <div className="flex items-center gap-1.5">
                <button type="button" onClick={() => onNudge(-60)} disabled={!bound.time} className={nudgeClass} aria-label={`${label} one minute earlier`}>−1m</button>
                <input
                    type="time"
                    step={1}
                    value={bound.time ? toClockValue(bound.time) : ""}
                    onChange={(e) => onType(e.target.value)}
                    aria-label={`${label} time`}
                    className={clsx(
                        "border bg-fields rounded-md h-9 px-2 text-sm font-data tabular-nums flex-1 min-w-0 focus:outline-none focus:ring-2 focus:ring-muted transition-colors",
                        bound.time ? (isStart ? "border-terracotta" : "border-olive") : "border-hairline"
                    )}
                />
                <button type="button" onClick={() => onNudge(60)} disabled={!bound.time} className={nudgeClass} aria-label={`${label} one minute later`}>+1m</button>
                <button
                    type="button"
                    onClick={onClear}
                    disabled={!bound.time}
                    title={`Clear ${label.toLowerCase()}`}
                    aria-label={`Clear ${label.toLowerCase()} time`}
                    className="flex h-9 w-9 items-center justify-center rounded-md text-muted hover:bg-hover hover:text-error disabled:opacity-40 disabled:hover:bg-transparent disabled:hover:text-muted transition-colors"
                >
                    <X size={14} />
                </button>
            </div>
        </div>
    );
};

export default SectionTimeField;
