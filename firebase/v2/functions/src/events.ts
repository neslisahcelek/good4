import { randomUUID } from "node:crypto";
import {
  FieldValue,
  Timestamp,
  type DocumentSnapshot,
  type Firestore,
  type Transaction,
} from "firebase-admin/firestore";
import { HttpsError } from "firebase-functions/v2/https";
import { requireActiveActor, requireNonEmptyString } from "./shared.js";
import { enqueueNotification, notificationsEnabled } from "./notifications.js";
import { EVENT_CATEGORIES, type EventCategoryId } from "./eventCategories.js";
import { storageBucket } from "./firebase.js";
import { isRunStickerId } from "./runStickers.js";

export function isCommunityEventImageUrl(value: string, organizationId: string): boolean {
  try {
    const url = new URL(value);
    const storagePath = `/v0/b/${storageBucket.name}/o/`;
    if (url.origin !== "https://firebasestorage.googleapis.com" || url.username || url.password
        || url.hash || !url.pathname.startsWith(storagePath)) return false;
    const objectName = decodeURIComponent(url.pathname.slice(storagePath.length));
    const prefix = `community-events/${organizationId}/`;
    if (!objectName.startsWith(prefix)) return false;
    const fileName = objectName.slice(prefix.length);
    return fileName.length > 0 && !fileName.includes("/") && fileName !== "." && fileName !== "..";
  } catch {
    return false;
  }
}

export const EVENT_STATUSES = ["draft", "published", "cancelled", "completed"] as const;
export type EventStatus = (typeof EVENT_STATUSES)[number];

function safeId(value: unknown, fieldName: string): string {
  const id = requireNonEmptyString(value, fieldName, 128);
  if (!/^[A-Za-z0-9_-]+$/.test(id)) {
    throw new HttpsError("invalid-argument", `${fieldName.toUpperCase()}_INVALID`);
  }
  return id;
}

function nonNegativeInteger(value: unknown, fieldName: string): number {
  if (!Number.isInteger(value) || Number(value) < 0) {
    throw new HttpsError("invalid-argument", `${fieldName.toUpperCase()}_INVALID`);
  }
  return Number(value);
}

function eventStatus(value: unknown): EventStatus {
  if (typeof value === "string" && EVENT_STATUSES.includes(value as EventStatus)) {
    return value as EventStatus;
  }
  return "published";
}

const MANUAL_REASONS = ["phone", "student_id", "list"] as const;
type ManualReason = (typeof MANUAL_REASONS)[number];
/** A wrong scan can be taken back by the same gatekeeper for a short while; after that it stands. */
export const CHECKIN_UNDO_WINDOW_MS = 10 * 60 * 1000;
const SEAT_ALERT_WINDOW_MS = 10 * 60 * 1000;
const EVENT_MESSAGE_LIMIT = 280;
const EVENT_MESSAGES_PER_DAY = 3;
const WAITLIST_LIMIT = 500;
/** The door opens a while before the start and closes a while after the end; nobody is admitted days ahead or afterwards. */
export const CHECKIN_OPENS_BEFORE_MS = 2 * 60 * 60 * 1000;
export const CHECKIN_CLOSES_AFTER_MS = 2 * 60 * 60 * 1000;

const DEFAULT_EVENT_DURATION_MS = 2 * 60 * 60 * 1000;
const MAX_EVENT_DURATION_MS = 14 * 24 * 60 * 60 * 1000;
// A start picked a moment ago must survive the round trip to the server.
const EVENT_START_GRACE_MS = 5 * 60 * 1000;

function istanbulTimestamp(dateValue: unknown, timeValue: unknown, dateField = "date", timeField = "time"): Timestamp {
  const date = requireNonEmptyString(dateValue, dateField, 10);
  const time = requireNonEmptyString(timeValue, timeField, 5);
  if (!/^\d{4}-\d{2}-\d{2}$/.test(date) || !/^([01]\d|2[0-3]):[0-5]\d$/.test(time)) {
    throw new HttpsError("invalid-argument", "EVENT_DATE_TIME_INVALID");
  }
  const parsed = new Date(`${date}T${time}:00+03:00`);
  if (Number.isNaN(parsed.getTime())) {
    throw new HttpsError("invalid-argument", "EVENT_DATE_TIME_INVALID");
  }
  return Timestamp.fromDate(parsed);
}

