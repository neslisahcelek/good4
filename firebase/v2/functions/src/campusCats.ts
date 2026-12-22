import { randomUUID } from "node:crypto";
import {
  type DocumentSnapshot,
  FieldValue,
  type Firestore,
  Timestamp,
  type Transaction,
} from "firebase-admin/firestore";
import { HttpsError } from "firebase-functions/v2/https";
import { publicName } from "./market.js";
import { checkMarketText, containsPhoneNumber } from "./marketModeration.js";
import { deleteOrQueuePhotoPrefix, queuePhotoPrefixDeletion, tryMarketPhotoDeletion } from "./marketPhotoCleanup.js";
import { containsProfanity } from "./profanity.js";
import type { PushPayload } from "./push.js";
import { requireActiveActor } from "./shared.js";

/**
 * Kampüs Kedileri: the shared record of the campus cats players meet with the
 * camera. Everyone signed in can look at the atlas and the cat pages; any
 * student account meets, names and adds photos, notes and votes, without a
 * school e-mail check (decided 09.12.2026). The collections stay closed to
 * clients: every read and
 * write goes through these services.
 *
 * campusCats/{catId}            the cat: name, coat, place, counters
 * campusCatMeets/{catId}_{uid}  one player's sightings of one cat
 * campusCatVotes/{catId}_{uid}  one player's character picks for one cat
 * campusCatPhotos/{photoId}     a catch photo, with its Storage path
 * campusCatNotes/{noteId}       a short note on a cat
 * campusCatReports/{type}_{id}_{uid}
 * campusCatUserState/{uid}      daily counters and the "Ayın Kedi Dostu" awards
 * campusCatMonthly/{month}_{uid} one player's monthly points: different cats met that month
 * campusCatMonthAwards/{month}   marks a month whose top three were awarded
 */

export const CAMPUS_CAT_LIMITS = {
  meetsPerDay: 40,
  discoveriesPerDay: 3,
  photosPerDay: 20,
  notesPerDay: 10,
  reportsPerDay: 20,
  photosPerPlayerPerCat: 10,
  nameMin: 2,
  nameMax: 20,
  noteMax: 140,
  maxPhotoBytes: 4 * 1024 * 1024,
  /** Open reports that hide a photo or note until a moderator looks at it. */
  reportsToHide: 3,
  /** Different players who must meet a new cat before it counts as confirmed. */
  playersToConfirm: 3,
  atlasLimit: 300,
  pagePhotos: 30,
  pageNotes: 50,
  leaderboardSize: 10,
  /** Places that win the month's "Ayın Kedi Dostu" badge. */
  monthAwardPlaces: 3,
} as const;

/** Different cats met for the bronze, silver and gold "Kedi Dostu" badge. */
export const CAT_FRIEND_TIERS = [3, 10, 25] as const;

export const CAT_COATS = ["TABBY", "GINGER", "BLACK", "WHITE", "GRAY", "TUXEDO", "CALICO"] as const;
export const CAT_TRAITS = ["SWEET", "NAUGHTY", "FRIENDLY", "SHY"] as const;
export const CAT_REPORT_REASONS = ["inappropriate", "notACat", "wrongCat", "harassment", "other"] as const;
const CAT_MEMBER_ROLES = ["student", "good4Admin"] as const;
const DELETED_ACCOUNT_MARKER = "deleted-account";

export interface CampusCatPhotoStore {
  save(objectName: string, bytes: Buffer): Promise<string>;
  deletePrefix(prefix: string): Promise<void>;
}

export interface CampusCatDeps {
  photos: CampusCatPhotoStore;
  notify(uid: string, payload: PushPayload): Promise<unknown>;
  now?: () => number;
}

function nowOf(deps: Pick<CampusCatDeps, "now">): number {
  return deps.now?.() ?? Date.now();
}

/** Istanbul calendar day (UTC+3, no DST) for the daily counters. */
function dayKey(now: number): string {
  return new Date(now + 3 * 60 * 60 * 1000).toISOString().slice(0, 10);
}

/** Istanbul calendar month, e.g. 2026-12, for the monthly leaderboard. */
export function monthKey(now: number): string {
  return dayKey(now).slice(0, 7);
}

function previousMonthKey(now: number): string {
  const year = Number(monthKey(now).slice(0, 4));
  const month = Number(monthKey(now).slice(5, 7));
  return month === 1 ? `${year - 1}-12` : `${year}-${String(month - 1).padStart(2, "0")}`;
}

/**
 * The first sighting of a cat in a month is worth one point that month; the
 * meet remembers which month it last counted for, so undo can take it back.
 */
function countForMonth(transaction: Transaction, database: Firestore, uid: string, author: string,
  meet: DocumentSnapshot | null, now: number): Record<string, unknown> {
  const month = monthKey(now);
  if (meet?.exists && meet.get("month") === month) return {};
  transaction.set(database.doc(`campusCatMonthly/${month}_${uid}`), {
    uid, month, name: author, points: FieldValue.increment(1), updatedAt: Timestamp.fromMillis(now),
  }, { merge: true });
  return { month, prevMonth: meet?.exists ? (meet.get("month") ?? null) : null, monthAt: Timestamp.fromMillis(now) };
}

function iso(value: unknown): string | null {
  return value instanceof Timestamp ? value.toDate().toISOString() : null;
}

function requireId(value: unknown, code: string): string {
  if (typeof value !== "string" || !/^[A-Za-z0-9_-]{1,64}$/.test(value)) {
    throw new HttpsError("invalid-argument", code);
  }
  return value;
}

function requireOneOf<T extends string>(value: unknown, allowed: readonly T[], code: string): T {
  if (typeof value !== "string" || !allowed.includes(value as T)) throw new HttpsError("invalid-argument", code);
  return value as T;
}

/** Optional place: rounded to about 10 m so a cat's spot never pins a player's exact position. */
function parsePlace(latitude: unknown, longitude: unknown): { latitude: number; longitude: number } | null {
  if (latitude === undefined && longitude === undefined) return null;
  if (latitude === null && longitude === null) return null;
  if (typeof latitude !== "number" || typeof longitude !== "number"
    || !Number.isFinite(latitude) || !Number.isFinite(longitude)
    || Math.abs(latitude) > 90 || Math.abs(longitude) > 180) {
    throw new HttpsError("invalid-argument", "CAT_PLACE_INVALID");
  }
  return { latitude: Math.round(latitude * 1e4) / 1e4, longitude: Math.round(longitude * 1e4) / 1e4 };
}

