import { readFile } from 'node:fs/promises';
import { after, before, beforeEach, test } from 'node:test';
import assert from 'node:assert/strict';
import {
  assertFails,
  assertSucceeds,
  initializeTestEnvironment,
} from '@firebase/rules-unit-testing';
import {
  collection,
  collectionGroup,
  deleteDoc,
  doc,
  getDoc,
  getDocs,
  query,
  serverTimestamp,
  setDoc,
  updateDoc,
  where,
} from 'firebase/firestore';

const projectId = 'demo-good4-v2';
let testEnv;

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId,
    firestore: {
      host: '127.0.0.1',
      port: Number(process.env.FIRESTORE_EMULATOR_HOST?.split(':').at(-1) ?? 8285),
      rules: await readFile(new URL('./firestore.rules', import.meta.url), 'utf8'),
    },
  });
});

beforeEach(async () => {
  await testEnv.clearFirestore();
});

after(async () => {
  await testEnv?.cleanup();
});

async function seed(path, value) {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await setDoc(doc(context.firestore(), path), value);
  });
}

test('follower documents are self-readable but writable only through the callable', async () => {
  await seed('users/student-1', { role: 'student', status: 'active' });
  await seed('organizations/community-1', { type: 'community', status: 'active', followerCount: 1 });
  await seed('organizations/community-1/followers/student-1', { userId: 'student-1', followedAt: 1 });
  const db = testEnv.authenticatedContext('student-1').firestore();
  const own = doc(db, 'organizations/community-1/followers/student-1');
  await assertSucceeds(getDoc(own));
  await assertFails(updateDoc(own, { followedAt: serverTimestamp() }));
  await assertFails(deleteDoc(own));
  await assertFails(setDoc(doc(db, 'organizations/community-2/followers/student-1'), { userId: 'student-1', followedAt: serverTimestamp() }));
  await assertFails(updateDoc(doc(db, 'organizations/community-1'), { followerCount: 99 }));
  await assertFails(getDocs(query(collectionGroup(db, 'followers'), where('userId', '==', 'student-1'))));
  const other = testEnv.authenticatedContext('student-2').firestore();
  await assertFails(getDoc(doc(other, 'organizations/community-1/followers/student-1')));
  await assertFails(getDoc(doc(testEnv.unauthenticatedContext().firestore(), 'organizations/community-1/followers/student-1')));
});

test('event category cannot be written directly even by its manager', async () => {
  await seed('users/manager-1', { role: 'communityManager', status: 'active' });
  await seed('organizations/community-1/members/manager-1', { userId: 'manager-1', role: 'manager', status: 'active' });
  await seed('events/category-event', { organizationId: 'community-1', status: 'published', categoryId: 'technology' });
  const db = testEnv.authenticatedContext('manager-1').firestore();
  await assertSucceeds(getDoc(doc(db, 'events/category-event')));
  await assertFails(updateDoc(doc(db, 'events/category-event'), { categoryId: 'culture-arts' }));
});

test('unauthenticated users cannot read active organizations', async () => {
  await seed('organizations/community-1', {
    type: 'community',
    status: 'active',
    name: 'Test Community',
  });

  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(getDoc(doc(db, 'organizations/community-1')));
});

test('clients cannot create user profiles directly', async () => {
  const auth = { email: 'student@example.com', email_verified: true };
  const db = testEnv.authenticatedContext('student-1', auth).firestore();

  await assertFails(setDoc(doc(db, 'users/student-1'), {
    email: 'student@example.com',
    displayName: 'Student',
    role: 'student',
    status: 'active',
    university: 'Akdeniz University',
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  }));

  await assertFails(setDoc(doc(db, 'users/admin-1'), {
    email: 'student@example.com',
    displayName: 'Fake Admin',
    role: 'good4Admin',
    status: 'active',
    university: '',
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  }));
});

test('active students can update profile selections but not protected fields', async () => {
  await seed('users/student-profile-update', {
    email: 'student@example.com',
    displayName: 'Student',
    role: 'student',
    status: 'active',
    university: 'Akdeniz University',
    createdAt: 1,
    updatedAt: 1,
  });

  const db = testEnv.authenticatedContext('student-profile-update', {
    email: 'student@example.com',
    email_verified: true,
  }).firestore();

  await assertSucceeds(setDoc(doc(db, 'users/student-profile-update'), {
    fullName: 'Student Updated',
    phoneNumber: null,
    faculty: 'İktisadi ve İdari Bilimler Fakültesi',
    major: 'İşletme',
    classYear: '2. Sınıf',
    educationLevel: 'Lisans',
    updatedAt: 1,
  }, { merge: true }));

  await assertFails(setDoc(doc(db, 'users/student-profile-update'), {
    role: 'good4Admin',
    updatedAt: serverTimestamp(),
  }, { merge: true }));
});