async function requireCommunityMembership(
  database: Firestore,
  transaction: Transaction,
  actorUid: string,
  organizationId: string,
): Promise<"manager" | "staff"> {
  // Door helpers invited by a manager keep their student account; they only get the staff seat.
  const actor = await requireActiveActor(database, transaction, actorUid, ["communityManager", "communityStaff", "student"]);
  const membership = await transaction.get(
    database.doc(`organizations/${organizationId}/members/${actorUid}`),
  );
  const role = membership.get("role");
  if (!membership.exists || membership.get("status") !== "active" || !["manager", "staff"].includes(role)
    || (actor.role === "student" && role !== "staff")) {
    throw new HttpsError("permission-denied", "COMMUNITY_MEMBERSHIP_REQUIRED");
  }
  return role as "manager" | "staff";
}

export async function requireCommunityManager(database: Firestore, transaction: Transaction, actorUid: string, organizationId: string) {
  if (await requireCommunityMembership(database, transaction, actorUid, organizationId) !== "manager") {
    throw new HttpsError("permission-denied", "COMMUNITY_MANAGER_REQUIRED");
  }
}

export interface SaveEventInput {
  eventId?: unknown;
  title: unknown;
  description: unknown;
  date: unknown;
  time: unknown;
  /** Optional; without it a new event lasts two hours and an edit keeps its duration. */
  endDate?: unknown;
  endTime?: unknown;
  location: unknown;
  capacity?: unknown;
  status?: unknown;
  imageUrl?: unknown;
  categoryId?: unknown;
  /** What attendees earn, in communities with the run card. Absent keeps the saved one. */
  runStickerId?: unknown;
}

