import { FieldPath, FieldValue, Timestamp, type Firestore } from "firebase-admin/firestore";
import { HttpsError } from "firebase-functions/v2/https";
import { cancelEventService, isCommunityEventImageUrl, saveEventService } from "./events.js";
import { requireActiveActor, requireNonEmptyString } from "./shared.js";

export interface CommunityContextResult {
  organizationId: string;
  organizationName: string;
  university: string;
  legacyTestCommunityId: string | null;
  membershipRole: "manager" | "staff";
  listed?: boolean;
}

export interface CommunityPortalEntry {
  id: string;
  kind: "event" | "coupon";
  title: string;
  description: string;
  date: string;
  time: string;
  endDate: string;
  endTime: string;
  location: string;
  categoryId: string;
  businessId: string;
  businessName: string;
  discountType: "percentage" | "fixed" | "freeItem";
  discountValue: number;
  capacity: number;
  totalLimit: number;
  status: "published" | "draft" | "pending" | "cancelled";
  registrationCount: number;
  attendanceCount: number;
  participants: Array<{ userId: string; displayName: string; registeredAt: string | null; checkedIn: boolean }>;
  imageUrl?: string;
  waitlistCount?: number;
  runStickerId?: string;
}

export interface CommunityPortalDashboard {
  community: {
    name: string;
    university: string;
    description: string;
    logoUrl: string;
    coverUrl: string;
    listed?: boolean;
    runCardEnabled?: boolean;
  };
  followerCount: number;
  businesses: Array<{ id: string; name: string }>;
  entries: CommunityPortalEntry[];
  nextCursor: string | null;
}

function safeId(value: unknown, fieldName: string): string {
  const id = requireNonEmptyString(value, fieldName, 128);
  if (!/^[A-Za-z0-9_-]+$/.test(id)) throw new HttpsError("invalid-argument", `${fieldName.toUpperCase()}_INVALID`);
  return id;
}

function integer(value: unknown, fallback = 0): number {
  return Number.isInteger(value) && Number(value) >= 0 ? Number(value) : fallback;
}

function dateString(value: unknown, fieldName: string): string {
  const result = requireNonEmptyString(value, fieldName, 10);
  if (!/^\d{4}-\d{2}-\d{2}$/.test(result) || Number.isNaN(new Date(`${result}T00:00:00Z`).getTime())) {
    throw new HttpsError("invalid-argument", `${fieldName.toUpperCase()}_INVALID`);
  }
  return result;
}

function instant(value: unknown): string | null {
  if (value instanceof Timestamp) return value.toDate().toISOString();
  if (typeof value === "number") return new Date(value * 1000).toISOString();
  return null;
}

function eventDateTime(value: unknown): { date: string; time: string } {
  if (!(value instanceof Timestamp)) return { date: "", time: "" };
  const parts = new Intl.DateTimeFormat("en-CA", {
    timeZone: "Europe/Istanbul", year: "numeric", month: "2-digit", day: "2-digit",
    hour: "2-digit", minute: "2-digit", hourCycle: "h23",
  }).formatToParts(value.toDate());
  const part = (type: Intl.DateTimeFormatPartTypes) => parts.find((item) => item.type === type)?.value ?? "";
  return { date: `${part("year")}-${part("month")}-${part("day")}`, time: `${part("hour")}:${part("minute")}` };
}

export async function getCommunityContextService(database: Firestore, actorUid: string): Promise<CommunityContextResult> {
  await database.runTransaction((transaction) => requireActiveActor(
    database, transaction, actorUid, ["communityManager", "communityStaff"],
  ));
  let memberships: FirebaseFirestore.QuerySnapshot;
  try {
    memberships = await database.collectionGroup("members").where("userId", "==", actorUid).limit(10).get();
  } catch (error) {
    // If collectionGroup index is building (e.g. in test environment), inspect active community orgs directly.
    const orgs = await database.collection("organizations").where("type", "==", "community").where("status", "==", "active").limit(20).get();
    for (const org of orgs.docs) {
      const member = await org.ref.collection("members").doc(actorUid).get();
      const role = member.get("role");
      if (member.exists && member.get("status") === "active" && ["manager", "staff"].includes(role)) {
        const legacyValue = String(org.get("legacyTestCommunityId") ?? "");
        return {
          organizationId: org.id,
          organizationName: String(org.get("name") ?? "Topluluk"),
          university: String(org.get("university") ?? ""),
          legacyTestCommunityId: /^[A-Za-z0-9_-]{1,128}$/.test(legacyValue) ? legacyValue : null,
          membershipRole: role as "manager" | "staff",
          listed: org.get("listed") !== false,
        };
      }
    }
    throw error;
  }
  for (const membership of memberships.docs) {
    const role = membership.get("role");
    if (membership.get("status") !== "active" || !["manager", "staff"].includes(role)) continue;
    const organizationRef = membership.ref.parent.parent;
    if (!organizationRef) continue;
    const organization = await organizationRef.get();
    if (!organization.exists || organization.get("type") !== "community" || organization.get("status") !== "active") continue;
    const legacyValue = String(organization.get("legacyTestCommunityId") ?? "");
    return {
      organizationId: organization.id,
      organizationName: String(organization.get("name") ?? "Topluluk"),
      university: String(organization.get("university") ?? ""),
      legacyTestCommunityId: /^[A-Za-z0-9_-]{1,128}$/.test(legacyValue) ? legacyValue : null,
      membershipRole: role as "manager" | "staff",
      listed: organization.get("listed") !== false,
    };
  }
  throw new HttpsError("failed-precondition", "COMMUNITY_MEMBERSHIP_NOT_FOUND");
}

