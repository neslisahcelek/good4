import assert from "node:assert/strict";
import { after, beforeEach, test } from "node:test";
import sharp from "sharp";
import { db, legacyTestDb } from "./firebase.js";
import {
  addCampusCatNoteService,
  awardCampusCatsMonthService,
  CAMPUS_CAT_LIMITS,
  type CampusCatDeps,
  discoverCampusCatService,
  eraseCampusCatsForUser,
  getCampusCatService,
  getCampusCatsAtlasService,
  getCampusCatsLeaderboardService,
  meetCampusCatService,
  moderateCampusCatContentService,
  reportCampusCatContentService,
  undoCampusCatMeetService,
  voteCampusCatService,
} from "./campusCats.js";

const finder = "finder1";
const friend = "friend1";
const visitor = "visitor1";
const admin = "admin1";
const NOW = Date.UTC(2026, 11, 9, 9, 0, 0);

let saved: string[];
let deleted: string[];
let notified: string[];
let deps: CampusCatDeps;

beforeEach(async () => {
  await Promise.all([
    "users", "campusCats", "campusCatMeets", "campusCatVotes", "campusCatPhotos",
    "campusCatNotes", "campusCatReports", "campusCatUserState", "campusCatMonthly",
    "campusCatMonthAwards", "marketPhotoDeletions",
  ].map((collection) => db.recursiveDelete(db.collection(collection))));
  saved = [];
  deleted = [];
  notified = [];
  deps = {
    photos: {
      async save(objectName, bytes) {
        saved.push(objectName);
        const metadata = await sharp(bytes).metadata();
        assert.equal(metadata.exif, undefined, "cat photos must be stored without EXIF (GPS)");
        assert.ok((metadata.width ?? 0) <= 768 && (metadata.height ?? 0) <= 768);
        return `https://example.test/${objectName}`;
      },
      async deletePrefix(prefix) {
        deleted.push(prefix);
      },
    },
    notify: async (uid) => {
      notified.push(uid);
    },
    now: () => NOW,
  };
  await Promise.all([
    student(finder, "Ayşe Yılmaz", "ayse@ogr.akdeniz.edu.tr"),
    student(friend, "Mehmet Kaya", "mehmet@ogr.akdeniz.edu.tr"),
    student(visitor, "Zeynep Ak", null),
    db.doc(`users/${admin}`).set({ role: "good4Admin", status: "active", email: "admin@good4.test" }),
  ]);
});

after(async () => {
  await Promise.all([db.terminate(), legacyTestDb.terminate()]);
});

async function student(uid: string, displayName: string, eduEmail: string | null) {
  await db.doc(`users/${uid}`).set({
    role: "student", status: "active", displayName,
    ...(eduEmail ? { eduEmail, eduVerified: true } : {}),
  });
}

let photoCache: string | null = null;
async function photo(): Promise<string> {
  photoCache ??= (await sharp({ create: { width: 2000, height: 1500, channels: 3, background: "#777" } })
    .withMetadata({ exif: { IFD0: { Copyright: "camera" } } })
    .jpeg()
    .toBuffer()).toString("base64");
  return photoCache;
}

async function discover(name = "Duman", uid = finder, withPhoto = true) {
  const result = await discoverCampusCatService(db, uid, {
    name, coat: "GRAY", zone: "Kütüphane", latitude: 36.896123, longitude: 30.652987,
    ...(withPhoto ? { photo: await photo() } : {}),
  }, deps);
  return result.cat;
}

test("the first finder names a cat; its place is rounded and the photo is re-encoded without EXIF", async () => {
  const cat = await discover();
  assert.equal(cat.name, "Duman");
  assert.equal(cat.metCount, 1);
  assert.equal(cat.firstFinderName, "A.. Y..");
  assert.equal(cat.discoveredByMe, true);
  assert.equal(cat.latitude, 36.8961);
  assert.equal(cat.longitude, 30.653);
  assert.equal(saved.length, 2);
  assert.ok(saved.every((name) => name.startsWith(`campus-cats/${cat.id}/${finder}/`)));
  assert.ok(cat.coverThumbUrl?.endsWith("thumb.jpg"));
});