export async function saveEventService(
  database: Firestore,
  actorUid: string,
  organizationId: string,
  input: SaveEventInput,
): Promise<{ eventId: string; status: EventStatus }> {
  const eventId = typeof input.eventId === "string" && input.eventId.trim()
    ? safeId(input.eventId, "eventId")
    : "";
  const title = requireNonEmptyString(input.title, "title", 120);
  const description = requireNonEmptyString(input.description, "description", 4000);
  const startsAt = istanbulTimestamp(input.date, input.time);
  const requestedEndsAt = input.endDate === undefined && input.endTime === undefined
    ? null
    : istanbulTimestamp(input.endDate, input.endTime, "endDate", "endTime");
  const location = requireNonEmptyString(input.location, "location", 200);
  const capacity = nonNegativeInteger(input.capacity ?? 0, "capacity");
  const status = eventStatus(input.status);
  // Absence is accepted for older clients. Explicit empty/unknown values are invalid.
  const categoryId = input.categoryId === undefined ? undefined : input.categoryId;
  if (categoryId !== undefined && !EVENT_CATEGORIES.some((category) => category.id === categoryId)) {
    throw new HttpsError("invalid-argument", "EVENT_CATEGORY_INVALID");
  }
  const runStickerId = input.runStickerId;
  if (runStickerId !== undefined && !isRunStickerId(runStickerId)) {
    throw new HttpsError("invalid-argument", "RUN_STICKER_INVALID");
  }
  if (input.imageUrl !== undefined && typeof input.imageUrl !== "string") {
    throw new HttpsError("invalid-argument", "IMAGE_URL_INVALID");
  }
  const requestedImageUrl = typeof input.imageUrl === "string" ? input.imageUrl.trim() : null;
  const eventRef = eventId ? database.doc(`events/${eventId}`) : database.collection("events").doc();

  await database.runTransaction(async (transaction) => {
    const membershipRole = await requireCommunityMembership(database, transaction, actorUid, organizationId);
    if (membershipRole !== "manager") {
      throw new HttpsError("permission-denied", "COMMUNITY_MANAGER_REQUIRED");
    }
    const organization = await transaction.get(database.doc(`organizations/${organizationId}`));
    if (!organization.exists || organization.get("type") !== "community" || organization.get("status") !== "active") {
      throw new HttpsError("failed-precondition", "COMMUNITY_NOT_ACTIVE");
    }
    const current = eventId ? await transaction.get(eventRef) : null;
    if (eventId && (!current?.exists || current.get("organizationId") !== organizationId)) {
      throw new HttpsError("not-found", "EVENT_NOT_FOUND");
    }
    if (current?.get("status") === "cancelled") {
      throw new HttpsError("failed-precondition", "EVENT_NOT_EDITABLE");
    }
    // Students may already hold tickets for a published event, so it cannot quietly become a draft.
    if (status === "draft" && current?.exists && current.get("status") !== "draft") {
      throw new HttpsError("failed-precondition", "EVENT_ALREADY_PUBLISHED");
    }
    const currentStartsAt = current?.get("startsAt");
    const currentEndsAt = current?.get("endsAt");
    const startChanged = !(currentStartsAt instanceof Timestamp) || !currentStartsAt.isEqual(startsAt);
    const publishingDraft = status === "published" && current?.get("status") === "draft";
    if ((startChanged || publishingDraft) && startsAt.toMillis() < Date.now() - EVENT_START_GRACE_MS) {
      throw new HttpsError("invalid-argument", "EVENT_START_IN_PAST");
    }
    const keptDuration = currentStartsAt instanceof Timestamp && currentEndsAt instanceof Timestamp
      ? currentEndsAt.toMillis() - currentStartsAt.toMillis()
      : DEFAULT_EVENT_DURATION_MS;
    const endsAt = requestedEndsAt ?? Timestamp.fromMillis(startsAt.toMillis() + keptDuration);
    if (endsAt.toMillis() <= startsAt.toMillis()) {
      throw new HttpsError("invalid-argument", "EVENT_END_BEFORE_START");
    }
    if (endsAt.toMillis() - startsAt.toMillis() > MAX_EVENT_DURATION_MS) {
      throw new HttpsError("invalid-argument", "EVENT_DURATION_TOO_LONG");
    }
    const imageUrl = requestedImageUrl ?? String(current?.get("imageUrl") ?? "");
    // Keep existing covers editable, including URLs created before callable uploads.
    if (imageUrl && imageUrl !== current?.get("imageUrl") && !isCommunityEventImageUrl(imageUrl, organizationId)) {
      throw new HttpsError("invalid-argument", "IMAGE_URL_INVALID");
    }
    const savedCategoryId = categoryId ?? current?.get("categoryId");
    const currentRunStickerId = current?.get("runStickerId");
    if (runStickerId !== undefined && runStickerId !== currentRunStickerId && organization.get("runCardEnabled") !== true) {
      throw new HttpsError("failed-precondition", "RUN_CARD_NOT_ENABLED");
    }
    const savedRunStickerId = runStickerId ?? currentRunStickerId;
    const auditRef = database.collection("auditLogs").doc();
    if (notificationsEnabled() && status === "published" && startsAt.toMillis() > Date.now()) {
      const firstPublication = !current?.exists || current.get("status") === "draft";
      const changed = current?.get("status") === "published" && (
        (current.get("startsAt") as Timestamp | undefined)?.toMillis() !== startsAt.toMillis()
        || current.get("location") !== location
      );
      if (firstPublication || changed) enqueueNotification(database, transaction, `event_${eventRef.id}_${randomUUID()}`, {
        kind: firstPublication ? "eventPublished" : "eventChanged",
        title: firstPublication ? "Takip ettiğin toplulukta yeni etkinlik" : "Etkinlik bilgileri güncellendi",
        body: `${title} · ${String(input.date)} ${String(input.time)} · ${location}`,
        organizationId, eventId: eventRef.id, startsAt: startsAt.seconds,
        audience: firstPublication ? "followers" : "registrations", actorUid,
      });
    }
    transaction.set(eventRef, {
      organizationId,
      title,
      description,
      startsAt,
      endsAt,
      timezone: "Europe/Istanbul",
      location,
      imageUrl,
      ...(savedCategoryId !== undefined ? { categoryId: savedCategoryId as EventCategoryId } : {}),
      ...(isRunStickerId(savedRunStickerId) ? { runStickerId: savedRunStickerId } : {}),
      capacity,
      registrationCount: Number(current?.get("registrationCount") ?? 0),
      attendanceCount: Number(current?.get("attendanceCount") ?? 0),
      waitlistCount: Number(current?.get("waitlistCount") ?? 0),
      status,
      createdAt: current?.get("createdAt") ?? FieldValue.serverTimestamp(),
      createdBy: current?.get("createdBy") ?? actorUid,
      updatedAt: FieldValue.serverTimestamp(),
      ...(notificationsEnabled() && status === "published" && startsAt.toMillis() > Date.now()
        && (!current?.get("startsAt") || (current.get("startsAt") as Timestamp).toMillis() !== startsAt.toMillis() || !current.get("notificationReminderEnrolled"))
        ? { notificationReminderAt: Timestamp.fromMillis(Math.max(Date.now(), startsAt.toMillis() - 3600000)), notificationReminderEnrolled: true }
        : {}),
    });
    transaction.create(auditRef, {
      action: eventId ? "event.updated" : "event.created",
      actorUid,
      targetType: "event",
      targetId: eventRef.id,
      metadata: { organizationId, status },
      createdAt: FieldValue.serverTimestamp(),
    });
  });

  return { eventId: eventRef.id, status };
}