test('profile save updates only editable fields on a server-created user', async () => {
  await seed('users/student-profile-existing', {
    email: 'student@example.com',
    displayName: 'Old Name',
    role: 'student',
    status: 'active',
    university: '',
    createdAt: 1,
    updatedAt: 1,
  });

  const db = testEnv.authenticatedContext('student-profile-existing', {
    email: 'student@example.com',
    email_verified: true,
  }).firestore();
  const user = doc(db, 'users/student-profile-existing');

  await assertFails(setDoc(user, {
    email: 'student@example.com',
    displayName: 'Can Kılınç',
    fullName: 'Can Kılınç',
    role: 'student',
    status: 'active',
    university: 'Akdeniz Üniversitesi',
    faculty: 'İktisadi ve İdari Bilimler Fakültesi',
    major: 'İşletme',
    classYear: '3. Sınıf',
    createdAt: 1,
    updatedAt: 1,
    credit: null,
  }));

  await assertSucceeds(updateDoc(user, {
    displayName: 'Can Kılınç',
    fullName: 'Can Kılınç',
    university: 'Akdeniz Üniversitesi',
    faculty: 'İktisadi ve İdari Bilimler Fakültesi',
    major: 'İşletme',
    classYear: '3. Sınıf',
  }));

  const stored = (await getDoc(user)).data();
  assert.equal(stored.email, 'student@example.com');
  assert.equal(stored.role, 'student');
  assert.equal(stored.status, 'active');
  assert.equal(stored.credit, undefined);
  assert.equal(stored.classYear, '3. Sınıf');
});

test('active organization members can read their organization', async () => {
  await seed('users/manager-1', {
    role: 'communityManager',
    status: 'active',
  });
  await seed('organizations/community-1', {
    type: 'community',
    status: 'pending',
    name: 'Test Community',
  });
  await seed('organizations/community-1/members/manager-1', {
    role: 'manager',
    status: 'active',
  });

  const db = testEnv.authenticatedContext('manager-1').firestore();
  await assertSucceeds(getDoc(doc(db, 'organizations/community-1')));
});

test('campaign code state cannot be changed directly by a business user', async () => {
  await seed('users/business-1', {
    role: 'businessOwner',
    status: 'active',
  });
  await seed('campaignCodes/code-1', {
    studentId: 'student-1',
    organizationId: 'business-org-1',
    status: 'issued',
  });

  const db = testEnv.authenticatedContext('business-1').firestore();
  await assertFails(setDoc(doc(db, 'campaignCodes/code-1'), {
    studentId: 'student-1',
    organizationId: 'business-org-1',
    status: 'redeemed',
  }));
});

test('Good4 admins can read audit logs but cannot write them from a client', async () => {
  await seed('users/admin-1', {
    role: 'good4Admin',
    status: 'active',
  });
  await seed('auditLogs/log-1', { action: 'organization.created' });

  const db = testEnv.authenticatedContext('admin-1').firestore();
  await assertSucceeds(getDoc(doc(db, 'auditLogs/log-1')));
  await assertFails(setDoc(doc(db, 'auditLogs/log-2'), {
    action: 'role.changed',
  }));
});

test('signed-in users can read the published dining menu but clients cannot write it', async () => {
  await seed('users/student-1', { role: 'student', status: 'active' });
  await seed('users/admin-1', { role: 'good4Admin', status: 'active' });
  await seed('app_config/akdeniz_dining_menu', {
    weekLabel: '21–25 Eylül 2026',
    weekStart: '2026-09-21',
    weekEnd: '2026-09-25',
    days: [],
  });

  const studentDb = testEnv.authenticatedContext('student-1').firestore();
  const adminDb = testEnv.authenticatedContext('admin-1').firestore();
  const anonymousDb = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(getDoc(doc(studentDb, 'app_config/akdeniz_dining_menu')));
  await assertFails(getDoc(doc(anonymousDb, 'app_config/akdeniz_dining_menu')));
  await assertFails(setDoc(doc(adminDb, 'app_config/akdeniz_dining_menu'), {
    weekLabel: 'Değiştirilmiş',
  }));
});

test('signed-in users can read a KYK menu day but clients cannot list or write them', async () => {
  await seed('users/student-1', { role: 'student', status: 'active' });
  await seed('users/admin-1', { role: 'good4Admin', status: 'active' });
  await seed('kyk_menu_days/2026-10-01', { date: '2026-10-01', breakfast: ['Çay'], dinner: ['Pilav'] });
  const studentDb = testEnv.authenticatedContext('student-1').firestore();
  const adminDb = testEnv.authenticatedContext('admin-1').firestore();
  const anonymousDb = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(getDoc(doc(studentDb, 'kyk_menu_days/2026-10-01')));
  await assertFails(getDoc(doc(anonymousDb, 'kyk_menu_days/2026-10-01')));
  await assertFails(getDocs(collection(studentDb, 'kyk_menu_days')));
  await assertFails(setDoc(doc(adminDb, 'kyk_menu_days/2026-10-02'), { date: '2026-10-02', breakfast: ['Çay'] }));
});

