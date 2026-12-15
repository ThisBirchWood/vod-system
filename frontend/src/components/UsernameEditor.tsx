import { useState } from "react";
import { Pencil, Check, X } from "lucide-react";
import { updateUsername } from "../utils/api/users.ts";
import { formatLocalDate, stringToDate } from "../utils/utils.ts";
import type { User } from "../utils/types.ts";

const USERNAME_COOLDOWN_DAYS = 30;
const USERNAME_PATTERN = /^[a-z0-9_]{3,30}$/;

type Props = {
    user: User;
    onChanged: () => Promise<void>;
};

const nextChangeAllowedAt = (user: User): Date | null => {
    if (!user.usernameChangedAt) return null;
    const next = stringToDate(user.usernameChangedAt);
    next.setDate(next.getDate() + USERNAME_COOLDOWN_DAYS);
    return next > new Date() ? next : null;
};

const UsernameEditor = ({ user, onChanged }: Props) => {
    const [editing, setEditing] = useState(false);
    const [value, setValue] = useState(user.username);
    const [saving, setSaving] = useState(false);
    const [error, setError] = useState<string | null>(null);

    const lockedUntil = nextChangeAllowedAt(user);
    const valid = USERNAME_PATTERN.test(value);

    const startEditing = () => {
        setValue(USERNAME_PATTERN.test(user.username) ? user.username : "");
        setError(null);
        setEditing(true);
    };

    const cancel = () => {
        setEditing(false);
        setError(null);
    };

    const save = async () => {
        if (value === user.username) return cancel();
        setSaving(true);
        setError(null);
        try {
            await updateUsername(value);
            await onChanged();
            setEditing(false);
        } catch (e) {
            setError(e instanceof Error ? e.message : "Failed to update username");
        } finally {
            setSaving(false);
        }
    };

    if (!editing) {
        return (
            <div className="flex flex-col gap-0.5">
                <div className="flex items-center gap-1 h-8 min-w-0">
                    <p className="text-sm text-text-secondary truncate">@{user.username}</p>
                    <button
                        onClick={startEditing}
                        disabled={lockedUntil !== null}
                        title={lockedUntil ? `You can change your username again on ${formatLocalDate(lockedUntil.toISOString())}` : "Change username"}
                        className="shrink-0 p-1.5 rounded text-muted hover:text-text-primary hover:bg-hover disabled:opacity-40 disabled:hover:bg-transparent disabled:hover:text-muted disabled:cursor-not-allowed transition-colors duration-150"
                    >
                        <Pencil size={12} />
                    </button>
                </div>
                {lockedUntil && (
                    <p className="text-xs text-muted -mt-1 mb-1">
                        Can be changed again on {formatLocalDate(lockedUntil.toISOString())}
                    </p>
                )}
            </div>
        );
    }

    return (
        <div className="flex flex-col gap-1.5 pb-1">
            <div className="flex items-center gap-1 h-8 min-w-0">
                <span className="shrink-0 text-sm text-text-secondary">@</span>
                <input
                    autoFocus
                    type="text"
                    value={value}
                    maxLength={30}
                    onChange={(e) => setValue(e.target.value.toLowerCase())}
                    onKeyDown={(e) => {
                        if (e.key === "Enter" && valid && !saving) save();
                        if (e.key === "Escape") cancel();
                    }}
                    placeholder="username"
                    className="h-8 min-w-0 flex-1 max-w-56 bg-fields border border-hairline rounded-md px-2 text-sm text-text-strong focus:outline-none focus:border-text-secondary"
                />
                <button
                    onClick={save}
                    disabled={!valid || saving}
                    title="Save"
                    className="shrink-0 p-1.5 rounded text-text-secondary hover:bg-hover disabled:opacity-40 disabled:hover:bg-transparent transition-colors duration-150"
                >
                    <Check size={14} />
                </button>
                <button
                    onClick={cancel}
                    title="Cancel"
                    className="shrink-0 p-1.5 rounded text-text-secondary hover:bg-hover transition-colors duration-150"
                >
                    <X size={14} />
                </button>
            </div>
            {error ? (
                <p className="text-xs text-error text-balance">{error}</p>
            ) : (
                <p className="text-xs text-muted text-balance max-w-md">
                    3–30 lowercase letters, numbers or underscores. After this you can change it once every {USERNAME_COOLDOWN_DAYS} days.
                </p>
            )}
        </div>
    );
};

export default UsernameEditor;