export async function getCommunityPortalDashboardService(
  database: Firestore, legacyDatabase: Firestore, actorUid: string, input: Record<string, unknown> = {},
): Promise<CommunityPortalDashboard> {
  const context = await getCommunityContextService(database, actorUid);
  const organizationRef = database.doc(`organizations/${context.organizationId}`);
  const includeLegacy = input.section === "coupons";
  const pageSize = input.pageSize === undefined ? 50 : Number(input.pageSize);
  if (!Number.isInteger(pageSize) || pageSize < 1 || pageSize > 100) throw new HttpsError("invalid-argument", "PAGE_SIZE_INVALID");
  const cursor = input.cursor ? safeId(input.cursor, "cursor") : "";
  const legacyCommunityRef = includeLegacy && context.legacyTestCommunityId
    ? legacyDatabase.doc(`communities/${context.legacyTestCommunityId}`) : null;
  let eventsQuery = database.collection("events").where("organizationId", "==", context.organizationId).orderBy(FieldPath.documentId()).limit(pageSize);
  if (cursor) eventsQuery = eventsQuery.startAfter(cursor);
  let couponsQuery = legacyCommunityRef?.collection("entries").where("kind", "==", "coupon").orderBy(FieldPath.documentId()).limit(pageSize);
  if (cursor && couponsQuery) couponsQuery = couponsQuery.startAfter(cursor);
  const [organization, eventsSnapshot, legacyCommunity, legacyEntriesSnapshot, businessesSnapshot] = await Promise.all([
    organizationRef.get(), includeLegacy ? Promise.resolve(null) : eventsQuery.get(),
    legacyCommunityRef?.get() ?? Promise.resolve(null),
    couponsQuery?.get() ?? Promise.resolve(null),
    includeLegacy ? legacyDatabase.collection("businesses").limit(100).get() : Promise.resolve(null),
  ]);
  if (!organization.exists) throw new HttpsError("not-found", "COMMUNITY_NOT_FOUND");
  const businessNames = new Map((businessesSnapshot?.docs ?? []).map((item) => [item.id, String(item.get("name") ?? "İşletme")]));
  const eventEntries = (eventsSnapshot?.docs ?? []).map((entry): CommunityPortalEntry => {
    const dateTime = eventDateTime(entry.get("startsAt"));
    const end = eventDateTime(entry.get("endsAt"));
    return {
      id: entry.id, kind: "event", title: String(entry.get("title") ?? ""),
      description: String(entry.get("description") ?? ""), date: dateTime.date, time: dateTime.time,
      endDate: end.date, endTime: end.time,
      location: String(entry.get("location") ?? ""), businessId: "", businessName: "",
      categoryId: String(entry.get("categoryId") ?? ""),
      discountType: "percentage", discountValue: 0, capacity: integer(entry.get("capacity")), totalLimit: 0,
      status: entry.get("status") === "cancelled" ? "cancelled" : entry.get("status") === "draft" ? "draft" : "published",
      registrationCount: integer(entry.get("registrationCount")),
      attendanceCount: integer(entry.get("attendanceCount")), participants: [],
      imageUrl: String(entry.get("imageUrl") ?? ""), waitlistCount: integer(entry.get("waitlistCount")),
      runStickerId: String(entry.get("runStickerId") ?? ""),
    };
  });
  const couponEntries: CommunityPortalEntry[] = (legacyEntriesSnapshot?.docs ?? []).map((entry) => {
    const statusValue = entry.get("status");
    const status = statusValue === "cancelled" || statusValue === "pending" ? statusValue : "published";
    const discountTypeValue = entry.get("discountType");
    const discountType = discountTypeValue === "fixed" || discountTypeValue === "freeItem" ? discountTypeValue : "percentage";
    const businessId = String(entry.get("businessId") ?? "");
    return {
      id: entry.id, kind: "coupon", title: String(entry.get("title") ?? ""),
      description: String(entry.get("description") ?? ""), date: String(entry.get("date") ?? ""), time: "",
      endDate: "", endTime: "",
      location: String(entry.get("location") ?? ""), businessId, businessName: businessNames.get(businessId) ?? "",
      categoryId: "",
      discountType, discountValue: integer(entry.get("discountValue")), capacity: 0,
      totalLimit: integer(entry.get("totalLimit")), status, registrationCount: 0, attendanceCount: 0, participants: [],
    };
  });
  const entries = [...eventEntries, ...couponEntries];
  return {
    community: {
      name: String(organization.get("name") ?? legacyCommunity?.get("name") ?? context.organizationName),
      university: String(organization.get("university") ?? legacyCommunity?.get("university") ?? context.university),
      description: String(organization.get("description") ?? legacyCommunity?.get("description") ?? ""),
      logoUrl: String(organization.get("logoUrl") ?? legacyCommunity?.get("logoUrl") ?? ""),
      coverUrl: String(organization.get("coverUrl") ?? legacyCommunity?.get("coverUrl") ?? ""),
      listed: organization.get("listed") !== false,
      runCardEnabled: organization.get("runCardEnabled") === true,
    },
    followerCount: integer(organization.get("followerCount")),
    nextCursor: (includeLegacy ? legacyEntriesSnapshot : eventsSnapshot)?.size === pageSize
      ? (includeLegacy ? legacyEntriesSnapshot : eventsSnapshot)!.docs.at(-1)!.id : null,
    businesses: (businessesSnapshot?.docs ?? []).map((item) => ({ id: item.id, name: businessNames.get(item.id) ?? "İşletme" }))
      .sort((a, b) => a.name.localeCompare(b.name, "tr")),
    entries: entries.sort((a, b) => `${b.date}${b.time}`.localeCompare(`${a.date}${a.time}`)),
  };
}

