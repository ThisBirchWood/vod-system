function formatTime(seconds: number): string {
    const h = Math.floor(seconds / 3600);
    const m = Math.floor((seconds % 3600) / 60);
    const s = Math.floor(seconds % 60);
    const pad = (n: number) => n.toString().padStart(2, '0');
    if (h > 0) return `${h}:${pad(m)}:${pad(s)}`;
    return `${m}:${pad(s)}`;
}

// Coarser than formatTime, for totals and stream lengths: "2h 14m" reads
// better there than "2:14:07".
function formatDuration(seconds: number): string {
    const h = Math.floor(seconds / 3600);
    const m = Math.floor((seconds % 3600) / 60);
    if (h > 0) return `${h}h ${m}m`;
    if (m > 0) return `${m}m`;
    return `${Math.floor(seconds)}s`;
}

// Parses a UTC date string, appending Z if no timezone offset is present so
// the browser always interprets the value as UTC rather than local time.
function stringToDate(dateString: string): Date {
    const normalized = dateString.replace(/(\.\d{3})\d+/, "$1");
    const withTz = /[Zz]$|[+-]\d{2}:\d{2}$|[+-]\d{4}$/.test(normalized) ? normalized : `${normalized}Z`;
    const date = new Date(withTz);
    if (isNaN(date.getTime())) throw new Error("Invalid date string");
    return date;
}

function formatLocalDate(dateString: string, options?: Intl.DateTimeFormatOptions): string {
    return stringToDate(dateString).toLocaleDateString(undefined, options ?? { year: "numeric", month: "long", day: "numeric" });
}

// Clock time only, no date — markers within a stream are all from the same day,
// so the date would just be noise beside them.
function formatLocalTime(dateString: string): string {
    return stringToDate(dateString).toLocaleTimeString(undefined, { hour: "2-digit", minute: "2-digit", second: "2-digit" });
}

function dateToTimeAgo(date: Date): string {
    const secondsAgo = Math.floor((Date.now() - date.getTime()) / 1000);
    const units: [number, string][] = [
        [31536000, 'year'],
        [2592000, 'month'],
        [86400, 'day'],
        [3600, 'hour'],
        [60, 'minute'],
    ];
    for (const [threshold, unit] of units) {
        if (secondsAgo >= threshold) {
            const count = Math.floor(secondsAgo / threshold);
            return `${count} ${unit}${count !== 1 ? 's' : ''} ago`;
        }
    }
    const s = Math.max(0, secondsAgo);
    return `${s} second${s !== 1 ? 's' : ''} ago`;
}

function startOfDay(date: Date): Date {
    return new Date(date.getFullYear(), date.getMonth(), date.getDate());
}

// Weeks start on Monday.
function startOfWeek(date: Date): Date {
    const day = startOfDay(date);
    day.setDate(day.getDate() - ((day.getDay() + 6) % 7));
    return day;
}

// Buckets a date relative to now. Anything before last month falls back to its
// month and year, so older items still group sensibly.
function timeRangeLabel(date: Date, now: Date = new Date()): string {
    const today = startOfDay(now);
    const yesterday = new Date(today);
    yesterday.setDate(today.getDate() - 1);
    const thisWeek = startOfWeek(now);
    const lastWeek = new Date(thisWeek);
    lastWeek.setDate(thisWeek.getDate() - 7);
    const thisMonth = new Date(now.getFullYear(), now.getMonth(), 1);
    const lastMonth = new Date(now.getFullYear(), now.getMonth() - 1, 1);

    if (date >= today) return "Today";
    if (date >= yesterday) return "Yesterday";
    if (date >= thisWeek) return "This Week";
    if (date >= lastWeek) return "Last Week";
    if (date >= thisMonth) return "This Month";
    if (date >= lastMonth) return "Last Month";
    return date.toLocaleDateString(undefined, { month: "long", year: "numeric" });
}

// Today's local date as "YYYY-MM-DD - ", for prefilling titles so they sort
// chronologically and the user only has to type the rest.
function datePrefix(date: Date = new Date()): string {
    const pad = (n: number) => n.toString().padStart(2, '0');
    return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} `;
}

// Local clock time as "HH:MM:SS", the value format of <input type="time" step="1">.
function toClockValue(date: Date): string {
    const pad = (n: number) => n.toString().padStart(2, '0');
    return `${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`;
}

// Turns a typed local clock time ("HH:MM" or "HH:MM:SS") into a full Date. A clock
// time alone doesn't say which day it is, and streams can run past midnight, so
// try the anchor's day and the days either side: prefer one inside the window,
// then whichever is closest to the anchor.
function resolveClockTime(value: string, anchor: Date, windowStart: Date | null, windowEnd: Date): Date | null {
    const match = /^(\d{1,2}):(\d{2})(?::(\d{2}))?$/.exec(value);
    if (!match) return null;
    const [h, m, s] = [Number(match[1]), Number(match[2]), Number(match[3] ?? 0)];
    const candidates = [-1, 0, 1].map((offset) =>
        new Date(anchor.getFullYear(), anchor.getMonth(), anchor.getDate() + offset, h, m, s));
    const inWindow = candidates.filter((c) =>
        (!windowStart || c >= windowStart) && c <= windowEnd);
    const pool = inWindow.length > 0 ? inWindow : candidates;
    const distance = (c: Date) => Math.abs(c.getTime() - anchor.getTime());
    return pool.reduce((best, c) => distance(c) < distance(best) ? c : best);
}

type TimeGroup<T> = { label: string, items: T[] };

// Expects items already sorted newest first; groups keep that order.
function groupByTimeRange<T>(items: T[], getDateString: (item: T) => string): TimeGroup<T>[] {
    const now = new Date();
    const groups: TimeGroup<T>[] = [];
    for (const item of items) {
        const label = timeRangeLabel(stringToDate(getDateString(item)), now);
        const last = groups[groups.length - 1];
        if (last?.label === label) last.items.push(item);
        else groups.push({ label, items: [item] });
    }
    return groups;
}

export { formatTime, formatDuration, stringToDate, dateToTimeAgo, formatLocalDate, formatLocalTime, timeRangeLabel, groupByTimeRange, datePrefix, toClockValue, resolveClockTime };
export type { TimeGroup };
