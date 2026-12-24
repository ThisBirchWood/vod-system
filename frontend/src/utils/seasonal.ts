/** True between the 23rd and the 28th of December, when festive touches activate. */
export const isChristmasSeason = (now: Date = new Date()): boolean =>
    now.getMonth() === 11 && now.getDate() >= 23 && now.getDate() <= 28;
