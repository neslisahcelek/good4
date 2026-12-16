/** The running club's stickers; ids and names match RunSticker in the app. Shared with the web panel. */
export const RUN_STICKERS = [
  { id: "coffee-night", label: "Run and Coffee, gece" },
  { id: "coffee-day", label: "Run and Coffee, gündüz" },
  { id: "volleyball", label: "Run and Volleyball" },
  { id: "meetup", label: "Tanışma buluşması" },
  { id: "year-end", label: "Yılın son koşusu" },
  { id: "night", label: "Gece koşusu" },
  { id: "coast", label: "Sahil koşusu" },
  { id: "morning", label: "Sabah koşusu" },
  { id: "rain", label: "Yağmur koşusu" },
  { id: "race", label: "Yarış günü" },
  { id: "campus", label: "Kampüs koşusu" },
] as const;

export type RunStickerId = (typeof RUN_STICKERS)[number]["id"];

export function isRunStickerId(value: unknown): value is RunStickerId {
  return RUN_STICKERS.some((sticker) => sticker.id === value);
}
