import { useEffect, useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { ArrowLeft } from "lucide-react";
import clsx from "clsx";
import TimeGroupedGrid from "../components/video/TimeGroupedGrid";
import RecycleBinCard from "../components/video/RecycleBinCard";
import { getRecyclingBin } from "../utils/api/media";
import { restoreClip } from "../utils/api/clips";
import { restoreVod } from "../utils/api/vods";
import { stringToDate } from "../utils/utils";
import type { Clip, Vod } from "../utils/types";

type Filter = "all" | "clips" | "vods";

type RecycledItem = {
    key: string;
    id: number;
    type: "clip" | "vod";
    title: string;
    duration: number;
    deletedAt: string;
};

const toRecycledItems = (clips: Clip[], vods: Vod[]): RecycledItem[] => {
    const clipItems: RecycledItem[] = clips
        .filter((c): c is Clip & { deletedAt: string } => c.deletedAt !== null)
        .map((c) => ({
            key: `clip-${c.id}`,
            id: c.id,
            type: "clip",
            title: c.title,
            duration: c.duration,
            deletedAt: c.deletedAt,
        }));

    const vodItems: RecycledItem[] = vods
        .filter((v): v is Vod & { deletedAt: string } => v.deletedAt !== null)
        .map((v) => ({
            key: `vod-${v.id}`,
            id: v.id,
            type: "vod",
            title: v.title,
            duration: v.duration,
            deletedAt: v.deletedAt,
        }));

    return [...clipItems, ...vodItems].sort(
        (a, b) => stringToDate(b.deletedAt).getTime() - stringToDate(a.deletedAt).getTime()
    );
};

const parseFilter = (value: string | null): Filter => {
    if (value === "clips" || value === "vods") return value;
    return "all";
};

const RecycleBin = () => {
    const [searchParams] = useSearchParams();
    const initialType = parseFilter(searchParams.get("type"));

    const [items, setItems] = useState<RecycledItem[]>([]);
    const [filter, setFilter] = useState<Filter>(initialType);
    const [backLink] = useState(() => {
        if (initialType === "clips") return { to: "/my-clips", label: "My Clips" };
        if (initialType === "vods") return { to: "/my-vods", label: "My VoDs" };
        return null;
    });
    const [restoringKeys, setRestoringKeys] = useState<Set<string>>(new Set());
    const [error, setError] = useState<string | null>(null);
    const [loading, setLoading] = useState(true);

    useEffect(() => {
        getRecyclingBin()
            .then((data) => setItems(toRecycledItems(data.clips, data.vods)))
            .catch((err) => setError(err instanceof Error ? err.message : "Failed to load recycle bin"))
            .finally(() => setLoading(false));
    }, []);

    const handleRestore = async (item: RecycledItem) => {
        setError(null);
        setRestoringKeys((prev) => new Set(prev).add(item.key));

        try {
            if (item.type === "clip") {
                await restoreClip(item.id);
            } else {
                await restoreVod(item.id);
            }
            setItems((prev) => prev.filter((existing) => existing.key !== item.key));
        } catch (err) {
            setError(err instanceof Error ? err.message : `Failed to restore ${item.type}`);
        } finally {
            setRestoringKeys((prev) => {
                const next = new Set(prev);
                next.delete(item.key);
                return next;
            });
        }
    };

    const clipCount = items.filter((item) => item.type === "clip").length;
    const vodCount = items.filter((item) => item.type === "vod").length;

    const visibleItems = items.filter((item) => {
        if (filter === "clips") return item.type === "clip";
        if (filter === "vods") return item.type === "vod";
        return true;
    });

    const filterTabs: { id: Filter; label: string; count: number }[] = [
        { id: "all", label: "All", count: items.length },
        { id: "clips", label: "Clips", count: clipCount },
        { id: "vods", label: "VoDs", count: vodCount },
    ];

    return (
        <div className="p-6">
            <div className="flex items-end justify-between gap-4">
                <h1 className="text-4xl font-heading text-text-primary">Recycle Bin</h1>
                {backLink && (
                    <Link
                        to={backLink.to}
                        className="flex items-center gap-1.5 text-sm text-text-secondary hover:text-text-strong transition-colors"
                    >
                        <ArrowLeft size={15} />
                        {backLink.label}
                    </Link>
                )}
            </div>

            <div className="flex flex-wrap items-center justify-between gap-4 mt-1 mb-6">
                <p className="text-sm text-text-secondary">
                    Deleted clips and VoDs are permanently removed after 30 days.
                </p>

                {items.length > 0 && (
                    <div className="inline-flex items-center gap-1 p-1 bg-fields rounded-lg border border-hairline">
                        {filterTabs.map((tab) => (
                            <button
                                key={tab.id}
                                type="button"
                                onClick={() => setFilter(tab.id)}
                                className={clsx(
                                    "px-3 py-1.5 rounded-md text-sm font-body transition-colors duration-150 cursor-pointer",
                                    filter === tab.id
                                        ? "bg-card text-text-strong font-medium shadow-sm"
                                        : "text-text-secondary hover:text-text-strong hover:bg-hover"
                                )}
                            >
                                {tab.label}
                                <span className="ml-1.5 font-data text-xs text-muted">{tab.count}</span>
                            </button>
                        ))}
                    </div>
                )}
            </div>

            <TimeGroupedGrid
                items={visibleItems}
                getDate={(item) => item.deletedAt}
                renderItem={(item) => (
                    <RecycleBinCard
                        key={item.key}
                        id={item.id}
                        type={item.type}
                        title={item.title}
                        duration={item.duration}
                        deletedAt={item.deletedAt}
                        restoring={restoringKeys.has(item.key)}
                        onRestore={() => handleRestore(item)}
                    />
                )}
            />

            {!loading && !error && visibleItems.length === 0 && (
                <div className="flex flex-col items-center justify-center py-16 text-muted">
                    {items.length === 0 ? (
                        <>
                            <p className="text-base">Recycle bin is empty.</p>
                            <p className="text-sm mt-1">Deleted clips and VoDs will appear here before being permanently removed.</p>
                        </>
                    ) : (
                        <p className="text-base">
                            No deleted {filter === "clips" ? "clips" : "VoDs"} in the recycle bin.
                        </p>
                    )}
                </div>
            )}

            {error && <p className="text-sm text-error mt-4">{error}</p>}
        </div>
    );
};

export default RecycleBin;