function parseZone(value: unknown): string {
  if (value === undefined || value === null || value === "") return "";
  if (typeof value !== "string" || value.trim().length > 60) throw new HttpsError("invalid-argument", "CAT_ZONE_INVALID");
  return value.trim();
}

const JPEG = Buffer.from([0xff, 0xd8, 0xff]);
const PNG = Buffer.from([0x89, 0x50, 0x4e, 0x47]);

function decodePhoto(value: unknown): Buffer | null {
  if (value === undefined || value === null || value === "") return null;
  const maxEncoded = Math.ceil(CAMPUS_CAT_LIMITS.maxPhotoBytes / 3) * 4;
  if (typeof value !== "string" || value.length > maxEncoded || value.length % 4 !== 0
    || !/^[A-Za-z0-9+/]+={0,2}$/.test(value)) {
    throw new HttpsError("invalid-argument", "CAT_PHOTO_INVALID");
  }
  const bytes = Buffer.from(value, "base64");
  const isWebp = bytes.subarray(0, 4).toString("ascii") === "RIFF" && bytes.subarray(8, 12).toString("ascii") === "WEBP";
  if (!bytes.subarray(0, 3).equals(JPEG) && !bytes.subarray(0, 4).equals(PNG) && !isWebp) {
    throw new HttpsError("invalid-argument", "CAT_PHOTO_CONTENT_INVALID");
  }
  return bytes;
}

/**
 * Re-encodes on the server: applies rotation, strips EXIF (and GPS), 768 px photo + 256 px thumbnail.
 * iOS sends the cat lifted out of its background as a transparent PNG; JPEG has no transparency, so
 * it is laid on white first; without that the empty area turns black.
 */
async function processPhoto(bytes: Buffer): Promise<{ full: Buffer; thumb: Buffer }> {
  const { default: sharp } = await import("sharp");
  try {
    const base = sharp(bytes, { failOn: "error", limitInputPixels: 40_000_000 }).rotate().flatten({ background: "#ffffff" });
    const [full, thumb] = await Promise.all([
      base.clone().resize(768, 768, { fit: "inside", withoutEnlargement: true }).jpeg({ quality: 80, mozjpeg: true }).toBuffer(),
      base.clone().resize(256, 256, { fit: "cover" }).jpeg({ quality: 74, mozjpeg: true }).toBuffer(),
    ]);
    return { full, thumb };
  } catch {
    throw new HttpsError("invalid-argument", "CAT_PHOTO_CONTENT_INVALID");
  }
}

/** Names and notes are public to every user: no swearing, no phone numbers. */
function requireCleanText(text: string, code: string) {
  if (containsProfanity(text) || checkMarketText(text).blockedTerm || containsPhoneNumber(text)) {
    throw new HttpsError("invalid-argument", code);
  }
}

interface Member {
  user: DocumentSnapshot;
  state: DocumentSnapshot;
}

/** Active campus member with today's counters; [counter] must still be under [limit]. */
async function requireMember(
  database: Firestore,
  transaction: Transaction,
  uid: string,
  counter?: { field: string; limit: number },
  now = Date.now(),
): Promise<Member> {
  await requireActiveActor(database, transaction, uid, CAT_MEMBER_ROLES);
  const [user, state] = await Promise.all([
    transaction.get(database.doc(`users/${uid}`)),
    transaction.get(database.doc(`campusCatUserState/${uid}`)),
  ]);
  if (counter && todayCount(state, counter.field, now) >= counter.limit) {
    throw new HttpsError("resource-exhausted", "CAT_DAILY_LIMIT");
  }
  return { user, state };
}

function todayCount(state: DocumentSnapshot, field: string, now: number): number {
  return state.get("dayKey") === dayKey(now) ? Number(state.get(field) ?? 0) : 0;
}

function bumpToday(transaction: Transaction, database: Firestore, uid: string, state: DocumentSnapshot,
  fields: string[], now: number) {
  const today = dayKey(now);
  const sameDay = state.get("dayKey") === today;
  const update: Record<string, unknown> = { dayKey: today };
  for (const field of ["meetsToday", "discoveriesToday", "photosToday", "notesToday", "reportsToday"]) {
    if (fields.includes(field)) update[field] = sameDay ? FieldValue.increment(1) : 1;
    else if (!sameDay) update[field] = 0;
  }
  transaction.set(database.doc(`campusCatUserState/${uid}`), update, { merge: true });
}

async function savePhoto(database: Firestore, deps: CampusCatDeps, catId: string, uid: string, bytes: Buffer) {
  const processed = await processPhoto(bytes);
  const photoId = randomUUID().replace(/-/g, "").slice(0, 20);
  const folder = `campus-cats/${catId}/${uid}/${photoId}/`;
  const [fullResult, thumbResult] = await Promise.allSettled([
    deps.photos.save(`${folder}full.jpg`, processed.full),
    deps.photos.save(`${folder}thumb.jpg`, processed.thumb),
  ]);
  if (fullResult.status === "fulfilled" && thumbResult.status === "fulfilled") {
    return { photoId, folder, url: fullResult.value, thumbUrl: thumbResult.value };
  }
  await deleteOrQueuePhotoPrefix(database, `cat_${photoId}`, folder, deps.photos.deletePrefix, uid, nowOf(deps));
  throw fullResult.status === "rejected" ? fullResult.reason : (thumbResult as PromiseRejectedResult).reason;
}

type SavedPhoto = Awaited<ReturnType<typeof savePhoto>>;

function writePhoto(transaction: Transaction, database: Firestore, catId: string, uid: string, author: string,
  photo: SavedPhoto, now: number) {
  transaction.create(database.doc(`campusCatPhotos/${photo.photoId}`), {
    catId, uid, authorName: author, url: photo.url, thumbUrl: photo.thumbUrl, folder: photo.folder,
    status: "visible", reportCount: 0, createdAt: Timestamp.fromMillis(now),
  });
}