test('meal rating counters are readable, a vote only by its owner, and clients cannot write either', async () => {
  await seed('users/student-1', { role: 'student', status: 'active' });
  await seed('users/student-2', { role: 'student', status: 'active' });
  await seed('meal_ratings/2026-10-04_kyk_dinner', { date: '2026-10-04', meal: 'kyk_dinner', good: 3, okay: 1, bad: 0 });
  await seed('meal_ratings/2026-10-04_kyk_dinner/votes/student-1', { rating: 'good' });
  const studentDb = testEnv.authenticatedContext('student-1').firestore();
  const otherDb = testEnv.authenticatedContext('student-2').firestore();
  await assertSucceeds(getDoc(doc(studentDb, 'meal_ratings/2026-10-04_kyk_dinner')));
  await assertFails(getDoc(doc(testEnv.unauthenticatedContext().firestore(), 'meal_ratings/2026-10-04_kyk_dinner')));
  await assertSucceeds(getDoc(doc(studentDb, 'meal_ratings/2026-10-04_kyk_dinner/votes/student-1')));
  await assertFails(getDoc(doc(otherDb, 'meal_ratings/2026-10-04_kyk_dinner/votes/student-1')));
  await assertFails(getDocs(collection(studentDb, 'meal_ratings/2026-10-04_kyk_dinner/votes')));
  await assertFails(getDocs(collection(studentDb, 'meal_ratings')));
  await assertFails(setDoc(doc(studentDb, 'meal_ratings/2026-10-04_kyk_dinner'), { good: 999 }));
  await assertFails(setDoc(doc(studentDb, 'meal_ratings/2026-10-04_kyk_dinner/votes/student-1'), { rating: 'bad' }));
});

test('signed-in users can read the extra home slider banners but clients cannot write them', async () => {
  await seed('users/student-1', { role: 'student', status: 'active' });
  await seed('app_config/home_banner_4', { imageUrl: 'https://example.com/4.jpg', active: true });
  const studentDb = testEnv.authenticatedContext('student-1').firestore();
  await assertSucceeds(getDoc(doc(studentDb, 'app_config/home_banner_4')));
  await assertFails(getDoc(doc(testEnv.unauthenticatedContext().firestore(), 'app_config/home_banner_4')));
  await assertFails(getDoc(doc(studentDb, 'app_config/home_banner_5')));
  await assertFails(setDoc(doc(studentDb, 'app_config/home_banner_2'), { imageUrl: 'https://example.com/x.jpg' }));
});

test('signed-in users can read the home banner but clients cannot write it', async () => {
  await seed('users/student-1', { role: 'student', status: 'active' });
  await seed('users/admin-1', { role: 'good4Admin', status: 'active' });
  await seed('app_config/home_banner', {
    imageUrl: 'https://example.com/banner.jpg', active: true,
  });
  const studentDb = testEnv.authenticatedContext('student-1').firestore();
  const adminDb = testEnv.authenticatedContext('admin-1').firestore();
  const anonymousDb = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(getDoc(doc(studentDb, 'app_config/home_banner')));
  await assertFails(getDoc(doc(anonymousDb, 'app_config/home_banner')));
  await assertFails(setDoc(doc(adminDb, 'app_config/home_banner'), { active: false }));
});

test('unknown collections are denied by default', async () => {
  await seed('users/student-1', { role: 'student', status: 'active' });
  await seed('unexpected/data', { value: true });

  const db = testEnv.authenticatedContext('student-1').firestore();
  await assertFails(getDoc(doc(db, 'unexpected/data')));
});

test('students can query only their own server-created event registration and check-in', async () => {
  await seed('users/student-1', { role: 'student', status: 'active' });
  await seed('events/event-1', { organizationId: 'community-1', status: 'published' });
  await seed('events/event-1/registrations/reg-1', { userId: 'student-1', status: 'registered' });
  await seed('events/event-1/registrations/reg-2', { userId: 'student-2', status: 'registered' });
  await seed('events/event-1/checkins/reg-1', { userId: 'student-1' });

  const db = testEnv.authenticatedContext('student-1').firestore();
  await assertSucceeds(getDocs(query(
    collection(db, 'events/event-1/registrations'),
    where('userId', '==', 'student-1'),
  )));
  await assertFails(getDocs(collection(db, 'events/event-1/registrations')));
  await assertSucceeds(getDocs(query(
    collection(db, 'events/event-1/checkins'),
    where('userId', '==', 'student-1'),
  )));
});

test('clients cannot create event registrations or check-ins directly', async () => {
  await seed('users/student-1', { role: 'student', status: 'active' });
  await seed('events/event-1', { organizationId: 'community-1', status: 'published' });
  const db = testEnv.authenticatedContext('student-1').firestore();
  await assertFails(setDoc(doc(db, 'events/event-1/registrations/reg-1'), {
    userId: 'student-1', status: 'registered',
  }));
  await assertFails(setDoc(doc(db, 'events/event-1/checkins/reg-1'), {
    userId: 'student-1', checkedInBy: 'student-1',
  }));
});