export async function saveCommunityPortalEntryService(
  database: Firestore, legacyDatabase: Firestore, actorUid: string, input: Record<string, unknown>,
): Promise<{ entryId: string; status: "published" | "draft" | "pending" }> {
  const context = await getCommunityContextService(database, actorUid);
  if (context.membershipRole !== "manager") throw new HttpsError("permission-denied", "COMMUNITY_MANAGER_REQUIRED");
  const kind = input.kind === "coupon" ? "coupon" : input.kind === "event" ? "event" : null;
  if (!kind) throw new HttpsError("invalid-argument", "ENTRY_KIND_INVALID");
  if (kind === "event") {
    const result = await saveEventService(database, actorUid, context.organizationId, {
      eventId: input.entryId, title: input.title, description: input.description,
      date: input.date, time: input.time, endDate: input.endDate, endTime: input.endTime,
      location: input.location, capacity: input.capacity,
      status: input.status === "draft" ? "draft" : "published", imageUrl: input.imageUrl,
      categoryId: input.categoryId, runStickerId: input.runStickerId,
    });
    return { entryId: result.eventId, status: result.status === "draft" ? "draft" : "published" };
  }
  if (!context.legacyTestCommunityId) throw new HttpsError("failed-precondition", "LEGACY_COUPON_NOT_LINKED");
  const entryId = typeof input.entryId === "string" && input.entryId.trim() ? safeId(input.entryId, "entryId") : "";
  const title = requireNonEmptyString(input.title, "title", 120);
  const description = requireNonEmptyString(input.description, "description", 4000);
  const date = dateString(input.date, "date");
  const businessId = safeId(input.businessId, "businessId");
  const discountType = input.discountType === "fixed" || input.discountType === "freeItem" ? input.discountType : "percentage";
  const discountValue = integer(input.discountValue, -1);
  if ((discountType === "percentage" && (discountValue < 1 || discountValue > 100))
    || (discountType === "fixed" && discountValue < 1)) {
    throw new HttpsError("invalid-argument", "DISCOUNT_VALUE_INVALID");
  }
  const business = await legacyDatabase.doc(`businesses/${businessId}`).get();
  if (!business.exists) throw new HttpsError("not-found", "BUSINESS_NOT_FOUND");
  const entries = legacyDatabase.collection(`communities/${context.legacyTestCommunityId}/entries`);
  const entryRef = entryId ? entries.doc(entryId) : entries.doc();
  const current = entryId ? await entryRef.get() : null;
  if (entryId && (!current?.exists || current.get("kind") !== kind || current.get("status") === "cancelled")) {
    throw new HttpsError("failed-precondition", "ENTRY_NOT_EDITABLE");
  }
  await entryRef.set({
    kind, title, description, date, time: "", location: String(business.get("name") ?? "İşletme"),
    imageUrl: String(current?.get("imageUrl") ?? ""), code: String(current?.get("code") ?? ""), businessId,
    discountType, discountValue, capacity: 0, totalLimit: integer(input.totalLimit),
    perUserLimit: 1, status: "pending",
  });
  await database.collection("auditLogs").add({
    action: entryId ? "communityEntry.updated" : "communityEntry.created",
    actorUid, targetType: "legacyCommunityEntry", targetId: `${context.legacyTestCommunityId}:${entryRef.id}`,
    metadata: { organizationId: context.organizationId, kind, status: "pending" }, createdAt: FieldValue.serverTimestamp(),
  });
  return { entryId: entryRef.id, status: "pending" };
}