/** A hidden photo must not stay on the map as its cat's cover. Reads first: call before the transaction writes. */
async function coverClearer(transaction: Transaction, database: Firestore, photo: DocumentSnapshot) {
  const catRef = database.doc(`campusCats/${String(photo.get("catId") ?? "")}`);
  const cat = await transaction.get(catRef);
  return () => {
    if (cat.exists && cat.get("coverUrl") === photo.get("url")) {
      transaction.update(catRef, { coverUrl: null, coverThumbUrl: null });
    }
  };
}

function catForPlayer(cat: DocumentSnapshot, meet?: DocumentSnapshot) {
  return {
    id: cat.id,
    name: String(cat.get("name") ?? ""),
    coat: (cat.get("coat") as string | null) ?? null,
    zone: String(cat.get("zone") ?? ""),
    latitude: (cat.get("latitude") as number | null) ?? null,
    longitude: (cat.get("longitude") as number | null) ?? null,
    metCount: Number(cat.get("metCount") ?? 0),
    firstFinderName: String(cat.get("firstFinderName") ?? ""),
    confirmed: cat.get("confirmed") === true,
    coverThumbUrl: (cat.get("coverThumbUrl") as string | null) ?? null,
    coverUrl: (cat.get("coverUrl") as string | null) ?? null,
    createdAt: iso(cat.get("createdAt")),
    lastSeenAt: iso(cat.get("lastSeenAt")),
    mySightings: meet?.exists ? Number(meet.get("sightings") ?? 0) : 0,
    discoveredByMe: meet?.exists ? meet.get("discovered") === true : false,
  };
}

// ---------------------------------------------------------------------------
// Writes
// ---------------------------------------------------------------------------

/**
 * The player caught a cat already in the atlas. The first meeting returns its
 * place in line ("37. tanışan sensin"); later ones only count the sighting.
 */
export async function meetCampusCatService(
  database: Firestore,
  uid: string,
  input: Record<string, unknown>,
  deps: CampusCatDeps,
) {
  const now = nowOf(deps);
  const catId = requireId(input.catId, "CAT_ID_INVALID");
  const place = parsePlace(input.latitude, input.longitude);
  const zone = parseZone(input.zone);
  const rawPhoto = decodePhoto(input.photo);
  const catRef = database.doc(`campusCats/${catId}`);
  const meetRef = database.doc(`campusCatMeets/${catId}_${uid}`);

  // Cheap checks before any Storage work.
  const precheck = await database.runTransaction(async (transaction) => {
    const member = await requireMember(database, transaction, uid, { field: "meetsToday", limit: CAMPUS_CAT_LIMITS.meetsPerDay }, now);
    const cat = await transaction.get(catRef);
    if (!cat.exists || cat.get("status") !== "active") throw new HttpsError("not-found", "CAT_NOT_FOUND");
    const meet = await transaction.get(meetRef);
    return {
      photoCount: meet.exists ? Number(meet.get("photoCount") ?? 0) : 0,
      photosToday: todayCount(member.state, "photosToday", now),
    };
  });
  const withPhoto = rawPhoto !== null
    && precheck.photoCount < CAMPUS_CAT_LIMITS.photosPerPlayerPerCat
    && precheck.photosToday < CAMPUS_CAT_LIMITS.photosPerDay;
  const photo = withPhoto ? await savePhoto(database, deps, catId, uid, rawPhoto!) : null;

  try {
    return await database.runTransaction(async (transaction) => {
      const member = await requireMember(database, transaction, uid,
        { field: "meetsToday", limit: CAMPUS_CAT_LIMITS.meetsPerDay }, now);
      const [cat, meet] = await Promise.all([transaction.get(catRef), transaction.get(meetRef)]);
      if (!cat.exists || cat.get("status") !== "active") throw new HttpsError("not-found", "CAT_NOT_FOUND");
      const currentPhotoCount = meet.exists ? Number(meet.get("photoCount") ?? 0) : 0;
      const photoAllowed = photo !== null
        && currentPhotoCount < CAMPUS_CAT_LIMITS.photosPerPlayerPerCat
        && todayCount(member.state, "photosToday", now) < CAMPUS_CAT_LIMITS.photosPerDay;
      const firstMeet = !meet.exists;
      const metCount = Number(cat.get("metCount") ?? 0) + (firstMeet ? 1 : 0);
      const author = publicName(member.user.get("displayName"));

      const monthFields = countForMonth(transaction, database, uid, author, meet, now);
      // A cat found on a phone that sends no place (Android) is not on the map; the first
      // sighting that has one puts it there. The meet remembers it, so undo can take it back.
      const placesCat = place !== null && typeof cat.get("latitude") !== "number";
      transaction.set(meetRef, {
        catId, uid,
        ...monthFields,
        ...(placesCat ? { placedAt: Timestamp.fromMillis(now), placedZone: !cat.get("zone") && zone !== "" } : {}),
        sightings: FieldValue.increment(1),
        ...(firstMeet ? { firstAt: Timestamp.fromMillis(now), meetNumber: metCount, discovered: false } : {}),
        ...(photoAllowed ? { photoCount: FieldValue.increment(1) } : {}),
        prevLastAt: meet.exists ? (meet.get("lastAt") ?? null) : null,
        lastAt: Timestamp.fromMillis(now),
        undoableAt: Timestamp.fromMillis(now),
      }, { merge: true });
      transaction.update(catRef, {
        metCount,
        confirmed: cat.get("confirmed") === true || metCount >= CAMPUS_CAT_LIMITS.playersToConfirm,
        lastSeenAt: Timestamp.fromMillis(now),
        ...(place ? { lastLatitude: place.latitude, lastLongitude: place.longitude } : {}),
        ...(placesCat ? { latitude: place!.latitude, longitude: place!.longitude } : {}),
        ...(placesCat && !cat.get("zone") && zone !== "" ? { zone } : {}),
        ...(photoAllowed && !cat.get("coverUrl") ? { coverUrl: photo!.url, coverThumbUrl: photo!.thumbUrl } : {}),
        updatedAt: Timestamp.fromMillis(now),
      });
      if (photoAllowed) writePhoto(transaction, database, catId, uid, author, photo!, now);
      bumpToday(transaction, database, uid, member.state, photoAllowed ? ["meetsToday", "photosToday"] : ["meetsToday"], now);
      return {
        catId,
        firstMeet,
        meetNumber: firstMeet ? metCount : Number(meet.get("meetNumber") ?? 0),
        sightings: (meet.exists ? Number(meet.get("sightings") ?? 0) : 0) + 1,
        photoSaved: photoAllowed,
      };
    }).then(async (result) => {
      // Over today's or per-cat photo limit: the sighting counts, the uploaded files go.
      if (photo && !result.photoSaved) {
        await deleteOrQueuePhotoPrefix(database, `cat_${photo.photoId}`, photo.folder, deps.photos.deletePrefix, uid, now);
      }
      return result;
    });
  } catch (error) {
    if (photo) {
      await deleteOrQueuePhotoPrefix(database, `cat_${photo.photoId}`, photo.folder, deps.photos.deletePrefix, uid, now);
    }
    throw error;
  }
}