test('event messages follow the event, waitlist spots are private and nothing is client-written', async () => {
  await seed('users/student-1', { role: 'student', status: 'active' });
  await seed('users/manager-1', { role: 'communityManager', status: 'active' });
  await seed('organizations/community-1/members/manager-1', { role: 'manager', status: 'active' });
  await seed('events/event-1', { organizationId: 'community-1', status: 'published' });
  await seed('events/event-2', { organizationId: 'community-1', status: 'draft' });
  await seed('events/event-1/messages/m1', { body: 'Salon değişti.' });
  await seed('events/event-2/messages/m1', { body: 'Taslak notu' });
  await seed('events/event-1/waitlist/student-1', { userId: 'student-1' });
  await seed('events/event-1/waitlist/student-2', { userId: 'student-2' });

  const student = testEnv.authenticatedContext('student-1').firestore();
  await assertSucceeds(getDocs(collection(student, 'events/event-1/messages')));
  await assertFails(getDoc(doc(student, 'events/event-2/messages/m1')));
  await assertFails(getDoc(doc(testEnv.unauthenticatedContext().firestore(), 'events/event-1/messages/m1')));
  await assertFails(setDoc(doc(student, 'events/event-1/messages/m2'), { body: 'spam' }));
  await assertSucceeds(getDoc(doc(student, 'events/event-1/waitlist/student-1')));
  await assertFails(getDoc(doc(student, 'events/event-1/waitlist/student-2')));
  await assertFails(getDocs(collection(student, 'events/event-1/waitlist')));
  await assertFails(setDoc(doc(student, 'events/event-1/waitlist/student-1'), { userId: 'student-1' }));

  const manager = testEnv.authenticatedContext('manager-1').firestore();
  await assertSucceeds(getDoc(doc(manager, 'events/event-2/messages/m1')));
  await assertFails(setDoc(doc(manager, 'events/event-1/messages/m3'), { body: 'direct' }));
});

test('staff invites are never readable by clients', async () => {
  await seed('users/manager-1', { role: 'communityManager', status: 'active' });
  await seed('staffInvites/abc', { organizationId: 'community-1', status: 'open' });
  const db = testEnv.authenticatedContext('manager-1').firestore();
  await assertFails(getDoc(doc(db, 'staffInvites/abc')));
});

test('an invited door helper reads only the published event\'s door lists, never the community\'s private data', async () => {
  await seed('users/helper-1', { role: 'student', status: 'active', staffOrganizationIds: ['community-1'] });
  await seed('users/staff-1', { role: 'communityStaff', status: 'active' });
  await seed('users/student-2', { role: 'student', status: 'active' });
  await seed('organizations/community-1', { type: 'community', status: 'active' });
  await seed('organizations/community-1/members/helper-1', { userId: 'helper-1', role: 'staff', status: 'active', via: 'invite' });
  await seed('organizations/community-1/members/staff-1', { userId: 'staff-1', role: 'staff', status: 'active' });
  await seed('organizations/community-1/followers/student-2', { userId: 'student-2', followedAt: 1 });
  await seed('events/live', { organizationId: 'community-1', status: 'published' });
  await seed('events/draft', { organizationId: 'community-1', status: 'draft' });
  await seed('events/live/registrations/reg-1', { userId: 'student-2', status: 'registered', displayName: 'Ayşe' });
  await seed('events/live/checkins/reg-1', { userId: 'student-2', checkedInBy: 'helper-1' });
  await seed('events/draft/registrations/reg-2', { userId: 'student-2', status: 'registered' });
  await seed('events/draft/messages/m-1', { body: 'taslak not', organizationId: 'community-1', eventId: 'draft' });
  await seed('campaigns/private', { organizationId: 'community-1', status: 'draft' });
  await seed('redemptions/r-1', { organizationId: 'community-1', studentId: 'student-2' });

  const helper = testEnv.authenticatedContext('helper-1').firestore();
  // What the door needs.
  await assertSucceeds(getDocs(collection(helper, 'events/live/registrations')));
  await assertSucceeds(getDoc(doc(helper, 'events/live/checkins/reg-1')));
  await assertSucceeds(getDocs(query(collection(helper, 'events'), where('organizationId', '==', 'community-1'), where('status', '==', 'published'))));
  // Nothing else of the community.
  await assertFails(getDoc(doc(helper, 'events/draft')));
  await assertFails(getDocs(query(collection(helper, 'events'), where('organizationId', '==', 'community-1'))));
  await assertFails(getDocs(collection(helper, 'events/draft/registrations')));
  await assertFails(getDoc(doc(helper, 'events/draft/messages/m-1')));
  await assertFails(getDocs(collection(helper, 'organizations/community-1/followers')));
  await assertFails(getDoc(doc(helper, 'organizations/community-1/followers/student-2')));
  await assertFails(getDoc(doc(helper, 'campaigns/private')));
  await assertFails(getDoc(doc(helper, 'redemptions/r-1')));
  await assertFails(getDocs(collection(helper, 'organizations/community-1/members')));

  // The community's own staff account keeps its team view.
  const staff = testEnv.authenticatedContext('staff-1').firestore();
  await assertSucceeds(getDoc(doc(staff, 'events/draft')));
  await assertSucceeds(getDocs(collection(staff, 'events/draft/registrations')));
  await assertSucceeds(getDocs(collection(staff, 'organizations/community-1/followers')));

  // A removed helper loses the door lists too.
  await seed('organizations/community-1/members/helper-1', { userId: 'helper-1', role: 'staff', status: 'removed', via: 'invite' });
  await assertFails(getDocs(collection(helper, 'events/live/registrations')));
});