export async function cancelCommunityPortalEntryService(
  database: Firestore, legacyDatabase: Firestore, actorUid: string, input: { entryId: unknown },
): Promise<{ status: "cancelled" }> {
  const context = await getCommunityContextService(database, actorUid);
  if (context.membershipRole !== "manager") throw new HttpsError("permission-denied", "COMMUNITY_MANAGER_REQUIRED");
  const entryId = safeId(input.entryId, "entryId");
  const v2Event = await database.doc(`events/${entryId}`).get();
  if (v2Event.exists && v2Event.get("organizationId") === context.organizationId) {
    return cancelEventService(database, actorUid, context.organizationId, entryId);
  }
  if (!context.legacyTestCommunityId) throw new HttpsError("not-found", "ENTRY_NOT_FOUND");
  const entryRef = legacyDatabase.doc(`communities/${context.legacyTestCommunityId}/entries/${entryId}`);
  const entry = await entryRef.get();
  if (!entry.exists || entry.get("kind") !== "coupon") throw new HttpsError("not-found", "ENTRY_NOT_FOUND");
  if (entry.get("status") !== "cancelled") await entryRef.update({ status: "cancelled" });
  await database.collection("auditLogs").add({
    action: "communityEntry.cancelled", actorUid, targetType: "legacyCommunityEntry",
    targetId: `${context.legacyTestCommunityId}:${entryId}`,
    metadata: { organizationId: context.organizationId }, createdAt: FieldValue.serverTimestamp(),
  });
  return { status: "cancelled" };
}

export const PARTICIPANT_EXPORT_PAGE = 500;

export async function getCommunityEventParticipantsService(database: Firestore, actorUid: string, input: Record<string, unknown>) {
  const context = await getCommunityContextService(database, actorUid);
  const eventId = safeId(input.eventId, "eventId");
  const event = await database.doc(`events/${eventId}`).get();
  if (event.get("organizationId") !== context.organizationId) throw new HttpsError("permission-denied", "EVENT_ACCESS_DENIED");
  // The screen pages by 50; an export may ask for bigger pages so a large event fits in a few calls.
  const pageSize = input.pageSize === undefined ? 50 : Number(input.pageSize);
  if (!Number.isInteger(pageSize) || pageSize < 1 || pageSize > PARTICIPANT_EXPORT_PAGE) throw new HttpsError("invalid-argument", "PAGE_SIZE_INVALID");
  let query = event.ref.collection("registrations").orderBy(FieldPath.documentId()).limit(pageSize);
  if (input.cursor) query = query.startAfter(safeId(input.cursor, "cursor"));
  const registrations = await query.get();
  const checkins = registrations.empty ? [] : await database.getAll(...registrations.docs.map((item) => event.ref.collection("checkins").doc(item.id)));
  const arrivals = new Map(checkins.filter((item) => item.exists).map((item) => [item.id, item]));
  return { participants: registrations.docs.map((item) => {
    const checkin = arrivals.get(item.id);
    return { id: item.id, userId: String(item.get("userId") ?? ""),
      displayName: String(item.get("displayName") ?? "Good4 öğrencisi"), registeredAt: instant(item.get("registeredAt")), checkedIn: Boolean(checkin),
      checkedInAt: checkin ? instant(checkin.get("checkedInAt")) : null,
      method: checkin ? (checkin.get("method") === "manual" ? "manual" : "qr") : null,
      reason: checkin?.get("method") === "manual" ? String(checkin.get("reason") ?? "") : null,
      checkedInByMe: checkin?.get("checkedInBy") === actorUid };
  }),
    nextCursor: registrations.size === pageSize ? registrations.docs.at(-1)!.id : null };
}

