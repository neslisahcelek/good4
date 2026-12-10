import type { Firestore } from "firebase-admin/firestore";
import { Timestamp } from "firebase-admin/firestore";

/**
 * Public share page for a community event (good4tr.com/e/{eventId}).
 *
 * The page only shows the event and sends people to the app: registration and
 * QR tickets stay in the app. It reveals only what a published event already
 * shows students (poster, title, community, time, place, description), never
 * registrations, capacity or internal fields.
 */

export const PUBLIC_SITE_ORIGIN = "https://good4tr.com";
const APP_STORE_URL = "https://apps.apple.com/tr/app/good4/id6762288474?l=tr";
const GOOGLE_PLAY_URL = "https://play.google.com/store/apps/details?id=com.good4&pcampaignid=event_share";
const FALLBACK_IMAGE = `${PUBLIC_SITE_ORIGIN}/good4-logo.png`;
const EVENT_ID_PATTERN = /^[A-Za-z0-9_-]{1,64}$/;

export interface PublicEvent {
  id: string;
  title: string;
  description: string;
  location: string;
  imageUrl: string;
  startsAt: Date;
  endsAt: Date | null;
  communityName: string;
  communityLogoUrl: string;
}

/** `/e/{eventId}` (optionally with a trailing slash) → eventId, otherwise null. */
export function eventIdFromPath(path: string): string | null {
  const match = /^\/e\/([^/]+)\/?$/.exec(path);
  if (!match) return null;
  let id: string;
  try {
    id = decodeURIComponent(match[1] ?? "");
  } catch {
    return null;
  }
  return EVENT_ID_PATTERN.test(id) ? id : null;
}

function httpsUrlOrEmpty(value: unknown, allowedOrigins: string[]): string {
  if (typeof value !== "string" || !value) return "";
  try {
    const url = new URL(value);
    if (url.protocol !== "https:" || url.username || url.password) return "";
    if (!allowedOrigins.some((origin) => url.origin === origin || url.hostname.endsWith(origin))) return "";
    return url.toString();
  } catch {
    return "";
  }
}

const IMAGE_ORIGINS = ["https://firebasestorage.googleapis.com", ".googleusercontent.com"];

/** Loads a published event of an active community, or null when it must not be shown. */
export async function loadPublicEvent(database: Firestore, eventId: string): Promise<PublicEvent | null> {
  if (!EVENT_ID_PATTERN.test(eventId)) return null;
  const event = await database.doc(`events/${eventId}`).get();
  if (!event.exists || event.get("status") !== "published") return null;
  const startsAt = event.get("startsAt");
  if (!(startsAt instanceof Timestamp)) return null;
  const organizationId = event.get("organizationId");
  if (typeof organizationId !== "string" || !organizationId) return null;
  const organization = await database.doc(`organizations/${organizationId}`).get();
  if (!organization.exists || organization.get("type") !== "community" || organization.get("status") !== "active" || organization.get("listed") === false) return null;
  const endsAt = event.get("endsAt");
  return {
    id: eventId,
    title: String(event.get("title") ?? "").trim() || "Etkinlik",
    description: String(event.get("description") ?? "").trim(),
    location: String(event.get("location") ?? "").trim(),
    imageUrl: httpsUrlOrEmpty(event.get("imageUrl"), IMAGE_ORIGINS),
    startsAt: startsAt.toDate(),
    endsAt: endsAt instanceof Timestamp ? endsAt.toDate() : null,
    communityName: String(organization.get("name") ?? "").trim() || "Topluluk",
    communityLogoUrl: httpsUrlOrEmpty(organization.get("logoUrl"), IMAGE_ORIGINS),
  };
}