test('test harness is active', () => {
  assert.ok(testEnv);
});

test('students cannot mark their own .edu.tr address as verified or read verification data', async () => {
  await seed('users/student-edu', {
    email: 'student@gmail.com',
    displayName: 'Student',
    role: 'student',
    status: 'active',
    createdAt: 1,
    updatedAt: 1,
  });
  await seed('eduVerifications/student-edu', { email: 'student@akdeniz.edu.tr', codeHash: 'x' });
  await seed('campusEmailVerifications/student-edu', { email: 'student@ogr.akdeniz.edu.tr', requestHash: 'x' });
  await seed('eduEmailClaims/claim-1', { uid: 'student-edu' });
  await seed('mail/mail-1', { to: ['student@akdeniz.edu.tr'], uid: 'student-edu' });

  const db = testEnv.authenticatedContext('student-edu', { email: 'student@gmail.com', email_verified: true }).firestore();
  await assertFails(setDoc(doc(db, 'users/student-edu'), {
    eduEmail: 'student@akdeniz.edu.tr',
    eduVerified: true,
    updatedAt: serverTimestamp(),
  }, { merge: true }));
  await assertFails(getDoc(doc(db, 'eduVerifications/student-edu')));
  await assertFails(getDoc(doc(db, 'eduEmailClaims/claim-1')));
  await assertFails(getDoc(doc(db, 'mail/mail-1')));
  await assertFails(getDoc(doc(db, 'campusEmailVerifications/student-edu')));
  await assertFails(setDoc(doc(db, 'campusEmailVerifications/student-edu'), { email: 'student@ogr.akdeniz.edu.tr' }));
});

test('signed-in users can read campus weather but clients cannot write it', async () => {
  await seed('users/student-1', { role: 'student', status: 'active' });
  await seed('app_config/campus_weather', { temperature: 26, label: 'Açık', source: 'MET Norway' });
  const studentDb = testEnv.authenticatedContext('student-1', { email_verified: true }).firestore();
  const anonymousDb = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(getDoc(doc(studentDb, 'app_config/campus_weather')));
  await assertFails(getDoc(doc(anonymousDb, 'app_config/campus_weather')));
  await assertFails(setDoc(doc(studentDb, 'app_config/campus_weather'), { temperature: 99 }));
});

test('Kampüs Dolabı collections are closed to clients; the callables own every read and write', async () => {
  await seed('marketListings/published-1', { sellerUid: 'seller-1', status: 'published', publishedAt: 1 });
  await seed('marketConversations/listing-1_buyer-1', {
    participants: ['seller-1', 'buyer-1'], sellerUid: 'seller-1', buyerUid: 'buyer-1', lastMessageAt: 1,
  });
  await seed('marketConversations/listing-1_buyer-1/messages/m1', { senderUid: 'buyer-1', text: 'Merhaba', createdAt: 1 });
  await seed('marketUserState/buyer-1', { termsVersion: 1, unreadCount: 2 });
  await seed('marketReports/listing_l1_buyer-1', { reporterUid: 'buyer-1', status: 'open' });
  await seed('marketViolations/v1', { uid: 'buyer-1', term: 'sigara' });
  const buyerDb = testEnv.authenticatedContext('buyer-1').firestore();
  const sellerDb = testEnv.authenticatedContext('seller-1').firestore();

  await assertFails(getDoc(doc(buyerDb, 'marketListings/published-1')));
  await assertFails(getDocs(query(collection(buyerDb, 'marketListings'), where('status', '==', 'published'))));
  await assertFails(updateDoc(doc(sellerDb, 'marketListings/published-1'), { price: 1 }));
  await assertFails(setDoc(doc(sellerDb, 'marketListings/new-1'), { sellerUid: 'seller-1', status: 'published' }));
  await assertFails(getDoc(doc(buyerDb, 'marketConversations/listing-1_buyer-1')));
  await assertFails(getDocs(collection(buyerDb, 'marketConversations/listing-1_buyer-1/messages')));
  await assertFails(setDoc(doc(buyerDb, 'marketConversations/listing-1_buyer-1/messages/m2'),
    { senderUid: 'buyer-1', text: 'Selam', createdAt: 2 }));
  await assertFails(getDoc(doc(buyerDb, 'marketUserState/buyer-1')));
  await assertFails(updateDoc(doc(buyerDb, 'marketUserState/buyer-1'), { termsVersion: 2 }));
  await assertFails(getDoc(doc(buyerDb, 'marketReports/listing_l1_buyer-1')));
  await assertFails(getDoc(doc(buyerDb, 'marketViolations/v1')));
});

