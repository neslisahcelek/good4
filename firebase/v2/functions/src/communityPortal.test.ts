import assert from "node:assert/strict";
import { after, beforeEach, test } from "node:test";
import {
  cancelCommunityPortalEntryService,
  getCommunityPortalDashboardService,
  getCommunityEventParticipantsService,
  saveCommunityPortalEntryService,
  updateCommunityProfileService,
} from "./communityPortal.js";
import { FieldValue, Timestamp } from "firebase-admin/firestore";
import { db, legacyTestDb, storageBucket } from "./firebase.js";

beforeEach(async () => {
  for (const collection of ["users", "organizations", "events", "auditLogs"]) {
    await db.recursiveDelete(db.collection(collection));
  }
  for (const collection of ["communities", "businesses"]) {
    await legacyTestDb.recursiveDelete(legacyTestDb.collection(collection));
  }
  await Promise.all([
    db.doc("users/manager-1").set({ role: "communityManager", status: "active" }),
    db.doc("organizations/community-org").set({
      name: "Kadın Girişimciler Topluluğu", university: "Akdeniz Üniversitesi",
      type: "community", status: "active", followerCount: 1, legacyTestCommunityId: "demo-toplulugu",
    }),
    db.doc("organizations/community-org/members/manager-1").set({
      userId: "manager-1", role: "manager", status: "active",
    }),
    legacyTestDb.doc("communities/demo-toplulugu").set({
      name: "Kadın Girişimciler Topluluğu", university: "Akdeniz Üniversitesi", description: "Demo",
    }),
    legacyTestDb.doc("businesses/business-1").set({ name: "Demo Kahve" }),
  ]);
});

after(async () => {
  await Promise.all([db.terminate(), legacyTestDb.terminate()]);
});

test("community dashboard returns live registration and attendance totals", async () => {
  await Promise.all([
    db.doc("organizations/community-org/followers/student-1").set({ userId: "student-1" }),
    db.doc("events/event-1").set({
      organizationId: "community-org", title: "Tanışma", description: "Demo",
      startsAt: Timestamp.fromDate(new Date("2026-10-01T15:00:00Z")),
      location: "Kampüs", status: "published", registrationCount: 1, attendanceCount: 1,
    }),
    db.doc("events/event-1/registrations/registration-1").set({
      userId: "student-1", displayName: "Öğrenci", registeredAt: 1,
    }),
    db.doc("events/event-1/checkins/registration-1").set({ userId: "student-1" }),
  ]);
  const dashboard = await getCommunityPortalDashboardService(db, legacyTestDb, "manager-1");
  assert.equal(dashboard.followerCount, 1);
  assert.equal(dashboard.entries[0]?.registrationCount, 1);
  assert.equal(dashboard.entries[0]?.attendanceCount, 1);
  assert.deepEqual(dashboard.entries[0]?.participants, []);
  const participants = await getCommunityEventParticipantsService(db, "manager-1", { eventId: "event-1" });
  assert.equal(participants.participants[0]?.displayName, "Öğrenci");
});

test("community event writes only to the canonical V2 event collection", async () => {
  await db.doc("organizations/community-org").update({ legacyTestCommunityId: FieldValue.delete() });
  const created = await saveCommunityPortalEntryService(db, legacyTestDb, "manager-1", {
    kind: "event", title: "V2 Buluşması", description: "Tek kaynak", date: "2030-10-01",
    time: "18:00", location: "Kampüs", capacity: 50, categoryId: "career-entrepreneurship",
  });
  assert.equal(created.status, "published");
  const event = await db.doc(`events/${created.entryId}`).get();
  assert.equal(event.get("organizationId"), "community-org");
  assert.equal(event.get("categoryId"), "career-entrepreneurship");
  assert.ok(event.get("startsAt") instanceof Timestamp);
  assert.equal((await legacyTestDb.doc(`communities/demo-toplulugu/entries/${created.entryId}`).get()).exists, false);
  assert.equal((await getCommunityPortalDashboardService(db, legacyTestDb, "manager-1")).entries[0]?.id, created.entryId);
  assert.equal((await getCommunityPortalDashboardService(db, legacyTestDb, "manager-1")).entries[0]?.categoryId, "career-entrepreneurship");
  const listed = (await getCommunityPortalDashboardService(db, legacyTestDb, "manager-1")).entries[0];
  assert.deepEqual([listed?.date, listed?.time, listed?.endDate, listed?.endTime], ["2030-10-01", "18:00", "2030-10-01", "20:00"]);
});