export async function cancelEventService(
  database: Firestore,
  actorUid: string,
  organizationId: string,
  eventIdValue: unknown,
): Promise<{ status: "cancelled" }> {
  const eventId = safeId(eventIdValue, "eventId");
  const eventRef = database.doc(`events/${eventId}`);
  await database.runTransaction(async (transaction) => {
    const membershipRole = await requireCommunityMembership(database, transaction, actorUid, organizationId);
    if (membershipRole !== "manager") {
      throw new HttpsError("permission-denied", "COMMUNITY_MANAGER_REQUIRED");
    }
    const event = await transaction.get(eventRef);
    if (!event.exists || event.get("organizationId") !== organizationId) {
      throw new HttpsError("not-found", "EVENT_NOT_FOUND");
    }
    if (event.get("status") !== "cancelled") {
      if (notificationsEnabled() && event.get("status") === "published") enqueueNotification(database, transaction, `cancel_${eventId}_${randomUUID()}`, {
        kind: "eventCancelled", title: "Etkinlik iptal edildi", body: String(event.get("title") ?? ""),
        organizationId, eventId, startsAt: 0, audience: "registrations", actorUid,
      });
      transaction.update(eventRef, {
        status: "cancelled",
        notificationReminderAt: FieldValue.delete(),
        updatedAt: FieldValue.serverTimestamp(),
      });
    }
    transaction.create(database.collection("auditLogs").doc(), {
      action: "event.cancelled",
      actorUid,
      targetType: "event",
      targetId: eventId,
      metadata: { organizationId },
      createdAt: FieldValue.serverTimestamp(),
    });
  });
  return { status: "cancelled" };
}

function registrationResult(snapshot: DocumentSnapshot) {
  const registeredAt = snapshot.get("registeredAt");
  return {
    registrationId: snapshot.id,
    userId: String(snapshot.get("userId") ?? ""),
    displayName: String(snapshot.get("displayName") ?? "Good4 öğrencisi"),
    registeredAt: registeredAt instanceof Timestamp ? registeredAt.toDate().toISOString() : null,
  };
}