test("a transparent cat sticker (iOS) is saved on white, not black", async () => {
  const sticker = (await sharp({ create: { width: 64, height: 64, channels: 4, background: { r: 200, g: 120, b: 40, alpha: 0 } } })
    .png().toBuffer()).toString("base64");
  const kept: Buffer[] = [];
  const save = deps.photos.save;
  deps.photos.save = async (objectName, bytes) => {
    kept.push(bytes);
    return save(objectName, bytes);
  };
  await discoverCampusCatService(db, finder, { name: "Pamuk", coat: "WHITE", zone: "Kütüphane", photo: sticker }, deps);
  assert.equal(kept.length, 2);
  for (const bytes of kept) {
    const { data } = await sharp(bytes).raw().toBuffer({ resolveWithObject: true });
    const [r = 0, g = 0, b = 0] = data;
    assert.ok(r > 240 && g > 240 && b > 240, `expected white, got ${r},${g},${b}`);
  }
});

test("any student plays without a school e-mail; other accounts can only look", async () => {
  const cat = await discover();
  await db.doc("users/shop1").set({ role: "business", status: "active", displayName: "Kafe" });
  await assert.rejects(discover("Pamuk", "shop1"));
  await assert.rejects(meetCampusCatService(db, "shop1", { catId: cat.id }, deps));
  const meet = await meetCampusCatService(db, visitor, { catId: cat.id }, deps);
  assert.equal(meet.firstMeet, true, "a student without a verified school e-mail meets cats too");
  assert.equal((await getCampusCatsAtlasService(db, visitor)).canPlay, true);
  const atlas = await getCampusCatsAtlasService(db, "shop1");
  assert.equal(atlas.canPlay, false);
  assert.deepEqual(atlas.cats.map((item) => item.name), ["Duman"]);
  const page = await getCampusCatService(db, "shop1", { catId: cat.id });
  assert.equal(page.photos.length, 1);
  assert.equal(page.photos[0]!.isMine, false);
});

test("meeting counts players once and gives each their place in line", async () => {
  const cat = await discover();
  const first = await meetCampusCatService(db, friend, { catId: cat.id }, deps);
  assert.equal(first.firstMeet, true);
  assert.equal(first.meetNumber, 2);
  const again = await meetCampusCatService(db, friend, { catId: cat.id }, deps);
  assert.equal(again.firstMeet, false);
  assert.equal(again.meetNumber, 2);
  assert.equal(again.sightings, 2);
  const stored = await db.doc(`campusCats/${cat.id}`).get();
  assert.equal(stored.get("metCount"), 2);
  assert.equal(stored.get("confirmed"), false);
  await student("third", "Can Er", "can@ogr.akdeniz.edu.tr");
  await meetCampusCatService(db, "third", { catId: cat.id }, deps);
  assert.equal((await db.doc(`campusCats/${cat.id}`).get()).get("confirmed"), true);
});

test("a cat found without a place (Android) gets one from the first located sighting; undo takes it back", async () => {
  const found = await discoverCampusCatService(db, finder, { name: "Pamuk", coat: "WHITE" }, deps);
  const ref = db.doc(`campusCats/${found.cat.id}`);
  assert.equal((await ref.get()).get("latitude"), null);

  // A sighting without a place changes nothing.
  await meetCampusCatService(db, friend, { catId: found.cat.id }, deps);
  assert.equal((await ref.get()).get("latitude"), null);

  // The first one with a place puts the cat on the map, with its zone.
  await meetCampusCatService(db, friend, { catId: found.cat.id, latitude: 36.896123, longitude: 30.652987, zone: "Kütüphane" }, deps);
  let cat = await ref.get();
  assert.equal(cat.get("latitude"), 36.8961);
  assert.equal(cat.get("longitude"), 30.653);
  assert.equal(cat.get("zone"), "Kütüphane");
  const atlas = await getCampusCatsAtlasService(db, finder);
  assert.equal(atlas.cats.find((entry) => entry.id === found.cat.id)?.latitude, 36.8961);

  // "That was another cat": the place goes with the sighting.
  await undoCampusCatMeetService(db, friend, { catId: found.cat.id }, deps);
  cat = await ref.get();
  assert.equal(cat.get("latitude"), null);
  assert.equal(cat.get("zone"), "");
});

