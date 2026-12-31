import VideoCard from "../components/video/VideoCard";
import TimeGroupedGrid from "../components/video/TimeGroupedGrid";
import { useEffect, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { Trash2 } from "lucide-react";
import { getClips, deleteClip, patchClip } from "../utils/api/clips";
import { stringToDate } from "../utils/utils";
import type { Clip } from "../utils/types";

const MyClips = () => {
    const [clips, setClips] = useState<Clip[]>([]);
    const [error, setError] = useState<null | string>(null);
    const [loading, setLoading] = useState(true);
    const navigate = useNavigate();

    useEffect(() => {
        getClips()
            .then((data) => setClips(data.sort((a, b) => stringToDate(b.createdAt).getTime() - stringToDate(a.createdAt).getTime())))
            .catch((err) => setError(err))
            .finally(() => setLoading(false));
    }, []);

    const handleToggleVisibility = async (clip: Clip) => {
        try {
            const updated = await patchClip(clip.id, { isPublic: !clip.isPublic });
            setClips(prev => prev.map(item => item.id === updated.id ? { ...item, isPublic: updated.isPublic } : item));
        } catch (err) {
            setError(err instanceof Error ? err.message : "Failed to change visibility");
        }
    };

    const handleDelete = async (id: number) => {
        try {
            await deleteClip(id);
            setClips(prev => prev.filter(c => c.id !== id));
        } catch (err) {
            setError(err instanceof Error ? err.message : "Failed to delete clip");
        }
    };

    return (
        <div className="p-6">
            <div className="flex items-end justify-between gap-4 mb-6">
                <h1 className="text-4xl font-heading text-text-primary">My Clips</h1>
                <Link
                    to="/recycle-bin?type=clips"
                    className="flex items-center gap-1.5 text-sm text-text-secondary hover:text-text-strong transition-colors"
                >
                    <Trash2 size={15} />
                    Recycle Bin
                </Link>
            </div>

            <TimeGroupedGrid
                items={clips}
                getDate={(clip) => clip.createdAt}
                renderItem={(clip) => (
                    <VideoCard
                        key={clip.id}
                        id={clip.id}
                        title={clip.title}
                        duration={clip.duration}
                        createdAt={clip.createdAt}
                        onEdit={() => navigate(`/clips/${clip.id}/edit`)}
                        isPublic={clip.isPublic}
                        onToggleVisibility={() => handleToggleVisibility(clip)}
                        onDelete={() => handleDelete(clip.id)}
                    />
                )}
            />

            {clips.length === 0 && !error && !loading && (
                <div className="flex flex-col items-center justify-center py-16 text-muted">
                    <p className="text-base">No clips yet.</p>
                    <p className="text-sm mt-1">Upload your first clip to get started.</p>
                </div>
            )}

            {error && <p className="text-sm text-error mt-4">{error.toString()}</p>}
        </div>
    );
}

export default MyClips;