const INSTAGRAM_USERNAME = /^[a-z0-9._]{1,30}$/;
const INSTAGRAM_LINK = /^(?:https?:\/\/)?(?:www\.|m\.)?(?:instagram\.com|instagr\.am)\//i;

/** Mirrors the app's InstagramHandle: "@kulup", "kulup" or a profile link become "kulup"; "" clears it. */
export function normalizeInstagramHandle(value: unknown): string {
  if (value === undefined || value === null) return "";
  if (typeof value !== "string" || value.length > 200) throw new HttpsError("invalid-argument", "INSTAGRAM_INVALID");
  let handle = value.trim();
  if (!handle) return "";
  if (INSTAGRAM_LINK.test(handle)) {
    handle = handle.replace(INSTAGRAM_LINK, "").split("?")[0]!.split("#")[0]!.replace(/\/+$/, "");
    if (handle.includes("/")) throw new HttpsError("invalid-argument", "INSTAGRAM_INVALID");
  }
  handle = handle.replace(/^@/, "").toLowerCase();
  if (!INSTAGRAM_USERNAME.test(handle) || handle.startsWith(".") || handle.endsWith(".") || handle.includes("..")) {
    throw new HttpsError("invalid-argument", "INSTAGRAM_INVALID");
  }
  return handle;
}

/** A profile image may stay as it is, be removed, or point at an image this community uploaded. */
function profileImageUrl(value: unknown, current: string, organizationId: string): string {
  if (value === undefined || value === null) return current;
  if (typeof value !== "string" || value.length > 2048) throw new HttpsError("invalid-argument", "PROFILE_IMAGE_INVALID");
  const url = value.trim();
  if (!url || url === current) return url;
  if (!isCommunityEventImageUrl(url, organizationId)) throw new HttpsError("invalid-argument", "PROFILE_IMAGE_INVALID");
  return url;
}

/**
 * The community's own profile: description, Instagram, logo and cover. Name, university and
 * listing stay with Good4 admins. Only the community's manager may change it.
 */
export async function updateCommunityProfileService(
  database: Firestore, actorUid: string, input: Record<string, unknown>,
): Promise<{ organizationId: string; description: string; instagram: string; logoUrl: string; coverUrl: string }> {
  const context = await getCommunityContextService(database, actorUid);
  if (context.membershipRole !== "manager") throw new HttpsError("permission-denied", "COMMUNITY_MANAGER_REQUIRED");
  if (input.organizationId !== undefined && input.organizationId !== context.organizationId) {
    throw new HttpsError("permission-denied", "COMMUNITY_MANAGER_REQUIRED");
  }
  const rawDescription = input.description ?? "";
  if (typeof rawDescription !== "string") throw new HttpsError("invalid-argument", "DESCRIPTION_INVALID");
  const description = rawDescription.trim();
  if (description.length > 2000) throw new HttpsError("invalid-argument", "DESCRIPTION_TOO_LONG");
  const instagram = normalizeInstagramHandle(input.instagram);
  const organizationRef = database.doc(`organizations/${context.organizationId}`);
  return database.runTransaction(async (transaction) => {
    const organization = await transaction.get(organizationRef);
    if (!organization.exists || organization.get("type") !== "community" || organization.get("status") !== "active") {
      throw new HttpsError("failed-precondition", "COMMUNITY_NOT_ACTIVE");
    }
    const logoUrl = profileImageUrl(input.logoUrl, String(organization.get("logoUrl") ?? ""), context.organizationId);
    const coverUrl = profileImageUrl(input.coverUrl, String(organization.get("coverUrl") ?? ""), context.organizationId);
    transaction.update(organizationRef, { description, instagram, logoUrl, coverUrl, updatedAt: FieldValue.serverTimestamp() });
    transaction.create(database.collection("auditLogs").doc(), {
      action: "community.profile.update", actorUid, targetType: "organization", targetId: context.organizationId,
      metadata: { fields: ["description", "instagram", "logoUrl", "coverUrl"] }, createdAt: FieldValue.serverTimestamp(),
    });
    return { organizationId: context.organizationId, description, instagram, logoUrl, coverUrl };
  });
}