test("community events can be saved as drafts and published later", async () => {
  const input = {
    kind: "event", title: "Taslak", description: "Hazırlanıyor", date: "2030-10-01",
    time: "18:00", location: "Kampüs", capacity: 0, categoryId: "technology",
  };
  const draft = await saveCommunityPortalEntryService(db, legacyTestDb, "manager-1", { ...input, status: "draft" });
  assert.equal(draft.status, "draft");
  assert.equal((await db.doc(`events/${draft.entryId}`).get()).get("status"), "draft");
  assert.equal((await getCommunityPortalDashboardService(db, legacyTestDb, "manager-1")).entries
    .find((entry) => entry.id === draft.entryId)?.status, "draft");
  const published = await saveCommunityPortalEntryService(db, legacyTestDb, "manager-1", { ...input, entryId: draft.entryId });
  assert.equal(published.status, "published");
  await assert.rejects(
    saveCommunityPortalEntryService(db, legacyTestDb, "manager-1", { ...input, entryId: draft.entryId, status: "draft" }),
    /EVENT_ALREADY_PUBLISHED/,
  );
});

test("community manager can create a coupon and cancel it", async () => {
  const created = await saveCommunityPortalEntryService(db, legacyTestDb, "manager-1", {
    kind: "coupon", title: "Kahvede indirim", description: "Öğrencilere özel",
    date: "2026-10-31", businessId: "business-1", discountType: "percentage",
    discountValue: 20, totalLimit: 100,
  });
  assert.equal(created.status, "pending");
  const entry = await legacyTestDb.doc(`communities/demo-toplulugu/entries/${created.entryId}`).get();
  assert.equal(entry.get("status"), "pending");
  assert.equal(entry.get("location"), "Demo Kahve");
  await entry.ref.update({ imageUrl: "https://cdn.good4.test/coupon.jpg", code: "GOOD4" });
  await saveCommunityPortalEntryService(db, legacyTestDb, "manager-1", {
    entryId: created.entryId, kind: "coupon", title: "Güncel indirim", description: "Öğrencilere özel",
    date: "2026-10-31", businessId: "business-1", discountType: "percentage",
    discountValue: 25, totalLimit: 100,
  });
  const edited = await entry.ref.get();
  assert.equal(edited.get("imageUrl"), "https://cdn.good4.test/coupon.jpg");
  assert.equal(edited.get("code"), "GOOD4");
  await cancelCommunityPortalEntryService(db, legacyTestDb, "manager-1", { entryId: created.entryId });
  assert.equal((await entry.ref.get()).get("status"), "cancelled");
});

