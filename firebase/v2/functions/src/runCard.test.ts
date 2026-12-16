import assert from "node:assert/strict";
import { after, beforeEach, test } from "node:test";
import { Timestamp } from "firebase-admin/firestore";
import { db, legacyTestDb } from "./firebase.js";
import { recordEventAttendanceService, saveEventService, setEventRegistrationService } from "./events.js";
import { getCommunityPortalDashboardService, saveCommunityPortalEntryService } from "./communityPortal.js";
import { myRunCardService, setCommunityRunCardService } from "./runCard.js";
import { RUN_STICKERS } from "./runStickers.js";

const HOUR = 3_600_000;

beforeEach(async () => {
  for (const collection of ["users", "organizations", "events", "auditLogs", "notificationJobs", "notificationDispatches"]) {
    await db.recursiveDelete(db.collection(collection));
  }
  await Promise.all([
    db.doc("users/admin-1").set({ role: "good4Admin", status: "active" }),
    db.doc("users/manager-1").set({ role: "communityManager", status: "active" }),
    db.doc("users/student-1").set({ role: "student", status: "active", displayName: "Bir" }),
    db.doc("users/student-2").set({ role: "student", status: "active", displayName: "İki" }),
    db.doc("organizations/run-club").set({ type: "community", status: "active", name: "Koşu Topluluğu" }),
    db.doc("organizations/other-club").set({ type: "community", status: "active", name: "Diğer", runCardEnabled: true }),
    db.doc("organizations/shop").set({ type: "business", status: "active", name: "İşletme" }),
    db.doc("organizations/run-club/members/manager-1").set({ userId: "manager-1", role: "manager", status: "active" }),
  ]);
});

after(async () => { await Promise.all([db.terminate(), legacyTestDb.terminate()]); });

const eventInput = {
  title: "Run and Coffee", description: "Koşu", date: "2030-10-01", time: "19:00", location: "Beach Park", capacity: 0, categoryId: "sports-nature",
};

async function seedEvent(id: string, startsInHours: number, fields: Record<string, unknown> = {}) {
  await db.doc(`events/${id}`).set({
    organizationId: "run-club", title: id, status: "published", capacity: 0, registrationCount: 0, attendanceCount: 0,
    startsAt: Timestamp.fromMillis(Date.now() + startsInHours * HOUR), endsAt: Timestamp.fromMillis(Date.now() + (startsInHours + 2) * HOUR),
    runStickerId: "night", ...fields,
  });
}

async function attend(eventId: string, uid = "student-1", organizationId = "run-club") {
  await db.doc(`events/${eventId}/registrations/${eventId}-${uid}`).set({ eventId, organizationId, userId: uid, status: "registered" });
  await db.doc(`events/${eventId}/checkins/${eventId}-${uid}`).set({ eventId, organizationId, userId: uid, registrationId: `${eventId}-${uid}` });
}

const enable = () => setCommunityRunCardService(db, "admin-1", { organizationId: "run-club", enabled: true });

test("only a Good4 admin turns the run card on, only for a community, and the change is audited once", async () => {
  for (const actor of ["manager-1", "student-1", "missing"]) {
    await assert.rejects(setCommunityRunCardService(db, actor, { organizationId: "run-club", enabled: true }), { code: "permission-denied" });
  }
  await assert.rejects(setCommunityRunCardService(db, "admin-1", { organizationId: "shop", enabled: true }), /COMMUNITY_NOT_FOUND/);
  await assert.rejects(setCommunityRunCardService(db, "admin-1", { organizationId: "run-club", enabled: "yes" }), /ENABLED_REQUIRED/);
  await assert.rejects(setCommunityRunCardService(db, "admin-1", { organizationId: "a/b", enabled: true }), /ORGANIZATIONID_INVALID/);
  assert.equal((await db.doc("organizations/run-club").get()).get("runCardEnabled"), undefined);
  await enable();
  await enable();
  assert.equal((await db.doc("organizations/run-club").get()).get("runCardEnabled"), true);
  assert.equal((await db.collection("auditLogs").where("action", "==", "community.runCardEnabled").get()).size, 1);
});

test("stickers need the run card, a known id, and survive edits from clients that do not send them", async () => {
  await assert.rejects(saveEventService(db, "manager-1", "run-club", { ...eventInput, runStickerId: "night" }), /RUN_CARD_NOT_ENABLED/);
  await enable();
  for (const runStickerId of ["", "unknown", null, 1, ["night"]]) {
    await assert.rejects(saveEventService(db, "manager-1", "run-club", { ...eventInput, runStickerId }), /RUN_STICKER_INVALID/);
  }
  for (const { id: runStickerId } of RUN_STICKERS) {
    const { eventId } = await saveEventService(db, "manager-1", "run-club", { ...eventInput, runStickerId });
    await saveEventService(db, "manager-1", "run-club", { ...eventInput, eventId });
    assert.equal((await db.doc(`events/${eventId}`).get()).get("runStickerId"), runStickerId);
  }
  const plain = await saveEventService(db, "manager-1", "run-club", eventInput);
  assert.equal((await db.doc(`events/${plain.eventId}`).get()).get("runStickerId"), undefined);
});