test('social activity collections are closed to clients; the callables own every read and write', async () => {
  await seed('socialActivities/a1', { organizerUid: 'organizer-1', status: 'open', startsAt: 1 });
  await seed('socialActivities/a1/joinRequests/student-1', { requesterUid: 'student-1', status: 'pending' });
  await seed('socialConversations/a1_student-1', { participants: ['organizer-1', 'student-1'], lastMessageAt: 1 });
  await seed('socialConversations/a1_student-1/messages/m1', { senderUid: 'student-1', text: 'Merhaba', createdAt: 1 });
  await seed('socialUserState/student-1', { termsVersion: 1, unreadCount: 1 });
  await seed('socialReports/activity_a1_student-1', { reporterUid: 'student-1', status: 'open' });
  const studentDb = testEnv.authenticatedContext('student-1').firestore();
  const organizerDb = testEnv.authenticatedContext('organizer-1').firestore();

  await assertFails(getDoc(doc(studentDb, 'socialActivities/a1')));
  await assertFails(getDocs(query(collection(studentDb, 'socialActivities'), where('status', '==', 'open'))));
  await assertFails(setDoc(doc(organizerDb, 'socialActivities/a2'), { organizerUid: 'organizer-1', status: 'open' }));
  await assertFails(updateDoc(doc(organizerDb, 'socialActivities/a1'), { capacity: 99 }));
  await assertFails(getDoc(doc(organizerDb, 'socialActivities/a1/joinRequests/student-1')));
  await assertFails(updateDoc(doc(organizerDb, 'socialActivities/a1/joinRequests/student-1'), { status: 'accepted' }));
  await assertFails(setDoc(doc(studentDb, 'socialActivities/a1/joinRequests/student-1'), { status: 'accepted' }));
  await assertFails(getDoc(doc(studentDb, 'socialConversations/a1_student-1')));
  await assertFails(getDocs(collection(studentDb, 'socialConversations/a1_student-1/messages')));
  await assertFails(setDoc(doc(studentDb, 'socialConversations/a1_student-1/messages/m2'),
    { senderUid: 'student-1', text: 'Selam', createdAt: 2 }));
  await assertFails(getDoc(doc(studentDb, 'socialUserState/student-1')));
  await assertFails(updateDoc(doc(studentDb, 'socialUserState/student-1'), { termsVersion: 2 }));
  await assertFails(getDoc(doc(studentDb, 'socialReports/activity_a1_student-1')));
});

test('notification inbox is self-readable and every mutation and endpoint is server-only', async () => {
  await seed('users/student-1', { role: 'student', status: 'active' });
  await seed('users/student-2', { role: 'student', status: 'active' });
  await seed('users/student-1/notifications/n1', { title: 'Duyuru', readAt: 0 });
  await seed('users/student-1/notificationPreferences/default', { announcements: false });
  await seed('pushDevices/phone', { uid: 'student-1', token: 'secret' });
  await seed('notificationJobs/job', { status: 'queued' });
  const own = testEnv.authenticatedContext('student-1').firestore();
  const other = testEnv.authenticatedContext('student-2').firestore();
  await assertSucceeds(getDocs(collection(own, 'users/student-1/notifications')));
  await assertSucceeds(getDoc(doc(own, 'users/student-1/notificationPreferences/default')));
  await assertFails(getDoc(doc(other, 'users/student-1/notifications/n1')));
  await assertFails(updateDoc(doc(own, 'users/student-1/notifications/n1'), { readAt: 1 }));
  await assertFails(setDoc(doc(own, 'users/student-1/notificationPreferences/default'), { announcements: true }));
  await assertFails(getDoc(doc(own, 'pushDevices/phone')));
  await assertFails(setDoc(doc(own, 'notificationJobs/job2'), { status: 'queued' }));
  await assertFails(getDoc(doc(own, 'notificationJobs/job')));
});


test('community coupons expose only published documents; private coupon collections deny even admins', async () => {
  await seed('users/student-1', {role:'student',status:'active'});
  await seed('users/admin-1', {role:'good4Admin',status:'active'});
  await seed('communityCoupons/published', {status:'published'});
  await seed('communityCoupons/pending', {status:'pending'});
  const db = testEnv.authenticatedContext('student-1').firestore();
  await assertSucceeds(getDoc(doc(db,'communityCoupons/published')));
  await assertSucceeds(getDocs(query(collection(db,'communityCoupons'),where('status','==','published'))));
  await assertFails(getDoc(doc(db,'communityCoupons/pending')));
  await assertFails(getDocs(collection(db,'communityCoupons')));
  await assertFails(setDoc(doc(db,'communityCoupons/new'),{status:'published'}));
  await assertFails(updateDoc(doc(db,'communityCoupons/published'),{redemptionCount:0}));
  await assertFails(deleteDoc(doc(db,'communityCoupons/published')));
  await assertFails(getDoc(doc(testEnv.unauthenticatedContext().firestore(),'communityCoupons/published')));
  for (const path of ['communityCouponCodes','communityCouponClaims','communityCouponRedemptions']) {
    await seed(`${path}/private`,{studentId:'student-1'});
    for (const uid of ['student-1','admin-1']) {
      const client = testEnv.authenticatedContext(uid).firestore();
      await assertFails(getDoc(doc(client,path,'private')));
      await assertFails(getDocs(collection(client,path)));
      await assertFails(setDoc(doc(client,path,'new'),{studentId:uid}));
    }
  }
});


