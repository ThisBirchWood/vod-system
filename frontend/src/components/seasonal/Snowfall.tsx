import type { CSSProperties } from "react";

type Flake = {
    id: number;
    left: number;
    size: number;
    opacity: number;
    fallDuration: number;
    fallDelay: number;
    swayDuration: number;
    swayDelay: number;
    drift: number;
    blur: number;
};

/**
 * Deterministic flake field so renders stay pure and snow is already gently
 * drifting across the viewport on mount rather than dropping in a single wave.
 */
const FLAKES: Flake[] = Array.from({ length: 30 }, (_, i) => {
    const t = ((i * 37) % 100) / 100;
    const u = ((i * 61 + 17) % 100) / 100;
    const size = 2 + (i % 4) * 0.9;
    return {
        id: i,
        left: 2 + ((i + 0.5) / 30) * 96 + (t - 0.5) * 2.5,
        size,
        opacity: 0.22 + u * 0.3,
        fallDuration: 13 + t * 12,
        fallDelay: -(u * 24),
        swayDuration: 4.5 + u * 3.5,
        swayDelay: -(t * 6),
        drift: 8 + (i % 5) * 3.5,
        blur: size > 4 ? 0.6 : 0,
    };
});

/**
 * Subtle ambient snowfall overlay for the Christmas season. Uses pure CSS
 * transforms and hides automatically when `prefers-reduced-motion` is enabled.
 */
const Snowfall = () => (
    <div
        aria-hidden="true"
        className="pointer-events-none fixed inset-0 z-40 overflow-hidden motion-reduce:hidden"
    >
        {FLAKES.map((flake) => (
            <span
                key={flake.id}
                className="absolute top-0 will-change-transform"
                style={{
                    left: `${flake.left}%`,
                    animation: `snow-fall ${flake.fallDuration}s linear ${flake.fallDelay}s infinite`,
                }}
            >
                <span
                    className="block rounded-full"
                    style={
                        {
                            width: `${flake.size}px`,
                            height: `${flake.size}px`,
                            opacity: flake.opacity,
                            backgroundColor: "var(--color-snow, #F5F4EF)",
                            filter: flake.blur ? `blur(${flake.blur}px)` : undefined,
                            "--snow-drift": `${flake.drift}px`,
                            animation: `snow-sway ${flake.swayDuration}s ease-in-out ${flake.swayDelay}s infinite`,
                        } as CSSProperties
                    }
                />
            </span>
        ))}
    </div>
);

export default Snowfall;