test("a cat that already has a place is not moved by later sightings", async () => {
  const cat = await discover();
  await meetCampusCatService(db, friend, { catId: cat.id, latitude: 36.9, longitude: 30.7, zone: "Başka yer" }, deps);
  const stored = await db.doc(`campusCats/${cat.id}`).get();
  assert.equal(stored.get("latitude"), 36.8961);
  assert.equal(stored.get("zone"), "Kütüphane");
  await undoCampusCatMeetService(db, friend, { catId: cat.id }, deps);
  assert.equal((await db.doc(`campusCats/${cat.id}`).get()).get("latitude"), 36.8961);
});

test("a sighting can be taken back soon after, with its photo", async () => {
  const cat = await discover("Duman", finder, false);
  await meetCampusCatService(db, friend, { catId: cat.id, photo: await photo() }, deps);
  await undoCampusCatMeetService(db, friend, { catId: cat.id }, deps);
  assert.equal((await db.doc(`campusCatMeets/${cat.id}_${friend}`).get()).exists, false);
  const stored = await db.doc(`campusCats/${cat.id}`).get();
  assert.equal(stored.get("metCount"), 1);
  assert.equal(stored.get("coverUrl"), null);
  assert.equal((await db.collection("campusCatPhotos").get()).size, 0);
  assert.ok(deleted.some((prefix) => prefix.startsWith(`campus-cats/${cat.id}/${friend}/`)));
  await assert.rejects(undoCampusCatMeetService(db, finder, { catId: cat.id }, deps), /CAT_UNDO_NOT_AVAILABLE/,
    "the finder cannot take back their own discovery");
  await meetCampusCatService(db, friend, { catId: cat.id }, deps);
  deps.now = () => NOW + 31 * 60 * 1000;
  await assert.rejects(undoCampusCatMeetService(db, friend, { catId: cat.id }, deps), /CAT_UNDO_NOT_AVAILABLE/);
});

test("names and notes are public, so swearing and phone numbers are refused", async () => {
  await assert.rejects(discover("Siktir"), /CAT_NAME_NOT_ALLOWED/);
  await assert.rejects(discover("a"), /CAT_NAME_INVALID/);
  const cat = await discover();
  await meetCampusCatService(db, friend, { catId: cat.id }, deps);
  await assert.rejects(addCampusCatNoteService(db, friend, { catId: cat.id, text: "beni ara 0532 123 45 67" }, deps),
    /CAT_NOTE_NOT_ALLOWED/);
  await assert.rejects(addCampusCatNoteService(db, friend, { catId: cat.id, text: "x".repeat(141) }, deps),
    /CAT_NOTE_INVALID/);
  await addCampusCatNoteService(db, friend, { catId: cat.id, text: "Kucağa gelmeyi seviyor." }, deps);
  const page = await getCampusCatService(db, finder, { catId: cat.id });
  assert.deepEqual(page.notes.map((note) => [note.text, note.authorName]), [["Kucağa gelmeyi seviyor.", "M.. K.."]]);
});

test("notes and votes need a meeting first, and votes can change or be taken back", async () => {
  const cat = await discover();
  await assert.rejects(addCampusCatNoteService(db, friend, { catId: cat.id, text: "Tatlı" }, deps), /CAT_NOT_MET/);
  await assert.rejects(voteCampusCatService(db, friend, { catId: cat.id, traits: ["SWEET"] }, deps), /CAT_NOT_MET/);
  await meetCampusCatService(db, friend, { catId: cat.id }, deps);
  await voteCampusCatService(db, friend, { catId: cat.id, traits: ["SWEET", "SHY", "SWEET"] }, deps);
  await voteCampusCatService(db, finder, { catId: cat.id, traits: ["SWEET"] }, deps);
  await voteCampusCatService(db, friend, { catId: cat.id, traits: ["NAUGHTY"] }, deps);
  let page = await getCampusCatService(db, friend, { catId: cat.id });
  assert.deepEqual(page.traits, { voters: 2, counts: { SWEET: 1, NAUGHTY: 1, FRIENDLY: 0, SHY: 0 }, mine: ["NAUGHTY"] });
  await voteCampusCatService(db, friend, { catId: cat.id, traits: [] }, deps);
  page = await getCampusCatService(db, friend, { catId: cat.id });
  assert.deepEqual(page.traits, { voters: 1, counts: { SWEET: 1, NAUGHTY: 0, FRIENDLY: 0, SHY: 0 }, mine: [] });
});

