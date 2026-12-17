import { useState } from "react";
import { Eye, EyeOff, Copy, Check, RefreshCw, Radio } from "lucide-react";
import Box from "../components/Box.tsx";
import UsernameEditor from "../components/UsernameEditor.tsx";
import { useAuth } from "../auth/useAuth.ts";
import { rotateStreamKey } from "../utils/api/stream.ts";
import useCurrentStream from "../hooks/useCurrentStream.ts";
import { formatLocalDate } from "../utils/utils.ts";

const Profile = () => {
    const { user, refresh } = useAuth();
    const { isStreaming } = useCurrentStream();
    const [keyVisible, setKeyVisible] = useState(false);
    const [copied, setCopied] = useState(false);
    const [confirmRotate, setConfirmRotate] = useState(false);
    const [rotating, setRotating] = useState(false);
    const [rotateError, setRotateError] = useState<string | null>(null);
    const [rotated, setRotated] = useState(false);

    const handleCopy = () => {
        if (!user?.streamKey) return;
        navigator.clipboard.writeText(user.streamKey);
        setCopied(true);
        setTimeout(() => setCopied(false), 2000);
    };

    const handleRotate = async () => {
        setRotating(true);
        setRotateError(null);
        try {
            await rotateStreamKey();
            await refresh();
            setConfirmRotate(false);
            setRotated(true);
            setKeyVisible(true);
        } catch (e) {
            setRotateError(e instanceof Error ? e.message : "Failed to regenerate stream key");
        } finally {
            setRotating(false);
        }
    };

    if (!user) {
        return (
            <div className="flex justify-center items-center h-full text-muted text-base">
                Please log in to view your profile.
            </div>
        );
    }

    return (
        <div className="px-8 py-10 max-w-2xl mx-auto">
            <h1 className="text-4xl font-heading text-text-primary mb-6">Profile</h1>

            <Box className="p-6 mb-4 flex flex-col sm:flex-row items-start gap-6">
                <img
                    src={user.profilePictureUrl}
                    referrerPolicy="no-referrer"
                    alt="Profile picture"
                    className="w-20 h-20 shrink-0 rounded-full shadow-sm"
                />
                <div className="min-w-0 w-full flex flex-col">
                    <p className="text-2xl font-heading text-text-primary leading-tight break-words">{user.name}</p>
                    <div className="mt-1">
                        <UsernameEditor user={user} onChanged={refresh} />
                    </div>
                    <p className="text-sm text-text-secondary truncate">{user.email}</p>
                    <p className="text-xs text-muted mt-2.5">
                        Member since {formatLocalDate(user.createdAt)}
                    </p>
                </div>
            </Box>

            <Box className="p-6">
                <h2 className="text-xl font-heading text-text-primary mb-1">Stream Key</h2>
                <p className="text-sm text-text-secondary mb-4">
                    Use this key in OBS or any RTMP-compatible software to start streaming.
                    Keep it private — anyone with this key can stream to your account.
                </p>

                <div className="flex items-center gap-2">
                    <div className="flex-1 bg-fields border border-hairline rounded-md px-4 py-2 font-data text-sm text-text-strong overflow-hidden">
                        {keyVisible ? user.streamKey : "•".repeat(user.streamKey.length)}
                    </div>

                    <button
                        onClick={() => setKeyVisible(v => !v)}
                        title={keyVisible ? "Hide key" : "Show key"}
                        className="p-2 rounded-md bg-fields hover:bg-hover transition-colors duration-150 text-text-secondary"
                    >
                        {keyVisible ? <EyeOff size={16} /> : <Eye size={16} />}
                    </button>

                    <button
                        onClick={handleCopy}
                        title="Copy key"
                        className="p-2 rounded-md bg-fields hover:bg-hover transition-colors duration-150 text-text-secondary"
                    >
                        {copied ? <Check size={16} className="text-olive" /> : <Copy size={16} />}
                    </button>

                    <button
                        onClick={() => { setConfirmRotate(true); setRotateError(null); setRotated(false); }}
                        disabled={isStreaming || confirmRotate || rotating}
                        title={isStreaming ? "You can't regenerate your key while you're live" : "Regenerate key"}
                        className="p-2 rounded-md bg-fields hover:bg-hover disabled:opacity-40 disabled:hover:bg-fields transition-colors duration-150 text-text-secondary"
                    >
                        <RefreshCw size={16} className={rotating ? "animate-spin" : undefined} />
                    </button>
                </div>

                {isStreaming && (
                    <p className="flex items-center gap-1.5 text-xs text-muted mt-2">
                        <Radio size={12} className="shrink-0" />
                        You're live right now. End your stream to regenerate your key.
                    </p>
                )}

                {confirmRotate && !isStreaming && (
                    <div className="mt-4 p-3 rounded-md border border-hairline bg-fields">
                        <p className="text-sm text-text-secondary mb-3">
                            Generate a new stream key? Your current key stops working immediately,
                            so you'll need to update it in OBS before you next go live.
                        </p>
                        <p className="text-sm text-error mb-3">
                            You also won't be able to view or save sections or clips from streams made with
                            your current key. Save anything you need from your last stream first.
                        </p>
                        <div className="flex gap-2">
                            <button
                                onClick={handleRotate}
                                disabled={rotating}
                                className="text-sm bg-error text-on-accent rounded px-3 py-1.5 hover:bg-terracotta-hover disabled:opacity-60 transition-colors"
                            >
                                {rotating ? "Regenerating…" : "Regenerate key"}
                            </button>
                            <button
                                onClick={() => { setConfirmRotate(false); setRotateError(null); }}
                                disabled={rotating}
                                className="text-sm bg-card text-text-secondary rounded px-3 py-1.5 hover:bg-hover disabled:opacity-60 transition-colors"
                            >
                                Cancel
                            </button>
                        </div>
                    </div>
                )}

                {rotateError && <p className="text-xs text-error mt-2">{rotateError}</p>}
                {rotated && !rotateError && (
                    <p className="text-xs text-olive mt-2">New stream key generated. Update it in OBS before going live.</p>
                )}
            </Box>
        </div>
    );
};

export default Profile;