export async function setEventRegistrationService(
  database: Firestore,
  actorUid: string,
  input: { eventId: unknown; registered: unknown },
): Promise<{
  outcome: "registered" | "already_registered" | "unregistered" | "not_registered";
  registrationId?: string;
}> {
  const eventId = safeId(input.eventId, "eventId");
  if (typeof input.registered !== "boolean") {
    throw new HttpsError("invalid-argument", "REGISTERED_REQUIRED");
  }
  const eventRef = database.doc(`events/${eventId}`);

  return database.runTransaction(async (transaction) => {
    await requireActiveActor(database, transaction, actorUid, ["student"]);
    const event = await transaction.get(eventRef);
    if (!event.exists || event.get("status") !== "published") {
      throw new HttpsError("failed-precondition", "EVENT_NOT_OPEN");
    }
    const endsAt = event.get("endsAt");
    if (!(endsAt instanceof Timestamp) || Timestamp.now().toMillis() >= endsAt.toMillis()) {
      throw new HttpsError("failed-precondition", "EVENT_ENDED");
    }
    const existingQuery = eventRef.collection("registrations")
      .where("userId", "==", actorUid)
      .limit(1);
    const existing = await transaction.get(existingQuery);
    const current = existing.docs[0];

    if (input.registered) {
      if (current) {
        return { outcome: "already_registered" as const, registrationId: current.id };
      }
      const registrationCount = Number(event.get("registrationCount") ?? 0);
      const capacity = Number(event.get("capacity") ?? 0);
      if (capacity > 0 && registrationCount >= capacity) {
        throw new HttpsError("resource-exhausted", "EVENT_CAPACITY_REACHED");
      }
      const profile = await transaction.get(database.doc(`users/${actorUid}`));
      const waitlistRef = eventRef.collection("waitlist").doc(actorUid);
      const waiting = await transaction.get(waitlistRef);
      const registrationRef = eventRef.collection("registrations").doc(randomUUID());
      transaction.create(registrationRef, {
        eventId,
        organizationId: event.get("organizationId"),
        userId: actorUid,
        displayName: String(profile.get("displayName") ?? profile.get("fullName") ?? "Good4 öğrencisi"),
        status: "registered",
        registeredAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      });
      transaction.update(eventRef, {
        registrationCount: FieldValue.increment(1),
        ...(waiting.exists ? { waitlistCount: FieldValue.increment(-1) } : {}),
        updatedAt: FieldValue.serverTimestamp(),
      });
      if (waiting.exists) transaction.delete(waitlistRef);
      transaction.create(database.collection("auditLogs").doc(), {
        action: "event.registered",
        actorUid,
        targetType: "eventRegistration",
        targetId: `${eventId}:${registrationRef.id}`,
        metadata: { eventId, organizationId: event.get("organizationId") },
        createdAt: FieldValue.serverTimestamp(),
      });
      return { outcome: "registered" as const, registrationId: registrationRef.id };
    }

    if (!current) return { outcome: "not_registered" as const };
    const checkin = await transaction.get(eventRef.collection("checkins").doc(current.id));
    if (checkin.exists) {
      throw new HttpsError("failed-precondition", "CHECKED_IN_REGISTRATION_LOCKED");
    }
    const capacity = Number(event.get("capacity") ?? 0);
    const wasFull = capacity > 0 && Number(event.get("registrationCount") ?? 0) >= capacity;
    const anyoneWaiting = wasFull ? !(await transaction.get(eventRef.collection("waitlist").limit(1))).empty : false;
    // One alert per event per 10 minutes; the first waiter to register takes the seat.
    const seatJobRef = database.doc(`notificationJobs/seat_${eventId}_${Math.floor(Date.now() / SEAT_ALERT_WINDOW_MS)}`);
    const seatJob = anyoneWaiting && notificationsEnabled() ? await transaction.get(seatJobRef) : null;
    transaction.delete(current.ref);
    transaction.update(eventRef, {
      registrationCount: FieldValue.increment(-1),
      updatedAt: FieldValue.serverTimestamp(),
    });
    if (seatJob && !seatJob.exists) enqueueNotification(database, transaction, seatJobRef.id, {
      kind: "eventSeatOpened", title: "Beklediğin etkinlikte yer açıldı",
      body: `${String(event.get("title") ?? "")} · İlk kayıt olan yeri alır.`,
      organizationId: String(event.get("organizationId") ?? ""), eventId, startsAt: 0, audience: "waitlist", actorUid: "system",
    });
    transaction.create(database.collection("auditLogs").doc(), {
      action: "event.unregistered",
      actorUid,
      targetType: "eventRegistration",
      targetId: `${eventId}:${current.id}`,
      metadata: { eventId, organizationId: event.get("organizationId") },
      createdAt: FieldValue.serverTimestamp(),
    });
    return { outcome: "unregistered" as const };
  });
}