test("turning the card off keeps saved stickers editable but refuses new ones", async () => {
  await enable();
  const { eventId } = await saveEventService(db, "manager-1", "run-club", { ...eventInput, runStickerId: "coast" });
  await setCommunityRunCardService(db, "admin-1", { organizationId: "run-club", enabled: false });
  await saveEventService(db, "manager-1", "run-club", { ...eventInput, eventId, runStickerId: "coast" });
  await assert.rejects(saveEventService(db, "manager-1", "run-club", { ...eventInput, eventId, runStickerId: "rain" }), /RUN_CARD_NOT_ENABLED/);
  assert.equal((await db.doc(`events/${eventId}`).get()).get("runStickerId"), "coast");
});

test("the panel saves and returns the sticker and the switch", async () => {
  await enable();
  const saved = await saveCommunityPortalEntryService(db, legacyTestDb, "manager-1", { ...eventInput, kind: "event", runStickerId: "volleyball" });
  const dashboard = await getCommunityPortalDashboardService(db, legacyTestDb, "manager-1", {});
  assert.equal(dashboard.community.runCardEnabled, true);
  assert.equal(dashboard.entries.find((entry) => entry.id === saved.entryId)?.runStickerId, "volleyball");
});

test("a sticker can be picked after the run, so entries made before the switch still count", async () => {
  await seedEvent("past", -72, { runStickerId: null });
  await attend("past");
  await enable();
  assert.deepEqual((await myRunCardService(db, "student-1", { organizationId: "run-club" })).runs, []);
  const event = await db.doc("events/past").get();
  const parts = new Date((event.get("startsAt") as Timestamp).toMillis() + 3 * HOUR).toISOString();
  // The form keeps minutes only; store the start the same way so the edit does not count as moving it.
  await event.ref.update({ startsAt: Timestamp.fromDate(new Date(`${parts.slice(0, 16)}:00+03:00`)) });
  await saveEventService(db, "manager-1", "run-club", {
    ...eventInput, eventId: "past", date: parts.slice(0, 10), time: parts.slice(11, 16), runStickerId: "morning",
  });
  assert.deepEqual((await myRunCardService(db, "student-1", { organizationId: "run-club" })).runs.map((run) => run.stickerId), ["morning"]);
});

test("a run counts from the door entry, oldest first, and disappears when the entry is taken back", async () => {
  await enable();
  await seedEvent("older", -240, { runStickerId: "rain" });
  await attend("older");
  await seedEvent("today", -1);
  const ticket = await setEventRegistrationService(db, "student-1", { eventId: "today", registered: true });
  const card = () => myRunCardService(db, "student-1", { organizationId: "run-club" });
  assert.deepEqual((await card()).runs.map((run) => run.eventId), ["older"]);
  await recordEventAttendanceService(db, "manager-1", { eventId: "today", registrationId: ticket.registrationId });
  const runs = (await card()).runs;
  assert.deepEqual(runs.map((run) => [run.eventId, run.stickerId, run.title]), [["older", "rain", "older"], ["today", "night", "today"]]);
  assert.match(runs[0]!.startsAt, /^\d{4}-\d{2}-\d{2}T.*Z$/);
  await recordEventAttendanceService(db, "manager-1", { eventId: "today", registrationId: ticket.registrationId, undo: true });
  assert.deepEqual((await card()).runs.map((run) => run.eventId), ["older"]);
});

test("the card never shows someone else's runs, other communities, cancelled events or unknown stickers", async () => {
  await enable();
  await seedEvent("mine", -48);
  await seedEvent("theirs", -24);
  await seedEvent("cancelled", -20, { status: "cancelled" });
  await seedEvent("unknown", -10, { runStickerId: "made-up" });
  await seedEvent("foreign", -5, { organizationId: "other-club" });
  await Promise.all([attend("mine"), attend("theirs", "student-2"), attend("cancelled"), attend("unknown"), attend("foreign", "student-1", "other-club")]);
  await db.doc("events/registered-only/registrations/r").set({ eventId: "registered-only", organizationId: "run-club", userId: "student-1", status: "registered" });
  assert.deepEqual((await myRunCardService(db, "student-1", { organizationId: "run-club" })).runs.map((run) => run.eventId), ["mine"]);
});

test("the card is closed without the switch and to inactive or non-student accounts", async () => {
  await seedEvent("mine", -48);
  await attend("mine");
  assert.deepEqual(await myRunCardService(db, "student-1", { organizationId: "run-club" }), { enabled: false, runs: [] });
  assert.deepEqual(await myRunCardService(db, "student-1", { organizationId: "shop" }), { enabled: false, runs: [] });
  await enable();
  await assert.rejects(myRunCardService(db, "manager-1", { organizationId: "run-club" }), /ROLE_NOT_ALLOWED/);
  await db.doc("users/student-1").update({ status: "deleting" });
  await assert.rejects(myRunCardService(db, "student-1", { organizationId: "run-club" }), /ACCOUNT_NOT_ACTIVE/);
});
