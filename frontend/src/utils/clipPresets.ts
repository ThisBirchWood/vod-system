// One-tap "clip the last…" lengths, shared by the home page and stream control.
const CLIP_PRESETS: { seconds: number, label: string }[] = [
    { seconds: 30, label: "30s" },
    { seconds: 60, label: "1m" },
    { seconds: 120, label: "2m" },
];

const clipPresetClass = "h-10 rounded-lg border border-terracotta/40 text-sm font-medium text-terracotta hover:bg-terracotta hover:text-on-accent disabled:opacity-50 disabled:hover:bg-transparent disabled:hover:text-terracotta transition-colors duration-150 tabular-nums";

export { CLIP_PRESETS, clipPresetClass };
