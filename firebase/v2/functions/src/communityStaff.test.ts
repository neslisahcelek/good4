import assert from "node:assert/strict";
import { after, beforeEach, test } from "node:test";
import { Timestamp } from "firebase-admin/firestore";
import { db, legacyTestDb } from "./firebase.js";
import {
  acceptStaffInviteService,
  createStaffInviteService,
  listCommunityStaffService,
  removeCommunityStaffService,
} from "./communityStaff.js";

beforeEach(async () => {
  for (const collection of ["users", "organizations", "staffInvites", "auditLogs", "rateLimits"]) {
    await db.recursiveDelete(db.collection(collection));
  }
  await Promise.all([
    db.doc("users/manager-1").set({ role: "communityManager", status: "active", displayName: "Deniz" }),
    db.doc("users/student-1").set({ role: "student", status: "active", displayName: "Can" }),
    db.doc("users/student-2").set({ role: "student", status: "active", displayName: "Elif" }),
    db.doc("users/owner-1").set({ role: "businessOwner", status: "active" }),
    db.doc("organizations/community-org").set({ type: "community", status: "active", name: "Sinema Kulübü" }),
    db.doc("organizations/community-org/members/manager-1").set({ userId: "manager-1", role: "manager", status: "active" }),
  ]);
});

after(async () => {
  await Promise.all([db.terminate(), legacyTestDb.terminate()]);
});

test("an invite is single-use, stores only a hash and gives a student a staff seat", async () => {
  const invite = await createStaffInviteService(db, "manager-1", { organizationId: "community-org" });
  assert.match(invite.code, /^[2-9A-HJKMNP-Z]{4}-[2-9A-HJKMNP-Z]{4}-[2-9A-HJKMNP-Z]{4}$/);
  const stored = await db.collection("staffInvites").get();
  assert.equal(stored.size, 1);
  assert.equal(JSON.stringify(stored.docs[0]!.data()).includes(invite.code.replaceAll("-", "")), false);

  const accepted = await acceptStaffInviteService(db, "student-1", { code: invite.code.toLowerCase() });
  assert.deepEqual(accepted, { organizationId: "community-org", organizationName: "Sinema Kulübü" });
  const member = await db.doc("organizations/community-org/members/student-1").get();
  assert.equal(member.get("role"), "staff");
  assert.equal((await db.doc("users/student-1").get()).get("role"), "student");
  assert.deepEqual((await db.doc("users/student-1").get()).get("staffOrganizationIds"), ["community-org"]);
  await assert.rejects(acceptStaffInviteService(db, "student-2", { code: invite.code }), /STAFF_INVITE_INVALID/);
});

test("invites are manager-only, expire, and only students can accept", async () => {
  await db.doc("organizations/community-org/members/student-1").set({ userId: "student-1", role: "staff", status: "active" });
  await assert.rejects(createStaffInviteService(db, "student-1", { organizationId: "community-org" }), /COMMUNITY_MANAGER_REQUIRED/);
  await assert.rejects(createStaffInviteService(db, "student-2", { organizationId: "community-org" }), /COMMUNITY_MEMBERSHIP_REQUIRED/);

  const invite = await createStaffInviteService(db, "manager-1", { organizationId: "community-org" });
  await assert.rejects(acceptStaffInviteService(db, "owner-1", { code: invite.code }), /ROLE_NOT_ALLOWED/);
  await assert.rejects(acceptStaffInviteService(db, "student-1", { code: invite.code }), /ALREADY_MEMBER/);
  const [stored] = (await db.collection("staffInvites").get()).docs;
  await stored!.ref.update({ expiresAt: Timestamp.fromMillis(Date.now() - 1000) });
  await assert.rejects(acceptStaffInviteService(db, "student-2", { code: invite.code }), /STAFF_INVITE_INVALID/);
  await assert.rejects(acceptStaffInviteService(db, "student-2", { code: "AAAA-AAAA-AAA0" }), /STAFF_INVITE_INVALID/);
});

test("managers list their team and remove staff, never other managers", async () => {
  const invite = await createStaffInviteService(db, "manager-1", { organizationId: "community-org" });
  await acceptStaffInviteService(db, "student-1", { code: invite.code });
  const listed = await listCommunityStaffService(db, "manager-1", { organizationId: "community-org" });
  assert.deepEqual(listed.members, [
    { userId: "manager-1", displayName: "Deniz", role: "manager" },
    { userId: "student-1", displayName: "Can", role: "staff" },
  ]);
  await assert.rejects(listCommunityStaffService(db, "student-1", { organizationId: "community-org" }), /COMMUNITY_MANAGER_REQUIRED/);
  await assert.rejects(removeCommunityStaffService(db, "manager-1", { organizationId: "community-org", userId: "manager-1" }), /STAFF_NOT_FOUND/);
  await removeCommunityStaffService(db, "manager-1", { organizationId: "community-org", userId: "student-1" });
  assert.equal((await db.doc("organizations/community-org/members/student-1").get()).get("status"), "removed");
  assert.deepEqual((await db.doc("users/student-1").get()).get("staffOrganizationIds"), []);
  // A removed helper can be invited again.
  const again = await createStaffInviteService(db, "manager-1", { organizationId: "community-org" });
  await acceptStaffInviteService(db, "student-1", { code: again.code });
  assert.equal((await db.doc("organizations/community-org/members/student-1").get()).get("status"), "active");
});