test('campus test grant and verification are server-only, including on admin profiles', async () => {
  for (const role of ['student', 'good4Admin']) {
    const uid = `campus-test-${role}`;
    await seed(`users/${uid}`, { role, status: 'active', displayName: 'Test', updatedAt: 1 });
    const db = testEnv.authenticatedContext(uid).firestore();
    for (const data of [
      { adminEduTest: { enabled: true, email: 'self@example.com', grantId: 'forged' } },
      { adminEduTestVerification: { email: 'self@example.com', grantId: 'forged', verifiedAt: serverTimestamp() } },
      { adminEduTestGeneration: 0 },
    ]) await assertFails(updateDoc(doc(db, `users/${uid}`), data));
    await assertFails(setDoc(doc(db, 'app_config/admin_edu_test'), { uid }));
  }
});


test('students read only published business discounts; codes, claims and history remain server-private', async () => {
  await seed('users/student-discount', { role: 'student', status: 'active', eduVerified: false });
  await seed('businessDiscounts/published', { status: 'published', discountValue: 20 });
  await seed('businessDiscounts/ended', { status: 'ended' });
  const db = testEnv.authenticatedContext('student-discount').firestore();
  await assertSucceeds(getDoc(doc(db, 'businessDiscounts/published')));
  await assertSucceeds(getDocs(query(collection(db, 'businessDiscounts'), where('status', '==', 'published'))));
  await assertFails(getDoc(doc(db, 'businessDiscounts/ended')));
  await assertFails(getDocs(collection(db, 'businessDiscounts')));
  await assertFails(setDoc(doc(db, 'businessDiscounts/new'), { status: 'published' }));
  await assertFails(updateDoc(doc(db, 'businessDiscounts/published'), { discountValue: 100 }));
  await assertFails(getDoc(doc(testEnv.unauthenticatedContext().firestore(), 'businessDiscounts/published')));
  for (const name of ['businessDiscountClaims', 'businessDiscountRedemptions', 'communityCouponCodes']) {
    await seed(`${name}/private`, { studentId: 'student-discount' });
    await assertFails(getDoc(doc(db, `${name}/private`)));
    await assertFails(setDoc(doc(db, `${name}/new`), { studentId: 'student-discount' }));
  }
});

test('live quiz security rules allow joining by session id, hide correctIndex, and keep write client-closed', async () => {
  await seed('users/host-1', { role: 'student', status: 'active' });
  await seed('users/student-follower', { role: 'student', status: 'active' });
  await seed('users/stranger', { role: 'student', status: 'active' });
  await seed('organizations/comm-1', { type: 'community', status: 'active' });
  await seed('organizations/comm-1/members/host-1', { role: 'manager', status: 'active' });
  await seed('organizations/comm-1/followers/student-follower', { userId: 'student-follower' });

  await seed('quizSessions/s1', {
    organizationId: 'comm-1',
    hostUid: 'host-1',
    status: 'question',
  });
  await seed('quizSessions/s1/questions/0', {
    text: 'Soru 1',
    correctIndex: 2,
    options: ['A', 'B', 'C', 'D'],
  });
  await seed('quizSessions/s1/players/student-follower', {
    userId: 'student-follower',
    nickname: 'Follower',
    score: 100,
  });
  await seed('quizSessions/s1/counters/lobby', { playerCount: 1 });
  await seed('quizActive/comm-1', { sessionId: 's1' });
  await seed('quizReports/s1', { organizationId: 'comm-1', title: 'Rapor' });

  const followerDb = testEnv.authenticatedContext('student-follower').firestore();
  const strangerDb = testEnv.authenticatedContext('stranger').firestore();
  const hostDb = testEnv.authenticatedContext('host-1').firestore();

  // Follower can read session document
  await assertSucceeds(getDoc(doc(followerDb, 'quizSessions/s1')));
  // A non-follower holding the session id (QR join code) can open it as well
  await assertSucceeds(getDoc(doc(strangerDb, 'quizSessions/s1')));
  // ...but cannot enumerate sessions of a community they do not follow
  await assertFails(getDocs(query(collection(strangerDb, 'quizSessions'), where('organizationId', '==', 'comm-1'))));
  await assertSucceeds(getDocs(query(collection(followerDb, 'quizSessions'), where('organizationId', '==', 'comm-1'))));
  // Signed-out visitors and inactive accounts still cannot read it
  await assertFails(getDoc(doc(testEnv.unauthenticatedContext().firestore(), 'quizSessions/s1')));
  await seed('users/disabled-student', { role: 'student', status: 'disabled' });
  await assertFails(getDoc(doc(testEnv.authenticatedContext('disabled-student').firestore(), 'quizSessions/s1')));

  // Client cannot read questions subcollection (protects correctIndex)
  await assertFails(getDoc(doc(followerDb, 'quizSessions/s1/questions/0')));
  await assertFails(getDoc(doc(hostDb, 'quizSessions/s1/questions/0')));

  // Player can read only their own player document
  await assertSucceeds(getDoc(doc(followerDb, 'quizSessions/s1/players/student-follower')));
  await assertFails(getDocs(collection(followerDb, 'quizSessions/s1/players')));
  await assertFails(getDoc(doc(strangerDb, 'quizSessions/s1/players/student-follower')));

  // Host can read player collection and counters
  await assertSucceeds(getDocs(collection(hostDb, 'quizSessions/s1/players')));
  await assertSucceeds(getDoc(doc(hostDb, 'quizSessions/s1/counters/lobby')));
  // Player cannot read counters
  await assertFails(getDoc(doc(followerDb, 'quizSessions/s1/counters/lobby')));

  // Client cannot write to session or subcollections
  await assertFails(setDoc(doc(followerDb, 'quizSessions/s2'), { status: 'lobby' }));
  await assertFails(updateDoc(doc(followerDb, 'quizSessions/s1'), { status: 'finished' }));
  await assertFails(setDoc(doc(followerDb, 'quizSessions/s1/players/student-follower'), { score: 9999 }));
  await assertFails(setDoc(doc(followerDb, 'quizSessions/s1/answers/0_student-follower'), { option: 2 }));

  // quizActive, quizReports, and quizzes are closed to direct client reads
  await assertFails(getDoc(doc(followerDb, 'quizActive/comm-1')));
  await assertFails(getDoc(doc(followerDb, 'quizReports/s1')));
  await assertFails(getDoc(doc(hostDb, 'quizReports/s1')));
  await assertFails(getDocs(collection(hostDb, 'organizations/comm-1/quizzes')));
});