test("event summaries and participant pages are bounded and cursor traversal loses no records", async () => {
  const batch = db.batch();
  for (let i = 0; i < 105; i++) {
    const id = String(i).padStart(3, "0");
    batch.set(db.doc(`events/page-${id}`), { organizationId: "community-org", title: id, status: "published", startsAt: Timestamp.now() });
    batch.set(db.doc(`events/page-000/registrations/reg-${id}`), { userId: id, displayName: id, status: "registered" });
  }
  await batch.commit();
  const eventIds: string[] = [], participantIds: string[] = [];
  let cursor: string | null = null;
  do {
    const result = await getCommunityPortalDashboardService(db, legacyTestDb, "manager-1", { ...(cursor ? { cursor } : {}) });
    assert.ok(result.entries.length <= 50);
    assert.ok(result.entries.every((entry) => entry.participants.length === 0));
    eventIds.push(...result.entries.map((entry) => entry.id)); cursor = result.nextCursor;
  } while (cursor);
  do {
    const result = await getCommunityEventParticipantsService(db, "manager-1", { eventId: "page-000", ...(cursor ? { cursor } : {}) });
    assert.ok(result.participants.length <= 50);
    participantIds.push(...result.participants.map((item) => item.userId)); cursor = result.nextCursor;
  } while (cursor);
  assert.equal(new Set(eventIds).size, 105);
  assert.equal(new Set(participantIds).size, 105);
  await assert.rejects(getCommunityPortalDashboardService(db, legacyTestDb, "manager-1", { pageSize: 101 }), /PAGE_SIZE_INVALID/);
  // Exports take everyone in one bigger page; the page size stays bounded.
  const exported = await getCommunityEventParticipantsService(db, "manager-1", { eventId: "page-000", pageSize: 500 });
  assert.equal(exported.participants.length, 105);
  assert.equal(exported.nextCursor, null);
  for (const pageSize of [0, 501, 1.5, "all"]) {
    await assert.rejects(getCommunityEventParticipantsService(db, "manager-1", { eventId: "page-000", pageSize }), /PAGE_SIZE_INVALID/);
  }
});

const uploadedImage = (organizationId: string, file: string) =>
  `https://firebasestorage.googleapis.com/v0/b/${storageBucket.name}/o/${encodeURIComponent(`community-events/${organizationId}/${file}`)}?alt=media&token=t`;

test("community manager updates the profile with normalized Instagram and own uploads", async () => {
  const logo = uploadedImage("community-org", "logo.jpg");
  const result = await updateCommunityProfileService(db, "manager-1", {
    organizationId: "community-org", description: "  Girişimcilik buluşmaları  ",
    instagram: "https://www.instagram.com/Kadin.Girisim/?hl=tr", logoUrl: logo, coverUrl: "",
  });
  assert.deepEqual(result, {
    organizationId: "community-org", description: "Girişimcilik buluşmaları", instagram: "kadin.girisim", logoUrl: logo, coverUrl: "",
  });
  const organization = await db.doc("organizations/community-org").get();
  assert.equal(organization.get("instagram"), "kadin.girisim");
  assert.equal(organization.get("logoUrl"), logo);
  assert.equal(organization.get("name"), "Kadın Girişimciler Topluluğu");
  const audit = await db.collection("auditLogs").where("action", "==", "community.profile.update").get();
  assert.equal(audit.size, 1);
});

test("community profile keeps an existing image and rejects foreign or invalid values", async () => {
  await db.doc("organizations/community-org").update({ coverUrl: "https://example.com/admin-set.jpg" });
  const kept = await updateCommunityProfileService(db, "manager-1", {
    description: "", instagram: "@kulup", coverUrl: "https://example.com/admin-set.jpg",
  });
  assert.equal(kept.coverUrl, "https://example.com/admin-set.jpg");
  for (const input of [
    { coverUrl: "https://example.com/other.jpg" },
    { logoUrl: uploadedImage("other-org", "logo.jpg") },
    { logoUrl: uploadedImage("community-org", "nested/logo.jpg") },
    { instagram: "https://instagram.com/a/b" },
    { instagram: "bad..name" },
    { description: "x".repeat(2001) },
    { description: 5 },
  ]) {
    await assert.rejects(updateCommunityProfileService(db, "manager-1", input), (error: { code?: string }) => error.code === "invalid-argument");
  }
});

test("only the community's own manager may update its profile", async () => {
  await Promise.all([
    db.doc("users/staff-1").set({ role: "communityStaff", status: "active" }),
    db.doc("organizations/community-org/members/staff-1").set({ userId: "staff-1", role: "staff", status: "active" }),
  ]);
  await assert.rejects(updateCommunityProfileService(db, "staff-1", { description: "x" }),
    (error: { code?: string }) => error.code === "permission-denied");
  await assert.rejects(updateCommunityProfileService(db, "manager-1", { organizationId: "other-org", description: "x" }),
    (error: { code?: string }) => error.code === "permission-denied");
  const organization = await db.doc("organizations/community-org").get();
  assert.equal(organization.get("description"), undefined);
});