/** How long after a sighting the player can still say "that was another cat". */
export const CAT_UNDO_WINDOW_MS = 30 * 60 * 1000;

/**
 * Takes back the player's latest sighting of a cat ("Bu Duman değilmiş"), with
 * the photo taken then. A first meeting taken back leaves the cat as it was.
 */
export async function undoCampusCatMeetService(
  database: Firestore,
  uid: string,
  input: Record<string, unknown>,
  deps: CampusCatDeps,
) {
  const now = nowOf(deps);
  const catId = requireId(input.catId, "CAT_ID_INVALID");
  const catRef = database.doc(`campusCats/${catId}`);
  const meetRef = database.doc(`campusCatMeets/${catId}_${uid}`);
  const voteRef = database.doc(`campusCatVotes/${catId}_${uid}`);
  const jobIds = await database.runTransaction(async (transaction) => {
    await requireMember(database, transaction, uid, undefined, now);
    const [cat, meet, vote] = await Promise.all([
      transaction.get(catRef),
      transaction.get(meetRef),
      transaction.get(voteRef),
    ]);
    const sightings = Number(meet.get("sightings") ?? 1);
    const rawUndoableAt = meet.get("undoableAt");
    const lastAt = rawUndoableAt === undefined ? meet.get("lastAt") : rawUndoableAt;
    const isDiscoveryOnly = meet.get("discovered") === true && sightings <= 1;
    if (!cat.exists || !meet.exists || isDiscoveryOnly
      || !(lastAt instanceof Timestamp) || now - lastAt.toMillis() > CAT_UNDO_WINDOW_MS) {
      throw new HttpsError("failed-precondition", "CAT_UNDO_NOT_AVAILABLE");
    }
    const photos = await transaction.get(database.collection("campusCatPhotos")
      .where("catId", "==", catId).where("uid", "==", uid).where("createdAt", ">=", lastAt).limit(5));
    const update: Record<string, unknown> = { updatedAt: Timestamp.fromMillis(now) };
    // The sighting being taken back was of another cat, so the place it gave this one goes too.
    const placedAt = meet.get("placedAt");
    const undoesPlace = placedAt instanceof Timestamp && placedAt.isEqual(lastAt);
    if (undoesPlace) {
      update.latitude = null;
      update.longitude = null;
      if (meet.get("placedZone") === true) update.zone = "";
    }
    const monthAt = meet.get("monthAt");
    const undoesPoint = monthAt instanceof Timestamp && monthAt.isEqual(lastAt);
    if (undoesPoint) {
      transaction.set(database.doc(`campusCatMonthly/${meet.get("month")}_${uid}`), {
        points: FieldValue.increment(-1), updatedAt: Timestamp.fromMillis(now),
      }, { merge: true });
    }
    if (sightings <= 1) {
      transaction.delete(meetRef);
      update.metCount = Math.max(0, Number(cat.get("metCount") ?? 1) - 1);
      if (vote.exists) {
        const traits = (vote.get("traits") ?? []) as string[];
        if (traits.length > 0) {
          update.voterCount = FieldValue.increment(-1);
          for (const trait of traits) {
            if ((CAT_TRAITS as readonly string[]).includes(trait)) {
              update[`traitCounts.${trait}`] = FieldValue.increment(-1);
            }
          }
        }
        transaction.delete(voteRef);
      }
    } else {
      const nextPhotoCount = Math.max(0, Number(meet.get("photoCount") ?? 0) - photos.size);
      transaction.update(meetRef, {
        sightings: FieldValue.increment(-1),
        photoCount: nextPhotoCount,
        lastAt: meet.get("prevLastAt") ?? meet.get("firstAt") ?? lastAt,
        prevLastAt: null,
        undoableAt: null,
        ...(undoesPlace ? { placedAt: null, placedZone: null } : {}),
        ...(undoesPoint ? { month: meet.get("prevMonth") ?? null, prevMonth: null, monthAt: null } : {}),
      });
    }
    const queued: string[] = [];
    for (const photo of photos.docs) {
      if (cat.get("coverUrl") === photo.get("url")) { update.coverUrl = null; update.coverThumbUrl = null; }
      const folder = String(photo.get("folder") ?? "");
      if (folder.startsWith("campus-cats/")) {
        const jobId = `cat_${photo.id}`;
        queuePhotoPrefixDeletion(database, transaction, jobId, folder, uid);
        queued.push(jobId);
      }
      transaction.delete(photo.ref);
    }
    transaction.update(catRef, update);
    return queued;
  });
  await Promise.all(jobIds.map((jobId) => tryMarketPhotoDeletion(database, jobId, deps.photos.deletePrefix, now)));
  return { ok: true };
}