export async function recordEventAttendanceService(
  database: Firestore,
  actorUid: string,
  input: { eventId: unknown; registrationId?: unknown; userId?: unknown; undo?: unknown; method?: unknown; reason?: unknown },
): Promise<{ changed: boolean; registrationId: string; userId: string }> {
  const eventId = safeId(input.eventId, "eventId");
  const requestedRegistrationId = typeof input.registrationId === "string" && input.registrationId.trim()
    ? safeId(input.registrationId, "registrationId")
    : "";
  const requestedUserId = typeof input.userId === "string" && input.userId.trim()
    ? safeId(input.userId, "userId")
    : "";
  // Attendance is tied to a registration: a scanned ticket, or a gatekeeper's manual entry with a
  // reason for a registered student whose ticket can't be shown. Nobody unregistered can be marked present.
  if (!requestedRegistrationId) {
    throw new HttpsError("invalid-argument", requestedUserId ? "TICKET_REQUIRED" : "REGISTRATION_ID_REQUIRED");
  }
  const method = input.method === undefined || input.method === "qr" ? "qr" : input.method === "manual" ? "manual" : null;
  if (!method) throw new HttpsError("invalid-argument", "METHOD_INVALID");
  const reason = method === "manual" ? input.reason : undefined;
  if (method === "manual" && !MANUAL_REASONS.includes(reason as ManualReason)) {
    throw new HttpsError("invalid-argument", "MANUAL_REASON_REQUIRED");
  }
  const eventRef = database.doc(`events/${eventId}`);
  if (input.undo === true) return undoAttendance(database, actorUid, eventRef, requestedRegistrationId);

  return database.runTransaction(async (transaction) => {
    const event = await transaction.get(eventRef);
    if (!event.exists || event.get("status") !== "published") {
      throw new HttpsError("failed-precondition", "EVENT_NOT_OPEN");
    }
    const organizationId = String(event.get("organizationId") ?? "");
    await requireCommunityMembership(database, transaction, actorUid, organizationId);
    const startsAt = event.get("startsAt");
    const endsAt = event.get("endsAt");
    const now = Date.now();
    if (!(startsAt instanceof Timestamp) || now < startsAt.toMillis() - CHECKIN_OPENS_BEFORE_MS) {
      throw new HttpsError("failed-precondition", "CHECKIN_NOT_OPEN");
    }
    const closesAt = (endsAt instanceof Timestamp ? endsAt.toMillis() : startsAt.toMillis() + DEFAULT_EVENT_DURATION_MS) + CHECKIN_CLOSES_AFTER_MS;
    if (now > closesAt) throw new HttpsError("failed-precondition", "CHECKIN_CLOSED");
    const registration = await transaction.get(eventRef.collection("registrations").doc(requestedRegistrationId));
    if (!registration.exists || registration.get("status") !== "registered") {
      throw new HttpsError("not-found", "REGISTRATION_NOT_FOUND");
    }
    if (registration.get("userId") === actorUid) {
      throw new HttpsError("permission-denied", "SELF_CHECKIN_NOT_ALLOWED");
    }
    const checkinRef = eventRef.collection("checkins").doc(registration.id);
    const checkin = await transaction.get(checkinRef);
    if (checkin.exists) {
      return { changed: false, registrationId: registration.id, userId: String(registration.get("userId")) };
    }
    transaction.create(checkinRef, {
      eventId,
      organizationId,
      registrationId: registration.id,
      userId: registration.get("userId"),
      checkedInBy: actorUid,
      checkedInAt: FieldValue.serverTimestamp(),
      method,
      ...(method === "manual" ? { reason } : {}),
    });
    transaction.update(eventRef, {
      attendanceCount: FieldValue.increment(1),
      updatedAt: FieldValue.serverTimestamp(),
    });
    transaction.create(database.collection("auditLogs").doc(), {
      action: "event.checkedIn",
      actorUid,
      targetType: "eventCheckin",
      targetId: `${eventId}:${registration.id}`,
      metadata: { eventId, organizationId, method, ...(method === "manual" ? { reason } : {}) },
      createdAt: FieldValue.serverTimestamp(),
    });
    return { changed: true, registrationId: registration.id, userId: String(registration.get("userId")) };
  });
}

export function eventRegistrationFromSnapshot(snapshot: DocumentSnapshot) {
  return registrationResult(snapshot);
}

async function undoAttendance(
  database: Firestore,
  actorUid: string,
  eventRef: FirebaseFirestore.DocumentReference,
  registrationId: string,
): Promise<{ changed: boolean; registrationId: string; userId: string }> {
  return database.runTransaction(async (transaction) => {
    const event = await transaction.get(eventRef);
    if (!event.exists || event.get("status") !== "published") {
      throw new HttpsError("failed-precondition", "EVENT_NOT_OPEN");
    }
    const organizationId = String(event.get("organizationId") ?? "");
    await requireCommunityMembership(database, transaction, actorUid, organizationId);
    const checkinRef = eventRef.collection("checkins").doc(registrationId);
    const checkin = await transaction.get(checkinRef);
    if (!checkin.exists) return { changed: false, registrationId, userId: "" };
    const checkedInAt = checkin.get("checkedInAt");
    if (checkin.get("checkedInBy") !== actorUid || !(checkedInAt instanceof Timestamp)
      || Date.now() - checkedInAt.toMillis() > CHECKIN_UNDO_WINDOW_MS) {
      throw new HttpsError("failed-precondition", "CHECKIN_UNDO_EXPIRED");
    }
    transaction.delete(checkinRef);
    transaction.update(eventRef, { attendanceCount: FieldValue.increment(-1), updatedAt: FieldValue.serverTimestamp() });
    transaction.create(database.collection("auditLogs").doc(), {
      action: "event.checkinUndone",
      actorUid,
      targetType: "eventCheckin",
      targetId: `${eventRef.id}:${registrationId}`,
      metadata: { eventId: eventRef.id, organizationId, method: checkin.get("method") ?? "qr" },
      createdAt: FieldValue.serverTimestamp(),
    });
    return { changed: true, registrationId, userId: String(checkin.get("userId") ?? "") };
  });
}

async function waitlistPosition(database: Firestore, eventId: string, joinedAt: Timestamp): Promise<number> {
  const ahead = await database.collection(`events/${eventId}/waitlist`).where("joinedAt", "<", joinedAt).count().get();
  return ahead.data().count + 1;
}

