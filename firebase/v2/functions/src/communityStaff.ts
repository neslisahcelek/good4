import { createHash, randomInt } from "node:crypto";
import { FieldValue, Timestamp, type Firestore } from "firebase-admin/firestore";
import { HttpsError } from "firebase-functions/v2/https";
import { requireCommunityManager } from "./events.js";
import { assertRateLimit } from "./rateLimit.js";
import { requireActiveActor, requireNonEmptyString } from "./shared.js";

/**
 * Door helpers. A manager creates a one-person invite link that lives for 24 hours; a student who
 * opens it gets a staff seat in that community only (scanning tickets), and keeps their student account.
 */
export const STAFF_INVITE_TTL_MS = 24 * 60 * 60 * 1000;
const STAFF_LIMIT = 20;
// No 0/O, 1/I/L: the code is sometimes read aloud at a busy door.
const ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ";

const hash = (value: string) => createHash("sha256").update(value).digest("hex");

function documentIdOf(value: unknown, fieldName: string): string {
  const id = requireNonEmptyString(value, fieldName, 128);
  if (!/^[A-Za-z0-9_-]+$/.test(id)) throw new HttpsError("invalid-argument", `${fieldName.toUpperCase()}_INVALID`);
  return id;
}

const organizationIdOf = (value: unknown) => documentIdOf(value, "organizationId");

function normalizeCode(value: unknown): string {
  const code = requireNonEmptyString(value, "code", 32).toUpperCase().replace(/[^0-9A-Z]/g, "");
  if (code.length !== 12 || [...code].some((char) => !ALPHABET.includes(char))) {
    throw new HttpsError("invalid-argument", "STAFF_INVITE_INVALID");
  }
  return code;
}

export async function createStaffInviteService(database: Firestore, actorUid: string, input: { organizationId: unknown }) {
  const organizationId = organizationIdOf(input.organizationId);
  const raw = Array.from({ length: 12 }, () => ALPHABET[randomInt(ALPHABET.length)]).join("");
  const code = `${raw.slice(0, 4)}-${raw.slice(4, 8)}-${raw.slice(8)}`;
  const expiresAt = Timestamp.fromMillis(Date.now() + STAFF_INVITE_TTL_MS);
  // Authorize before consuming the organization-scoped rate limit so non-managers cannot exhaust the quota.
  await database.runTransaction(async (transaction) => {
    await requireCommunityManager(database, transaction, actorUid, organizationId);
  });
  // Rate limits read and write, so they get their own transaction ahead of the real one.
  await database.runTransaction((transaction) => assertRateLimit(database, transaction, { key: `staffInvites:${organizationId}`, limit: 10, windowSeconds: 3600 }));
  await database.runTransaction(async (transaction) => {
    await requireCommunityManager(database, transaction, actorUid, organizationId);
    const organization = await transaction.get(database.doc(`organizations/${organizationId}`));
    if (organization.get("type") !== "community" || organization.get("status") !== "active") {
      throw new HttpsError("failed-precondition", "COMMUNITY_NOT_ACTIVE");
    }
    // Only the hash is stored, so a database read never reveals a usable invite.
    transaction.create(database.doc(`staffInvites/${hash(raw)}`), {
      organizationId, createdBy: actorUid, status: "open", expiresAt, createdAt: FieldValue.serverTimestamp(),
    });
    transaction.create(database.collection("auditLogs").doc(), {
      action: "community.staffInviteCreated", actorUid, targetType: "organization", targetId: organizationId,
      metadata: { organizationId }, createdAt: FieldValue.serverTimestamp(),
    });
  });
  return { code, expiresAt: expiresAt.toDate().toISOString() };
}

