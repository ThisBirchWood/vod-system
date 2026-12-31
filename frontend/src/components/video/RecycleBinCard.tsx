import clsx from "clsx";
import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { RotateCcw } from "lucide-react";
import { config } from "../../config.ts";
import { dateToTimeAgo, formatTime, stringToDate } from "../../utils/utils.ts";

type RecycleBinCardProps = {
    id: number;
    type: "clip" | "vod";
    title: string;
    duration: number;
    deletedAt: string;
    restoring?: boolean;
    onRestore: () => void;
    className?: string;
};

const fallbackThumbnail = "/default_thumbnail.png";
const API_URL = config.apiUrl;

const RecycleBinCard = ({
    id,
    type,
    title,
    duration,
    deletedAt,
    restoring = false,
    onRestore,
    className,
}: RecycleBinCardProps) => {
    const [deletedAgo, setDeletedAgo] = useState(() => dateToTimeAgo(stringToDate(deletedAt)));
    const [imgFailed, setImgFailed] = useState(false);

    const mediaApiPath = type === "clip" ? "/api/v1/clips" : "/api/v1/vods";
    const playerPath = type === "clip" ? "/video" : "/vod";
    const typeLabel = type === "clip" ? "Clip" : "VoD";
    const thumbnailUrl = `${API_URL}${mediaApiPath}/${id}/thumbnail`;

    useEffect(() => {
        const interval = setInterval(() => {
            setDeletedAgo(dateToTimeAgo(stringToDate(deletedAt)));
        }, 1000);
        return () => clearInterval(interval);
    }, [deletedAt]);

    return (
        <div className={clsx("flex flex-col group", className)}>
            <Link to={`${playerPath}/${id}`} className="block">
                <div className="relative overflow-hidden rounded-lg">
                    <img
                        src={imgFailed ? fallbackThumbnail : thumbnailUrl}
                        onError={() => setImgFailed(true)}
                        alt="Video Thumbnail"
                        className="w-full aspect-video object-cover opacity-85 group-hover:opacity-100 group-hover:scale-105 transition-all duration-200"
                    />

                    <span className="absolute top-1.5 left-1.5 bg-media-backdrop/75 text-on-dark px-1.5 py-0.5 rounded text-xs font-data pointer-events-none">
                        {formatTime(duration)}
                    </span>

                    <span className="absolute bottom-1.5 left-1.5 bg-media-backdrop/75 text-on-dark px-1.5 py-0.5 rounded text-[11px] font-data pointer-events-none">
                        {typeLabel}
                    </span>
                </div>

                <div className="flex flex-col px-2 pt-2">
                    <p className="font-body text-text-strong text-sm leading-snug line-clamp-2">
                        {title === "" ? "(No Title)" : title}
                    </p>
                    <p className="text-muted text-xs mt-0.5">Deleted {deletedAgo}</p>
                </div>
            </Link>

            <div className="px-2 pt-2 pb-1">
                <button
                    type="button"
                    disabled={restoring}
                    onClick={onRestore}
                    className="flex items-center justify-center gap-1.5 w-full px-2.5 py-1.5 text-xs font-body font-medium text-text-strong bg-card border border-hairline rounded-md shadow-sm hover:bg-hover disabled:opacity-50 disabled:cursor-not-allowed transition-colors duration-150 cursor-pointer"
                >
                    <RotateCcw size={13} />
                    {restoring ? "Restoring..." : "Restore"}
                </button>
            </div>
        </div>
    );
};

export default RecycleBinCard;