/** A full event's "notify me" list. Joining is only possible while every seat is taken. */
export async function setEventWaitlistService(
  database: Firestore,
  actorUid: string,
  input: { eventId: unknown; waiting: unknown },
): Promise<{ waiting: boolean; position: number | null }> {
  const eventId = safeId(input.eventId, "eventId");
  if (typeof input.waiting !== "boolean") throw new HttpsError("invalid-argument", "WAITING_REQUIRED");
  const eventRef = database.doc(`events/${eventId}`);
  const waitlistRef = eventRef.collection("waitlist").doc(actorUid);
  await database.runTransaction(async (transaction) => {
    await requireActiveActor(database, transaction, actorUid, ["student"]);
    const event = await transaction.get(eventRef);
    const current = await transaction.get(waitlistRef);
    if (!input.waiting) {
      if (current.exists) {
        transaction.delete(waitlistRef);
        if (event.exists) transaction.update(eventRef, { waitlistCount: FieldValue.increment(-1) });
      }
      return;
    }
    if (!event.exists || event.get("status") !== "published") throw new HttpsError("failed-precondition", "EVENT_NOT_OPEN");
    const endsAt = event.get("endsAt");
    if (!(endsAt instanceof Timestamp) || Date.now() >= endsAt.toMillis()) throw new HttpsError("failed-precondition", "EVENT_ENDED");
    if (current.exists) return;
    const capacity = Number(event.get("capacity") ?? 0);
    if (capacity <= 0 || Number(event.get("registrationCount") ?? 0) < capacity) {
      throw new HttpsError("failed-precondition", "EVENT_HAS_SEATS");
    }
    const registered = await transaction.get(eventRef.collection("registrations").where("userId", "==", actorUid).limit(1));
    if (!registered.empty) throw new HttpsError("failed-precondition", "ALREADY_REGISTERED");
    if (Number(event.get("waitlistCount") ?? 0) >= WAITLIST_LIMIT) throw new HttpsError("resource-exhausted", "WAITLIST_FULL");
    transaction.create(waitlistRef, {
      eventId, organizationId: event.get("organizationId"), userId: actorUid, joinedAt: Timestamp.now(),
    });
    transaction.update(eventRef, { waitlistCount: FieldValue.increment(1) });
  });
  return eventWaitlistStatusService(database, actorUid, { eventId });
}

export async function eventWaitlistStatusService(
  database: Firestore,
  actorUid: string,
  input: { eventId: unknown },
): Promise<{ waiting: boolean; position: number | null }> {
  const eventId = safeId(input.eventId, "eventId");
  const own = await database.doc(`events/${eventId}/waitlist/${actorUid}`).get();
  const joinedAt = own.get("joinedAt");
  if (!own.exists || !(joinedAt instanceof Timestamp)) return { waiting: false, position: null };
  return { waiting: true, position: await waitlistPosition(database, eventId, joinedAt) };
}

/**
 * A short note from the community to everyone registered: "the room changed", "doors open at 7".
 * It is kept on the event for the event page and pushed to registered students.
 */
export async function sendEventMessageService(
  database: Firestore,
  actorUid: string,
  input: { organizationId: unknown; eventId: unknown; body: unknown; requestId: unknown },
): Promise<{ messageId: string }> {
  const organizationId = safeId(input.organizationId, "organizationId");
  const eventId = safeId(input.eventId, "eventId");
  const body = requireNonEmptyString(input.body, "body", EVENT_MESSAGE_LIMIT);
  const requestId = safeId(input.requestId, "requestId");
  const eventRef = database.doc(`events/${eventId}`);
  const messageRef = eventRef.collection("messages").doc(requestId);
  const day = new Date(Date.now() + 3 * 3600000).toISOString().slice(0, 10);
  const quotaRef = eventRef.collection("messageQuotas").doc(day);
  await database.runTransaction(async (transaction) => {
    await requireCommunityManager(database, transaction, actorUid, organizationId);
    const [event, existing, quota] = await Promise.all([
      transaction.get(eventRef), transaction.get(messageRef), transaction.get(quotaRef),
    ]);
    if (!event.exists || event.get("organizationId") !== organizationId) throw new HttpsError("not-found", "EVENT_NOT_FOUND");
    if (existing.exists) {
      if (existing.get("body") !== body) throw new HttpsError("already-exists", "REQUEST_ID_REUSED");
      return;
    }
    if (event.get("status") !== "published") throw new HttpsError("failed-precondition", "EVENT_NOT_OPEN");
    const endsAt = event.get("endsAt");
    if (!(endsAt instanceof Timestamp) || Date.now() >= endsAt.toMillis()) throw new HttpsError("failed-precondition", "EVENT_ENDED");
    if (Number(quota.get("count") ?? 0) >= EVENT_MESSAGES_PER_DAY) throw new HttpsError("resource-exhausted", "EVENT_MESSAGE_LIMIT");
    // Readable by every signed-in student, so the author stays in the audit log only.
    transaction.create(messageRef, { body, organizationId, eventId, createdAt: FieldValue.serverTimestamp() });
    transaction.set(quotaRef, { count: FieldValue.increment(1) }, { merge: true });
    if (notificationsEnabled()) enqueueNotification(database, transaction, `message_${eventId}_${requestId}`, {
      kind: "eventMessage", title: String(event.get("title") ?? "Etkinlik duyurusu"), body,
      organizationId, eventId, startsAt: 0, audience: "registrations", actorUid,
    });
    transaction.create(database.collection("auditLogs").doc(), {
      action: "event.messageSent", actorUid, targetType: "event", targetId: eventId,
      metadata: { organizationId, length: body.length }, createdAt: FieldValue.serverTimestamp(),
    });
  });
  return { messageId: messageRef.id };
}

