import assert from "node:assert/strict";
import { after, beforeEach, test } from "node:test";
import { Timestamp } from "firebase-admin/firestore";
import { db, legacyTestDb } from "./firebase.js";
import { escapeHtml, eventIdFromPath, eventSharePageResponse, formatEventWhen } from "./eventSharePage.js";

const NOW = new Date("2026-12-07T12:00:00Z");
const POSTER = "https://firebasestorage.googleapis.com/v0/b/demo-good4-v2.appspot.com/o/community-events%2Fcommunity-org%2Fposter.jpg?alt=media";

beforeEach(async () => {
  for (const collection of ["organizations", "events"]) {
    await db.recursiveDelete(db.collection(collection));
  }
  await Promise.all([
    db.doc("organizations/community-org").set({ type: "community", status: "active", name: "Akdeniz Pazarlama Kulübü" }),
    db.doc("organizations/inactive-org").set({ type: "community", status: "inactive", name: "Kapalı" }),
    db.doc("organizations/unlisted-org").set({ type: "community", status: "active", listed: false, name: "Dahili Test Topluluğu" }),
    db.doc("events/miami").set({
      organizationId: "community-org", title: "THE MIAMI NIGHT", status: "published",
      description: "DJ performansı\nÖdüllü oyunlar", location: "Kampüs Amfi",
      imageUrl: POSTER, capacity: 200, registrationCount: 57,
      startsAt: Timestamp.fromDate(new Date("2026-12-11T17:00:00Z")),
      endsAt: Timestamp.fromDate(new Date("2026-12-11T20:30:00Z")),
      createdBy: "manager-1",
    }),
    db.doc("events/draft").set({ organizationId: "community-org", title: "Taslak", status: "draft", startsAt: Timestamp.fromDate(new Date("2026-12-11T17:00:00Z")) }),
    db.doc("events/cancelled").set({ organizationId: "community-org", title: "İptal", status: "cancelled", startsAt: Timestamp.fromDate(new Date("2026-12-11T17:00:00Z")) }),
    db.doc("events/closed-org").set({ organizationId: "inactive-org", title: "Kapalı topluluk", status: "published", startsAt: Timestamp.fromDate(new Date("2026-12-11T17:00:00Z")) }),
    db.doc("events/unlisted-org").set({ organizationId: "unlisted-org", title: "Dahili test etkinliği", status: "published", startsAt: Timestamp.fromDate(new Date("2026-12-11T17:00:00Z")) }),
    db.doc("events/past").set({
      organizationId: "community-org", title: "Geçmiş", status: "published", location: "Kütüphane",
      startsAt: Timestamp.fromDate(new Date("2026-11-01T17:00:00Z")), endsAt: Timestamp.fromDate(new Date("2026-11-01T19:00:00Z")),
    }),
    db.doc("events/xss").set({
      organizationId: "community-org", title: "<script>alert(1)</script>", status: "published",
      description: "\"><img src=x onerror=alert(1)>", location: "A&B",
      imageUrl: "javascript:alert(1)",
      startsAt: Timestamp.fromDate(new Date("2026-12-11T17:00:00Z")),
    }),
  ]);
});

after(async () => {
  await Promise.all([db.terminate(), legacyTestDb.terminate()]);
});

test("eventIdFromPath accepts only /e/{id}", () => {
  assert.equal(eventIdFromPath("/e/miami"), "miami");
  assert.equal(eventIdFromPath("/e/miami/"), "miami");
  assert.equal(eventIdFromPath("/e/"), null);
  assert.equal(eventIdFromPath("/e/a/b"), null);
  assert.equal(eventIdFromPath("/e/..%2Fusers"), null);
  assert.equal(eventIdFromPath("/e/%E0%A4%A"), null);
  assert.equal(eventIdFromPath("/x/miami"), null);
});

test("published event renders title, community, time, place and Open Graph tags without private fields", async () => {
  const result = await eventSharePageResponse(db, "/e/miami", NOW);
  assert.equal(result.status, 200);
  assert.match(result.cacheControl, /s-maxage=/);
  const html = result.html;
  assert.match(html, /<h1>THE MIAMI NIGHT<\/h1>/);
  assert.match(html, /Akdeniz Pazarlama Kulübü/);
  assert.match(html, /11 Aralık Cuma/);
  assert.match(html, /20:00 – 23:30/);
  assert.match(html, /Kampüs Amfi/);
  assert.match(html, /DJ performansı<br>Ödüllü oyunlar/);
  assert.match(html, /<meta property="og:title" content="THE MIAMI NIGHT · Akdeniz Pazarlama Kulübü">/);
  assert.ok(html.includes(`<meta property="og:image" content="${escapeHtml(POSTER)}">`));
  assert.match(html, /<meta property="og:url" content="https:\/\/good4tr\.com\/e\/miami">/);
  assert.match(html, /apps\.apple\.com/);
  assert.match(html, /play\.google\.com/);
  // The page never offers web registration and never leaks internal fields.
  assert.doesNotMatch(html, /<form|<button/i);
  assert.doesNotMatch(html, /manager-1|registrationCount|capacity|>57<|>200</);
});

test("draft, cancelled, unknown, unlisted and inactive-community events are not shown", async () => {
  for (const path of ["/e/draft", "/e/cancelled", "/e/closed-org", "/e/unlisted-org", "/e/nope", "/e/", "/"]) {
    const result = await eventSharePageResponse(db, path, NOW);
    assert.equal(result.status, 404, path);
    assert.match(result.html, /Etkinlik bulunamadı/);
    assert.match(result.html, /noindex/);
    assert.doesNotMatch(result.html, /Taslak|İptal|Kapalı topluluk|Dahili test etkinliği|Dahili Test Topluluğu/);
  }
});

test("past event says it is over and is not indexed", async () => {
  const result = await eventSharePageResponse(db, "/e/past", NOW);
  assert.equal(result.status, 200);
  assert.match(result.html, /Bu etkinlik tamamlandı/);
  assert.match(result.html, /noindex/);
  assert.doesNotMatch(result.html, /QR biletini/);
});

test("event text is escaped and unsafe image URLs are dropped", async () => {
  const { html } = await eventSharePageResponse(db, "/e/xss", NOW);
  assert.doesNotMatch(html, /<script>alert/);
  assert.doesNotMatch(html, /<img src=x/);
  assert.doesNotMatch(html, /javascript:/);
  assert.match(html, /&lt;script&gt;alert\(1\)&lt;\/script&gt;/);
  assert.match(html, /A&amp;B/);
  assert.match(html, /og:image" content="https:\/\/good4tr\.com\/good4-logo\.png"/);
});

test("formatEventWhen uses Istanbul time and spans days when needed", () => {
  const start = new Date("2026-12-11T20:00:00Z");
  assert.deepEqual(formatEventWhen(start, null), { day: "11 Aralık Cuma", time: "23:00" });
  assert.equal(formatEventWhen(start, new Date("2026-12-11T23:30:00Z")).time, "23:00 – 02:30");
  assert.equal(formatEventWhen(start, new Date("2026-12-13T10:00:00Z")).time, "23:00 – 13 Aralık 13:00");
});