/** A cat nobody registered yet: the first finder names it. */
export async function discoverCampusCatService(
  database: Firestore,
  uid: string,
  input: Record<string, unknown>,
  deps: CampusCatDeps,
) {
  const now = nowOf(deps);
  if (typeof input.name !== "string") throw new HttpsError("invalid-argument", "CAT_NAME_INVALID");
  const name = input.name.trim().replace(/\s+/g, " ");
  if (Array.from(name).length < CAMPUS_CAT_LIMITS.nameMin || Array.from(name).length > CAMPUS_CAT_LIMITS.nameMax
    || /[<>{}\[\]\\]/.test(name)) {
    throw new HttpsError("invalid-argument", "CAT_NAME_INVALID");
  }
  requireCleanText(name, "CAT_NAME_NOT_ALLOWED");
  const coat = input.coat === undefined || input.coat === null ? null : requireOneOf(input.coat, CAT_COATS, "CAT_COAT_INVALID");
  const place = parsePlace(input.latitude, input.longitude);
  const zone = parseZone(input.zone);
  const rawPhoto = decodePhoto(input.photo);
  const catRef = database.collection("campusCats").doc();

  const precheck = await database.runTransaction(async (transaction) => {
    const member = await requireMember(database, transaction, uid,
      { field: "discoveriesToday", limit: CAMPUS_CAT_LIMITS.discoveriesPerDay }, now);
    return { photosToday: todayCount(member.state, "photosToday", now) };
  });
  const photo = rawPhoto && precheck.photosToday < CAMPUS_CAT_LIMITS.photosPerDay
    ? await savePhoto(database, deps, catRef.id, uid, rawPhoto)
    : null;

  try {
    await database.runTransaction(async (transaction) => {
      const member = await requireMember(database, transaction, uid,
        { field: "discoveriesToday", limit: CAMPUS_CAT_LIMITS.discoveriesPerDay }, now);
      const photoAllowed = photo !== null && todayCount(member.state, "photosToday", now) < CAMPUS_CAT_LIMITS.photosPerDay;
      const author = publicName(member.user.get("displayName"));
      transaction.create(catRef, {
        name, coat, zone,
        latitude: place?.latitude ?? null,
        longitude: place?.longitude ?? null,
        firstFinderUid: uid,
        firstFinderName: author,
        metCount: 1,
        confirmed: false,
        status: "active",
        traitCounts: Object.fromEntries(CAT_TRAITS.map((trait) => [trait, 0])),
        voterCount: 0,
        coverUrl: photoAllowed ? photo!.url : null,
        coverThumbUrl: photoAllowed ? photo!.thumbUrl : null,
        createdAt: Timestamp.fromMillis(now),
        lastSeenAt: Timestamp.fromMillis(now),
        updatedAt: Timestamp.fromMillis(now),
      });
      const monthFields = countForMonth(transaction, database, uid, author, null, now);
      transaction.create(database.doc(`campusCatMeets/${catRef.id}_${uid}`), {
        catId: catRef.id, uid, ...monthFields, sightings: 1, meetNumber: 1, discovered: true,
        photoCount: photoAllowed ? 1 : 0,
        firstAt: Timestamp.fromMillis(now), lastAt: Timestamp.fromMillis(now),
        prevLastAt: null, undoableAt: null,
      });
      if (photoAllowed) writePhoto(transaction, database, catRef.id, uid, author, photo!, now);
      bumpToday(transaction, database, uid, member.state,
        photoAllowed ? ["discoveriesToday", "photosToday"] : ["discoveriesToday"], now);
      return photoAllowed;
    }).then(async (photoSaved) => {
      // Over today's photo limit: the cat is registered, the uploaded files go.
      if (photo && !photoSaved) {
        await deleteOrQueuePhotoPrefix(database, `cat_${photo.photoId}`, photo.folder, deps.photos.deletePrefix, uid, now);
      }
    });
  } catch (error) {
    if (photo) {
      await deleteOrQueuePhotoPrefix(database, `cat_${photo.photoId}`, photo.folder, deps.photos.deletePrefix, uid, now);
    }
    throw error;
  }
  const [cat, meet] = await Promise.all([catRef.get(), database.doc(`campusCatMeets/${catRef.id}_${uid}`).get()]);
  return { cat: catForPlayer(cat, meet) };
}

export async function addCampusCatNoteService(
  database: Firestore,
  uid: string,
  input: Record<string, unknown>,
  deps: Pick<CampusCatDeps, "now">,
) {
  const now = nowOf(deps);
  const catId = requireId(input.catId, "CAT_ID_INVALID");
  if (typeof input.text !== "string") throw new HttpsError("invalid-argument", "CAT_NOTE_INVALID");
  const text = input.text.trim().replace(/\s+/g, " ");
  if (text.length < 1 || Array.from(text).length > CAMPUS_CAT_LIMITS.noteMax) {
    throw new HttpsError("invalid-argument", "CAT_NOTE_INVALID");
  }
  requireCleanText(text, "CAT_NOTE_NOT_ALLOWED");
  const noteRef = database.collection("campusCatNotes").doc();
  await database.runTransaction(async (transaction) => {
    const member = await requireMember(database, transaction, uid,
      { field: "notesToday", limit: CAMPUS_CAT_LIMITS.notesPerDay }, now);
    const [cat, meet] = await Promise.all([
      transaction.get(database.doc(`campusCats/${catId}`)),
      transaction.get(database.doc(`campusCatMeets/${catId}_${uid}`)),
    ]);
    if (!cat.exists || cat.get("status") !== "active") throw new HttpsError("not-found", "CAT_NOT_FOUND");
    // Notes and votes come from players who met the cat.
    if (!meet.exists) throw new HttpsError("failed-precondition", "CAT_NOT_MET");
    transaction.create(noteRef, {
      catId, uid, authorName: publicName(member.user.get("displayName")), text,
      status: "visible", reportCount: 0, createdAt: Timestamp.fromMillis(now),
    });
    bumpToday(transaction, database, uid, member.state, ["notesToday"], now);
  });
  return { noteId: noteRef.id };
}

/** The player's character picks for a cat; an empty list takes the vote back. */
export async function voteCampusCatService(
  database: Firestore,
  uid: string,
  input: Record<string, unknown>,
  deps: Pick<CampusCatDeps, "now">,
) {
  const now = nowOf(deps);
  const catId = requireId(input.catId, "CAT_ID_INVALID");
  if (!Array.isArray(input.traits) || input.traits.length > CAT_TRAITS.length) {
    throw new HttpsError("invalid-argument", "CAT_TRAITS_INVALID");
  }
  const traits = [...new Set(input.traits.map((trait) => requireOneOf(trait, CAT_TRAITS, "CAT_TRAITS_INVALID")))];
  const catRef = database.doc(`campusCats/${catId}`);
  const voteRef = database.doc(`campusCatVotes/${catId}_${uid}`);
  return database.runTransaction(async (transaction) => {
    await requireMember(database, transaction, uid, undefined, now);
    const [cat, meet, vote] = await Promise.all([
      transaction.get(catRef),
      transaction.get(database.doc(`campusCatMeets/${catId}_${uid}`)),
      transaction.get(voteRef),
    ]);
    if (!cat.exists || cat.get("status") !== "active") throw new HttpsError("not-found", "CAT_NOT_FOUND");
    if (!meet.exists) throw new HttpsError("failed-precondition", "CAT_NOT_MET");
    const before = new Set(vote.exists ? (vote.get("traits") ?? []) as string[] : []);
    const after = new Set(traits);
    const update: Record<string, unknown> = { updatedAt: Timestamp.fromMillis(now) };
    for (const trait of CAT_TRAITS) {
      const delta = Number(after.has(trait)) - Number(before.has(trait));
      if (delta !== 0) update[`traitCounts.${trait}`] = FieldValue.increment(delta);
    }
    const voterDelta = Number(after.size > 0) - Number(before.size > 0);
    if (voterDelta !== 0) update.voterCount = FieldValue.increment(voterDelta);
    transaction.update(catRef, update);
    if (after.size === 0) transaction.delete(voteRef);
    else transaction.set(voteRef, { catId, uid, traits: [...after], updatedAt: Timestamp.fromMillis(now) });
    return { traits: [...after] };
  });
}

