import { normalizeForMatching } from "./marketModeration.js";

/**
 * Turkish swear words for short public texts (cat names and notes). Text goes
 * through the same normalisation as the market checks: Turkish letters folded,
 * leet digits mapped back and repeated letters collapsed, so terms here are
 * written folded and collapsed ("yarrak" → "yarak").
 */
// Words starting with these are insults in any form ("siktirgit", "orospucocugu").
const PREFIXES = [
  "siktir", "sikik", "sikim", "sikis", "sikerim", "sikeyim", "sikiyim", "sikti", "orospu", "yarak",
  "pezevenk", "amcik", "amina", "amini", "aminakoy", "kahpe", "gavat", "kaltak", "ibne", "yavsak",
  "serefsiz", "pust", "godos", "dalyarak", "fuck", "bitch",
];
// Short words that only count on their own, with Turkish endings ("piçler", "götü").
const EXACT = ["amk", "aq", "mk", "pic", "got", "oc"];
const ENDINGS = "(?:lar|ler|i|u|in|un|ci|cu)*";
const EXACT_PATTERN = new RegExp(`^(?:${EXACT.join("|")})${ENDINGS}$`);

export function containsProfanity(text: string): boolean {
  const words = normalizeForMatching(text).split(/[^a-z]+/).filter(Boolean);
  const joined = words.join("");
  return words.some((word) => EXACT_PATTERN.test(word) || PREFIXES.some((term) => word.startsWith(term)))
    // "s i k t i r" or "o.r.o.s.p.u": letters split by spaces or dots.
    || (words.length > 2 && words.every((word) => word.length <= 2) && PREFIXES.some((term) => joined.includes(term)));
}