const MY_EVENTS_LIMIT = 100;
const MY_WAITLIST_LIMIT = 20;

function isoOf(value: unknown): string | null {
  return value instanceof Timestamp ? value.toDate().toISOString() : null;
}

/**
 * The student's own tickets and waitlist spots across communities, with the event details the
 * "My events" page needs. Cancelled events stay listed (students can't read those directly);
 * drafts never appear.
 */
export async function myEventsService(database: Firestore, actorUid: string) {
  const user = await database.doc(`users/${actorUid}`).get();
  if (!user.exists || user.get("status") !== "active") throw new HttpsError("permission-denied", "ACCOUNT_NOT_ACTIVE");
  if (user.get("role") !== "student") throw new HttpsError("permission-denied", "ROLE_NOT_ALLOWED");
  const [registrations, waitlist] = await Promise.all([
    database.collectionGroup("registrations").where("userId", "==", actorUid).limit(MY_EVENTS_LIMIT).get(),
    database.collectionGroup("waitlist").where("userId", "==", actorUid).limit(MY_WAITLIST_LIMIT).get(),
  ]);
  const ownEvent = (doc: DocumentSnapshot) => {
    const parent = doc.ref.parent.parent;
    return parent && parent.parent.id === "events" ? parent.id : null;
  };
  const ticketByEvent = new Map<string, string>();
  for (const doc of registrations.docs) { const id = ownEvent(doc); if (id) ticketByEvent.set(id, doc.id); }
  const waitingByEvent = new Map<string, Timestamp>();
  for (const doc of waitlist.docs) {
    const id = ownEvent(doc); const joinedAt = doc.get("joinedAt");
    if (id && !ticketByEvent.has(id) && joinedAt instanceof Timestamp) waitingByEvent.set(id, joinedAt);
  }
  const eventIds = [...ticketByEvent.keys(), ...waitingByEvent.keys()];
  if (eventIds.length === 0) return { events: [] };
  const events = (await database.getAll(...eventIds.map((id) => database.doc(`events/${id}`))))
    .filter((event) => event.exists && ["published", "cancelled"].includes(String(event.get("status"))));
  const organizationIds = [...new Set(events.map((event) => String(event.get("organizationId") ?? "")).filter(Boolean))];
  const organizations = organizationIds.length
    ? await database.getAll(...organizationIds.map((id) => database.doc(`organizations/${id}`)))
    : [];
  const names = new Map(organizations.map((org) => [org.id, String(org.get("name") ?? "")]));
  return {
    events: await Promise.all(events.map(async (event) => {
      const joinedAt = waitingByEvent.get(event.id);
      const organizationId = String(event.get("organizationId") ?? "");
      return {
        eventId: event.id,
        organizationId,
        organizationName: names.get(organizationId) ?? "",
        title: String(event.get("title") ?? ""),
        location: String(event.get("location") ?? ""),
        imageUrl: String(event.get("imageUrl") ?? ""),
        status: String(event.get("status")),
        startsAt: isoOf(event.get("startsAt")),
        endsAt: isoOf(event.get("endsAt")),
        registrationId: ticketByEvent.get(event.id) ?? null,
        waitlistPosition: joinedAt && event.get("status") === "published" ? await waitlistPosition(database, event.id, joinedAt) : null,
      };
    })),
  };
}