/** Any signed-in user may report what everyone sees; repeated reports hide a photo or note. */
export async function reportCampusCatContentService(
  database: Firestore,
  uid: string,
  input: Record<string, unknown>,
  deps: CampusCatDeps,
) {
  const now = nowOf(deps);
  const targetType = requireOneOf(input.targetType, ["cat", "photo", "note"] as const, "CAT_REPORT_TARGET_INVALID");
  const targetId = requireId(input.targetId, "CAT_REPORT_TARGET_INVALID");
  const reason = requireOneOf(input.reason, CAT_REPORT_REASONS, "CAT_REPORT_REASON_INVALID");
  const reportRef = database.doc(`campusCatReports/${targetType}_${targetId}_${uid}`);
  const targetRef = database.doc(`${targetType === "cat" ? "campusCats" : targetType === "photo" ? "campusCatPhotos" : "campusCatNotes"}/${targetId}`);

  const outcome = await database.runTransaction(async (transaction) => {
    await requireActiveActor(database, transaction, uid);
    const [target, existing, state] = await Promise.all([
      transaction.get(targetRef),
      transaction.get(reportRef),
      transaction.get(database.doc(`campusCatUserState/${uid}`)),
    ]);
    const visible = target.exists && (targetType === "cat" ? target.get("status") === "active" : target.get("status") === "visible");
    if (!visible) throw new HttpsError("not-found", "CAT_REPORT_TARGET_NOT_FOUND");
    const ownerUid = String(target.get(targetType === "cat" ? "firstFinderUid" : "uid") ?? "");
    if (ownerUid === uid) throw new HttpsError("invalid-argument", "CAT_REPORT_SELF");
    if (existing.exists) return { created: false, hidden: false };
    if (todayCount(state, "reportsToday", now) >= CAMPUS_CAT_LIMITS.reportsPerDay) {
      throw new HttpsError("resource-exhausted", "CAT_DAILY_LIMIT");
    }
    const reports = Number(target.get("reportCount") ?? 0) + 1;
    // A cat stays up until a moderator looks; photos and notes hide themselves after enough reports.
    const hide = targetType !== "cat" && reports >= CAMPUS_CAT_LIMITS.reportsToHide;
    if (hide && targetType === "photo") (await coverClearer(transaction, database, target))();
    transaction.update(targetRef, { reportCount: reports, ...(hide ? { status: "hidden", hiddenReason: "reports" } : {}) });
    transaction.create(reportRef, {
      reporterUid: uid, targetType, targetId, reportedUid: ownerUid, reason, status: "open",
      catId: targetType === "cat" ? targetId : String(target.get("catId") ?? ""),
      createdAt: Timestamp.fromMillis(now),
    });
    bumpToday(transaction, database, uid, state, ["reportsToday"], now);
    return { created: true, hidden: hide };
  });

  if (outcome.created) {
    const admins = await database.collection("users").where("role", "==", "good4Admin")
      .where("status", "==", "active").limit(5).get();
    await Promise.all(admins.docs.map((admin) => deps.notify(admin.id, {
      title: "Kampüs Kedileri: yeni şikayet",
      body: outcome.hidden ? "Bir içerik şikayet edildi ve gizlendi." : "Bir kedi içeriği şikayet edildi.",
      data: { type: "campus_cats_admin_report", reportId: reportRef.id },
    }).catch(() => undefined)));
  }
  return { reportId: reportRef.id };
}

/** Good4 admins hide or bring back a cat, photo or note. */
export async function moderateCampusCatContentService(
  database: Firestore,
  uid: string,
  input: Record<string, unknown>,
  deps: Pick<CampusCatDeps, "now">,
) {
  const now = nowOf(deps);
  const targetType = requireOneOf(input.targetType, ["cat", "photo", "note"] as const, "CAT_REPORT_TARGET_INVALID");
  const targetId = requireId(input.targetId, "CAT_REPORT_TARGET_INVALID");
  const action = requireOneOf(input.action, ["hide", "restore"] as const, "CAT_MODERATION_ACTION_INVALID");
  const targetRef = database.doc(`${targetType === "cat" ? "campusCats" : targetType === "photo" ? "campusCatPhotos" : "campusCatNotes"}/${targetId}`);
  await database.runTransaction(async (transaction) => {
    await requireActiveActor(database, transaction, uid, ["good4Admin"]);
    const target = await transaction.get(targetRef);
    if (!target.exists) throw new HttpsError("not-found", "CAT_REPORT_TARGET_NOT_FOUND");
    const reports = await transaction.get(database.collection("campusCatReports")
      .where("targetType", "==", targetType).where("targetId", "==", targetId).where("status", "==", "open").limit(100));
    const visibleStatus = targetType === "cat" ? "active" : "visible";
    if (action === "hide" && targetType === "photo") (await coverClearer(transaction, database, target))();
    transaction.update(targetRef, {
      status: action === "hide" ? "hidden" : visibleStatus,
      hiddenReason: action === "hide" ? "moderator" : FieldValue.delete(),
      ...(action === "restore" ? { reportCount: 0 } : {}),
      moderatedBy: uid, moderatedAt: Timestamp.fromMillis(now),
    });
    reports.docs.forEach((report) => transaction.update(report.ref, { status: "resolved", resolvedAt: Timestamp.fromMillis(now) }));
  });
  return { ok: true };
}