export function escapeHtml(value: string): string {
  return value
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

/** Percent-encodes characters that could end a CSS url('…') token. */
function cssUrl(value: string): string {
  return value.replace(/['"()\\\s]/g, (char) => `%${char.charCodeAt(0).toString(16).padStart(2, "0").toUpperCase()}`);
}

function truncate(value: string, max: number): string {
  const singleLine = value.replace(/\s+/g, " ").trim();
  return singleLine.length > max ? `${singleLine.slice(0, max - 1).trimEnd()}…` : singleLine;
}

const dayFormat = new Intl.DateTimeFormat("tr-TR", { timeZone: "Europe/Istanbul", day: "numeric", month: "long", weekday: "long" });
const shortDayFormat = new Intl.DateTimeFormat("tr-TR", { timeZone: "Europe/Istanbul", day: "numeric", month: "long" });
const timeFormat = new Intl.DateTimeFormat("tr-TR", { timeZone: "Europe/Istanbul", hour: "2-digit", minute: "2-digit" });
const monthShortFormat = new Intl.DateTimeFormat("tr-TR", { timeZone: "Europe/Istanbul", month: "short" });
const dayNumberFormat = new Intl.DateTimeFormat("tr-TR", { timeZone: "Europe/Istanbul", day: "numeric" });

export function formatEventWhen(startsAt: Date, endsAt: Date | null): { day: string; time: string } {
  // A night event ending after midnight (under 12 hours) still reads as one evening: "20:00 – 00:30".
  const sameDay = endsAt && (shortDayFormat.format(startsAt) === shortDayFormat.format(endsAt)
    || endsAt.getTime() - startsAt.getTime() < 12 * 3_600_000);
  const time = endsAt
    ? sameDay
      ? `${timeFormat.format(startsAt)} – ${timeFormat.format(endsAt)}`
      : `${timeFormat.format(startsAt)} – ${shortDayFormat.format(endsAt)} ${timeFormat.format(endsAt)}`
    : timeFormat.format(startsAt);
  return { day: dayFormat.format(startsAt), time };
}

const STYLES = `
*{box-sizing:border-box}html,body{margin:0}
body{min-height:100vh;background:#0e0e10;color:#f5f5f5;font-family:Inter,-apple-system,BlinkMacSystemFont,"Segoe UI",sans-serif;-webkit-font-smoothing:antialiased}
.backdrop{position:fixed;inset:0;z-index:0;background-size:cover;background-position:center;filter:blur(60px) saturate(1.3);opacity:.45;transform:scale(1.2)}
.shade{position:fixed;inset:0;z-index:0;background:linear-gradient(180deg,rgba(14,14,16,.35) 0%,#0e0e10 70%)}
main{position:relative;z-index:1;max-width:520px;margin:0 auto;padding:20px 20px 140px}
.top{display:flex;align-items:center;justify-content:space-between;margin-bottom:20px}
.brand{display:flex;align-items:center;gap:8px;color:#fff;text-decoration:none;font-family:"Bricolage Grotesque",Inter,sans-serif;font-weight:700;font-size:18px}
.brand img{width:28px;height:28px;border-radius:7px}
.poster{display:block;width:100%;height:auto;max-height:72vh;object-fit:contain;border-radius:22px;box-shadow:0 20px 60px rgba(0,0,0,.45)}
.pill{display:inline-flex;align-items:center;gap:8px;margin-top:22px;padding:7px 14px;border-radius:999px;background:rgba(255,255,255,.1);font-size:14px;font-weight:600;color:#d9d9d9}
.pill--ended{background:rgba(255,255,255,.08);color:#bdbdbd}
.pill i{width:7px;height:7px;border-radius:50%;background:#2fd17d}
.pill--ended i{background:#8a8a8a}
h1{margin:14px 0 14px;font-family:"Bricolage Grotesque",Inter,sans-serif;font-size:34px;line-height:1.08;font-weight:700;letter-spacing:-.01em;overflow-wrap:anywhere}
.community{display:flex;align-items:center;gap:10px;font-size:17px;font-weight:600;color:#ececec}
.avatar{width:30px;height:30px;border-radius:50%;object-fit:cover;background:#008556;color:#fff;display:inline-flex;align-items:center;justify-content:center;font-size:14px;font-weight:700;flex:none}
.rows{margin-top:24px;display:grid;gap:16px}
.row{display:flex;gap:14px;align-items:center}
.badge{width:48px;height:52px;border-radius:12px;background:rgba(255,255,255,.08);border:1px solid rgba(255,255,255,.08);display:flex;flex-direction:column;align-items:center;justify-content:center;flex:none;overflow:hidden}
.badge small{font-size:10px;font-weight:700;letter-spacing:.06em;text-transform:uppercase;color:#a8a8a8}
.badge b{font-size:19px;line-height:1.1}
.badge svg{width:22px;height:22px;stroke:#d0d0d0}
.row strong{display:block;font-size:16px;font-weight:600;overflow-wrap:anywhere}
.row span{display:block;margin-top:2px;font-size:14px;color:#a8a8a8}
.about{margin-top:28px;padding-top:22px;border-top:1px solid rgba(255,255,255,.08)}
.about h2{margin:0 0 10px;font-size:13px;font-weight:700;letter-spacing:.08em;text-transform:uppercase;color:#9a9a9a}
.about p{margin:0;font-size:16px;line-height:1.55;color:#dcdcdc;overflow-wrap:anywhere}
.cta{position:fixed;left:0;right:0;bottom:0;z-index:2;padding:14px 20px calc(14px + env(safe-area-inset-bottom));background:linear-gradient(180deg,rgba(14,14,16,0),#0e0e10 35%)}
.cta-inner{max-width:520px;margin:0 auto;padding:12px;border-radius:24px;background:rgba(32,32,36,.92);border:1px solid rgba(255,255,255,.08);backdrop-filter:blur(16px);-webkit-backdrop-filter:blur(16px)}
.cta p{margin:2px 6px 10px;font-size:14px;color:#bdbdbd;text-align:center}
.stores{display:grid;grid-template-columns:1fr 1fr;gap:8px}
.store{display:flex;align-items:center;justify-content:center;gap:8px;min-height:50px;border-radius:999px;background:#f5f5f5;color:#111;text-decoration:none;font-weight:700;font-size:15px}
.store--dark{background:rgba(255,255,255,.1);color:#fff}
.store svg{width:18px;height:18px;fill:currentColor}
.hint{margin-top:22px;padding:14px 16px;border-radius:16px;background:rgba(255,255,255,.05);font-size:14px;line-height:1.5;color:#b8b8b8}
.hint b{color:#e8e8e8;font-weight:600}
.missing{text-align:center;padding-top:12vh}
.missing h1{font-size:28px}
.missing p{color:#b0b0b0;font-size:16px;line-height:1.5}
@media (min-width:700px){main{padding-top:40px}h1{font-size:40px}}
`;

const APPLE_ICON = `<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M16.37 12.6c-.02-2.24 1.83-3.32 1.91-3.37-1.04-1.52-2.66-1.73-3.24-1.75-1.38-.14-2.69.81-3.39.81-.7 0-1.78-.79-2.92-.77-1.5.02-2.89.87-3.66 2.22-1.56 2.71-.4 6.72 1.12 8.92.74 1.08 1.63 2.29 2.79 2.24 1.12-.04 1.54-.72 2.89-.72 1.35 0 1.73.72 2.91.7 1.2-.02 1.96-1.1 2.7-2.18.85-1.25 1.2-2.46 1.22-2.52-.03-.01-2.33-.9-2.35-3.55zM14.15 6c.62-.75 1.03-1.79.92-2.83-.89.04-1.97.59-2.6 1.34-.57.66-1.07 1.71-.94 2.73.99.08 2-.5 2.62-1.24z"/></svg>`;
const PLAY_ICON = `<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4.3 2.6c-.2.2-.3.6-.3 1v16.8c0 .4.1.8.3 1l9.4-9.4-9.4-9.4zm10.8 8 2.6-2.6-11-6.3c-.3-.2-.7-.2-1 0l9.4 8.9zm0 2.8-9.4 8.9c.3.2.7.2 1 0l11-6.3-2.6-2.6zm5.2-3.6-2.9-1.7-2.9 2.9 2.9 2.9 2.9-1.7c.8-.5.8-1.9 0-2.4z"/></svg>`;
const PIN_ICON = `<svg viewBox="0 0 24 24" fill="none" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M12 21s-7-6.2-7-11.5A7 7 0 0 1 19 9.5C19 14.8 12 21 12 21z"/><circle cx="12" cy="9.5" r="2.5"/></svg>`;

function storeButtons(): string {
  return `<div class="stores">
<a class="store" href="${escapeHtml(APP_STORE_URL)}" rel="noopener">${APPLE_ICON}App Store</a>
<a class="store store--dark" href="${escapeHtml(GOOGLE_PLAY_URL)}" rel="noopener">${PLAY_ICON}Google Play</a>
</div>`;
}

function page(options: { title: string; description: string; image: string; url: string; body: string; backdrop?: string; indexable: boolean }): string {
  const { title, description, image, url, body, backdrop, indexable } = options;
  return `<!doctype html>
<html lang="tr">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
<meta name="theme-color" content="#0e0e10">
<title>${escapeHtml(title)}</title>
<meta name="description" content="${escapeHtml(description)}">
${indexable ? "" : `<meta name="robots" content="noindex">\n`}<link rel="canonical" href="${escapeHtml(url)}">
<meta property="og:type" content="website">
<meta property="og:site_name" content="Good4">
<meta property="og:locale" content="tr_TR">
<meta property="og:title" content="${escapeHtml(title)}">
<meta property="og:description" content="${escapeHtml(description)}">
<meta property="og:url" content="${escapeHtml(url)}">
<meta property="og:image" content="${escapeHtml(image)}">
<meta name="twitter:card" content="summary_large_image">
<meta name="twitter:title" content="${escapeHtml(title)}">
<meta name="twitter:description" content="${escapeHtml(description)}">
<meta name="twitter:image" content="${escapeHtml(image)}">
<meta name="apple-itunes-app" content="app-id=6762288474">
<link rel="icon" type="image/png" href="/good4-logo.png">
<link rel="preconnect" href="https://fonts.googleapis.com">
<link rel="preconnect" href="https://fonts.gstatic.com" crossorigin>
<link href="https://fonts.googleapis.com/css2?family=Bricolage+Grotesque:opsz,wght@12..96,700&family=Inter:wght@400;600;700&display=swap" rel="stylesheet">
<style>${STYLES}</style>
</head>
<body>
${backdrop ? `<div class="backdrop" style="background-image:url('${escapeHtml(cssUrl(backdrop))}')"></div>` : ""}<div class="shade"></div>
${body}
</body>
</html>`;
}

const TOP = `<header class="top"><a class="brand" href="/"><img src="/good4-logo.png" alt="">Good4</a></header>`;

export function renderEventPage(event: PublicEvent, now: Date = new Date()): string {
  const url = `${PUBLIC_SITE_ORIGIN}/e/${encodeURIComponent(event.id)}`;
  const ended = (event.endsAt ?? event.startsAt).getTime() < now.getTime();
  const when = formatEventWhen(event.startsAt, event.endsAt);
  const summary = `${event.communityName} · ${when.day}, ${when.time}${event.location ? ` · ${event.location}` : ""}`;
  const description = truncate(event.description ? `${summary}. ${event.description}` : summary, 200);
  const initial = escapeHtml(Array.from(event.communityName)[0]?.toLocaleUpperCase("tr-TR") ?? "G");
  const avatar = event.communityLogoUrl
    ? `<img class="avatar" src="${escapeHtml(event.communityLogoUrl)}" alt="">`
    : `<span class="avatar" aria-hidden="true">${initial}</span>`;
  const poster = event.imageUrl
    ? `<img class="poster" src="${escapeHtml(event.imageUrl)}" alt="${escapeHtml(event.title)} afişi">`
    : "";
  const about = event.description
    ? `<section class="about"><h2>Etkinlik hakkında</h2><p>${escapeHtml(event.description).replace(/\r?\n/g, "<br>")}</p></section>`
    : "";
  const status = ended
    ? `<span class="pill pill--ended"><i></i>Bu etkinlik tamamlandı</span>`
    : `<span class="pill"><i></i>Kayıt Good4 uygulamasında</span>`;
  const cta = ended
    ? `<p>Topluluğun yeni etkinlikleri için Good4’u indir.</p>`
    : `<p>Kayıt olmak ve QR biletini almak için Good4’u indir.</p>`;
  const body = `<main>
${TOP}
${poster}
${status}
<h1>${escapeHtml(event.title)}</h1>
<div class="community">${avatar}<span>${escapeHtml(event.communityName)}</span></div>
<div class="rows">
<div class="row"><div class="badge"><small>${escapeHtml(monthShortFormat.format(event.startsAt))}</small><b>${escapeHtml(dayNumberFormat.format(event.startsAt))}</b></div><div><strong>${escapeHtml(when.day)}</strong><span>${escapeHtml(when.time)}</span></div></div>
${event.location ? `<div class="row"><div class="badge">${PIN_ICON}</div><div><strong>${escapeHtml(event.location)}</strong></div></div>` : ""}
</div>
${about}
${ended ? "" : `<div class="hint">Uygulamada <b>Topluluklar → ${escapeHtml(event.communityName)}</b> sayfasından bu etkinliğe kayıt olabilirsin.</div>`}
</main>
<div class="cta"><div class="cta-inner">${cta}${storeButtons()}</div></div>`;
  return page({
    title: `${event.title} · ${event.communityName}`,
    description,
    image: event.imageUrl || FALLBACK_IMAGE,
    url,
    body,
    backdrop: event.imageUrl || undefined,
    indexable: !ended,
  });
}

export function renderMissingEventPage(): string {
  const body = `<main>
${TOP}
<section class="missing">
<h1>Etkinlik bulunamadı</h1>
<p>Bu etkinlik kaldırılmış ya da artık yayında değil. Kampüsteki diğer topluluk etkinlikleri Good4’ta.</p>
</section>
</main>
<div class="cta"><div class="cta-inner"><p>Etkinlikleri görmek için Good4’u indir.</p>${storeButtons()}</div></div>`;
  return page({
    title: "Etkinlik bulunamadı · Good4",
    description: "Kampüsteki topluluk etkinlikleri Good4’ta.",
    image: FALLBACK_IMAGE,
    url: `${PUBLIC_SITE_ORIGIN}/indir`,
    body,
    indexable: false,
  });
}

/** Builds the HTTP response for a request path. Kept free of Express so it can be tested directly. */
export async function eventSharePageResponse(
  database: Firestore,
  path: string,
  now: Date = new Date(),
): Promise<{ status: number; html: string; cacheControl: string }> {
  const eventId = eventIdFromPath(path);
  const event = eventId ? await loadPublicEvent(database, eventId) : null;
  if (!event) {
    return { status: 404, html: renderMissingEventPage(), cacheControl: "public, max-age=60, s-maxage=120" };
  }
  return { status: 200, html: renderEventPage(event, now), cacheControl: "public, max-age=300, s-maxage=600" };
}