export async function acceptStaffInviteService(database: Firestore, actorUid: string, input: { code: unknown }) {
  const raw = normalizeCode(input.code);
  const inviteRef = database.doc(`staffInvites/${hash(raw)}`);
  await database.runTransaction((transaction) => assertRateLimit(database, transaction, { key: `staffInviteAccept:${actorUid}`, limit: 10, windowSeconds: 3600 }));
  return database.runTransaction(async (transaction) => {
    await requireActiveActor(database, transaction, actorUid, ["student"]);
    const invite = await transaction.get(inviteRef);
    const expiresAt = invite.get("expiresAt");
    if (!invite.exists || invite.get("status") !== "open" || !(expiresAt instanceof Timestamp) || expiresAt.toMillis() <= Date.now()) {
      throw new HttpsError("not-found", "STAFF_INVITE_INVALID");
    }
    const organizationId = String(invite.get("organizationId"));
    const organizationRef = database.doc(`organizations/${organizationId}`);
    const memberRef = organizationRef.collection("members").doc(actorUid);
    const [organization, member, staff] = await Promise.all([
      transaction.get(organizationRef),
      transaction.get(memberRef),
      transaction.get(organizationRef.collection("members").where("role", "==", "staff").where("status", "==", "active").limit(STAFF_LIMIT)),
    ]);
    if (organization.get("type") !== "community" || organization.get("status") !== "active") {
      throw new HttpsError("failed-precondition", "COMMUNITY_NOT_ACTIVE");
    }
    if (member.get("status") === "active") throw new HttpsError("already-exists", "ALREADY_MEMBER");
    if (staff.size >= STAFF_LIMIT) throw new HttpsError("resource-exhausted", "STAFF_LIMIT_REACHED");
    transaction.set(memberRef, {
      userId: actorUid, role: "staff", status: "active", via: "invite",
      assignedBy: invite.get("createdBy"), assignedAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp(),
    });
    transaction.update(inviteRef, { status: "used", usedBy: actorUid, usedAt: FieldValue.serverTimestamp() });
    // The app reads this to find a student's gates without scanning every community.
    transaction.update(database.doc(`users/${actorUid}`), { staffOrganizationIds: FieldValue.arrayUnion(organizationId) });
    transaction.create(database.collection("auditLogs").doc(), {
      action: "community.staffJoined", actorUid, targetType: "organizationMember", targetId: `${organizationId}:${actorUid}`,
      metadata: { organizationId, invitedBy: invite.get("createdBy") }, createdAt: FieldValue.serverTimestamp(),
    });
    return { organizationId, organizationName: String(organization.get("name") ?? "") };
  });
}

export async function listCommunityStaffService(database: Firestore, actorUid: string, input: { organizationId: unknown }) {
  const organizationId = organizationIdOf(input.organizationId);
  await database.runTransaction((transaction) => requireCommunityManager(database, transaction, actorUid, organizationId));
  const members = await database.collection(`organizations/${organizationId}/members`).where("status", "==", "active").limit(50).get();
  const users = members.empty ? [] : await database.getAll(...members.docs.map((member) => database.doc(`users/${member.id}`)));
  return {
    members: members.docs.map((member, index) => ({
      userId: member.id,
      displayName: String(users[index]?.get("displayName") ?? users[index]?.get("fullName") ?? "Good4 kullanıcısı"),
      role: member.get("role") === "manager" ? "manager" : "staff",
    })).sort((a, b) => (a.role === b.role ? a.displayName.localeCompare(b.displayName, "tr") : a.role === "manager" ? -1 : 1)),
  };
}

export async function removeCommunityStaffService(
  database: Firestore, actorUid: string, input: { organizationId: unknown; userId: unknown },
) {
  const organizationId = organizationIdOf(input.organizationId);
  // Used in document paths, so a "/" must never reach them.
  const userId = documentIdOf(input.userId, "userId");
  const memberRef = database.doc(`organizations/${organizationId}/members/${userId}`);
  await database.runTransaction(async (transaction) => {
    await requireCommunityManager(database, transaction, actorUid, organizationId);
    const userRef = database.doc(`users/${userId}`);
    const [member, user] = await Promise.all([transaction.get(memberRef), transaction.get(userRef)]);
    // Managers are changed by Good4 admins only.
    if (!member.exists || member.get("role") !== "staff") throw new HttpsError("not-found", "STAFF_NOT_FOUND");
    if (user.exists) transaction.update(userRef, { staffOrganizationIds: FieldValue.arrayRemove(organizationId) });
    if (member.get("status") !== "active") return;
    transaction.update(memberRef, { status: "removed", removedBy: actorUid, updatedAt: FieldValue.serverTimestamp() });
    transaction.create(database.collection("auditLogs").doc(), {
      action: "community.staffRemoved", actorUid, targetType: "organizationMember", targetId: `${organizationId}:${userId}`,
      metadata: { organizationId }, createdAt: FieldValue.serverTimestamp(),
    });
  });
  return { removed: true };
}