// ---------------------------------------------------------------------------
// Reads: any active signed-in user.
// ---------------------------------------------------------------------------

async function requireReader(database: Firestore, uid: string) {
  const user = await database.doc(`users/${uid}`).get();
  if (!user.exists || user.get("status") !== "active") throw new HttpsError("permission-denied", "ACCOUNT_NOT_ACTIVE");
  // Product decision (09.12.2026): any student account plays; no school e-mail check.
  const canPlay = (CAT_MEMBER_ROLES as readonly string[]).includes(String(user.get("role") ?? ""));
  return { user, canPlay };
}

/** Every cat on the map and in the atlas, with this player's sightings. */
export async function getCampusCatsAtlasService(database: Firestore, uid: string) {
  const { canPlay } = await requireReader(database, uid);
  const [cats, meets] = await Promise.all([
    database.collection("campusCats").where("status", "==", "active")
      .orderBy("createdAt", "asc").limit(CAMPUS_CAT_LIMITS.atlasLimit).get(),
    database.collection("campusCatMeets").where("uid", "==", uid).limit(CAMPUS_CAT_LIMITS.atlasLimit).get(),
  ]);
  const byCat = new Map(meets.docs.map((meet) => [String(meet.get("catId")), meet]));
  return { canPlay, cats: cats.docs.map((cat) => catForPlayer(cat, byCat.get(cat.id))) };
}

/** One cat's page: photos, notes and character picks. */
export async function getCampusCatService(database: Firestore, uid: string, input: Record<string, unknown>) {
  const { canPlay } = await requireReader(database, uid);
  const catId = requireId(input.catId, "CAT_ID_INVALID");
  const [cat, meet, vote, photos, notes] = await Promise.all([
    database.doc(`campusCats/${catId}`).get(),
    database.doc(`campusCatMeets/${catId}_${uid}`).get(),
    database.doc(`campusCatVotes/${catId}_${uid}`).get(),
    database.collection("campusCatPhotos").where("catId", "==", catId).where("status", "==", "visible")
      .orderBy("createdAt", "desc").limit(CAMPUS_CAT_LIMITS.pagePhotos).get(),
    database.collection("campusCatNotes").where("catId", "==", catId).where("status", "==", "visible")
      .orderBy("createdAt", "desc").limit(CAMPUS_CAT_LIMITS.pageNotes).get(),
  ]);
  if (!cat.exists || cat.get("status") !== "active") throw new HttpsError("not-found", "CAT_NOT_FOUND");
  const counts = (cat.get("traitCounts") ?? {}) as Record<string, unknown>;
  return {
    canPlay,
    cat: catForPlayer(cat, meet),
    traits: {
      voters: Number(cat.get("voterCount") ?? 0),
      counts: Object.fromEntries(CAT_TRAITS.map((trait) => [trait, Number(counts[trait] ?? 0)])),
      mine: vote.exists ? (vote.get("traits") ?? []) as string[] : [],
    },
    photos: photos.docs.map((photo) => ({
      id: photo.id,
      url: String(photo.get("url")),
      thumbUrl: String(photo.get("thumbUrl")),
      authorName: String(photo.get("authorName") ?? ""),
      isMine: photo.get("uid") === uid,
      createdAt: iso(photo.get("createdAt")),
    })),
    notes: notes.docs.map((note) => ({
      id: note.id,
      text: String(note.get("text") ?? ""),
      authorName: String(note.get("authorName") ?? ""),
      isMine: note.get("uid") === uid,
      createdAt: iso(note.get("createdAt")),
    })),
  };
}

// ---------------------------------------------------------------------------
// Leaderboard and badges
// ---------------------------------------------------------------------------

function friendTier(count: number): number {
  return CAT_FRIEND_TIERS.filter((needed) => count >= needed).length;
}

/**
 * This month's "Kedi Dostları" table: the top ten by different cats met this
 * month (ties go to whoever got there first), the caller's own place, and the
 * caller's badges.
 */
export async function getCampusCatsLeaderboardService(database: Firestore, uid: string, now: number = Date.now()) {
  const { canPlay } = await requireReader(database, uid);
  const month = monthKey(now);
  const monthly = database.collection("campusCatMonthly").where("month", "==", month);
  const [top, mine, friends, discoveries, state] = await Promise.all([
    monthly.where("points", ">", 0).orderBy("points", "desc").orderBy("updatedAt", "asc")
      .limit(CAMPUS_CAT_LIMITS.leaderboardSize).get(),
    database.doc(`campusCatMonthly/${month}_${uid}`).get(),
    database.collection("campusCatMeets").where("uid", "==", uid).count().get(),
    database.collection("campusCats").where("firstFinderUid", "==", uid).where("confirmed", "==", true).count().get(),
    database.doc(`campusCatUserState/${uid}`).get(),
  ]);
  const myPoints = mine.exists ? Number(mine.get("points") ?? 0) : 0;
  let me: { rank: number; points: number } | null = null;
  if (myPoints > 0) {
    const [ahead, tiedAhead] = await Promise.all([
      monthly.where("points", ">", myPoints).count().get(),
      monthly.where("points", "==", myPoints).where("updatedAt", "<", mine.get("updatedAt")).count().get(),
    ]);
    me = { rank: ahead.data().count + tiedAhead.data().count + 1, points: myPoints };
  }
  const friendCount = friends.data().count;
  const awards = ((state.get("monthAwards") ?? []) as Array<Record<string, unknown>>)
    .map((award) => ({ month: String(award.month ?? ""), rank: Number(award.rank ?? 0) }))
    .filter((award) => award.month && award.rank > 0)
    .sort((a, b) => b.month.localeCompare(a.month));
  return {
    canPlay,
    month,
    top: top.docs.map((entry, index) => ({
      rank: index + 1,
      name: String(entry.get("name") ?? ""),
      points: Number(entry.get("points") ?? 0),
      isMe: entry.get("uid") === uid,
    })),
    me,
    badges: {
      friendCount,
      friendTier: friendTier(friendCount),
      friendTiers: [...CAT_FRIEND_TIERS],
      discoveries: discoveries.data().count,
      monthAwards: awards,
    },
  };
}

/**
 * Runs on the first day of a month: the previous month's top three get the
 * "Ayın Kedi Dostu" badge. A marker document makes a retry a no-op.
 */