test("the swear filter catches common evasions without flagging ordinary cat words", async () => {
  const { containsProfanity } = await import("./profanity.js");
  for (const bad of ["Siktir", "s1kt1r git", "O.R.O.S.P.U", "amk", "piçler", "Yarrrak", "s i k t i r"]) {
    assert.equal(containsProfanity(bad), true, bad);
  }
  for (const fine of ["Duman", "Sıkı dost", "Amcası gibi", "Got it", "Pamuk", "Kütüphanede uyuyor", "Ama çok tatlı", "Sikke"]) {
    assert.equal(containsProfanity(fine), fine === "Got it", fine);
  }
});

test("discoveries are limited per day", async () => {
  for (let index = 0; index < CAMPUS_CAT_LIMITS.discoveriesPerDay; index++) await discover(`Kedi ${index + 1}`, finder, false);
  await assert.rejects(discover("Fazla", finder, false), /CAT_DAILY_LIMIT/);
  deps.now = () => NOW + 24 * 60 * 60 * 1000;
  await discover("Ertesi gün", finder, false);
});

test("a photo over today's photo limit is skipped before upload and the sighting still counts", async () => {
  const cat = await discover("Duman", finder, false);
  await db.doc(`campusCatUserState/${friend}`).set({ dayKey: "2026-12-09", photosToday: CAMPUS_CAT_LIMITS.photosPerDay });
  const result = await meetCampusCatService(db, friend, { catId: cat.id, photo: await photo() }, deps);
  assert.equal(result.photoSaved, false);
  assert.equal(result.sightings, 1);
  assert.equal(saved.length, 0);
  assert.equal(deleted.length, 0);
  assert.equal((await db.collection("campusCatPhotos").get()).size, 0);
});

test("undo only takes back the latest sighting once, cleans votes on first meet undo, and queues failed Storage deletes", async () => {
  const cat = await discover("Duman", finder, false);
  await meetCampusCatService(db, friend, { catId: cat.id, photo: await photo() }, deps);
  await voteCampusCatService(db, friend, { catId: cat.id, traits: ["SWEET"] }, deps);
  await meetCampusCatService(db, friend, { catId: cat.id }, deps);

  // First undo rolls back the 2nd sighting; a repeated undo must fail so older sightings stay intact.
  await undoCampusCatMeetService(db, friend, { catId: cat.id }, deps);
  assert.equal((await db.doc(`campusCatMeets/${cat.id}_${friend}`).get()).get("sightings"), 1);
  await assert.rejects(undoCampusCatMeetService(db, friend, { catId: cat.id }, deps), /CAT_UNDO_NOT_AVAILABLE/);

  // Finder's 2nd sighting can be undone while keeping the original discovery.
  await meetCampusCatService(db, finder, { catId: cat.id }, deps);
  await undoCampusCatMeetService(db, finder, { catId: cat.id }, deps);
  assert.equal((await db.doc(`campusCatMeets/${cat.id}_${finder}`).get()).get("sightings"), 1);
  await assert.rejects(undoCampusCatMeetService(db, finder, { catId: cat.id }, deps), /CAT_UNDO_NOT_AVAILABLE/);

  // Undoing a 1-sighting meet removes the user's vote too, and queues a durable retry job if Storage fails.
  const cat2 = await discover("Pamuk", finder, false);
  await meetCampusCatService(db, visitor, { catId: cat2.id, photo: await photo() }, deps);
  await voteCampusCatService(db, visitor, { catId: cat2.id, traits: ["SHY"] }, deps);
  deps.photos.deletePrefix = async () => { throw new Error("storage offline"); };
  await undoCampusCatMeetService(db, visitor, { catId: cat2.id }, deps);
  assert.equal((await db.doc(`campusCatVotes/${cat2.id}_${visitor}`).get()).exists, false);
  assert.equal((await db.doc(`campusCats/${cat2.id}`).get()).get("voterCount"), 0);
  assert.equal((await db.collection("marketPhotoDeletions").get()).size, 1);
});

