import { FieldValue, Timestamp, type Firestore } from "firebase-admin/firestore";
import { HttpsError } from "firebase-functions/v2/https";
import { requireActiveActor, requireNonEmptyString } from "./shared.js";
import { isRunStickerId, type RunStickerId } from "./runStickers.js";

// A community with the run card lets its manager pick a sticker for an event; every student whose
// entry was recorded there has that sticker. Nothing is stored per student: the card is read from
// the check-ins, so a taken-back entry or a deleted account needs no extra bookkeeping.

const MAX_REGISTRATIONS = 500;

function organizationIdFrom(value: unknown): string {
  const id = requireNonEmptyString(value, "organizationId", 128);
  if (!/^[A-Za-z0-9_-]+$/.test(id)) throw new HttpsError("invalid-argument", "ORGANIZATIONID_INVALID");
  return id;
}

/** Only Good4 admins turn the card on or off, and only for a community. */
export async function setCommunityRunCardService(
  database: Firestore,
  actorUid: string,
  input: { organizationId?: unknown; enabled?: unknown },
): Promise<{ organizationId: string; enabled: boolean }> {
  const organizationId = organizationIdFrom(input.organizationId);
  if (typeof input.enabled !== "boolean") throw new HttpsError("invalid-argument", "ENABLED_REQUIRED");
  const enabled = input.enabled;
  const organizationRef = database.doc(`organizations/${organizationId}`);
  await database.runTransaction(async (transaction) => {
    await requireActiveActor(database, transaction, actorUid, ["good4Admin"]);
    const organization = await transaction.get(organizationRef);
    if (!organization.exists || organization.get("type") !== "community") {
      throw new HttpsError("not-found", "COMMUNITY_NOT_FOUND");
    }
    if ((organization.get("runCardEnabled") === true) === enabled) return;
    transaction.update(organizationRef, { runCardEnabled: enabled, updatedAt: FieldValue.serverTimestamp() });
    transaction.create(database.collection("auditLogs").doc(), {
      action: enabled ? "community.runCardEnabled" : "community.runCardDisabled",
      actorUid,
      targetType: "organization",
      targetId: organizationId,
      metadata: { name: String(organization.get("name") ?? "") },
      createdAt: FieldValue.serverTimestamp(),
    });
  });
  return { organizationId, enabled };
}

export interface EarnedRunSummary {
  eventId: string;
  stickerId: RunStickerId;
  title: string;
  startsAt: string;
}

/** The signed-in student's runs with one community, oldest first. */
export async function myRunCardService(
  database: Firestore,
  actorUid: string,
  input: { organizationId?: unknown },
): Promise<{ enabled: boolean; runs: EarnedRunSummary[] }> {
  const organizationId = organizationIdFrom(input.organizationId);
  const [user, organization] = await Promise.all([
    database.doc(`users/${actorUid}`).get(), database.doc(`organizations/${organizationId}`).get(),
  ]);
  if (!user.exists || user.get("status") !== "active") throw new HttpsError("permission-denied", "ACCOUNT_NOT_ACTIVE");
  if (user.get("role") !== "student") throw new HttpsError("permission-denied", "ROLE_NOT_ALLOWED");
  if (!organization.exists || organization.get("type") !== "community" || organization.get("status") !== "active"
    || organization.get("runCardEnabled") !== true) {
    return { enabled: false, runs: [] };
  }

  // The (userId) collection group index on registrations already serves "my events" and account deletion.
  const registrations = (await database.collectionGroup("registrations")
    .where("userId", "==", actorUid).limit(MAX_REGISTRATIONS).get()).docs
    .filter((item) => item.get("organizationId") === organizationId && item.ref.parent.parent?.parent.id === "events");
  if (registrations.length === 0) return { enabled: true, runs: [] };

  const checkins = await database.getAll(
    ...registrations.map((item) => item.ref.parent.parent!.collection("checkins").doc(item.id)),
  );
  const attended = checkins.filter((item) => item.exists && item.get("userId") === actorUid);
  if (attended.length === 0) return { enabled: true, runs: [] };

  const events = await database.getAll(...attended.map((item) => item.ref.parent.parent!));
  const runs = events.flatMap((event) => {
    const startsAt = event.get("startsAt");
    const stickerId = event.get("runStickerId");
    if (!event.exists || event.get("organizationId") !== organizationId || !isRunStickerId(stickerId)
      || !["published", "completed"].includes(String(event.get("status"))) || !(startsAt instanceof Timestamp)) return [];
    return [{ eventId: event.id, stickerId, title: String(event.get("title") ?? ""), startsAt }];
  }).sort((a, b) => a.startsAt.toMillis() - b.startsAt.toMillis() || a.eventId.localeCompare(b.eventId));
  return { enabled: true, runs: runs.map((run) => ({ ...run, startsAt: run.startsAt.toDate().toISOString() })) };
}