test('campus events are readable when published, hidden when removed, and never client-writable', async () => {
  await seed('users/student-1', { role: 'student', status: 'active' });
  await seed('users/disabled-1', { role: 'student', status: 'disabled' });
  await seed('users/admin-1', { role: 'good4Admin', status: 'active' });
  await seed('campusEvents/akdeniz-etkinlik-1', { title: 'Kampüste Yoga', status: 'published', endsAt: new Date('2099-01-01') });
  await seed('campusEvents/akdeniz-etkinlik-2', { title: 'Kaldırılan', status: 'removed', endsAt: new Date('2099-01-01') });

  const studentDb = testEnv.authenticatedContext('student-1').firestore();
  const adminDb = testEnv.authenticatedContext('admin-1').firestore();

  await assertSucceeds(getDoc(doc(studentDb, 'campusEvents/akdeniz-etkinlik-1')));
  await assertSucceeds(getDocs(query(collection(studentDb, 'campusEvents'), where('status', '==', 'published'))));
  await assertFails(getDoc(doc(studentDb, 'campusEvents/akdeniz-etkinlik-2')));
  await assertFails(getDocs(collection(studentDb, 'campusEvents')));
  await assertSucceeds(getDoc(doc(adminDb, 'campusEvents/akdeniz-etkinlik-2')));
  await assertFails(getDoc(doc(testEnv.unauthenticatedContext().firestore(), 'campusEvents/akdeniz-etkinlik-1')));
  await assertFails(getDoc(doc(testEnv.authenticatedContext('disabled-1').firestore(), 'campusEvents/akdeniz-etkinlik-1')));

  await assertFails(setDoc(doc(studentDb, 'campusEvents/new'), { title: 'x', status: 'published' }));
  await assertFails(updateDoc(doc(studentDb, 'campusEvents/akdeniz-etkinlik-1'), { posterUrl: 'https://evil' }));
  await assertFails(updateDoc(doc(adminDb, 'campusEvents/akdeniz-etkinlik-1'), { posterUrl: 'https://x' }));
});

test('campus cats collections remain closed to direct client reads and writes', async () => {
  await seed('users/student-1', { role: 'student', status: 'active' });
  await seed('users/admin-1', { role: 'good4Admin', status: 'active' });
  const collections = [
    ['campusCats/cat-1', { name: 'Duman', status: 'active' }],
    ['campusCatMeets/cat-1_student-1', { catId: 'cat-1', uid: 'student-1', sightings: 1 }],
    ['campusCatVotes/cat-1_student-1', { catId: 'cat-1', uid: 'student-1', traits: ['SWEET'] }],
    ['campusCatPhotos/photo-1', { catId: 'cat-1', uid: 'student-1', status: 'visible' }],
    ['campusCatNotes/note-1', { catId: 'cat-1', uid: 'student-1', status: 'visible', text: 'Tatlı' }],
    ['campusCatReports/photo_photo-1_student-1', { reporterUid: 'student-1', status: 'open' }],
    ['campusCatUserState/student-1', { dayKey: '2026-12-15', meetsToday: 1 }],
    ['campusCatMonthly/2026-12_student-1', { month: '2026-12', uid: 'student-1', points: 2 }],
    ['campusCatMonthAwards/2026-11', { month: '2026-11', winners: [] }],
  ];
  for (const [path, data] of collections) await seed(path, data);

  const studentDb = testEnv.authenticatedContext('student-1').firestore();
  const adminDb = testEnv.authenticatedContext('admin-1').firestore();
  const anonDb = testEnv.unauthenticatedContext().firestore();

  for (const [path] of collections) {
    const col = path.split('/')[0];
    await assertFails(getDoc(doc(studentDb, path)));
    await assertFails(getDocs(collection(studentDb, col)));
    await assertFails(setDoc(doc(studentDb, path), { tampered: true }));
    await assertFails(getDoc(doc(adminDb, path)));
    await assertFails(setDoc(doc(adminDb, path), { tampered: true }));
    await assertFails(getDoc(doc(anonDb, path)));
  }
});