test("three reports hide a photo; a moderator can bring it back", async () => {
  const cat = await discover();
  const photoId = (await db.collection("campusCatPhotos").get()).docs[0]!.id;
  await assert.rejects(reportCampusCatContentService(db, finder, { targetType: "photo", targetId: photoId, reason: "notACat" }, deps),
    /CAT_REPORT_SELF/);
  await student("r2", "Ali Veli", null);
  await reportCampusCatContentService(db, friend, { targetType: "photo", targetId: photoId, reason: "notACat" }, deps);
  await reportCampusCatContentService(db, friend, { targetType: "photo", targetId: photoId, reason: "notACat" }, deps);
  await reportCampusCatContentService(db, visitor, { targetType: "photo", targetId: photoId, reason: "inappropriate" }, deps);
  assert.equal((await getCampusCatService(db, friend, { catId: cat.id })).photos.length, 1, "repeat reports by one player count once");
  await reportCampusCatContentService(db, "r2", { targetType: "photo", targetId: photoId, reason: "other" }, deps);
  const hidden = await getCampusCatService(db, friend, { catId: cat.id });
  assert.equal(hidden.photos.length, 0);
  assert.equal(hidden.cat.coverUrl, null, "a hidden photo no longer covers the cat on the map");
  assert.ok(notified.includes(admin));

  await assert.rejects(moderateCampusCatContentService(db, friend, { targetType: "photo", targetId: photoId, action: "restore" }, deps),
    /ROLE_NOT_ALLOWED/);
  await moderateCampusCatContentService(db, admin, { targetType: "photo", targetId: photoId, action: "restore" }, deps);
  assert.equal((await getCampusCatService(db, friend, { catId: cat.id })).photos.length, 1);
  const open = await db.collection("campusCatReports").where("status", "==", "open").get();
  assert.equal(open.size, 0);

  const restored = await db.doc(`campusCatPhotos/${photoId}`).get();
  await db.doc(`campusCats/${cat.id}`).update({ coverUrl: restored.get("url"), coverThumbUrl: restored.get("thumbUrl") });
  await moderateCampusCatContentService(db, admin, { targetType: "photo", targetId: photoId, action: "hide" }, deps);
  assert.equal((await getCampusCatService(db, friend, { catId: cat.id })).cat.coverThumbUrl, null);
});

test("a hidden cat leaves the atlas and cannot be met", async () => {
  const cat = await discover();
  await moderateCampusCatContentService(db, admin, { targetType: "cat", targetId: cat.id, action: "hide" }, deps);
  assert.equal((await getCampusCatsAtlasService(db, friend)).cats.length, 0);
  await assert.rejects(meetCampusCatService(db, friend, { catId: cat.id }, deps), /CAT_NOT_FOUND/);
  await assert.rejects(getCampusCatService(db, friend, { catId: cat.id }), /CAT_NOT_FOUND/);
});

test("account deletion removes the player's photos, notes, votes and sightings; their cats stay unnamed", async () => {
  const cat = await discover();
  await meetCampusCatService(db, friend, { catId: cat.id, photo: await photo() }, deps);
  await voteCampusCatService(db, friend, { catId: cat.id, traits: ["SWEET"] }, deps);
  await voteCampusCatService(db, finder, { catId: cat.id, traits: ["SWEET", "SHY"] }, deps);
  await addCampusCatNoteService(db, finder, { catId: cat.id, text: "Kütüphanenin önünde uyuyor." }, deps);
  await reportCampusCatContentService(db, friend, { targetType: "cat", targetId: cat.id, reason: "other" }, deps);

  await eraseCampusCatsForUser(db, finder, deps.photos.deletePrefix);

  assert.ok(deleted.some((prefix) => prefix.startsWith(`campus-cats/${cat.id}/${finder}/`)));
  for (const collection of ["campusCatPhotos", "campusCatNotes", "campusCatVotes", "campusCatMeets"]) {
    const left = await db.collection(collection).where("uid", "==", finder).get();
    assert.equal(left.size, 0, collection);
  }
  const stored = await db.doc(`campusCats/${cat.id}`).get();
  assert.equal(stored.get("firstFinderUid"), "deleted-account");
  assert.equal(stored.get("firstFinderName"), "");
  assert.equal(stored.get("metCount"), 1);
  assert.equal(stored.get("voterCount"), 1);
  assert.deepEqual(stored.get("traitCounts"), { SWEET: 1, NAUGHTY: 0, FRIENDLY: 0, SHY: 0 });
  assert.equal(stored.get("coverUrl"), null, "the cover was the deleted player's photo");
  const reportsStillWithUid = await db.collection("campusCatReports").where("reportedUid", "==", finder).get();
  assert.equal(reportsStillWithUid.size, 0, "reportedUid must be scrubbed on account deletion");
  const page = await getCampusCatService(db, friend, { catId: cat.id });
  assert.equal(page.photos.length, 1);
  assert.equal(page.photos[0]!.isMine, true);
});