export async function awardCampusCatsMonthService(database: Firestore, deps: Pick<CampusCatDeps, "notify" | "now">) {
  const month = previousMonthKey(nowOf(deps));
  const marker = database.doc(`campusCatMonthAwards/${month}`);
  const candidates = await database.collection("campusCatMonthly").where("month", "==", month).where("points", ">", 0)
    .orderBy("points", "desc").orderBy("updatedAt", "asc").limit(CAMPUS_CAT_LIMITS.monthAwardPlaces * 5).get();
  const users = await Promise.all(candidates.docs.map((entry) => database.doc(`users/${String(entry.get("uid") ?? "")}`).get()));
  const winners: Array<{ uid: string; rank: number }> = [];
  for (let index = 0; index < candidates.docs.length && winners.length < CAMPUS_CAT_LIMITS.monthAwardPlaces; index++) {
    const user = users[index];
    if (!user?.exists || user.get("status") !== "active") continue;
    winners.push({ uid: String(candidates.docs[index]!.get("uid")), rank: winners.length + 1 });
  }
  const awarded = await database.runTransaction(async (transaction) => {
    if ((await transaction.get(marker)).exists) return false;
    transaction.create(marker, { month, winners, createdAt: Timestamp.fromMillis(nowOf(deps)) });
    for (const winner of winners) {
      transaction.set(database.doc(`campusCatUserState/${winner.uid}`), {
        monthAwards: FieldValue.arrayUnion({ month, rank: winner.rank }),
      }, { merge: true });
    }
    return true;
  });
  if (!awarded) return { month, awarded: 0 };
  await Promise.all(winners.map((winner) => deps.notify(winner.uid, {
    title: "Ayın Kedi Dostu oldun!",
    body: `Kampüs kedileri sıralamasını ${winner.rank}. bitirdin; rozetin profilinde.`,
    data: { type: "campusCatsAward", month },
  }).catch(() => undefined)));
  return { month, awarded: winners.length };
}

// ---------------------------------------------------------------------------
// Account deletion
// ---------------------------------------------------------------------------

/**
 * Removes a deleted account's photos (with their Storage files), notes, votes
 * and sightings. Cats it discovered stay for everyone, without its name.
 */
export async function eraseCampusCatsForUser(database: Firestore, uid: string, deletePrefix: (prefix: string) => Promise<void>) {
  while (true) {
    const page = await database.collection("campusCatPhotos").where("uid", "==", uid).limit(100).get();
    if (page.empty) break;
    for (const photo of page.docs) {
      const folder = String(photo.get("folder") ?? "");
      if (folder.startsWith("campus-cats/")) await deletePrefix(folder);
      await database.runTransaction(async (transaction) => {
        const catRef = database.doc(`campusCats/${photo.get("catId")}`);
        const cat = await transaction.get(catRef);
        if (cat.exists && cat.get("coverUrl") === photo.get("url")) {
          transaction.update(catRef, { coverUrl: null, coverThumbUrl: null });
        }
        transaction.delete(photo.ref);
      });
    }
  }
  while (true) {
    const page = await database.collection("campusCatNotes").where("uid", "==", uid).limit(400).get();
    if (page.empty) break;
    const batch = database.batch();
    page.docs.forEach((note) => batch.delete(note.ref));
    await batch.commit();
  }
  while (true) {
    const page = await database.collection("campusCatVotes").where("uid", "==", uid).limit(100).get();
    if (page.empty) break;
    for (const vote of page.docs) {
      await database.runTransaction(async (transaction) => {
        const current = await transaction.get(vote.ref);
        if (!current.exists) return;
        const catRef = database.doc(`campusCats/${current.get("catId")}`);
        const cat = await transaction.get(catRef);
        const traits = (current.get("traits") ?? []) as string[];
        if (cat.exists && traits.length > 0) {
          transaction.update(catRef, {
            voterCount: FieldValue.increment(-1),
            ...Object.fromEntries(traits.filter((trait) => (CAT_TRAITS as readonly string[]).includes(trait))
              .map((trait) => [`traitCounts.${trait}`, FieldValue.increment(-1)])),
          });
        }
        transaction.delete(vote.ref);
      });
    }
  }
  while (true) {
    const page = await database.collection("campusCatMeets").where("uid", "==", uid).limit(100).get();
    if (page.empty) break;
    for (const meet of page.docs) {
      await database.runTransaction(async (transaction) => {
        const current = await transaction.get(meet.ref);
        if (!current.exists) return;
        const catRef = database.doc(`campusCats/${current.get("catId")}`);
        const cat = await transaction.get(catRef);
        if (cat.exists) {
          transaction.update(catRef, { metCount: Math.max(0, Number(cat.get("metCount") ?? 1) - 1) });
        }
        transaction.delete(meet.ref);
      });
    }
  }
  while (true) {
    const page = await database.collection("campusCats").where("firstFinderUid", "==", uid).limit(400).get();
    if (page.empty) break;
    const batch = database.batch();
    page.docs.forEach((cat) => batch.update(cat.ref, { firstFinderUid: DELETED_ACCOUNT_MARKER, firstFinderName: "" }));
    await batch.commit();
  }
  for (const field of ["reporterUid", "reportedUid"] as const) {
    while (true) {
      const page = await database.collection("campusCatReports").where(field, "==", uid).limit(400).get();
      if (page.empty) break;
      const batch = database.batch();
      page.docs.forEach((report) => batch.update(report.ref, { [field]: DELETED_ACCOUNT_MARKER }));
      await batch.commit();
    }
  }
  while (true) {
    const page = await database.collection("campusCatMonthly").where("uid", "==", uid).limit(400).get();
    if (page.empty) break;
    const batch = database.batch();
    page.docs.forEach((entry) => batch.delete(entry.ref));
    await batch.commit();
  }
  const awardDocs = await database.collection("campusCatMonthAwards").limit(200).get();
  for (const awardDoc of awardDocs.docs) {
    const winners = (awardDoc.get("winners") ?? []) as Array<Record<string, unknown>>;
    if (winners.some((winner) => winner.uid === uid)) {
      await awardDoc.ref.update({
        winners: winners.map((winner) => winner.uid === uid ? { ...winner, uid: DELETED_ACCOUNT_MARKER } : winner),
      });
    }
  }
  await database.doc(`campusCatUserState/${uid}`).delete();
}