const DAY = 24 * 60 * 60 * 1000;

async function points(uid: string, month: string): Promise<number> {
  return Number((await db.doc(`campusCatMonthly/${month}_${uid}`).get()).get("points") ?? 0);
}

test("each different cat met in a month is one point; repeats do not count and undo takes it back", async () => {
  const cat = await discover("Duman", finder, false);
  assert.equal(await points(finder, "2026-12"), 1, "discovering is meeting");
  await meetCampusCatService(db, friend, { catId: cat.id }, deps);
  await meetCampusCatService(db, friend, { catId: cat.id }, deps);
  assert.equal(await points(friend, "2026-12"), 1, "seeing the same cat again is not another point");

  deps.now = () => NOW + 31 * DAY;
  await meetCampusCatService(db, friend, { catId: cat.id }, deps);
  assert.equal(await points(friend, "2027-01"), 1, "a new month counts the cat again");
  await undoCampusCatMeetService(db, friend, { catId: cat.id }, deps);
  assert.equal(await points(friend, "2027-01"), 0);
  assert.equal(await points(friend, "2026-12"), 1, "last month's point stays");
  assert.equal((await db.doc(`campusCatMeets/${cat.id}_${friend}`).get()).get("month"), "2026-12");
  await meetCampusCatService(db, friend, { catId: cat.id }, deps);
  assert.equal(await points(friend, "2027-01"), 1);
});

test("the leaderboard ranks this month's players, ties to whoever got there first, with badges", async () => {
  const first = await discover("Duman", finder, false);
  await discover("Pamuk", finder, false);
  deps.now = () => NOW + 60_000;
  await meetCampusCatService(db, friend, { catId: first.id }, deps);
  await student("third", "Can Er", "can@ogr.akdeniz.edu.tr");
  deps.now = () => NOW + 120_000;
  await meetCampusCatService(db, "third", { catId: first.id }, deps);

  await db.doc("users/shop1").set({ role: "business", status: "active", displayName: "Kafe" });
  const seen = await getCampusCatsLeaderboardService(db, "shop1", NOW + 180_000);
  assert.equal(seen.canPlay, false, "anyone signed in can look at the table");
  assert.equal(seen.month, "2026-12");
  assert.equal(seen.me, null);
  assert.deepEqual(seen.top.map((row) => [row.rank, row.name, row.points]),
    [[1, "A.. Y..", 2], [2, "M.. K..", 1], [3, "C.. E..", 1]]);

  const mine = await getCampusCatsLeaderboardService(db, "third", NOW + 180_000);
  assert.deepEqual(mine.me, { rank: 3, points: 1 });
  assert.equal(mine.top[2]?.isMe, true);

  const finderView = await getCampusCatsLeaderboardService(db, finder, NOW + 180_000);
  assert.equal(finderView.badges.friendCount, 2);
  assert.equal(finderView.badges.friendTier, 0);
  assert.equal(finderView.badges.discoveries, 1, "a find counts once three players have met it");
});

test("the month's top three get the Ayın Kedi Dostu badge once and disabled accounts are skipped", async () => {
  const cat = await discover("Duman", finder, false);
  await meetCampusCatService(db, friend, { catId: cat.id }, deps);
  await db.doc(`users/${finder}`).update({ status: "disabled" });
  deps.now = () => Date.UTC(2026, 11, 31, 21, 40);
  const result = await awardCampusCatsMonthService(db, deps);
  assert.deepEqual(result, { month: "2026-12", awarded: 1 });
  assert.deepEqual(notified, [friend]);
  assert.deepEqual((await awardCampusCatsMonthService(db, deps)).awarded, 0, "a retry awards nothing twice");
  const view = await getCampusCatsLeaderboardService(db, friend, Date.UTC(2027, 0, 2));
  assert.deepEqual(view.badges.monthAwards, [{ month: "2026-12", rank: 1 }]);
  assert.deepEqual(view.top, [], "the new month starts empty");

  await eraseCampusCatsForUser(db, friend, async () => undefined);
  assert.equal((await db.collection("campusCatMonthly").where("uid", "==", friend).get()).size, 0);
  const awardDoc = await db.doc("campusCatMonthAwards/2026-12").get();
  assert.deepEqual(awardDoc.get("winners"), [{ uid: "deleted-account", rank: 1 }]);
});
