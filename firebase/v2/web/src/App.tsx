import { CommunityQuizAdmin } from "./components/CommunityQuizAdmin";
import { QuizPresenterView } from "./components/QuizPresenterView";
import { normalizeCouponCode as normalizeCode, couponCodeRoute, formatCommunityCouponDate } from "./communityCouponCode";
import { FormEvent, lazy, Suspense, useCallback, useEffect, useRef, useState } from "react";
import { createAccountRequestScope } from "./accountRequestScope";
import {
  getRedirectResult,
  GoogleAuthProvider,
  onAuthStateChanged,
  sendPasswordResetEmail,
  signInWithEmailAndPassword,
  signInWithPopup,
  signInWithRedirect,
  signOut,
  type User,
} from "firebase/auth";
import { httpsCallable } from "firebase/functions";
import { IllustratedEmpty } from "./components/PanelBlocks";
import { BusinessApplicationForm, BusinessPendingPanel, type BusinessApplicationView } from "./components/BusinessOnboarding";
import { AdminHome } from "./components/AdminHome";
import { auth, authHandlerIsSameOrigin, functions, getFirestoreDb } from "./firebase";
import { CampusEventsAdmin } from "./components/CampusEventsAdmin";
import { socialText } from "./socialStrings";
import { EVENT_CATEGORIES } from "../../functions/src/eventCategories";
import { RUN_STICKERS } from "../../functions/src/runStickers";
import { parseKykMenuText, type KykMenuDay } from "../../functions/src/kykMenuParser";
import "./gate.css";
import {
  AnnouncementDialog,
  EventDetail,
  EventDirectory,
  EventRow,
  GateConfirm,
  ManualAdmitDialog,
  TeamPage,
  eventInTab,
  eventPhase,
  type EventsTab,
  type GateParticipant,
} from "./components/CommunityEvents";
import { useCommunityTeam, useEventGate } from "./components/useEventGate";

const BusinessDiscountsAdmin = lazy(() => import("./components/BusinessDiscountsAdmin").then((module) => ({ default: module.BusinessDiscountsAdmin })));
const NotificationAdmin = lazy(() => import("./NotificationAdmin").then((module) => ({ default: module.NotificationAdmin })));
const CampusClosetAdmin = lazy(() => import("./components/CampusClosetAdmin").then((module) => ({ default: module.CampusClosetAdmin })));
const SocialActivitiesAdmin = lazy(() => import("./components/SocialActivitiesAdmin").then((module) => ({ default: module.SocialActivitiesAdmin })));

const eventCategoryLabel = (id?: string) => EVENT_CATEGORIES.find((category) => category.id === id)?.label ?? "Kategori belirtilmemiş";
import {
  BusinessAppShell,
  Button,
  Card,
  CommunityAppShell,
  CommunityDashboardSkeleton,
  CommunityIcon,
  ConfirmationDialog,
  EmptyState,
  PageHeader,
  StatCard,
  StatusBadge,
  Table,
  type BusinessSection,
  type CommunitySection, AdminAppShell } from "./components/CommunityUi";

type BusinessContext = {
  organizationId: string;
  organizationName: string;
  membershipRole: "owner" | "staff";
};

type PortalContext =
  | { portalRole: "applicant"; businessApplication: BusinessApplicationView | null }
  | ({ portalRole: "business" } & BusinessContext)
  | {
    portalRole: "community";
    organizationId: string;
    organizationName: string;
    university: string;
    legacyTestCommunityId: string;
    membershipRole: "manager" | "staff";
    listed?: boolean;
  }
  | { portalRole: "admin"; displayName: string };

type V2CommunityCoupon = {
  id: string;
  communityId: string;
  communityName: string;
  businessId: string;
  businessName: string;
  title: string;
  description: string;
  discountType: "percentage" | "fixed" | "freeItem";
  discountValue: number;
  freeItem: string;
  startsAt: string;
  endsAt: string;
  totalLimit: number;
  dailyLimit: number | null;
  redemptionCount: number;
  status: "pending" | "published" | "rejected" | "ended";
  rejectionReason: string;
};
const saveCommunityCoupon = httpsCallable<
  Record<string, unknown>,
  { couponId: string; status: string }
>(functions, "saveCommunityCoupon");
const endCommunityCoupon = httpsCallable<{ couponId: string }, { status: string }>(
  functions,
  "endCommunityCoupon",
);
const listCommunityCoupons = httpsCallable<
  Record<string, unknown>,
  {
    coupons: V2CommunityCoupon[];
    businesses: Array<{ id: string; name: string }>;
    nextCursor: string | null;
    businessesNextCursor: string | null;
  }
>(functions, "listCommunityCoupons");
const reviewCommunityCoupon = httpsCallable<
  { couponId: string; decision: "approve" | "reject"; reason?: string },
  { status: string }
>(functions, "reviewCommunityCoupon");
function couponEntry(c: V2CommunityCoupon): CommunityEntry {
  const date = (value: string) =>
    new Intl.DateTimeFormat("sv-SE", { timeZone: "Europe/Istanbul" }).format(new Date(value));
  return {
    ...c,
    kind: "coupon",
    date: date(c.endsAt),
    startsOn: date(c.startsAt),
    time: "",
    location: c.businessName,
    capacity: 0,
    registrationCount: 0,
    attendanceCount: 0,
    participants: [],
  };
}

type CommunityEntry = {
  id: string;
  kind: "event" | "coupon";
  title: string;
  description: string;
  date: string;
  time: string;
  location: string;
  categoryId?: string;
  businessId: string;
  businessName: string;
  discountType: "percentage" | "fixed" | "freeItem";
  discountValue: number;
  capacity: number;
  totalLimit: number;
  status: "published" | "draft" | "pending" | "cancelled" | "rejected" | "ended";
  endDate?: string;
  endTime?: string;
  imageUrl?: string;
  waitlistCount?: number;
  runStickerId?: string;
  startsOn?: string;
  freeItem?: string;
  dailyLimit?: number | null;
  redemptionCount?: number;
  rejectionReason?: string;
  registrationCount: number;
  attendanceCount: number;
  participants: GateParticipant[];
};
type CommunityDashboardData = {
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
  entries: CommunityEntry[];
  nextCursor: string | null;
  businessesNextCursor?: string | null;
};
type EventView = "list" | "form" | "detail";

type AdminBusiness = { id: string; name: string; legacyTestBusinessId: string };
type AdminCommunity = {
  id: string;
  name: string;
  university: string;
  legacyTestCommunityId: string;
  status?: string;
  listed?: boolean;
  runCardEnabled?: boolean;
};
type LegacyBusiness = { id: string; name: string; linked: boolean };
type PendingCoupon = {
  communityId: string;
  entryId: string;
  communityName: string;
  businessId: string;
  businessName: string;
  title: string;
  description: string;
  expiresOn: string;
  discountLabel: string;
  totalLimit: number | null;
};
type AuditRow = {
  id: string;
  action: string;
  actorUid: string;
  targetType: string;
  targetId: string;
  createdAt: string | null;
  metadata: Record<string, string | number | boolean | null>;
};
type AdminFeedback = {
  id: string;
  subject: string;
  message: string;
  userId: string;
  userEmail: string;
  userDisplayName: string;
  status: string;
  environment: "v2" | "legacyTest";
  createdAt: string | null;
  report: { communityId: string; entryId: string; kind: "event" | "coupon" } | null;
};
type DiningMenuDay = {
  date: string;
  dayName: string;
  meals: string[];
  calories: number | null;
};
type DiningMenu = {
  weekLabel: string;
  weekStart: string;
  weekEnd: string;
  days: DiningMenuDay[];
  updatedAt: string | null;
};
type HomeBanner = {
  imageUrl: string;
  advertiserName: string;
  targetUrl: string;
  startsOn: string;
  endsOn: string;
  active: boolean;
  updatedAt: string | null;
};
type AcademicCalendarEvent = {
  id: string;
  title: string;
  description: string;
  startDate: string;
  endDate: string;
  faculty: string;
  category: string;
  academicYear: string;
  sourcePage: number | null;
  active: boolean;
  updatedAt: string | null;
};
type AdminDashboardData = {
  nextCursors: Record<string, string | null>;
  businesses: AdminBusiness[];
  communities: AdminCommunity[];
  legacyBusinesses: LegacyBusiness[];
  pendingCoupons: PendingCoupon[];
  pendingCommunityCoupons: V2CommunityCoupon[];
  feedback: AdminFeedback[];
  audits: AuditRow[];
  diningMenu: DiningMenu | null;
  homeBanner: HomeBanner | null;
  homeBanners?: Array<HomeBanner | null>;
  calendarEvents: AcademicCalendarEvent[];
};

type RedeemOutcome =
  | "redeemed"
  | "not_found"
  | "wrong_business"
  | "already_redeemed"
  | "expired"
  | "campaign_inactive"
  | "stale_code"
  | "campaign_limit_reached"
  | "coupon_inactive"
  | "limit_reached"
  | "daily_limit_reached"
  | "already_used_today"
  | "student_inactive";

type RedeemResult = {
  outcome: RedeemOutcome;
  campaignId?: string;
  campaignTitle?: string;
  couponTitle?: string;
  discountConditions?: string;
  communityName?: string;
  discountLabel?: string;
};

type Feedback = {
  tone: "success" | "warning" | "error";
  title: string;
  description: string;
};

type BusinessRedemption = {
  id: string;
  code: string;
  campaignId: string;
  campaignTitle: string;
  redeemedAt: Date | null;
  source: "campaign" | "communityCoupon" | "businessDiscount";
  communityName: string;
  discountLabel: string;
};

const getPortalContext = httpsCallable<void, PortalContext>(functions, "getPortalContext");
const redeemCommunityCouponCode = httpsCallable<{ code: string }, RedeemResult>(
  functions,
  "redeemCommunityCouponCode",
);
const listBusinessRedemptions = httpsCallable<
  void,
  {
    redemptions: Array<{
      id: string;
      source: "campaign" | "communityCoupon" | "businessDiscount";
      code: string;
      title: string;
      communityName: string;
      discountLabel: string;
      redeemedAt: string;
    }>;
  }
>(functions, "listBusinessRedemptions");
const redeemCampaignCode = httpsCallable<{ code: string }, RedeemResult>(functions, "redeemCampaignCode");
const redeemLegacyTestCoupon = httpsCallable<{ code: string }, RedeemResult>(functions, "redeemLegacyTestCoupon");
const getAdminDashboard = httpsCallable<Record<string, unknown>, AdminDashboardData>(functions, "getAdminDashboard");
const reviewLegacyCoupon = httpsCallable<
  { communityId: string; entryId: string; decision: "approve" | "reject" },
  { status: "published" | "cancelled" }
>(functions, "reviewLegacyCoupon");
const moderateContentReport = httpsCallable<
  { feedbackId: string; decision: "dismiss" | "remove" },
  { status: "dismissed" | "resolved" }
>(functions, "moderateContentReport");
const saveDiningMenu = httpsCallable<{
  weekLabel: string;
  weekStart: string;
  weekEnd: string;
  days: DiningMenuDay[];
}, DiningMenu>(functions, "saveDiningMenu");
const createCampaign = httpsCallable<{
  organizationId: string; title: string; description: string; startsAt: string; endsAt: string;
  status: "published"; totalLimit: number | null;
}, { campaignId: string }>(functions, "createCampaign");
const endCampaign = httpsCallable<{ campaignId: string }, { status: "ended" }>(functions, "endCampaign");
type AdminCampaign = {
  id: string; title: string; description: string; organizationId: string; status: string;
  startsAt: number; endsAt: number; totalLimit: number | null; redemptionCount: number;
};
const saveKykMenu = httpsCallable<{ days: KykMenuDay[] }, { savedDates: string[] }>(functions, "saveKykMenu");
const saveHomeBanner = httpsCallable<{
  imageUrl: string;
  advertiserName: string;
  targetUrl: string;
  startsOn: string;
  endsOn: string;
  active: boolean;
  slot: number;
}, HomeBanner>(functions, "saveHomeBanner");
const uploadHomeBannerImage = httpsCallable<{
  base64: string;
  contentType: string;
  slot: number;
}, { imageUrl: string }>(functions, "uploadHomeBannerImage");
const saveAcademicCalendarEvent = httpsCallable<{
  eventId?: string;
  title: string;
  description: string;
  startDate: string;
  endDate: string;
  faculty: string;
  category: string;
  academicYear: string;
  sourcePage: number | null;
  active: boolean;
}, AcademicCalendarEvent>(functions, "saveAcademicCalendarEvent");
const createOrganization = httpsCallable<
  { name: string; type: "business" | "community"; university?: string; legacyTestBusinessId?: string; listed?: boolean },
  { organizationId: string }
>(functions, "createOrganization");
const setOrganizationListing = httpsCallable<
  { organizationId: string; listed: boolean },
  { organizationId: string; listed: boolean }
>(functions, "setOrganizationListing");
const setCommunityRunCard = httpsCallable<
  { organizationId: string; enabled: boolean },
  { organizationId: string; enabled: boolean }
>(functions, "setCommunityRunCard");
const assignOrganizationMemberByEmail = httpsCallable<
  { organizationId: string; email: string; displayName: string; role: "owner" | "manager" | "staff"; temporaryPassword?: string },
  { organizationId: string; userId: string; created: boolean }
>(functions, "assignOrganizationMemberByEmail");
export type CommunityApplication = {
  id: string;
  communityName: string;
  university: string;
  applicantName: string;
  applicantEmail: string;
  description: string;
  socialUrl: string;
  status: "pending" | "approved" | "rejected";
  rejectionReason: string;
  createdAt: string | null;
};
const listCommunityApplications = httpsCallable<{ cursor?: string }, { applications: CommunityApplication[]; nextCursor: string | null }>(functions, "listCommunityApplications");
const reviewCommunityApplication = httpsCallable<
  { applicationId: string; decision: "approve" | "reject"; reason?: string },
  { status: "approved" | "rejected"; organizationId?: string }
>(functions, "reviewCommunityApplication");
export type BusinessApplication = {
  id: string;
  businessName: string;
  contactName: string;
  phone: string;
  applicantEmail: string;
  status: "pending" | "approved" | "rejected";
  rejectionReason: string;
  createdAt: string | null;
};
const listBusinessApplications = httpsCallable<{ cursor?: string }, { applications: BusinessApplication[]; nextCursor: string | null }>(functions, "listBusinessApplications");
const reviewBusinessApplication = httpsCallable<
  { applicationId: string; decision: "approve" | "reject"; reason?: string },
  { status: "approved" | "rejected"; organizationId?: string }
>(functions, "reviewBusinessApplication");
const getCommunityPortalDashboard = httpsCallable<Record<string, unknown>, CommunityDashboardData>(functions, "getCommunityPortalDashboard");
const saveCommunityPortalEntry = httpsCallable<{
  entryId?: string;
  kind: "event" | "coupon";
  title: string;
  description: string;
  date: string;
  time?: string;
  endDate?: string;
  endTime?: string;
  status?: "published" | "draft";
  location?: string;
  capacity?: number;
  categoryId?: string;
  runStickerId?: string;
  businessId?: string;
  discountType?: "percentage" | "fixed" | "freeItem";
  discountValue?: number;
  totalLimit?: number;
}, { entryId: string; status: "published" | "draft" | "pending" }>(functions, "saveCommunityPortalEntry");
const cancelCommunityPortalEntry = httpsCallable<{ entryId: string }, { status: "cancelled" }>(functions, "cancelCommunityPortalEntry");

const feedbackByOutcome: Record<RedeemOutcome, Feedback> = {
  coupon_inactive: {
    tone: "warning",
    title: "Kupon kullanıma kapalı",
    description: "Kuponun yayın ve tarih aralığını kontrol edin.",
  },
  limit_reached: {
    tone: "warning",
    title: "Kupon limiti doldu",
    description: "Bu kupon için kullanım hakkı kalmadı.",
  },
  daily_limit_reached: {
    tone: "warning",
    title: "Günlük kupon limiti doldu",
    description: "Bugün için kullanım hakkı kalmadı.",
  },
  already_used_today: {
    tone: "warning",
    title: "Bugün kullanılmış",
    description: "Öğrenci bu kuponu yarın tekrar kullanabilir.",
  },
  student_inactive: {
    tone: "error",
    title: "Kullanım onaylanamadı",
    description: "Öğrenciden hesabını kontrol etmesini isteyin.",
  },
  redeemed: {
    tone: "success",
    title: "Kod onaylandı",
    description: "Öğrencinin kampanya hakkı başarıyla kullanıldı.",
  },
  not_found: {
    tone: "error",
    title: "Kod bulunamadı",
    description: "Kodu kontrol edip tekrar deneyin.",
  },
  wrong_business: {
    tone: "error",
    title: "Bu kod bu işletmeye ait değil",
    description: "Öğrenciden doğru işletmenin kampanyasını açmasını isteyin.",
  },
  already_redeemed: {
    tone: "warning",
    title: "Kod daha önce kullanılmış",
    description: "Bu kampanya kodu ikinci kez kullanılamaz.",
  },
  expired: {
    tone: "warning",
    title: "Kodun süresi dolmuş",
    description: "Öğrenciden geçerli bir kampanya göstermesini isteyin.",
  },
  campaign_inactive: {
    tone: "warning",
    title: "Kampanya şu anda aktif değil",
    description: "Kampanyanın tarih veya yayın durumunu kontrol edin.",
  },
  stale_code: {
    tone: "warning",
    title: "Kod güncel değil",
    description:
      "Öğrenciden kuponunu uygulamada yeniden açıp orada görünen kodu göstermesini isteyin.",
  },
  campaign_limit_reached: {
    tone: "warning",
    title: "Kampanya limiti dolmuş",
    description: "Bu kampanya için yeni kod kullanımı kabul edilemiyor.",
  },
};

/** Which entrance the panel was opened from: Good4 staff and businesses, or community managers. */
export type PortalEntrance = "staff" | "community";
export const STAFF_PANEL_URL = "https://panel.good4tr.com";
export const COMMUNITY_PANEL_URL = "https://good4tr.com/topluluk-paneli";
/** Public share page of a published community event (served by the eventSharePage function). */
export function eventShareUrl(eventId: string): string {
  return `https://good4tr.com/e/${encodeURIComponent(eventId)}`;
}

/** Google sign-in for both entrances: communities apply and sign in at /topluluk-basvuru and /topluluk-paneli, businesses at the staff panel. */
export async function signInWithGoogle(): Promise<void> {
  const provider = new GoogleAuthProvider();
  provider.setCustomParameters({ prompt: "select_account" });
  // Mobile browsers (iOS Safari especially) block the Google popup; a full-page redirect always works
  // there, but only when the auth handler is on our own domain (see firebase.ts).
  if (authHandlerIsSameOrigin && prefersRedirectSignIn()) {
    await signInWithRedirect(auth, provider);
    return;
  }
  try {
    await signInWithPopup(auth, provider);
  } catch (error) {
    if (authHandlerIsSameOrigin && authErrorCode(error) === "auth/popup-blocked") {
      await signInWithRedirect(auth, provider);
      return;
    }
    throw error;
  }
}

function prefersRedirectSignIn(): boolean {
  if (typeof window === "undefined") return false;
  return window.matchMedia?.("(pointer: coarse)").matches ?? false;
}

let redirectErrorPromise: Promise<string> | null = null;
/** Error message from a Google redirect sign-in that just returned to the page, or "" if none. Resolved once per page load. */
export function googleRedirectErrorMessage(): Promise<string> {
  if (!authHandlerIsSameOrigin) return Promise.resolve("");
  if (!redirectErrorPromise) {
    redirectErrorPromise = getRedirectResult(auth).then(
      () => "",
      (error: unknown) => (isPopupDismissed(error) ? "" : authErrorMessage(error)),
    );
  }
  return redirectErrorPromise;
}

function authErrorCode(error: unknown): string {
  return typeof error === "object" && error && "code" in error ? String(error.code) : "";
}

export function isPopupDismissed(error: unknown): boolean {
  const code = typeof error === "object" && error && "code" in error ? String(error.code) : "";
  return code === "auth/popup-closed-by-user" || code === "auth/cancelled-popup-request";
}

export function authErrorMessage(error: unknown): string {
  const code = typeof error === "object" && error && "code" in error
    ? String(error.code)
    : "";
  if (code === "auth/popup-blocked") {
    return "Google giriş penceresi açılamadı. Butona tekrar dokunun; olmazsa sayfayı yenileyip yeniden deneyin.";
  }
  if (["auth/invalid-credential", "auth/user-not-found", "auth/wrong-password"].includes(code)) {
    return "E-posta veya şifre hatalı.";
  }
  if (code === "auth/too-many-requests") {
    return "Çok fazla deneme yapıldı. Birkaç dakika sonra tekrar deneyin.";
  }
  if (code === "auth/network-request-failed") {
    return "İnternet bağlantınızı kontrol edin.";
  }
  return "Giriş yapılamadı. Lütfen tekrar deneyin.";
}

export function functionErrorMessage(error: unknown): string {
  const code = typeof error === "object" && error && "code" in error
    ? String(error.code)
    : "";
  const message = error instanceof Error ? error.message : "";
  if (message.includes("APPLICANT_ACCOUNT_NOT_ACTIVE")) return "Başvuran hesap devre dışı. Başvuruyu onaylamadan önce hesap durumunu kontrol edin.";
  if (message.includes("APPLICANT_ACCOUNT_NOT_FOUND")) return "Başvuran hesap silinmiş. Bu başvuru artık onaylanamaz.";
  if (message.includes("APPLICANT_ACCOUNT_CHECK_FAILED")) return "Başvuran hesabın durumu kontrol edilemedi. Lütfen tekrar deneyin.";
  if (message.includes("ACCOUNT_NOT_ACTIVE")) return "Hesabınız devre dışı. Hesap erişimi için Good4 yöneticinizle iletişime geçin.";
  if (code.includes("unauthenticated")) {
    return "Oturumunuz sona erdi. Yeniden giriş yapın.";
  }
  if (code.includes("permission-denied") || message.includes("ROLE_NOT_ALLOWED")) {
    return "Bu hesap işletme panelini kullanmaya yetkili değil.";
  }
  if (message.includes("BUSINESS_MEMBERSHIP_NOT_FOUND")) {
    return "Hesabınıza bağlı aktif bir işletme bulunamadı.";
  }
  if (message.includes("LEGACY_TEST_BUSINESS_NOT_LINKED")) {
    return "Bu işletme Good4Test kuponlarına henüz bağlanmamış.";
  }
  if (message.includes("LEGACY_TEST_COMMUNITY_NOT_LINKED")) {
    return "Topluluk hesabı mobil uygulamadaki toplulukla henüz eşleştirilmemiş.";
  }
  if (message.includes("COMMUNITY_MEMBERSHIP_NOT_FOUND")) {
    return "Hesabınıza bağlı aktif bir topluluk bulunamadı.";
  }
  if (message.includes("COMMUNITY_MANAGER_REQUIRED")) {
    return "Bu işlem yalnızca topluluk yöneticisi tarafından yapılabilir.";
  }
  if (message.includes("EVENT_CATEGORY_INVALID")) {
    return "Geçerli bir etkinlik kategorisi seçin.";
  }
  if (message.includes("RUN_CARD_NOT_ENABLED")) return "Koşu Kartı bu topluluk için kapalı. Sayfayı yenileyip tekrar dene.";
  if (message.includes("RUN_STICKER_INVALID")) return "Listeden bir koşu stickerı seç.";
  if (message.includes("COUPON_NOT_EDITABLE")) return "Yalnızca onay bekleyen veya reddedilen kuponları düzenleyebilirsin.";
  if (message.includes("COUPON_NOT_PENDING")) return "Kuponun durumu değişmiş. Listeyi yenileyip tekrar dene.";
  if (message.includes("TOTAL_LIMIT_INVALID")) return "Toplam kullanım limitini en az 1 olacak şekilde gir.";
  if (message.includes("DAILY_LIMIT_INVALID")) return "Günlük limit 1 ile toplam limit arasında olmalı.";
  if (message.includes("DATE_RANGE_INVALID")) return "Bitiş tarihi başlangıç tarihinden sonra olmalı.";
  if (message.includes("BUSINESS_NOT_ACTIVE") || message.includes("ORGANIZATION_NOT_ACTIVE")) return "Aktif ve onaylı bir işletme ile topluluk seçmelisin.";
  if (message.includes("ORGANIZATION_MEMBERSHIP_REQUIRED")) return "Bu işlem için aktif kurum yetkisi gerekiyor.";
  if (message.includes("FREEITEM_")) return "Ücretsiz verilecek ürünün adını gir (en fazla 80 karakter).";
  if (message.includes("DISCOUNT_INVALID")) return "Geçerli bir indirim türü ve değeri gir.";
  if (message.includes("DISCOUNT_VALUE_INVALID")) {
    return "İndirim değerini kontrol edin. Yüzde indirimi 1–100 arasında olmalıdır.";
  }
  if (message.includes("ENTRY_NOT_EDITABLE")) {
    return "Yayından kaldırılmış içerik düzenlenemez. Yeni bir içerik oluşturun.";
  }
  if (message.includes("DATE_INVALID") || message.includes("TIME_INVALID")) {
    return "Geçerli bir tarih ve saat seçin.";
  }
  if (message.includes("LEGACY_TEST_BUSINESS_ALREADY_LINKED")) {
    return "Seçilen Good4Test işletmesi başka bir işletmeye bağlı.";
  }
  if (message.includes("TEMPORARY_PASSWORD_REQUIRED")) {
    return "Yeni hesap için en az 12 karakterli geçici şifre girin.";
  }
  if (message.includes("COUPON_ALREADY_REVIEWED")) {
    return "Bu kupon daha önce değerlendirilmiş. Liste yenileniyor.";
  }
  if (message.includes("EMAIL_INVALID")) {
    return "Geçerli bir e-posta adresi girin.";
  }
  if (message.includes("STUDENT_ACCOUNT_NOT_ALLOWED")) {
    return "Bu Google hesabı Good4 uygulamasında öğrenci hesabı olarak kullanılıyor. Topluluğun kendi Google hesabıyla başvurun.";
  }
  if (message.includes("ACCOUNT_ALREADY_HAS_ROLE")) {
    return "Bu hesap zaten bir işletme ya da topluluk paneline bağlı.";
  }
  if (message.includes("APPLICATION_ALREADY_REVIEWED")) {
    return "Bu başvuru daha önce değerlendirilmiş. Liste yenileniyor.";
  }
  if (message.includes("SOCIAL_URL_INVALID")) {
    return "Bağlantı https:// ile başlayan geçerli bir adres olmalı.";
  }
  if (message.includes("PHONE_INVALID")) {
    return "Geçerli bir telefon numarası girin (örneğin 0532 123 45 67).";
  }
  if (message.includes("COMMUNITY_APPLICATION_PENDING")) {
    return "Bu hesabın bekleyen bir topluluk başvurusu var. İşletme için farklı bir Google hesabı kullanın.";
  }
  if (message.includes("BUSINESS_APPLICATION_PENDING")) {
    return "Bu hesabın bekleyen bir işletme başvurusu var. Topluluk için farklı bir Google hesabı kullanın.";
  }
  if (message.includes("GOOGLE_SIGN_IN_REQUIRED") || message.includes("VERIFIED_EMAIL_REQUIRED")) {
    return "Başvuru için Google hesabıyla giriş yapın.";
  }
  if (code.includes("resource-exhausted") || message.includes("RATE_LIMIT_EXCEEDED")) {
    return "Çok sık istek gönderildi. Bir dakika bekleyip sayfayı yenileyin.";
  }
  if (code.includes("failed-precondition") || code.includes("internal")) {
    return "İşlem tamamlanamadı. Lütfen tekrar deneyin.";
  }
  return "Bağlantı kurulamadı. Sayfayı yenileyip tekrar deneyin.";
}


function formatCode(value: string): string {
  return value.length > 4 ? `${value.slice(0, 4)} ${value.slice(4)}` : value;
}

export function BrandMark({ compact = false, label = "Yönetim Paneli" }: { compact?: boolean; label?: string }) {
  return (
    <div className={`brand-mark ${compact ? "brand-mark--compact" : ""}`}>
      <img src="/good4-logo.png" alt="Good4" />
      <div>
        <span>Good4</span>
        {!compact && <small>{label}</small>}
      </div>
    </div>
  );
}

function LoginScreen({ portal }: { portal: PortalEntrance }) {
  const community = portal === "community";
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [showPassword, setShowPassword] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [message, setMessage] = useState("");
  const [resetSent, setResetSent] = useState(false);
  const [googleSubmitting, setGoogleSubmitting] = useState(false);

  useEffect(() => {
    let active = true;
    void googleRedirectErrorMessage().then((text) => {
      if (active && text) setMessage(text);
    });
    return () => {
      active = false;
    };
  }, []);

  async function handleGoogle() {
    setMessage("");
    setResetSent(false);
    setGoogleSubmitting(true);
    try {
      await signInWithGoogle();
    } catch (error) {
      if (!isPopupDismissed(error)) setMessage(authErrorMessage(error));
    } finally {
      setGoogleSubmitting(false);
    }
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setMessage("");
    setResetSent(false);
    setSubmitting(true);
    try {
      await signInWithEmailAndPassword(auth, email.trim(), password);
    } catch (error) {
      setMessage(authErrorMessage(error));
    } finally {
      setSubmitting(false);
    }
  }

  async function handleReset() {
    setMessage("");
    setResetSent(false);
    if (!email.trim()) {
      setMessage("Önce e-posta adresinizi yazın.");
      return;
    }
    try {
      await sendPasswordResetEmail(auth, email.trim());
      setResetSent(true);
    } catch (error) {
      setMessage(authErrorMessage(error));
    }
  }

  return (
    <main className="login-shell">
      <section className="login-form-area">
        <div className="login-card">
          <div className="login-card__brand"><BrandMark label={community ? "Topluluk Paneli" : "Yönetim Paneli"} /></div>
          <h1>{community ? "Topluluk paneline giriş" : "Yönetim paneline giriş"}</h1>
          <p className="card-intro">
            {community
              ? "Topluluğunuzun yönetici hesabıyla devam edin."
              : "Good4 tarafından tanımlanan hesabınızla devam edin."}
          </p>

          <form onSubmit={handleSubmit} noValidate>
            <label className="field-label" htmlFor="email">E-posta</label>
            <input
              id="email"
              name="email"
              type="email"
              autoComplete="email"
              value={email}
              onChange={(event) => setEmail(event.target.value)}
              placeholder="ornek@good4tr.com"
              required
            />

            <div className="label-row">
              <label className="field-label" htmlFor="password">Şifre</label>
              <button className="text-button" type="button" onClick={handleReset}>
                Şifremi unuttum
              </button>
            </div>
            <div className="password-field">
              <input
                id="password"
                name="password"
                type={showPassword ? "text" : "password"}
                autoComplete="current-password"
                value={password}
                onChange={(event) => setPassword(event.target.value)}
                placeholder="Şifreniz"
                required
              />
              <button
                type="button"
                onClick={() => setShowPassword((current) => !current)}
                aria-label={showPassword ? "Şifreyi gizle" : "Şifreyi göster"}
              >
                {showPassword ? "Gizle" : "Göster"}
              </button>
            </div>

            {message && <div className="inline-message inline-message--error" role="alert">{message}</div>}
            {resetSent && (
              <div className="inline-message inline-message--success" role="status">
                Şifre yenileme bağlantısı e-posta adresinize gönderildi.
              </div>
            )}

            <button className="primary-button" type="submit" disabled={submitting || !email || !password}>
              {submitting ? <><span className="spinner" /> Giriş yapılıyor</> : "Giriş yap"}
            </button>
          </form>
          <div className="auth-divider"><span>veya</span></div>
          <button className="secondary-button google-button" type="button" onClick={() => void handleGoogle()} disabled={googleSubmitting}>
            {googleSubmitting ? "Google açılıyor…" : "Google ile giriş yap"}
          </button>
          <p className="support-copy">
            {community ? (
              <>Topluluğunuz henüz Good4'da değilse <a href="/topluluk-basvuru">başvuru yapın</a>.<br />
                Good4 ekibi misiniz? <a href={STAFF_PANEL_URL}>Yönetim paneline gidin</a>.</>
            ) : (
              <>Hesap erişimi için Good4 yöneticinizle iletişime geçin.<br />
                Topluluk yöneticisi misiniz? <a href={COMMUNITY_PANEL_URL}>Topluluk paneline gidin</a>.</>
            )}
          </p>
        </div>
      </section>
    </main>
  );
}

function AccessError({ message, onRetry }: { message: string; onRetry?: () => void }) {
  return (
    <main className="centered-page">
      <div className="access-card">
        <BrandMark compact />
        <div className="result-icon result-icon--error" aria-hidden="true">!</div>
        <h1>Panele erişilemiyor</h1>
        <p>{message}</p>
        <div style={{ display: "flex", flexDirection: "column", gap: "0.5rem", width: "100%" }}>
          {onRetry && (
            <button className="primary-button" onClick={onRetry}>Tekrar dene</button>
          )}
          <button className="secondary-button" onClick={() => void signOut(auth)}>Farklı hesapla giriş yap</button>
        </div>
      </div>
    </main>
  );
}

/** A signed-in account that belongs to the other entrance is sent there instead of being shown its panel here. */
function WrongPortal({ portal }: { portal: PortalEntrance }) {
  const toCommunity = portal === "staff";
  return (
    <main className="centered-page">
      <div className="access-card">
        <BrandMark compact />
        <h1>{toCommunity ? "Topluluk paneline gidin" : "Bu panel topluluklar içindir"}</h1>
        <p>
          {toCommunity
            ? "Bu hesap bir topluluk yöneticisi hesabı. Topluluğunuzu topluluk panelinden yönetebilirsiniz."
            : "Bu hesap Good4 yönetim paneline aittir."}
        </p>
        <a className="primary-button" href={toCommunity ? COMMUNITY_PANEL_URL : STAFF_PANEL_URL}>
          {toCommunity ? "Topluluk paneline git" : "Yönetim paneline git"}
        </a>
        <button className="secondary-button" onClick={() => void signOut(auth)}>Farklı hesapla giriş yap</button>
      </div>
    </main>
  );
}

function firestoreDate(value: unknown): Date | null {
  if (!value || typeof value !== "object" || !("toDate" in value) || typeof value.toDate !== "function") return null;
  const date = value.toDate();
  return date instanceof Date && !Number.isNaN(date.getTime()) ? date : null;
}

function businessDateKey(value: Date): string {
  return new Intl.DateTimeFormat("en-CA", { timeZone: "Europe/Istanbul" }).format(value);
}

function formatBusinessUsageDate(value: Date | null): string {
  if (!value) return "Tarih bekleniyor";
  return new Intl.DateTimeFormat("tr-TR", {
    dateStyle: "medium",
    timeStyle: "short",
    timeZone: "Europe/Istanbul",
  }).format(value);
}

function BusinessUsageList({ items, compact = false }: { items: BusinessRedemption[]; compact?: boolean }) {
  if (items.length === 0) {
    return (
      <EmptyState
        title="Henüz kullanım yok"
        description="Topluluk kuponları, İndirimler ve Askıda Yemek kodları doğrulandığında burada görünecek."
      />
    );
  }

  return (
    <Table label="Kupon kullanımları" className={`business-usage-table ${compact ? "is-compact" : ""}`}>
      <div className="business-usage-table__header" role="row">
        <span role="columnheader">Kampanya</span>
        <span role="columnheader">Kullanım zamanı</span>
        <span role="columnheader">Durum</span>
      </div>
      <div role="rowgroup">
        {items.map((item) => (
          <div className="business-usage-table__row" role="row" key={`${item.source}:${item.id}`}>
            <div role="cell" data-label="Kampanya">
              <strong>{item.campaignTitle}</strong>
              <small>
                {item.source === "communityCoupon" ? "Topluluk kuponu" : item.source === "businessDiscount" ? "İndirimler" : "Askıda Yemek"}
                {item.communityName ? ` · ${item.communityName}` : ""}
                {item.discountLabel ? ` · ${item.discountLabel}` : ""}
              </small>
              {item.code ? <span>Kod •••• {item.code.slice(-4)}</span> : null}
            </div>
            <time role="cell" data-label="Kullanım zamanı" dateTime={item.redeemedAt?.toISOString()}>{formatBusinessUsageDate(item.redeemedAt)}</time>
            <div role="cell" data-label="Durum"><span className="event-state-pill is-checked">Başarılı</span></div>
          </div>
        ))}
      </div>
    </Table>
  );
}

function VerificationPanel({ user, context }: { user: User; context: BusinessContext }) {
  const [section, setSection] = useState<BusinessSection>("verify");
  const [code, setCode] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [feedback, setFeedback] = useState<Feedback | null>(null);
  const [campaignTitle, setCampaignTitle] = useState("");
  const [redemptions, setRedemptions] = useState<BusinessRedemption[]>([]);
  const [usageLoading, setUsageLoading] = useState(true);
  const [usageError, setUsageError] = useState("");
  const [usageSearch, setUsageSearch] = useState("");
  const [usagePeriod, setUsagePeriod] = useState<"all" | "today" | "month">("all");
  const codeInput = useRef<HTMLInputElement>(null);
  const usageGeneration = useRef(0);
  const normalizedCode = normalizeCode(code);

  const refreshUsage = useCallback(
    async (showLoader = true) => {
      const generation = ++usageGeneration.current;
      const isCurrent = () => usageGeneration.current === generation;
      setUsageLoading(showLoader);
      try {
        const response = await listBusinessRedemptions();
        if (!isCurrent()) return;
        setRedemptions(
          response.data.redemptions.map((item) => ({
            ...item,
            code: item.code,
            campaignId: item.id,
            campaignTitle: item.title,
            redeemedAt: new Date(item.redeemedAt),
          })),
        );
        setUsageError("");
      } catch (error) {
        if (isCurrent()) setUsageError(functionErrorMessage(error));
      } finally {
        if (isCurrent()) setUsageLoading(false);
      }
    },
    [context.organizationId],
  );

  useEffect(() => {
    void refreshUsage();
    return () => { usageGeneration.current++; };
  }, [refreshUsage]);

  async function handleVerify(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const route = couponCodeRoute(normalizedCode);
    if (submitting) return;
    if (!route) {
      setFeedback({
        tone: "error",
        title: "Kod eksik görünüyor",
        description: "Öğrencinin gösterdiği kodun tamamını girin.",
      });
      return;
    }

    setSubmitting(true);
    setFeedback(null);
    setCampaignTitle("");
    try {
      const isLegacyCode = route === "legacy";
      const response = await (route === "communityCoupon"
        ? redeemCommunityCouponCode({ code: normalizedCode })
        : isLegacyCode
          ? redeemLegacyTestCoupon({ code: normalizedCode })
          : redeemCampaignCode({ code: normalizedCode }));
      const nextFeedback = feedbackByOutcome[response.data.outcome];
      setFeedback(nextFeedback);
      setCampaignTitle(
        [
          response.data.couponTitle ?? response.data.campaignTitle,
          response.data.communityName,
          response.data.discountConditions,
          response.data.discountLabel ? `${response.data.discountLabel} uygula` : "",
        ]
          .filter(Boolean)
          .join(" · "),
      );
      if (response.data.outcome === "redeemed") {
        setCode("");
        if (!isLegacyCode) await refreshUsage(false);
      }
    } catch (error) {
      setFeedback({
        tone: "error",
        title: "Kod doğrulanamadı",
        description: functionErrorMessage(error),
      });
    } finally {
      setSubmitting(false);
      window.setTimeout(() => codeInput.current?.focus(), 0);
    }
  }

  function resetForm() {
    setCode("");
    setFeedback(null);
    setCampaignTitle("");
    codeInput.current?.focus();
  }

  const currentDate = new Date();
  const todayKey = businessDateKey(currentDate);
  const monthKey = todayKey.slice(0, 7);
  const todayUsage = redemptions.filter((item) => item.redeemedAt && businessDateKey(item.redeemedAt) === todayKey).length;
  const monthUsage = redemptions.filter((item) => item.redeemedAt && businessDateKey(item.redeemedAt).startsWith(monthKey)).length;
  const normalizedUsageSearch = usageSearch.trim().toLocaleLowerCase("tr-TR");
  const filteredUsage = redemptions.filter((item) => {
    const matchesSearch = !normalizedUsageSearch
      || `${item.campaignTitle} ${item.code}`.toLocaleLowerCase("tr-TR").includes(normalizedUsageSearch);
    const itemDateKey = item.redeemedAt ? businessDateKey(item.redeemedAt) : "";
    const matchesPeriod = usagePeriod === "all"
      || (usagePeriod === "today" && itemDateKey === todayKey)
      || (usagePeriod === "month" && itemDateKey.startsWith(monthKey));
    return matchesSearch && matchesPeriod;
  });

  return (
    <BusinessAppShell
      businessName={context.organizationName}
      userEmail={user.email ?? ""}
      activeSection={section}
      usageCount={redemptions.length}
      onNavigate={(nextSection) => {
        setSection(nextSection);
        window.scrollTo({ top: 0, behavior: "smooth" });
      }}
      onLogout={() => void signOut(auth)}
    >
      {section === "overview" ? (
        <div className="business-page business-overview">
          <PageHeader
            title="Genel Bakış"
            description="İşletmenin Good4 üzerindeki güncel V2 kampanya kullanımlarını hızlıca takip et."
            action={<Button variant="primary" icon="verify" onClick={() => setSection("verify")}>Kupon Doğrula</Button>}
          />
          {usageError ? <div className="inline-message inline-message--error" role="alert">{usageError}</div> : null}
          <section className="community-stat-grid business-stat-grid" aria-label="İşletme kullanım özeti">
            <StatCard label="Listelenen bugünkü kullanım" value={usageLoading ? "—" : todayUsage} detail="Yüklenen kayıtlardaki bugünkü V2 kodları" />
            <StatCard label="Listelenen bu ay" value={usageLoading ? "—" : monthUsage} detail="Yüklenen kayıtlardaki bu ayın V2 kodları" />
            <StatCard label="Listelenen doğrulama" value={usageLoading ? "—" : redemptions.length} detail="Topluluk kuponu, İndirimler ve Askıda Yemek için kaynak başına son 100 kullanım" />
          </section>
          <Card className="business-recent-card">
            <div className="business-card-heading"><div><h2>Son Kullanımlar</h2><p>En son doğrulanan V2 kampanya kodları.</p></div><Button variant="ghost" onClick={() => setSection("usage")}>Tümünü gör</Button></div>
            {usageLoading ? <div className="business-list-skeleton" aria-label="Kullanımlar yükleniyor" aria-busy="true"><span /><span /><span /></div> : <BusinessUsageList items={redemptions.slice(0, 5)} compact />}
          </Card>
        </div>
      ) : null}

      {section === "verify" ? (
        <div className="business-page business-verify-page">
          <PageHeader title="Kupon Doğrula" description="Öğrencinin kampanya kodunu girerek doğrula." />
          <div className="business-verify-layout">
            <Card className="business-verification-card">
              <div className="business-verification-card__heading"><span aria-hidden="true"><CommunityIcon name="verify" /></span><div><h2>Kampanya kodu</h2><p>Kodu boşluklarıyla birlikte veya doğrudan yazabilirsin.</p></div></div>
              <form onSubmit={handleVerify}>
                <label className="field-label" htmlFor="campaign-code">Kampanya kodunu gir</label>
                <div className="code-input-wrap">
                  <input
                    ref={codeInput}
                    id="campaign-code"
                    name="campaign-code"
                    type="text"
                    inputMode="text"
                    autoComplete="off"
                    pattern="[A-Za-z0-9 -]*"
                    spellCheck={false}
                    value={formatCode(normalizedCode)}
                    onChange={(event) => {
                      setCode(event.target.value);
                      setFeedback(null);
                    }}
                    placeholder="1234 5678"
                    aria-describedby="code-help"
                    autoFocus
                  />
                  {normalizedCode ? <button type="button" className="clear-button" onClick={resetForm} aria-label="Kodu temizle">×</button> : null}
                </div>
                <p id="code-help" className="field-help">4 haneli topluluk kuponu, 6 haneli Good4Test veya 8 haneli Askıda Yemek kodunu kullan. Daha önce verilmiş harfli kampanya kodlarını da girebilirsin.</p>
                <Button className="business-verify-button" variant="primary" type="submit" disabled={submitting || !couponCodeRoute(normalizedCode)}>
                  {submitting ? <><span className="spinner" /> Kontrol ediliyor</> : "Doğrula"}
                </Button>
              </form>

              {feedback ? (
                <div className={`business-result business-result--${feedback.tone}`} role="status" aria-live="polite">
                  <div className={`result-icon result-icon--${feedback.tone}`} aria-hidden="true">{feedback.tone === "success" ? "✓" : feedback.tone === "warning" ? "!" : "×"}</div>
                  <div>
                    <span>{feedback.tone === "success" ? "Doğrulama başarılı" : "Doğrulama sonucu"}</span>
                    <h2>{feedback.title}</h2>
                    {campaignTitle ? (
                      <strong className="verification-coupon-title">{campaignTitle}</strong>
                    ) : null}
                    <p>{feedback.description}</p>
                    <Button type="button" variant="secondary" onClick={resetForm}>
                      Yeni kod doğrula
                    </Button>
                  </div>
                </div>
              ) : null}
            </Card>
            <aside className="business-verify-note"><strong>Hızlı doğrulama</strong><p>İşlem başarılı olduğunda kod mevcut akışta otomatik olarak kullanılmış sayılır. İkinci bir onay adımı gerekmez.</p></aside>
          </div>
        </div>
      ) : null}

      {section === "usage" ? (
        <div className="business-page">
          <PageHeader title="Kullanımlar" description="Topluluk kuponu, İndirimler ve Askıda Yemek için kaynak başına son 100 kullanımını incele." action={<Button variant="primary" icon="verify" onClick={() => setSection("verify")}>Kupon Doğrula</Button>} />
          {usageError ? <div className="inline-message inline-message--error" role="alert">{usageError}</div> : null}
          <Card className="business-usage-card">
            <div className="business-usage-toolbar">
              <label><span className="visually-hidden">Kullanımlarda ara</span><input type="search" value={usageSearch} onChange={(event) => setUsageSearch(event.target.value)} placeholder="Kampanya veya kod ara" /></label>
              <label><span className="visually-hidden">Tarihe göre filtrele</span><select value={usagePeriod} onChange={(event) => setUsagePeriod(event.target.value as typeof usagePeriod)}><option value="all">Tüm tarihler</option><option value="today">Bugün</option><option value="month">Bu ay</option></select></label>
            </div>
            {usageLoading ? <div className="business-list-skeleton" aria-label="Kullanımlar yükleniyor" aria-busy="true"><span /><span /><span /></div> : filteredUsage.length > 0 ? <BusinessUsageList items={filteredUsage} /> : <EmptyState title="Eşleşen kullanım bulunamadı" description="Arama metnini veya tarih filtresini değiştirerek tekrar dene." action={<Button variant="ghost" onClick={() => { setUsageSearch(""); setUsagePeriod("all"); }}>Filtreleri temizle</Button>} />}
          </Card>
        </div>
      ) : null}

      {section === "profile" ? (
        <div className="business-page business-profile-page">
          <PageHeader title="İşletme Profili" description="Good4 işletme hesabına bağlı temel bilgileri görüntüle." />
          <Card className="business-profile-card">
            <div className="business-card-heading"><div><h2>İşletme Bilgileri</h2><p>Bu bilgiler mevcut Good4 kurum kaydından gelir.</p></div></div>
            <dl>
              <div><dt>İşletme adı</dt><dd>{context.organizationName}</dd></div>
              <div><dt>Hesap e-postası</dt><dd>{user.email ?? "Belirtilmedi"}</dd></div>
              <div><dt>Panel yetkisi</dt><dd>{context.membershipRole === "owner" ? "İşletme sahibi" : "Personel"}</dd></div>
              <div><dt>Hesap durumu</dt><dd><span className="event-state-pill is-checked">Aktif</span></dd></div>
            </dl>
            <p className="business-profile-note">Profil alanlarını değiştiren mevcut bir iş akışı bulunmadığı için bu ekran salt okunurdur. Güncelleme için Good4 yöneticinle iletişime geç.</p>
          </Card>
        </div>
      ) : null}
    </BusinessAppShell>
  );
}

function formatCommunityEventDate(dateValue: string, timeValue: string): string {
  const eventDate = new Date(`${dateValue}T${timeValue || "12:00"}:00`);
  if (Number.isNaN(eventDate.getTime())) return [dateValue, timeValue].filter(Boolean).join(" · ");
  const formattedDate = new Intl.DateTimeFormat("tr-TR", {
    day: "numeric",
    month: "long",
    weekday: "short",
    timeZone: "Europe/Istanbul",
  }).format(eventDate);
  return timeValue ? `${formattedDate} · ${timeValue}` : formattedDate;
}

function formatCommunityParticipantDate(value: string | null): string {
  if (!value) return "Tarih bilgisi yok";
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return "Tarih bilgisi yok";
  return new Intl.DateTimeFormat("tr-TR", {
    dateStyle: "medium",
    timeStyle: "short",
    timeZone: "Europe/Istanbul",
  }).format(date);
}

function CommunityPanel({
  user,
  context,
}: {
  user: User;
  context: Extract<PortalContext, { portalRole: "community" }>;
}) {
  const [tab, setTab] = useState<CommunitySection>("overview");
  const [data, setData] = useState<CommunityDashboardData | null>(null);
  const [quizCount, setQuizCount] = useState<number | undefined>(undefined);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [busyId, setBusyId] = useState("");
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [copiedEventId, setCopiedEventId] = useState("");
  const [editingId, setEditingId] = useState("");
  const [title, setTitle] = useState("");
  const [description, setDescription] = useState("");
  const [date, setDate] = useState("");
  const [time, setTime] = useState("");
  const [endTime, setEndTime] = useState("");
  const [location, setLocation] = useState("");
  const [capacity, setCapacity] = useState("");
  const [categoryId, setCategoryId] = useState("");
  const [runStickerId, setRunStickerId] = useState("");
  const [businessId, setBusinessId] = useState("");
  const [discountType, setDiscountType] = useState<"percentage" | "fixed" | "freeItem">(
    "percentage",
  );
  const [discountValue, setDiscountValue] = useState("");
  const [totalLimit, setTotalLimit] = useState("");
  const [couponStartsOn, setCouponStartsOn] = useState("");
  const [dailyLimit, setDailyLimit] = useState("");
  const [freeItem, setFreeItem] = useState("");
  const [eventView, setEventView] = useState<EventView>("list");
  const [selectedEventId, setSelectedEventId] = useState("");
  const [eventSearch, setEventSearch] = useState("");
  const [eventTab, setEventTab] = useState<EventsTab>("upcoming");
  const [pendingCancellation, setPendingCancellation] = useState<CommunityEntry | null>(null);
  // Drafts stay drafts until the manager explicitly publishes; publishing can't be undone.
  const [editingStatus, setEditingStatus] = useState<"new" | "draft" | "published">("new");
  const [publishConfirmOpen, setPublishConfirmOpen] = useState(false);
  const isManager = context.membershipRole === "manager";
  useEffect(() => {
    if (!notice) return;
    const id = window.setTimeout(() => setNotice(""), 6000);
    return () => window.clearTimeout(id);
  }, [notice]);
  useEffect(() => {
    if (!error) return;
    const id = window.setTimeout(() => setError(""), 9000);
    return () => window.clearTimeout(id);
  }, [error]);

  const dashboardRequest = useRef<{ key: string; promise: Promise<void> } | null>(null);
  const dashboardGeneration = useRef(0);
  const [businessesLoading, setBusinessesLoading] = useState(false);
  const feedback = {
    reportError: (requestError: unknown) => setError(functionErrorMessage(requestError)),
    notify: setNotice,
    clearFeedback: () => { setError(""); setNotice(""); },
  };
  const gate = useEventGate({
    ...feedback,
    organizationId: context.organizationId,
    eventId: selectedEventId,
    active: tab === "events" && eventView === "detail",
    onAttendanceChange: (eventId, delta) => setData((current) => current ? {
      ...current,
      entries: current.entries.map((entry) => entry.kind === "event" && entry.id === eventId
        ? { ...entry, attendanceCount: Math.max(0, entry.attendanceCount + delta) } : entry),
    } : current),
  });
  const team = useCommunityTeam({ ...feedback, organizationId: context.organizationId, active: tab === "team" && isManager });
  async function refresh(showLoader = true, cursor?: string) {
    const section = tab === "coupons" ? "coupons" : "events";
    const key = `${section}:${cursor ?? ""}`;
    if (showLoader && dashboardRequest.current?.key === key) return dashboardRequest.current.promise;
    const generation = ++dashboardGeneration.current;
    const isCurrent = () => dashboardGeneration.current === generation;
    setLoading(showLoader);
    setBusinessesLoading(false);
    const promise = (async () => {
      try {
        const [dashboard, couponPage] = await Promise.all([
          cursor && section === "coupons" ? null : getCommunityPortalDashboard({
            section: "events",
            ...(section === "events" && cursor ? { cursor } : {}),
          }),
          cursor && section === "events" ? null : listCommunityCoupons(
            cursor ? { cursor, includeBusinesses: false } : {},
          ),
        ]);
        if (!isCurrent()) return;
        setData((current) => {
          const base = dashboard?.data ?? current;
          if (!base) return current;
          const entries = [...(dashboard?.data.entries ?? []), ...(couponPage?.data.coupons.map(couponEntry) ?? [])];
          return {
            ...base,
            businesses: cursor ? current?.businesses ?? base.businesses : couponPage?.data.businesses ?? base.businesses,
            businessesNextCursor: cursor ? current?.businessesNextCursor : couponPage?.data.businessesNextCursor,
            entries: cursor && current ? [...new Map([...current.entries, ...entries].map((entry) => [`${entry.kind}:${entry.id}`, entry])).values()] : entries,
            nextCursor: section === "coupons" ? couponPage?.data.nextCursor ?? null : dashboard?.data.nextCursor ?? null,
          };
        });
        if (!cursor && couponPage) setBusinessId((current) => current || couponPage.data.businesses[0]?.id || "");
        setError("");
      } catch (requestError) {
        if (isCurrent()) setError(functionErrorMessage(requestError));
      } finally {
        if (showLoader && isCurrent()) setLoading(false);
      }
    })();
    dashboardRequest.current = { key, promise };
    try { await promise; } finally { if (dashboardRequest.current?.promise === promise) dashboardRequest.current = null; }
  }
  useEffect(() => {
    void refresh();
    return () => { dashboardGeneration.current++; dashboardRequest.current = null; setBusinessesLoading(false); };
  }, [tab === "coupons"]);

  // Event actions only change events; refetching coupons too would waste the coupon rate limit.
  async function refreshEvents() {
    const generation = dashboardGeneration.current;
    try {
      const dashboard = await getCommunityPortalDashboard({ section: "events" });
      if (dashboardGeneration.current !== generation) return;
      setData((current) => current ? {
        ...dashboard.data,
        businesses: current.businesses,
        businessesNextCursor: current.businessesNextCursor,
        entries: [...dashboard.data.entries, ...current.entries.filter((entry) => entry.kind === "coupon")],
      } : current);
    } catch (requestError) { if (dashboardGeneration.current === generation) setError(functionErrorMessage(requestError)); }
  }

  async function loadMoreBusinesses() {
    const cursor = data?.businessesNextCursor;
    if (!cursor || businessesLoading) return;
    const generation = dashboardGeneration.current;
    const isCurrent = () => dashboardGeneration.current === generation;
    setBusinessesLoading(true);
    try {
      const response = await listCommunityCoupons({ businessesOnly: true, businessesCursor: cursor });
      if (!isCurrent()) return;
      setData((current) => current ? {
        ...current,
        businesses: [...new Map([...current.businesses, ...response.data.businesses].map((business) => [business.id, business])).values()],
        businessesNextCursor: response.data.businessesNextCursor,
      } : current);
      setError("");
    } catch (requestError) { if (isCurrent()) setError(functionErrorMessage(requestError)); }
    finally { if (isCurrent()) setBusinessesLoading(false); }
  }

  function resetForm() {
    setEditingId("");
    setTitle("");
    setDescription("");
    setDate("");
    setTime("");
    setEndTime("");
    setEditingStatus("new");
    setLocation("");
    setCapacity("");
    setCategoryId("");
    setRunStickerId("");
    setDiscountValue("");
    setTotalLimit("");
    setCouponStartsOn("");
    setDailyLimit("");
    setFreeItem("");
  }

  function editEntry(entry: CommunityEntry) {
    setTab(entry.kind === "event" ? "events" : "coupons");
    if (entry.kind === "event") setEventView("form");
    setEditingId(entry.id);
    setTitle(entry.title);
    setDescription(entry.description);
    setDate(entry.date);
    setTime(entry.time);
    setEndTime(entry.endTime ?? "");
    setEditingStatus(entry.status === "draft" ? "draft" : "published");
    setLocation(entry.location);
    setCapacity(entry.capacity ? String(entry.capacity) : "");
    setCategoryId(entry.categoryId ?? "");
    setRunStickerId(entry.runStickerId ?? "");
    setBusinessId(entry.businessId || data?.businesses[0]?.id || "");
    setDiscountType(entry.discountType);
    setDiscountValue(entry.discountValue ? String(entry.discountValue) : "");
    setTotalLimit(entry.totalLimit ? String(entry.totalLimit) : "");
    setCouponStartsOn(entry.startsOn ?? "");
    setDailyLimit(entry.dailyLimit ? String(entry.dailyLimit) : "");
    setFreeItem(entry.freeItem ?? "");
    window.scrollTo({ top: 0, behavior: "smooth" });
  }

  async function copyEventLink(entry: CommunityEntry) {
    const url = eventShareUrl(entry.id);
    try {
      await navigator.clipboard.writeText(url);
    } catch {
      // Clipboard can be unavailable (older browsers, denied permission): show the link to copy by hand.
      window.prompt("Etkinlik linki", url);
      return;
    }
    setCopiedEventId(entry.id);
    window.setTimeout(() => setCopiedEventId((current) => (current === entry.id ? "" : current)), 2000);
  }

  function duplicateEntry(entry: CommunityEntry) {
    editEntry(entry);
    // A copy is a brand-new draft: same details, new date.
    setEditingId("");
    setEditingStatus("new");
    setDate("");
    setTitle(entry.title);
    setNotice("Etkinlik kopyalandı. Yeni tarihi seçip kaydet.");
  }

  function eventEndDate(): string | undefined {
    if (!endTime || !date) return undefined;
    if (endTime > time) return date;
    const next = new Date(`${date}T12:00:00Z`);
    next.setUTCDate(next.getUTCDate() + 1);
    return next.toISOString().slice(0, 10);
  }

  async function saveEvent(status: "published" | "draft") {
    if (saving) return;
    setSaving(true);
    setError("");
    setNotice("");
    try {
      const endDate = eventEndDate();
      await saveCommunityPortalEntry({
        ...(editingId ? { entryId: editingId } : {}),
        kind: "event",
        title: title.trim(),
        description: description.trim(),
        date,
        time,
        ...(endDate ? { endDate, endTime } : {}),
        status,
        location: location.trim(),
        capacity: Number.parseInt(capacity || "0", 10),
        categoryId,
        ...(data?.community.runCardEnabled && runStickerId ? { runStickerId } : {}),
      });
      setNotice(status === "draft"
        ? "Taslak kaydedildi. Öğrenciler henüz göremez."
        : editingStatus === "published" ? "Etkinlik güncellendi." : "Etkinlik yayınlandı; takipçilere bildirim gidiyor.");
      setPublishConfirmOpen(false);
      resetForm();
      await refreshEvents();
      setEventTab(status === "draft" ? "draft" : "upcoming");
      setEventView("list");
    } catch (requestError) {
      setError(functionErrorMessage(requestError));
      setPublishConfirmOpen(false);
    } finally {
      setSaving(false);
    }
  }

  function submitEventForm(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (editingStatus === "published") void saveEvent("published");
    else setPublishConfirmOpen(true);
  }

  async function saveEntry(event: FormEvent<HTMLFormElement>, kind: "event" | "coupon") {
    event.preventDefault();
    if (kind === "event") return submitEventForm(event);
    if (saving) return;
    setSaving(true);
    setError("");
    setNotice("");
    try {
      await saveCommunityCoupon({
          ...(editingId ? { couponId: editingId } : {}),
          title: title.trim(),
          description: description.trim(),
          businessId,
          discountType,
          discountValue: discountType === "freeItem" ? 0 : Number(discountValue),
          freeItem: freeItem.trim(),
          totalLimit: Number(totalLimit),
          dailyLimit: dailyLimit ? Number(dailyLimit) : null,
          startsAt: new Date(`${couponStartsOn}T00:00:00+03:00`).toISOString(),
          endsAt: new Date(`${date}T23:59:59.999+03:00`).toISOString(),
        });
      setNotice(`Kupon ${editingId ? "güncellendi" : "oluşturuldu"}; Good4 onayına gönderildi.`);
      resetForm();
      await refresh(false);
    } catch (requestError) {
      setError(functionErrorMessage(requestError));
    } finally {
      setSaving(false);
    }
  }

  async function performCancelEntry(entry: CommunityEntry) {
    setBusyId(entry.id);
    setError("");
    setNotice("");
    try {
      if (entry.kind === "coupon") await endCommunityCoupon({ couponId: entry.id });
      else await cancelCommunityPortalEntry({ entryId: entry.id });
      setNotice(entry.kind === "coupon" ? "Kupon sonlandırıldı." : entry.status === "draft" ? "Taslak kaldırıldı." : "Etkinlik iptal edildi; kayıtlı öğrencilere bildirim gidiyor.");
      if (editingId === entry.id) resetForm();
      await (entry.kind === "event" ? refreshEvents() : refresh(false));
    } catch (requestError) {
      setError(functionErrorMessage(requestError));
    } finally {
      setBusyId("");
    }
  }

  async function cancelEntry(entry: CommunityEntry) {
    if (!window.confirm(`“${entry.title}” kuponunu sonlandırmak istiyor musunuz? Bu işlem geri alınamaz.`)) return;
    await performCancelEntry(entry);
  }

  const events = data?.entries.filter((entry) => entry.kind === "event") ?? [];
  const coupons = data?.entries.filter((entry) => entry.kind === "coupon") ?? [];
  const activeEvents = events.filter((entry) => entry.status === "published");
  const activeCoupons = coupons.filter((entry) => entry.status === "published");
  const upcomingEvents = events
    .filter((entry) => eventInTab(entry, "upcoming"))
    .slice()
    .sort((left, right) => `${left.date}T${left.time}`.localeCompare(`${right.date}T${right.time}`));
  const attendance = activeEvents.reduce((sum, entry) => sum + entry.attendanceCount, 0);
  const selectedEvent = events.find((entry) => entry.id === selectedEventId) ?? null;
  const editingEvent = events.find((entry) => entry.id === editingId && entry.kind === "event") ?? null;

  function navigate(section: CommunitySection) {
    setError("");
    setNotice("");
    if (section === "events" || section === "coupons" || section === "quizzes") resetForm();
    if (section === "events") setEventView("list");
    setTab(section);
    window.scrollTo({ top: 0, behavior: "smooth" });
  }

  function startNewEvent() {
    resetForm();
    setTab("events");
    setEventView("form");
    window.scrollTo({ top: 0, behavior: "smooth" });
  }

  function manageEvent(entry: CommunityEntry) {
    setSelectedEventId(entry.id);
    setTab("events");
    setEventView("detail");
    window.scrollTo({ top: 0, behavior: "smooth" });
  }

  function closeEventForm() {
    resetForm();
    setEventView("list");
    window.scrollTo({ top: 0, behavior: "smooth" });
  }

  async function confirmEventCancellation() {
    if (!pendingCancellation) return;
    await performCancelEntry(pendingCancellation);
    setPendingCancellation(null);
  }

  return (
    <CommunityAppShell
      communityName={data?.community.name ?? context.organizationName}
      university={data?.community.university ?? context.university}
      logoUrl={data?.community.logoUrl ?? ""}
      userEmail={user.email ?? ""}
      activeSection={tab}
      counts={{ events: events.length, coupons: coupons.length, quizzes: quizCount }}
      showQuizzes={true}
      showTeam={isManager}
      onNavigate={navigate}
      onLogout={() => void signOut(auth)}
    >
      {loading ? <CommunityDashboardSkeleton /> : null}

      {!loading ? (
        <>
          {tab === "overview" ? (
            <PageHeader
              title="Genel Bakış"
              description="Topluluğunun güncel durumunu, yaklaşan etkinliklerini ve katılım verilerini tek yerden takip et."
              action={<Button variant="primary" icon="calendar" onClick={startNewEvent}>Etkinlik Oluştur</Button>}
            />
          ) : null}
          {tab === "coupons" ? (
            <PageHeader title="Kuponlar" description="Topluluğuna özel işletme kuponlarını oluştur ve yayın durumlarını yönet." />
          ) : null}

          {error && tab !== "quizzes" ? (
            <div className="inline-message inline-message--error admin-message" role="alert">{error}</div>
          ) : null}
          {notice ? (
            <div className="inline-message inline-message--success admin-message" role="status">{notice}</div>
          ) : null}

          {data?.nextCursor && (
            <Button disabled={loading} onClick={() => void refresh(true, data.nextCursor!)}>Daha fazla kayıt yükle</Button>
          )}
          {data && tab === "overview" ? (
            <div className="community-overview">
              <section className="community-stat-grid" aria-label="Topluluk özeti">
                <StatCard label="Takipçi" value={data.followerCount} detail="Topluluğu takip eden öğrenci" />
                <StatCard label="Yaklaşan etkinlik" value={upcomingEvents.length} detail="Yayında ve tarihi yaklaşan" />
                <StatCard label="Toplam katılım" value={attendance} detail="Etkinliklerde giriş yapan" />
                <StatCard
                  label="Aktif kupon"
                  value={activeCoupons.length}
                  detail="Şu anda yayında olan"
                />
              </section>

              <section className="community-overview-section" aria-labelledby="upcoming-events-title">
                <div className="community-section-heading">
                  <div>
                    <h2 id="upcoming-events-title">Yaklaşan Etkinlikler</h2>
                    <p>Şu an süren ve yayındaki etkinlikler.</p>
                  </div>
                  <Button variant="ghost" onClick={() => void refresh(false)}>Şimdi yenile</Button>
                </div>

                {upcomingEvents.length === 0 ? (
                  <EmptyState
                    title="Yaklaşan etkinlik bulunmuyor"
                    description="Yeni bir etkinlik oluşturarak topluluğunu yeniden bir araya getir."
                    action={<Button variant="secondary" icon="calendar" onClick={startNewEvent}>Etkinlik oluştur</Button>}
                  />
                ) : (
                  <div className="gate-overview-list">
                    {upcomingEvents.slice(0, 6).map((entry) => (
                      <EventRow key={entry.id} event={entry} showDay onOpen={() => manageEvent(entry)} />
                    ))}
                  </div>
                )}
              </section>
            </div>
          ) : null}

          {data && tab === "events" && eventView === "list" ? (
            <div className="event-page">
              <PageHeader
                title="Etkinlikler"
                description="Topluluğunun etkinliklerini oluştur, yayınla ve yönet."
                action={<Button variant="primary" icon="calendar" onClick={startNewEvent}>Etkinlik Oluştur</Button>}
              />

              <EventDirectory
                events={events}
                tab={eventTab}
                onTab={setEventTab}
                search={eventSearch}
                onSearch={setEventSearch}
                onOpen={manageEvent}
                onCreate={startNewEvent}
              />
            </div>
          ) : null}

          {data && tab === "events" && eventView === "form" ? (
            <div className="event-page event-form-page">
              <PageHeader
                title={editingStatus === "published" ? "Etkinliği Düzenle" : editingStatus === "draft" ? "Taslağı Düzenle" : "Etkinlik Oluştur"}
                description={editingStatus === "published" ? "Tarih veya konum değişirse kayıtlı öğrencilere bildirim gider." : "Taslak olarak kaydedip sonra yayınlayabilirsin; taslağı öğrenciler göremez."}
                action={<Button variant="ghost" onClick={closeEventForm}>Etkinliklere dön</Button>}
              />
              <form className="event-form-layout" onSubmit={(event) => void saveEntry(event, "event")}>
                <div className="event-form-content">
                  <Card className="event-form-section">
                    <div className="event-form-section__heading">
                      <span>01</span><div><h2>Etkinlik Bilgileri</h2><p>Öğrencilerin etkinliği tanımasını sağlayacak temel bilgiler.</p></div>
                    </div>
                    <label className="field-label" htmlFor="event-title">Etkinlik adı</label>
                    <input id="event-title" value={title} onChange={(event) => setTitle(event.target.value)} placeholder="Örn. Sürdürülebilir Kampüs Buluşması" required />
                    <label className="field-label field-label-spaced" htmlFor="event-category">Kategori</label>
                    <select id="event-category" value={categoryId} onChange={(event) => setCategoryId(event.target.value)} required>
                      <option value="" disabled>Kategori seç</option>
                      {EVENT_CATEGORIES.map((category) => <option key={category.id} value={category.id}>{category.label}</option>)}
                    </select>
                    {data?.community.runCardEnabled ? <>
                      <label className="field-label field-label-spaced" htmlFor="event-run-sticker">Koşu stickerı</label>
                      <select id="event-run-sticker" value={runStickerId} onChange={(event) => setRunStickerId(event.target.value)} required={editingStatus !== "published"}>
                        <option value="" disabled>Sticker seç</option>
                        {RUN_STICKERS.map((sticker) => <option key={sticker.id} value={sticker.id}>{sticker.label}</option>)}
                      </select>
                      <small>Girişte QR’ı okutulan herkes bu stickerı Koşu Kartı’na ekler. Çizimleri uygulamada görebilirsin.</small>
                    </> : null}
                    <label className="field-label field-label-spaced" htmlFor="event-description">Açıklama</label>
                    <textarea id="event-description" value={description} onChange={(event) => setDescription(event.target.value)} rows={5} placeholder="Etkinliğin içeriğini ve katılımcıları nelerin beklediğini anlat." required />
                  </Card>

                  <Card className="event-form-section">
                    <div className="event-form-section__heading">
                      <span>02</span><div><h2>Tarih ve Konum</h2><p>Etkinliğin ne zaman ve nerede gerçekleşeceğini belirt.</p></div>
                    </div>
                    <div className="two-column-fields event-form-fields">
                      <div><label className="field-label" htmlFor="event-date">Tarih</label><input id="event-date" type="date" value={date} onChange={(event) => setDate(event.target.value)} required /></div>
                      <div><label className="field-label" htmlFor="event-time">Başlangıç saati</label><input id="event-time" type="time" value={time} onChange={(event) => setTime(event.target.value)} required /></div>
                    </div>
                    <div className="two-column-fields event-form-fields">
                      <div>
                        <label className="field-label" htmlFor="event-end-time">Bitiş saati (isteğe bağlı)</label>
                        <input id="event-end-time" type="time" value={endTime} onChange={(event) => setEndTime(event.target.value)} />
                        <p className="field-help">{endTime && time && endTime <= time ? "Ertesi gün biter." : "Boş bırakırsan 2 saat sürer."}</p>
                      </div>
                    </div>
                    <label className="field-label field-label-spaced" htmlFor="event-location">Konum</label>
                    <input id="event-location" value={location} onChange={(event) => setLocation(event.target.value)} placeholder="Örn. Kampüs Kültür Merkezi" required />
                  </Card>

                  <Card className="event-form-section">
                    <div className="event-form-section__heading">
                      <span>03</span><div><h2>Katılım</h2><p>Etkinliğe kabul edilecek öğrenci sayısını belirle.</p></div>
                    </div>
                    <label className="field-label" htmlFor="event-capacity">Kontenjan</label>
                    <input id="event-capacity" className="event-capacity-input" type="number" min="0" value={capacity} onChange={(event) => setCapacity(event.target.value)} placeholder="0" />
                    <p className="field-help">Sınırsız katılım için 0 yazabilir veya alanı boş bırakabilirsin.</p>
                  </Card>

                  <div className="event-form-actions">
                    <Button type="button" variant="ghost" onClick={closeEventForm}>Vazgeç</Button>
                    {editingStatus !== "published" ? (
                      <Button type="button" variant="secondary" disabled={saving || !title.trim() || !description.trim() || !date || !time || !location.trim() || !EVENT_CATEGORIES.some((category) => category.id === categoryId)} onClick={() => void saveEvent("draft")}>
                        Taslak kaydet
                      </Button>
                    ) : null}
                    <Button type="submit" variant="primary" disabled={saving || !title.trim() || !description.trim() || !date || !time || !location.trim() || !EVENT_CATEGORIES.some((category) => category.id === categoryId)}>
                      {saving ? "Kaydediliyor…" : editingStatus === "published" ? "Değişiklikleri kaydet" : "Yayınla"}
                    </Button>
                  </div>
                </div>

                <aside className="event-form-summary" aria-label="Etkinlik özeti">
                  <Card>
                    <p className="section-label">Etkinlik özeti</p>
                    <h2>{title.trim() || "Etkinlik adı"}</h2>
                    {editingEvent ? <span className={`gate-tag gate-tag--${eventPhase(editingEvent)}`}><i aria-hidden="true" />{editingStatus === "draft" ? "Taslak" : "Yayında"}</span> : <span className="gate-tag gate-tag--draft"><i aria-hidden="true" />Yeni</span>}
                    <dl>
                      <div><dt>Kategori</dt><dd>{categoryId ? eventCategoryLabel(categoryId) : "Henüz seçilmedi"}</dd></div>
                      <div><dt>Tarih ve saat</dt><dd>{date ? `${formatCommunityEventDate(date, time)}${endTime ? ` – ${endTime}` : ""}` : "Henüz seçilmedi"}</dd></div>
                      <div><dt>Konum</dt><dd>{location.trim() || "Henüz belirtilmedi"}</dd></div>
                      <div><dt>Kontenjan</dt><dd>{capacity && Number(capacity) > 0 ? `${capacity} kişi` : "Sınırsız"}</dd></div>
                    </dl>
                  </Card>
                </aside>
              </form>
            </div>
          ) : null}

          {data && tab === "events" && eventView === "detail" && selectedEvent ? (
            <EventDetail
              event={selectedEvent}
              hostName={data.community.name || context.organizationName}
              participants={gate.participants}
              participantsLoading={gate.loading}
              hasMoreParticipants={gate.hasMore}
              canManage={isManager}
              busy={gate.busy || busyId === selectedEvent.id}
              messages={gate.messages}
              onBack={() => setEventView("list")}
              onEdit={() => editEntry(selectedEvent)}
              onCancel={() => setPendingCancellation(selectedEvent)}
              onDuplicate={() => duplicateEntry(selectedEvent)}
              onCopyLink={() => void copyEventLink(selectedEvent)}
              linkCopied={copiedEventId === selectedEvent.id}
              onAnnounce={gate.openAnnouncement}
              onExport={() => void gate.exportAttendance(selectedEvent)}
              onLoadMore={gate.loadMore}
              onManualAdmit={gate.setManualGuest}
              onUndo={(guest) => void gate.undo(guest)}
            />
          ) : null}

          {data && tab === "events" && eventView === "detail" && !selectedEvent ? (
            <EmptyState title="Etkinlik bulunamadı" description="Etkinlik kaldırılmış veya artık erişilebilir olmayabilir." action={<Button variant="secondary" onClick={() => setEventView("list")}>Etkinliklere dön</Button>} />
          ) : null}

          {tab === "team" && isManager ? (
            <TeamPage
              members={team.members}
              loading={team.loading}
              invite={team.invite}
              busy={team.busy}
              onCreateInvite={() => void team.createInvite()}
              onCopyInvite={() => void team.copyInvite()}
              onRemove={team.setPendingRemoval}
            />
          ) : null}

          {data && tab === "coupons" ? (
            <section className="admin-section community-manage-grid">
              <div className="admin-card form-card sticky-form">
                <div className="form-card-heading"><div><p className="section-label">Kupon formu</p><h2>{editingId ? "Kuponu düzenle" : "İndirim kuponu ekle"}</h2><p>Kupon, Good4 onayından sonra yayınlanır.</p></div></div>
                <form onSubmit={(event) => void saveEntry(event, "coupon")}>
                  <label className="field-label" htmlFor="coupon-title">
                    Kampanya adı
                  </label>
                  <input
                    id="coupon-title"
                    value={title}
                    maxLength={120}
                    onChange={(event) => setTitle(event.target.value)}
                    required
                  />
                  <label className="field-label field-label-spaced" htmlFor="coupon-description">
                    Açıklama
                  </label>
                  <textarea
                    id="coupon-description"
                    maxLength={2000}
                    value={description}
                    onChange={(event) => setDescription(event.target.value)}
                    rows={4}
                    required
                  />
                  <label className="field-label field-label-spaced" htmlFor="coupon-business">
                    İşletme
                  </label>
                  <select
                    id="coupon-business"
                    value={businessId}
                    onChange={(event) => setBusinessId(event.target.value)}
                    required
                  >
                    <option value="" disabled>İşletme seçin</option>
                    {data.businesses.map((business) => (
                      <option key={business.id} value={business.id}>{business.name}</option>
                    ))}
                  </select>
                  {data.businessesNextCursor ? <Button type="button" variant="ghost" disabled={businessesLoading} onClick={() => void loadMoreBusinesses()}>{businessesLoading ? "İşletmeler yükleniyor…" : "Daha fazla işletme yükle"}</Button> : null}
                  <div className="two-column-fields">
                    <div>
                      <label className="field-label" htmlFor="discount-type">
                        İndirim türü
                      </label>
                      <select
                        id="discount-type"
                        value={discountType}
                        onChange={(event) =>
                          setDiscountType(event.target.value as typeof discountType)
                        }
                      >
                        <option value="percentage">Yüzde (%)</option>
                        <option value="fixed">Sabit tutar (TL)</option>
                        <option value="freeItem">Ücretsiz ürün</option>
                      </select>
                    </div>
                    {discountType !== "freeItem" ? (
                      <div>
                        <label className="field-label" htmlFor="discount-value">
                          Değer
                        </label>
                        <input
                          id="discount-value"
                          type="number"
                          min="1"
                          max={discountType === "percentage" ? 100 : undefined}
                          value={discountValue}
                          onChange={(event) => setDiscountValue(event.target.value)}
                          required
                        />
                      </div>
                    ) : (
                      <div>
                        <label className="field-label" htmlFor="coupon-free-item">
                          Ücretsiz ürün
                        </label>
                        <input
                          id="coupon-free-item"
                          value={freeItem}
                          maxLength={80}
                          onChange={(e) => setFreeItem(e.target.value)}
                          required
                        />
                      </div>
                    )}
                  </div>
                  <div className="two-column-fields">
                    <div>
                      <label className="field-label" htmlFor="coupon-start">
                        Başlangıç
                      </label>
                      <input
                        id="coupon-start"
                        type="date"
                        value={couponStartsOn}
                        onChange={(e) => setCouponStartsOn(e.target.value)}
                        required
                      />
                    </div>
                    <div>
                      <label className="field-label" htmlFor="coupon-date">
                        Son kullanım
                      </label>
                      <input
                        id="coupon-date"
                        type="date"
                        value={date}
                        onChange={(event) => setDate(event.target.value)}
                        required
                      />
                    </div>
                    <div>
                      <label className="field-label" htmlFor="coupon-limit">
                        Toplam limit
                      </label>
                      <input
                        id="coupon-limit"
                        type="number"
                        min="1"
                        max="1000000"
                        required
                        value={totalLimit}
                        onChange={(event) => setTotalLimit(event.target.value)}
                        placeholder="En az 1"
                      />
                    </div>
                  </div>
                  <label className="field-label" htmlFor="coupon-daily-limit">
                    Günlük limit (isteğe bağlı)
                  </label>
                  <input
                    id="coupon-daily-limit"
                    type="number"
                    min="1"
                    max={totalLimit || undefined}
                    value={dailyLimit}
                    onChange={(e) => setDailyLimit(e.target.value)}
                  />
                  <button className="primary-button" disabled={saving || !businessId || context.membershipRole !== "manager"}>{saving ? "Kaydediliyor…" : editingId ? "Değişiklikleri kaydet" : "Onaya gönder"}</button>
                  {editingId ? (
                    <button className="quiet-button full-button" type="button" onClick={resetForm}>Düzenlemeyi iptal et</button>
                  ) : null}
                </form>
              </div>
              {coupons.length === 0 ? (
                <div className="admin-card">
                  <IllustratedEmpty illustration="coupon" title="Henüz kupon yok">
                    Soldaki formla ilk kuponunu oluştur; Good4 onayına gönderilir.
                  </IllustratedEmpty>
                </div>
              ) : (
                <div className="community-entry-grid">
                  {coupons.map((entry) => (
                    <CommunityEntryCard key={entry.id} entry={entry} onEdit={editEntry} onCancel={cancelEntry} busy={busyId === entry.id} canManage={context.membershipRole === "manager"} />
                  ))}
                </div>
              )}
            </section>
          ) : null}

          {tab === "quizzes" ? (
            <CommunityQuizAdmin
              organizationId={context.organizationId}
              organizationName={context.organizationName}
              canManage={context.membershipRole === "manager"}
              onQuizCountChange={setQuizCount}
            />
          ) : null}
        </>
      ) : null}

      <GateConfirm
        open={Boolean(pendingCancellation)}
        title={pendingCancellation?.status === "draft" ? "Taslağı kaldır" : "Etkinliği iptal et"}
        description={pendingCancellation
          ? pendingCancellation.status === "draft"
            ? `“${pendingCancellation.title}” taslağı kaldırılacak. Öğrenciler bu taslağı hiç görmedi.`
            : `“${pendingCancellation.title}” iptal edilecek ve ${pendingCancellation.registrationCount} kayıtlı öğrenciye bildirim gidecek. Bu işlem geri alınamaz; etkinlik tekrar yayınlanamaz.`
          : ""}
        confirmLabel={pendingCancellation?.status === "draft" ? "Taslağı kaldır" : "Etkinliği iptal et"}
        destructive
        busy={Boolean(pendingCancellation && busyId === pendingCancellation.id)}
        onClose={() => setPendingCancellation(null)}
        onConfirm={() => void confirmEventCancellation()}
      />
      <GateConfirm
        open={publishConfirmOpen}
        title="Etkinlik yayınlansın mı?"
        description="Takipçilerine bildirim gider ve öğrenciler kayıt olmaya başlar. Yayınlanan etkinlik tekrar taslağa alınamaz; gerekirse iptal edebilirsin."
        confirmLabel="Yayınla"
        busy={saving}
        onClose={() => setPublishConfirmOpen(false)}
        onConfirm={() => void saveEvent("published")}
      />
      <ManualAdmitDialog guest={gate.manualGuest} busy={gate.busy} onAdmit={(reason) => void gate.admit(reason)} onClose={() => gate.setManualGuest(null)} />
      <AnnouncementDialog
        open={gate.announceOpen}
        registered={selectedEvent?.registrationCount ?? 0}
        busy={gate.busy}
        onSend={(body) => void gate.sendAnnouncement(body)}
        onClose={gate.closeAnnouncement}
      />
      <GateConfirm
        open={Boolean(team.pendingRemoval)}
        title="Görevliyi çıkar"
        description={team.pendingRemoval ? `${team.pendingRemoval.displayName} artık bu topluluğun etkinliklerinde QR okutamaz.` : ""}
        confirmLabel="Çıkar"
        destructive
        busy={team.busy}
        onClose={() => team.setPendingRemoval(null)}
        onConfirm={() => { if (team.pendingRemoval) void team.remove(team.pendingRemoval); }}
      />
    </CommunityAppShell>
  );
}

function CommunityEntryCard({
  entry,
  onEdit,
  onCancel,
  busy,
  canManage = true,
}: {
  entry: CommunityEntry;
  onEdit: (entry: CommunityEntry) => void;
  onCancel: (entry: CommunityEntry) => void;
  busy: boolean;
  canManage?: boolean;
}) {
  const statusLabel =
    entry.status === "published"
      ? "Yayında"
      : entry.status === "pending"
        ? "Onay bekliyor"
        : entry.status === "rejected"
          ? "Reddedildi"
          : entry.status === "ended"
            ? "Bitti"
            : "Yayından kaldırıldı";
  return (
    <article
      className={`admin-card community-entry-card ${entry.status === "cancelled" ? "is-cancelled" : ""}`}
    >
      <div className="community-entry-card__heading">
        <div>
          <span className="entry-kind">{entry.kind === "event" ? "Etkinlik" : "Kupon"}</span>
          <h3>{entry.title}</h3>
        </div>
        <span className={`status-pill status-pill--${entry.status}`}>{statusLabel}</span>
      </div>
      <p className="entry-description">{entry.description}</p>
      <dl className="entry-facts">
        <div>
          <dt>Tarih</dt>
          <dd>
            {entry.date}
            {entry.time ? ` · ${entry.time}` : ""}
          </dd>
        </div>
        <div>
          <dt>{entry.kind === "event" ? "Konum" : "İşletme"}</dt>
          <dd>{entry.kind === "event" ? entry.location : entry.businessName}</dd>
        </div>
      </dl>
      {entry.kind === "event" ? (
        <>
          <div className="entry-numbers">
            <div>
              <strong>{entry.registrationCount}</strong>
              <span>Kayıtlı</span>
            </div>
            <div>
              <strong>{entry.attendanceCount}</strong>
              <span>Giriş yaptı</span>
            </div>
            <div>
              <strong>{entry.capacity || "∞"}</strong>
              <span>Kontenjan</span>
            </div>
          </div>
          <details className="participant-list">
            <summary>Katılımcıları görüntüle</summary>
            {entry.participants.length === 0 ? (
              <p>Henüz kayıt yok.</p>
            ) : (
              entry.participants.map((participant) => (
                <div key={participant.userId}>
                  <span>{participant.displayName}</span>
                  <strong className={participant.checkedIn ? "arrived" : ""}>
                    {participant.checkedIn ? "Geldi" : "Kayıtlı"}
                  </strong>
                </div>
              ))
            )}
          </details>
        </>
      ) : (
        <div className="entry-numbers">
          <div>
            <strong>
              {entry.discountType === "percentage"
                ? `%${entry.discountValue}`
                : entry.discountType === "fixed"
                  ? `${entry.discountValue} TL`
                  : "Ücretsiz"}
            </strong>
            <span>İndirim</span>
          </div>
          <div>
            <strong>{entry.totalLimit || "∞"}</strong>
            <span>Toplam limit</span>
          </div>
        </div>
      )}
      {entry.rejectionReason ? <p role="note">{entry.rejectionReason}</p> : null}
      {entry.kind === "coupon" ? (
        <p>
          {entry.redemptionCount ?? 0} / {entry.totalLimit} kullanım
        </p>
      ) : null}
      {canManage && !["cancelled", "ended"].includes(entry.status) && (
        <div className="entry-actions">
          {entry.kind !== "coupon" || ["pending", "rejected"].includes(entry.status) ? (
            <button className="quiet-button" onClick={() => onEdit(entry)}>
              Düzenle
            </button>
          ) : null}
          <button className="danger-button" disabled={busy} onClick={() => onCancel(entry)}>
            {busy ? "İşleniyor…" : "Yayından kaldır"}
          </button>
        </div>
      )}
    </article>
  );
}

type AdminTab = "discounts" | "home" | "notifications" | "coupons" | "menu" | "kyk" | "suspended" | "ads" | "calendar" | "events" | "feedback" | "businesses" | "communities" | "market" | "social" | "audit";

// "Load more" buttons belong to the tab that lists those records.
const LOAD_MORE_TABS: Record<string, AdminTab[]> = {
  communityCoupons: ["coupons"],
  organizations: ["businesses", "communities"],
  calendar: ["calendar"],
  legacyBusinesses: ["businesses"],
  legacyCommunities: ["coupons"],
};
const LOAD_MORE_LABELS: Record<string, string> = {
  communityCoupons: "Daha fazla bekleyen topluluk kuponu",
  organizations: "Daha fazla kurum",
  calendar: "Daha fazla takvim kaydı",
  legacyBusinesses: "Daha fazla eski işletme",
  legacyCommunities: "Daha fazla eski topluluk kuponu",
};

type DiningMenuDayForm = { date: string; dayName: string; meals: string; calories: string };

const diningDayNames = ["Pazartesi", "Salı", "Çarşamba", "Perşembe", "Cuma"];
const calendarFaculties = [
  "Genel",
  "Tıp Fakültesi",
  "Diş Hekimliği Fakültesi",
  "Hukuk Fakültesi",
  "Lisansüstü Eğitim",
  "Uzaktan Eğitim",
  "Yaz Okulu",
  "Yabancı Diller Yüksekokulu",
  "Güzel Sanatlar Fakültesi",
  "Antalya Devlet Konservatuvarı",
  "Yatay Geçiş ve ÇAP",
  "Değişim Programları",
  "2547 Ek Sınav",
  "Diğer Birimler",
];

function addDays(date: string, count: number): string {
  const parsed = new Date(`${date}T12:00:00Z`);
  if (Number.isNaN(parsed.getTime())) return "";
  parsed.setUTCDate(parsed.getUTCDate() + count);
  return parsed.toISOString().slice(0, 10);
}

function diningWeekLabel(weekStart: string, weekEnd: string): string {
  if (!weekStart || !weekEnd) return "";
  const formatter = new Intl.DateTimeFormat("tr-TR", { day: "numeric", month: "short", year: "numeric", timeZone: "UTC" });
  return `${formatter.format(new Date(`${weekStart}T12:00:00Z`))} – ${formatter.format(new Date(`${weekEnd}T12:00:00Z`))}`;
}

function emptyDiningDays(weekStart = ""): DiningMenuDayForm[] {
  return diningDayNames.map((dayName, index) => ({
    date: weekStart ? addDays(weekStart, index) : "",
    dayName,
    meals: "",
    calories: "",
  }));
}

function diningDaysForForm(menu: DiningMenu | null): DiningMenuDayForm[] {
  if (!menu?.days.length) return emptyDiningDays(menu?.weekStart ?? "");
  return menu.days.map((day) => ({
    date: day.date,
    dayName: day.dayName,
    meals: day.meals.join("\n"),
    calories: day.calories === null ? "" : String(day.calories),
  }));
}

const auditLabels: Record<string, string> = {
  "community.runCardEnabled": "Koşu Kartı açıldı",
  "community.runCardDisabled": "Koşu Kartı kapatıldı",
  "legacyCoupon.approved": "Kupon onaylandı",
  "legacyCoupon.rejected": "Kupon reddedildi",
  "organization.created": "Kurum oluşturuldu",
  "organization.memberAssigned": "Kurum yetkilisi atandı",
  "legacyCoupon.redeemed": "Kupon kullanıldı",
  "communityCoupon.created": "Topluluk kuponu oluşturuldu",
  "communityCoupon.published": "Topluluk kuponu yayınlandı",
  "communityCoupon.rejected": "Topluluk kuponu reddedildi",
  "communityCoupon.ended": "Topluluk kuponu sonlandırıldı",
  "campaignCode.redeemed": "Kampanya kodu kullanıldı",
  "diningMenu.updated": "Haftalık yemek menüsü güncellendi",
  "kykMenu.updated": "KYK yemek menüsü güncellendi",
  "campaign.created": "Askıda yemek kampanyası oluşturuldu",
  "campaign.ended": "Askıda yemek kampanyası bitirildi",
  "homeBanner.published": "Ana sayfa reklamı yayınlandı",
  "homeBanner.unpublished": "Ana sayfa reklamı yayından kaldırıldı",
  "academicCalendar.created": "Takvim kaydı oluşturuldu",
  "academicCalendar.updated": "Takvim kaydı güncellendi",
  "communityApplication.approved": "Topluluk başvurusu onaylandı",
  "communityApplication.rejected": "Topluluk başvurusu reddedildi",
};

function readImageSize(file: File): Promise<{ width: number; height: number }> {
  return new Promise((resolve, reject) => {
    const url = URL.createObjectURL(file);
    const image = new Image();
    image.onload = () => {
      URL.revokeObjectURL(url);
      resolve({ width: image.naturalWidth, height: image.naturalHeight });
    };
    image.onerror = () => {
      URL.revokeObjectURL(url);
      reject(new Error("Görsel okunamadı."));
    };
    image.src = url;
  });
}

function readFileBase64(file: File): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => {
      const value = typeof reader.result === "string" ? reader.result : "";
      const separator = value.indexOf(",");
      if (separator < 0) reject(new Error("Görsel okunamadı."));
      else resolve(value.slice(separator + 1));
    };
    reader.onerror = () => reject(new Error("Görsel okunamadı."));
    reader.readAsDataURL(file);
  });
}

function formatAdminDate(value: string | null): string {
  if (!value) return "Tarih bekleniyor";
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return "Tarih bilinmiyor";
  return new Intl.DateTimeFormat("tr-TR", {
    dateStyle: "medium",
    timeStyle: "short",
    timeZone: "Europe/Istanbul",
  }).format(date);
}

function PanelLoading() {
  return <section className="admin-card admin-loading" role="status"><span className="spinner spinner--green" /><p>Bilgiler yükleniyor…</p></section>;
}

function AdminPanel({ user, context }: { user: User; context: Extract<PortalContext, { portalRole: "admin" }> }) {
  const [tab, setTab] = useState<AdminTab>("home");
  const [visitedSections, setVisitedSections] = useState(() => new Set<AdminTab>(["home"]));
  function navigate(section: AdminTab) {
    setVisitedSections((current) => current.has(section) ? current : new Set([...current, section]));
    setTab(section);
  }
  const [legacyLoading, setLegacyLoading] = useState(false);
  const legacyLoaded = useRef(false);
  const legacyGeneration = useRef(0);
  const legacyRequest = useRef<Promise<void> | null>(null);
  const [paging, setPaging] = useState(false);
  const [marketPendingCount, setMarketPendingCount] = useState(0);
  const [socialPendingCount, setSocialPendingCount] = useState(0);
  const [data, setData] = useState<AdminDashboardData | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [reviewing, setReviewing] = useState("");
  const [businessName, setBusinessName] = useState("");
  const [legacyBusinessId, setLegacyBusinessId] = useState("");
  const [creatingBusiness, setCreatingBusiness] = useState(false);
  const [memberOrganizationId, setMemberOrganizationId] = useState("");
  const [memberEmail, setMemberEmail] = useState("");
  const [memberName, setMemberName] = useState("");
  const [memberRole, setMemberRole] = useState<"owner" | "staff">("owner");
  const [temporaryPassword, setTemporaryPassword] = useState("");
  const [assigningMember, setAssigningMember] = useState(false);
  const [communityName, setCommunityName] = useState("");
  const [communityUniversity, setCommunityUniversity] = useState("");
  const [creatingCommunity, setCreatingCommunity] = useState(false);
  const [communityIsTest, setCommunityIsTest] = useState(false);
  const [togglingCommunityId, setTogglingCommunityId] = useState<string | null>(null);
  const [communityOrganizationId, setCommunityOrganizationId] = useState("");
  const [communityEmail, setCommunityEmail] = useState("");
  const [communityManagerName, setCommunityManagerName] = useState("");
  const [communityTemporaryPassword, setCommunityTemporaryPassword] = useState("");
  const [assigningCommunityManager, setAssigningCommunityManager] = useState(false);
  const [communityApplications, setCommunityApplications] = useState<CommunityApplication[]>([]);
  const [businessApplications, setBusinessApplications] = useState<BusinessApplication[]>([]);
  const [communityApplicationsCursor, setCommunityApplicationsCursor] = useState<string | null>(null);
  const [businessApplicationsCursor, setBusinessApplicationsCursor] = useState<string | null>(null);
  const [applicationsLoading, setApplicationsLoading] = useState(false);
  const applicationRequests = useRef({ business: 0, community: 0 });
  const adminGeneration = useRef(0);
  const [menuWeekStart, setMenuWeekStart] = useState("");
  const [menuWeekEnd, setMenuWeekEnd] = useState("");
  const [menuDays, setMenuDays] = useState<DiningMenuDayForm[]>(() => emptyDiningDays());
  const [campaigns, setCampaigns] = useState<AdminCampaign[]>([]);
  const [campaignBusinessId, setCampaignBusinessId] = useState("");
  const [campaignTitle, setCampaignTitle] = useState("");
  const [campaignDescription, setCampaignDescription] = useState("");
  const [campaignStartsAt, setCampaignStartsAt] = useState("");
  const [campaignEndsAt, setCampaignEndsAt] = useState("");
  const [campaignLimit, setCampaignLimit] = useState("");
  const [savingCampaign, setSavingCampaign] = useState(false);
  const [kykText, setKykText] = useState("");
  const [savingKyk, setSavingKyk] = useState(false);
  const kykPreview = parseKykMenuText(kykText);
  const [savingMenu, setSavingMenu] = useState(false);
  const [bannerFile, setBannerFile] = useState<File | null>(null);
  const [bannerPreviewUrl, setBannerPreviewUrl] = useState("");
  const [bannerAdvertiserName, setBannerAdvertiserName] = useState("");
  const [bannerTargetUrl, setBannerTargetUrl] = useState("");
  const [bannerStartsOn, setBannerStartsOn] = useState("");
  const [bannerEndsOn, setBannerEndsOn] = useState("");
  const [bannerActive, setBannerActive] = useState(true);
  const [bannerSlot, setBannerSlot] = useState(1);
  const [savingBanner, setSavingBanner] = useState(false);
  const [calendarEditingId, setCalendarEditingId] = useState("");
  const [calendarTitle, setCalendarTitle] = useState("");
  const [calendarDescription, setCalendarDescription] = useState("");
  const [calendarStartDate, setCalendarStartDate] = useState("");
  const [calendarEndDate, setCalendarEndDate] = useState("");
  const [calendarFaculty, setCalendarFaculty] = useState("Genel");
  const [calendarCategory, setCalendarCategory] = useState("Akademik");
  const [calendarAcademicYear, setCalendarAcademicYear] = useState("2026-2027");
  const [calendarSourcePage, setCalendarSourcePage] = useState("");
  const [calendarActive, setCalendarActive] = useState(true);
  const [savingCalendar, setSavingCalendar] = useState(false);

  async function loadAdminPage(kind: string, cursor: string) {
    if (loading || paging) return;
    const generation = adminGeneration.current;
    const isCurrent = () => adminGeneration.current === generation;
    setPaging(true);
    try {
      const response = await getAdminDashboard({ [`${kind}Cursor`]: cursor, includeLegacy: kind.startsWith("legacy"), legacyOnly: kind.startsWith("legacy") });
      if (!isCurrent()) return;
      setData((current) => !current ? response.data : { ...current,
        nextCursors: { ...current.nextCursors, [kind]: response.data.nextCursors[kind] },
        ...(kind === "organizations" ? { businesses: [...current.businesses, ...response.data.businesses], communities: [...current.communities, ...response.data.communities] } : {}),
        ...(kind === "calendar" ? { calendarEvents: [...current.calendarEvents, ...response.data.calendarEvents] } : {}),
        ...(kind === "legacyBusinesses" ? { legacyBusinesses: [...current.legacyBusinesses, ...response.data.legacyBusinesses] } : {}),
        ...(kind === "legacyCommunities" ? { pendingCoupons: [...current.pendingCoupons, ...response.data.pendingCoupons] } : {}),
        ...(kind === "communityCoupons" ? { pendingCommunityCoupons: [...new Map([...current.pendingCommunityCoupons, ...response.data.pendingCommunityCoupons].map((coupon) => [coupon.id, coupon])).values()] } : {}),
      });
    } catch (requestError) { if (isCurrent()) setError(functionErrorMessage(requestError)); }
    finally { if (isCurrent()) setPaging(false); }
  }

  async function loadLegacy(force = false): Promise<void> {
    if (!force && legacyRequest.current) return legacyRequest.current;
    if (!force && legacyLoaded.current) return;
    const generation = ++legacyGeneration.current;
    const isCurrent = () => legacyGeneration.current === generation;
    setLegacyLoading(true);
    const promise = (async () => {
      try {
        const response = await getAdminDashboard({ includeLegacy: true, legacyOnly: true });
        if (!isCurrent()) return;
        // A slower legacy response must never replace newer V2 data or form edits.
        setData((current) => current ? { ...current,
          legacyBusinesses: response.data.legacyBusinesses,
          pendingCoupons: response.data.pendingCoupons,
          nextCursors: { ...current.nextCursors,
            legacyBusinesses: response.data.nextCursors.legacyBusinesses,
            legacyCommunities: response.data.nextCursors.legacyCommunities,
          },
        } : current);
        legacyLoaded.current = true;
      } catch (requestError) {
        if (isCurrent()) setError(functionErrorMessage(requestError));
      } finally {
        if (isCurrent()) setLegacyLoading(false);
      }
    })().finally(() => { if (legacyRequest.current === promise) legacyRequest.current = null; });
    legacyRequest.current = promise;
    return promise;
  }

  const adminRequest = useRef<Promise<void> | null>(null);
  async function refresh(showLoader = true, clearExistingError = true): Promise<void> {
    if (showLoader && adminRequest.current) return adminRequest.current;
    const generation = ++adminGeneration.current;
    setApplicationsLoading(false);
    setPaging(false);
    const promise = refreshDashboard(showLoader, clearExistingError, generation)
      .finally(() => { if (adminRequest.current === promise) adminRequest.current = null; });
    adminRequest.current = promise;
    return promise;
  }
  async function refreshDashboard(showLoader: boolean, clearExistingError: boolean, generation: number) {
    const isCurrent = () => adminGeneration.current === generation;
    if (showLoader && !data) setLoading(true);
    if (clearExistingError) setError("");
    // Independent callables start together; applications must not hold the page
    // spinner open after the dashboard has arrived. The first load fetches both lists;
    // a later refresh (after an action) reloads only the list the open tab shows.
    const applications = !data
      ? Promise.all([loadCommunityApplications(false), loadBusinessApplications(false)])
      : tab === "communities"
        ? loadCommunityApplications(false)
        : tab === "businesses"
          ? loadBusinessApplications(false)
          : Promise.resolve();
    try {
      const response = await getAdminDashboard({ includeLegacy: false });
      if (!isCurrent()) return;
      setData((current) => ({ ...response.data,
        legacyBusinesses: current?.legacyBusinesses ?? [],
        pendingCoupons: current?.pendingCoupons ?? [],
        nextCursors: { ...response.data.nextCursors,
          legacyBusinesses: current?.nextCursors.legacyBusinesses ?? null,
          legacyCommunities: current?.nextCursors.legacyCommunities ?? null,
        },
      }));
      setMemberOrganizationId((current) => current || response.data.businesses[0]?.id || "");
      setCommunityOrganizationId((current) => current || response.data.communities[0]?.id || "");
      setMenuWeekStart(response.data.diningMenu?.weekStart ?? "");
      setMenuWeekEnd(response.data.diningMenu?.weekEnd ?? "");
      setMenuDays(diningDaysForForm(response.data.diningMenu));
      fillBannerForm(bannerForSlot(response.data, bannerSlot));
      if (legacyLoaded.current || tab === "coupons" || tab === "businesses") void loadLegacy(true);
    } catch (requestError) {
      if (isCurrent()) setError(functionErrorMessage(requestError));
    } finally {
      if (isCurrent()) setLoading(false);
    }
    await applications;
  }

  async function loadCommunityApplications(clearExistingError = true, cursor?: string) {
    const generation = adminGeneration.current;
    const request = ++applicationRequests.current.community;
    const isCurrent = () => adminGeneration.current === generation && applicationRequests.current.community === request;
    if (clearExistingError) setError("");
    try {
      const response = await listCommunityApplications(cursor ? { cursor } : {});
      if (!isCurrent()) return;
      setCommunityApplications((current) => cursor ? [...new Map([...current, ...response.data.applications].map((application) => [application.id, application])).values()] : response.data.applications);
      setCommunityApplicationsCursor(response.data.nextCursor);
    } catch (requestError) {
      if (isCurrent()) setError(`Topluluk başvuruları yüklenemedi. ${functionErrorMessage(requestError)}`);
    }
  }

  async function loadBusinessApplications(clearExistingError = true, cursor?: string) {
    const generation = adminGeneration.current;
    const request = ++applicationRequests.current.business;
    const isCurrent = () => adminGeneration.current === generation && applicationRequests.current.business === request;
    if (clearExistingError) setError("");
    try {
      const response = await listBusinessApplications(cursor ? { cursor } : {});
      if (!isCurrent()) return;
      setBusinessApplications((current) => cursor ? [...new Map([...current, ...response.data.applications].map((application) => [application.id, application])).values()] : response.data.applications);
      setBusinessApplicationsCursor(response.data.nextCursor);
    } catch (requestError) {
      if (isCurrent()) setError(`İşletme başvuruları yüklenemedi. ${functionErrorMessage(requestError)}`);
    }
  }

  async function loadMoreApplications(kind: "business" | "community") {
    const cursor = kind === "business" ? businessApplicationsCursor : communityApplicationsCursor;
    if (!cursor || applicationsLoading) return;
    const generation = adminGeneration.current;
    setApplicationsLoading(true);
    try {
      if (kind === "business") await loadBusinessApplications(true, cursor);
      else await loadCommunityApplications(true, cursor);
    } finally { if (adminGeneration.current === generation) setApplicationsLoading(false); }
  }

  async function handleBusinessApplication(application: BusinessApplication, decision: "approve" | "reject") {
    let reason = "";
    if (decision === "reject") {
      const answer = window.prompt(`“${application.businessName}” başvurusunu reddetme gerekçesi (işletmeye gösterilir):`);
      if (answer === null) return;
      reason = answer.trim();
    } else if (!window.confirm(`“${application.businessName}” işletmesi oluşturulsun ve ${application.applicantEmail} işletme sahibi olsun mu?`)) {
      return;
    }
    setReviewing(`business-application:${application.id}`);
    setError("");
    setNotice("");
    try {
      await reviewBusinessApplication({ applicationId: application.id, decision, ...(reason ? { reason } : {}) });
      setNotice(decision === "approve"
        ? "İşletme onaylandı. Kupon doğrulama işletmenin panelinde açıldı."
        : "Başvuru reddedildi. İşletme gerekçeyi panelinde görecek.");
    } catch (requestError) {
      setError(functionErrorMessage(requestError));
    } finally {
      setReviewing("");
      await refresh(false, false);
      await loadBusinessApplications(false);
    }
  }

  async function handleCommunityApplication(application: CommunityApplication, decision: "approve" | "reject") {
    let reason = "";
    if (decision === "reject") {
      const answer = window.prompt(`“${application.communityName}” başvurusunu reddetme gerekçesi (başvurana gösterilir):`);
      if (answer === null) return;
      reason = answer.trim();
    } else if (!window.confirm(`“${application.communityName}” topluluğu oluşturulsun ve ${application.applicantEmail} yönetici olsun mu?`)) {
      return;
    }
    setReviewing(`application:${application.id}`);
    setError("");
    setNotice("");
    try {
      await reviewCommunityApplication({ applicationId: application.id, decision, ...(reason ? { reason } : {}) });
      setNotice(decision === "approve"
        ? "Topluluk oluşturuldu. Başvuran kişi Google hesabıyla panele giriş yapabilir."
        : "Başvuru reddedildi.");
    } catch (requestError) {
      setError(functionErrorMessage(requestError));
    } finally {
      setReviewing("");
      await refresh(false, false);
      await loadCommunityApplications(false);
    }
  }

  useEffect(() => {
    void refresh();
    return () => {
      adminGeneration.current++;
      legacyGeneration.current++;
      adminRequest.current = null;
      legacyRequest.current = null;
    };
  }, []);
  useEffect(() => {
    if (data && (tab === "coupons" || tab === "businesses")) void loadLegacy();
  }, [tab, Boolean(data)]);
  // Opening an applications tab shows fresh requests without reloading the whole dashboard.
  // Runs on tab changes only: on mount `data` is still empty and the first load fetches both lists.
  useEffect(() => {
    if (!data) return;
    if (tab === "communities") void loadCommunityApplications(false);
    else if (tab === "businesses") void loadBusinessApplications(false);
  }, [tab]);
  useEffect(() => {
    if (tab !== "suspended") return;
    setCampaignBusinessId((current) => current || data?.businesses[0]?.id || "");
    loadCampaigns().catch(() => setError("Kampanyalar yüklenemedi."));
  }, [tab, data]);

  const [v2CouponBusyId, setV2CouponBusyId] = useState("");
  async function handleV2CouponReview(coupon: V2CommunityCoupon, decision: "approve" | "reject") {
    const reason =
      decision === "reject"
        ? window.prompt("Ret gerekçesi (en fazla 500 karakter)")?.trim()
        : undefined;
    if (decision === "reject" && !reason) return;
    setV2CouponBusyId(coupon.id);
    setError("");
    try {
      await reviewCommunityCoupon({ couponId: coupon.id, decision, ...(reason ? { reason } : {}) });
      await refresh(false);
    } catch (error) {
      setError(functionErrorMessage(error));
    } finally {
      setV2CouponBusyId("");
    }
  }
  async function handleReview(coupon: PendingCoupon, decision: "approve" | "reject") {
    if (decision === "reject" && !window.confirm(`“${coupon.title}” kuponunu reddetmek istiyor musunuz?`)) return;
    const key = `${coupon.communityId}:${coupon.entryId}`;
    setReviewing(key);
    setError("");
    setNotice("");
    try {
      await reviewLegacyCoupon({
        communityId: coupon.communityId,
        entryId: coupon.entryId,
        decision,
      });
      setNotice(decision === "approve" ? "Kupon yayınlandı." : "Kupon reddedildi.");
      await refresh(false);
    } catch (requestError) {
      setError(functionErrorMessage(requestError));
      await refresh(false);
    } finally {
      setReviewing("");
    }
  }

  async function handleContentReport(item: AdminFeedback, decision: "dismiss" | "remove") {
    if (!item.report || !item.id.startsWith("v2:")) return;
    if (decision === "remove" && !window.confirm(`“${item.subject}” bildirimindeki içeriği yayından kaldırmak istiyor musunuz?`)) return;
    setReviewing(item.id);
    setError("");
    setNotice("");
    try {
      await moderateContentReport({ feedbackId: item.id.slice(3), decision });
      setNotice(decision === "remove" ? "İçerik yayından kaldırıldı; bildirim sonuçlandırıldı." : "Bildirim incelendi.");
      await refresh(false);
    } catch (requestError) {
      setError(functionErrorMessage(requestError));
      await refresh(false);
    } finally {
      setReviewing("");
    }
  }

  async function handleCreateBusiness(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setCreatingBusiness(true);
    setError("");
    setNotice("");
    try {
      await createOrganization({
        name: businessName.trim(),
        type: "business",
        ...(legacyBusinessId ? { legacyTestBusinessId: legacyBusinessId } : {}),
      });
      setBusinessName("");
      setLegacyBusinessId("");
      setNotice("İşletme oluşturuldu. Şimdi yetkili kullanıcı atayabilirsiniz.");
      await refresh(false);
    } catch (requestError) {
      setError(functionErrorMessage(requestError));
    } finally {
      setCreatingBusiness(false);
    }
  }

  async function handleAssignMember(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setAssigningMember(true);
    setError("");
    setNotice("");
    try {
      const response = await assignOrganizationMemberByEmail({
        organizationId: memberOrganizationId,
        email: memberEmail.trim(),
        displayName: memberName.trim(),
        role: memberRole,
        ...(temporaryPassword ? { temporaryPassword } : {}),
      });
      setMemberEmail("");
      setMemberName("");
      setTemporaryPassword("");
      setNotice(response.data.created
        ? "Yeni işletme hesabı oluşturuldu ve yetkilendirildi."
        : "Mevcut hesap işletmeye yetkili olarak atandı.");
      await refresh(false);
    } catch (requestError) {
      setError(functionErrorMessage(requestError));
    } finally {
      setAssigningMember(false);
    }
  }

  async function handleCreateCommunity(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setCreatingCommunity(true);
    setError("");
    setNotice("");
    try {
      await createOrganization({
        name: communityName.trim(),
        type: "community",
        university: communityUniversity.trim(),
        listed: !communityIsTest,
      });
      setCommunityName("");
      setCommunityUniversity("");
      setCommunityIsTest(false);
      setNotice("Topluluk oluşturuldu. Şimdi yönetici hesabını atayabilirsiniz.");
      await refresh(false);
    } catch (requestError) {
      setError(functionErrorMessage(requestError));
    } finally {
      setCreatingCommunity(false);
    }
  }

  async function handleToggleCommunityListing(community: AdminCommunity) {
    const isCurrentlyListed = community.listed !== false;
    const nextListed = !isCurrentlyListed;
    setTogglingCommunityId(community.id);
    setError("");
    setNotice("");
    try {
      await setOrganizationListing({
        organizationId: community.id,
        listed: nextListed,
      });
      setNotice(nextListed ? `“${community.name}” mobilde yayına alındı.` : `“${community.name}” mobilde gizlendi (yalnızca yetkili yöneticiler görebilir).`);
      await refresh(false);
    } catch (requestError) {
      setError(functionErrorMessage(requestError));
    } finally {
      setTogglingCommunityId(null);
    }
  }

  async function handleToggleRunCard(community: AdminCommunity) {
    const enabled = community.runCardEnabled !== true;
    setTogglingCommunityId(community.id);
    setError("");
    setNotice("");
    try {
      await setCommunityRunCard({ organizationId: community.id, enabled });
      setNotice(enabled
        ? `“${community.name}” için Koşu Kartı açıldı. Topluluk artık etkinliklerine sticker seçebilir.`
        : `“${community.name}” için Koşu Kartı kapatıldı. Kazanılan stickerlar silinmez; yeniden açınca görünür.`);
      await refresh(false);
    } catch (requestError) {
      setError(functionErrorMessage(requestError));
    } finally {
      setTogglingCommunityId(null);
    }
  }

  async function handleAssignCommunityManager(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setAssigningCommunityManager(true);
    setError("");
    setNotice("");
    try {
      const response = await assignOrganizationMemberByEmail({
        organizationId: communityOrganizationId,
        email: communityEmail.trim(),
        displayName: communityManagerName.trim(),
        role: "manager",
        ...(communityTemporaryPassword ? { temporaryPassword: communityTemporaryPassword } : {}),
      });
      setCommunityEmail("");
      setCommunityManagerName("");
      setCommunityTemporaryPassword("");
      setNotice(response.data.created
        ? "Yeni topluluk yöneticisi hesabı oluşturuldu ve yetkilendirildi."
        : "Mevcut hesap topluluk yöneticisi olarak atandı.");
      await refresh(false);
    } catch (requestError) {
      setError(functionErrorMessage(requestError));
    } finally {
      setAssigningCommunityManager(false);
    }
  }

  function handleMenuWeekStart(value: string) {
    const weekEnd = value ? addDays(value, 4) : "";
    setMenuWeekStart(value);
    setMenuWeekEnd(weekEnd);
    setMenuDays((current) => diningDayNames.map((dayName, index) => ({
      ...(current[index] ?? { meals: "", calories: "" }),
      date: value ? addDays(value, index) : "",
      dayName,
    })));
  }

  function updateMenuDay(index: number, field: "meals" | "calories", value: string) {
    setMenuDays((current) => current.map((day, dayIndex) => dayIndex === index ? { ...day, [field]: value } : day));
  }

  async function handleSaveDiningMenu(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setSavingMenu(true);
    setError("");
    setNotice("");
    try {
      const days = menuDays.map((day) => ({
        date: day.date,
        dayName: day.dayName,
        meals: day.meals.split("\n").map((meal) => meal.trim()).filter(Boolean),
        calories: day.calories.trim() ? Number(day.calories) : null,
      }));
      if (!menuWeekStart || !menuWeekEnd || days.some((day) => !day.date || day.meals.length === 0)) {
        throw new Error("Her gün için en az bir yemek yazın.");
      }
      const response = await saveDiningMenu({
        weekLabel: diningWeekLabel(menuWeekStart, menuWeekEnd),
        weekStart: menuWeekStart,
        weekEnd: menuWeekEnd,
        days,
      });
      setData((current) => current ? { ...current, diningMenu: response.data } : current);
      setNotice("Haftalık menü yayınlandı. Mobil uygulama artık bu menüyü gösterecek.");
    } catch (requestError) {
      setError(requestError instanceof Error && !('code' in requestError)
        ? requestError.message
        : functionErrorMessage(requestError));
    } finally {
      setSavingMenu(false);
    }
  }

  async function loadCampaigns() {
    const [{ collection, getDocs, limit, query }, database] = await Promise.all([
      import("firebase/firestore/lite"),
      getFirestoreDb(),
    ]);
    const snapshot = await getDocs(query(collection(database, "campaigns"), limit(100)));
    const millis = (value: unknown) => (value as { toMillis?: () => number } | null)?.toMillis?.() ?? 0;
    setCampaigns(snapshot.docs.map((document) => {
      const item = document.data();
      return {
        id: document.id,
        title: String(item.title ?? ""),
        description: String(item.description ?? ""),
        organizationId: String(item.organizationId ?? ""),
        status: String(item.status ?? ""),
        startsAt: millis(item.startsAt),
        endsAt: millis(item.endsAt),
        totalLimit: typeof item.totalLimit === "number" ? item.totalLimit : null,
        redemptionCount: typeof item.redemptionCount === "number" ? item.redemptionCount : 0,
      };
    }).sort((left, right) => right.startsAt - left.startsAt));
  }

  async function handleCreateCampaign(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setSavingCampaign(true);
    setError("");
    setNotice("");
    try {
      const startsAt = new Date(campaignStartsAt);
      const endsAt = new Date(campaignEndsAt);
      if (Number.isNaN(startsAt.getTime()) || Number.isNaN(endsAt.getTime()) || endsAt <= startsAt) {
        throw new Error("Bitiş zamanı başlangıçtan sonra olmalı.");
      }
      const limit = campaignLimit.trim() ? Number.parseInt(campaignLimit, 10) : null;
      if (limit !== null && (!Number.isInteger(limit) || limit <= 0)) {
        throw new Error("Adet boş bırakılabilir ya da pozitif bir sayı olmalı.");
      }
      await createCampaign({
        organizationId: campaignBusinessId,
        title: campaignTitle.trim(),
        description: campaignDescription.trim(),
        startsAt: startsAt.toISOString(),
        endsAt: endsAt.toISOString(),
        status: "published",
        totalLimit: limit,
      });
      setCampaignTitle("");
      setCampaignDescription("");
      setCampaignLimit("");
      setNotice("Askıda yemek yayınlandı. Öğrenciler uygulamada hemen görecek.");
      await loadCampaigns();
    } catch (requestError) {
      setError(requestError instanceof Error && !('code' in requestError)
        ? requestError.message
        : functionErrorMessage(requestError));
    } finally {
      setSavingCampaign(false);
    }
  }

  async function handleEndCampaign(campaign: AdminCampaign) {
    if (!window.confirm(`"${campaign.title}" bitirilsin mi? Öğrenciler artık kod alamaz.`)) return;
    setError("");
    setNotice("");
    try {
      await endCampaign({ campaignId: campaign.id });
      setNotice("Kampanya bitirildi.");
      await loadCampaigns();
    } catch (requestError) {
      setError(functionErrorMessage(requestError));
    }
  }

  async function handleSaveKykMenu(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setSavingKyk(true);
    setError("");
    setNotice("");
    try {
      if (kykPreview.errors.length > 0 || kykPreview.days.length === 0) {
        throw new Error("Önizlemedeki hataları düzeltin.");
      }
      const response = await saveKykMenu({ days: kykPreview.days });
      setNotice(`${response.data.savedDates.length} günlük KYK menüsü yayınlandı. Mobil uygulama hemen gösterecek.`);
      setKykText("");
    } catch (requestError) {
      setError(requestError instanceof Error && !('code' in requestError)
        ? requestError.message
        : functionErrorMessage(requestError));
    } finally {
      setSavingKyk(false);
    }
  }

  function bannerForSlot(dashboard: AdminDashboardData | null, slot: number): HomeBanner | null {
    if (!dashboard) return null;
    return dashboard.homeBanners?.[slot - 1] ?? (slot === 1 ? dashboard.homeBanner : null);
  }

  function fillBannerForm(banner: HomeBanner | null) {
    setBannerAdvertiserName(banner?.advertiserName ?? "");
    setBannerTargetUrl(banner?.targetUrl ?? "");
    setBannerStartsOn(banner?.startsOn ?? "");
    setBannerEndsOn(banner?.endsOn ?? "");
    setBannerActive(banner?.active ?? true);
    setBannerFile(null);
    setBannerPreviewUrl((current) => {
      if (current) URL.revokeObjectURL(current);
      return "";
    });
  }

  function selectBannerSlot(slot: number) {
    setBannerSlot(slot);
    fillBannerForm(bannerForSlot(data, slot));
  }

  async function handleSaveHomeBanner(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setSavingBanner(true);
    setError("");
    setNotice("");
    try {
      let imageUrl = bannerForSlot(data, bannerSlot)?.imageUrl ?? "";
      if (bannerFile) {
        if (bannerFile.size > 5 * 1024 * 1024) throw new Error("Görsel en fazla 5 MB olabilir.");
        if (!['image/jpeg', 'image/png', 'image/webp'].includes(bannerFile.type)) {
          throw new Error("Yalnızca JPG, PNG veya WebP yükleyin.");
        }
        const size = await readImageSize(bannerFile);
        if (size.width < 960 || size.height < 384 || Math.abs(size.width / size.height - 2.5) > 0.03) {
          throw new Error("Görsel 5:2 oranında olmalı. Önerilen ölçü 1200×480 px, minimum 960×384 px.");
        }
        const uploaded = await uploadHomeBannerImage({
          base64: await readFileBase64(bannerFile),
          contentType: bannerFile.type,
          slot: bannerSlot,
        });
        imageUrl = `${uploaded.data.imageUrl}&v=${Date.now()}`;
      }
      if (!imageUrl) throw new Error("Bir reklam görseli seçin.");
      if (!bannerStartsOn || !bannerEndsOn || bannerStartsOn > bannerEndsOn) {
        throw new Error("Geçerli bir yayın tarih aralığı seçin.");
      }
      const response = await saveHomeBanner({
        imageUrl,
        advertiserName: bannerAdvertiserName.trim(),
        targetUrl: bannerTargetUrl.trim(),
        startsOn: bannerStartsOn,
        endsOn: bannerEndsOn,
        active: bannerActive,
        slot: bannerSlot,
      });
      setData((current) => {
        if (!current) return current;
        const banners = [0, 1, 2, 3].map((index) => bannerForSlot(current, index + 1));
        banners[bannerSlot - 1] = response.data;
        return { ...current, homeBanners: banners, homeBanner: banners[0] };
      });
      setBannerFile(null);
      setBannerPreviewUrl((current) => {
        if (current) URL.revokeObjectURL(current);
        return "";
      });
      setNotice(bannerActive ? "Reklam mobil uygulamanın ana sayfasında yayınlandı." : "Reklam kaydedildi ancak yayında değil.");
    } catch (requestError) {
      setError(requestError instanceof Error && !('code' in requestError)
        ? requestError.message
        : functionErrorMessage(requestError));
    } finally {
      setSavingBanner(false);
    }
  }

  function resetCalendarForm() {
    setCalendarEditingId("");
    setCalendarTitle("");
    setCalendarDescription("");
    setCalendarStartDate("");
    setCalendarEndDate("");
    setCalendarFaculty("Genel");
    setCalendarCategory("Akademik");
    setCalendarAcademicYear("2026-2027");
    setCalendarSourcePage("");
    setCalendarActive(true);
  }

  function editCalendarEvent(item: AcademicCalendarEvent) {
    setCalendarEditingId(item.id);
    setCalendarTitle(item.title);
    setCalendarDescription(item.description);
    setCalendarStartDate(item.startDate);
    setCalendarEndDate(item.endDate);
    setCalendarFaculty(item.faculty);
    setCalendarCategory(item.category);
    setCalendarAcademicYear(item.academicYear);
    setCalendarSourcePage(item.sourcePage === null ? "" : String(item.sourcePage));
    setCalendarActive(item.active);
    window.scrollTo({ top: 0, behavior: "smooth" });
  }

  async function handleSaveCalendarEvent(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setSavingCalendar(true);
    setError("");
    setNotice("");
    try {
      if (!calendarStartDate || !calendarEndDate || calendarStartDate > calendarEndDate) {
        throw new Error("Geçerli bir tarih aralığı seçin.");
      }
      const response = await saveAcademicCalendarEvent({
        ...(calendarEditingId ? { eventId: calendarEditingId } : {}),
        title: calendarTitle.trim(),
        description: calendarDescription.trim(),
        startDate: calendarStartDate,
        endDate: calendarEndDate,
        faculty: calendarFaculty,
        category: calendarCategory.trim() || "Akademik",
        academicYear: calendarAcademicYear.trim(),
        sourcePage: calendarSourcePage ? Number(calendarSourcePage) : null,
        active: calendarActive,
      });
      setData((current) => current ? {
        ...current,
        calendarEvents: [...current.calendarEvents.filter((item) => item.id !== response.data.id), response.data]
          .sort((left, right) => left.startDate.localeCompare(right.startDate)),
      } : current);
      setNotice(calendarEditingId ? "Takvim kaydı güncellendi." : "Takvim kaydı uygulamada yayınlandı.");
      resetCalendarForm();
    } catch (requestError) {
      setError(requestError instanceof Error && !('code' in requestError)
        ? requestError.message
        : functionErrorMessage(requestError));
    } finally {
      setSavingCalendar(false);
    }
  }

  const unlinkedLegacyBusinesses = data?.legacyBusinesses.filter((business) => !business.linked) ?? [];

  return (
    <AdminAppShell
      displayName={context.displayName || "Good4 Yöneticisi"}
      userEmail={user.email ?? ""}
      activeSection={tab}
      counts={{
        coupons: (data?.pendingCoupons.length ?? 0) + (data?.pendingCommunityCoupons.length ?? 0),
        feedback: data?.feedback.filter((item) => item.report && item.status === "new").length,
        communities: communityApplications.length,
        businesses: businessApplications.length,
        market: marketPendingCount,
        social: socialPendingCount,
      }}
      socialLabel={socialText("title")}
      onNavigate={navigate}
      onLogout={() => void signOut(auth)}
    >
      <div className="admin-content">


        <div className="admin-tab-content">

        {error && <div className="inline-message inline-message--error admin-message" role="alert">{error}</div>}
        {notice && <div className="inline-message inline-message--success admin-message" role="status">{notice}</div>}

        {loading && !["discounts", "market", "social"].includes(tab) && <section className="admin-card admin-loading"><span className="spinner spinner--green" /><p>Bilgiler yükleniyor…</p></section>}

        {!loading && data && tab === "home" && (
          <AdminHome
            displayName={context.displayName || "Good4 Yöneticisi"}
            counts={{
              coupons: (data.pendingCoupons.length + (data.pendingCommunityCoupons?.length ?? 0)),
              feedback: data.feedback.filter((item) => item.report && item.status === "new").length,
              communityApplications: communityApplications.length,
              businessApplications: businessApplications.length,
            }}
            totals={{ businesses: data.businesses.length, communities: data.communities.length }}
            onNavigate={navigate}
          />
        )}
        {data && visitedSections.has("notifications") && <div hidden={tab !== "notifications"}>
          <Suspense fallback={<PanelLoading />}><NotificationAdmin key={user.uid} uid={user.uid} communities={data.communities} /></Suspense>
        </div>}

        {visitedSections.has("discounts") && <div hidden={tab !== "discounts"}>
          <Suspense fallback={<PanelLoading />}><BusinessDiscountsAdmin key={user.uid} uid={user.uid} active={tab === "discounts"} /></Suspense>
        </div>}
        {legacyLoading && (tab === "coupons" || tab === "businesses") && <PanelLoading />}

        {!loading && data && tab === "coupons" && (
          <section className="admin-section" aria-labelledby="pending-coupons-title">
            <div className="section-title-row">
              <div><h2 id="pending-coupons-title">Bekleyen kuponlar</h2><p>Onaylanan kupon öğrencilerin uygulamasında yayınlanır.</p></div>
              <button className="quiet-button" onClick={() => void refresh(false)}>Yenile</button>
            </div>
            <div className="coupon-review-list">
              {data.pendingCommunityCoupons?.map((coupon) => (
                <article className="admin-card coupon-review-card" key={`v2:${coupon.id}`}>
                  <div>
                    <h3>{coupon.title}</h3>
                    <p>{coupon.communityName} → {coupon.businessName}</p>
                    <p>{coupon.description}</p>
                    <p>
                      {coupon.discountType === "freeItem"
                        ? `Ücretsiz: ${coupon.freeItem}`
                        : coupon.discountType === "fixed"
                          ? `${coupon.discountValue} TL indirim`
                          : `%${coupon.discountValue} indirim`}
                      {" · "}{coupon.redemptionCount} / {coupon.totalLimit}
                    </p>
                    <p>
                      Başlangıç: {formatCommunityCouponDate(coupon.startsAt)}
                      {" – "}Bitiş: {formatCommunityCouponDate(coupon.endsAt)}
                    </p>
                    {coupon.dailyLimit != null ? <p>Günlük limit: {coupon.dailyLimit}</p> : null}
                  </div>
                  <div className="entry-actions">
                    <button
                      disabled={v2CouponBusyId === coupon.id}
                      onClick={() => void handleV2CouponReview(coupon, "reject")}
                    >
                      Reddet
                    </button>
                    <button
                      className="primary-button"
                      disabled={v2CouponBusyId === coupon.id}
                      onClick={() => void handleV2CouponReview(coupon, "approve")}
                    >
                      Onayla
                    </button>
                  </div>
                </article>
              ))}
            </div>
            {(data.pendingCoupons.length + (data.pendingCommunityCoupons?.length ?? 0)) === 0 ? (
              <div className="admin-card empty-state"><h3>Bekleyen kupon yok</h3><p>Yeni başvurular burada görünecek.</p></div>
            ) : (
              <div className="coupon-review-list">
                {data.pendingCoupons.map((coupon) => {
                  const key = `${coupon.communityId}:${coupon.entryId}`;
                  const busy = reviewing === key;
                  return (
                    <article className="admin-card coupon-review-card" key={key}>
                      <div className="coupon-review-main">
                        <div className="coupon-review-title">
                          <div><h3>{coupon.title}</h3><p>{coupon.communityName} → {coupon.businessName}</p></div>
                        </div>
                        <div className="coupon-tags">
                          <span>{coupon.discountLabel}</span>
                          <span>Son gün: {coupon.expiresOn}</span>
                          <span>{coupon.totalLimit ? `${coupon.totalLimit} kullanım` : "Limitsiz"}</span>
                        </div>
                        <p className="coupon-description">{coupon.description}</p>
                      </div>
                      <div className="review-actions">
                        <button className="danger-button" disabled={busy} onClick={() => void handleReview(coupon, "reject")}>Reddet</button>
                        <button className="primary-button compact-button" disabled={busy} onClick={() => void handleReview(coupon, "approve")}>
                          {busy ? "İşleniyor…" : "Onayla ve yayınla"}
                        </button>
                      </div>
                    </article>
                  );
                })}
              </div>
            )}
          </section>
        )}

        {!loading && data && tab === "menu" && (
          <section className="admin-section" aria-labelledby="dining-menu-title">
            <div className="section-title-row">
              <div>
                <h2 id="dining-menu-title">Haftalık yemek menüsü</h2>
                <p>Burada yayınlanan menü, öğrencilerin ana sayfasındaki Günün Menüsü alanında gösterilir.</p>
              </div>
              {data.diningMenu?.updatedAt && <small className="menu-updated-at">Son güncelleme: {formatAdminDate(data.diningMenu.updatedAt)}</small>}
            </div>
            <form className="admin-card dining-menu-form" onSubmit={handleSaveDiningMenu}>
              <div className="dining-week-fields">
                <div>
                  <label className="field-label" htmlFor="menu-week-start">Hafta başlangıcı</label>
                  <input id="menu-week-start" type="date" value={menuWeekStart} onChange={(event) => handleMenuWeekStart(event.target.value)} required />
                </div>
                <div>
                  <label className="field-label" htmlFor="menu-week-end">Hafta bitişi</label>
                  <input id="menu-week-end" type="date" value={menuWeekEnd} readOnly aria-readonly="true" required />
                </div>
                <div className="dining-week-label">
                  <span>Uygulamada görünecek hafta</span>
                  <strong>{diningWeekLabel(menuWeekStart, menuWeekEnd) || "Hafta seçilmedi"}</strong>
                </div>
              </div>

              <div className="dining-days">
                {menuDays.map((day, index) => (
                  <fieldset className="dining-day-card" key={`${day.dayName}-${index}`}>
                    <legend>{day.dayName}</legend>
                    <div className="dining-day-meta">
                      <label>
                        <span>Tarih</span>
                        <input type="date" value={day.date} readOnly aria-label={`${day.dayName} tarihi`} />
                      </label>
                      <label>
                        <span>Toplam kalori</span>
                        <input type="number" min="0" max="5000" value={day.calories} onChange={(event) => updateMenuDay(index, "calories", event.target.value)} placeholder="İsteğe bağlı" />
                      </label>
                    </div>
                    <label>
                      <span>Yemekler — her satıra bir yemek</span>
                      <textarea rows={5} value={day.meals} onChange={(event) => updateMenuDay(index, "meals", event.target.value)} placeholder={"Çorba\nAna yemek\nPilav veya makarna\nTatlı veya içecek"} required />
                    </label>
                  </fieldset>
                ))}
              </div>

              <div className="dining-menu-actions">
                <p>Kaydettiğinizde önceki haftalık menü bu içerikle değiştirilir.</p>
                <button className="primary-button compact-button" disabled={savingMenu || !menuWeekStart || menuDays.some((day) => !day.meals.trim())}>
                  {savingMenu ? "Yayınlanıyor…" : "Menüyü yayınla"}
                </button>
              </div>
            </form>
          </section>
        )}

        {!loading && data && tab === "suspended" && (
          <section className="admin-section" aria-labelledby="suspended-title">
            <div className="section-title-row">
              <div>
                <h2 id="suspended-title">Askıda yemek</h2>
                <p>Yayınlanan kampanyayı edu doğrulaması yapmış öğrenciler uygulamada görür, 10 dakikalık kod alır ve işletmede gösterir.</p>
              </div>
            </div>
            <form className="admin-card dining-menu-form" onSubmit={handleCreateCampaign}>
              <label className="field-label" htmlFor="campaign-business">İşletme</label>
              <select id="campaign-business" value={campaignBusinessId} onChange={(event) => setCampaignBusinessId(event.target.value)} required>
                <option value="" disabled>İşletme seçin</option>
                {data.businesses.map((business) => <option key={business.id} value={business.id}>{business.name}</option>)}
              </select>
              <label className="field-label field-label-spaced" htmlFor="campaign-title">Başlık</label>
              <input id="campaign-title" value={campaignTitle} onChange={(event) => setCampaignTitle(event.target.value)} maxLength={160} placeholder="Örn. Askıda öğle yemeği" required />
              <label className="field-label field-label-spaced" htmlFor="campaign-description">Açıklama</label>
              <textarea id="campaign-description" rows={3} value={campaignDescription} onChange={(event) => setCampaignDescription(event.target.value)} maxLength={2000} placeholder="Ne veriliyor, nasıl alınır?" />
              <div className="dining-week-fields">
                <div>
                  <label className="field-label" htmlFor="campaign-starts">Başlangıç</label>
                  <input id="campaign-starts" type="datetime-local" value={campaignStartsAt} onChange={(event) => setCampaignStartsAt(event.target.value)} required />
                </div>
                <div>
                  <label className="field-label" htmlFor="campaign-ends">Bitiş</label>
                  <input id="campaign-ends" type="datetime-local" value={campaignEndsAt} onChange={(event) => setCampaignEndsAt(event.target.value)} required />
                </div>
                <div>
                  <label className="field-label" htmlFor="campaign-limit">Toplam adet</label>
                  <input id="campaign-limit" type="number" min="1" value={campaignLimit} onChange={(event) => setCampaignLimit(event.target.value)} placeholder="Sınırsız" />
                </div>
              </div>
              <div className="dining-menu-actions">
                <p>Kampanya hemen yayınlanır.</p>
                <button className="primary-button compact-button" disabled={savingCampaign || !campaignBusinessId || !campaignTitle.trim()}>
                  {savingCampaign ? "Yayınlanıyor…" : "Askıda yemeği yayınla"}
                </button>
              </div>
            </form>
            <div className="admin-card admin-card--padded">
              <h3>Kampanyalar</h3>
              {campaigns.length === 0 ? <p>Henüz kampanya yok.</p> : (
                <ul className="admin-list">
                  {campaigns.map((campaign) => {
                    const business = data.businesses.find((item) => item.id === campaign.organizationId)?.name ?? campaign.organizationId;
                    const live = campaign.status === "published" && Date.now() < campaign.endsAt;
                    return (
                      <li key={campaign.id}>
                        <div>
                          <strong>{campaign.title}</strong> · {business}
                          <div><small>
                            {new Date(campaign.startsAt).toLocaleString("tr-TR")} – {new Date(campaign.endsAt).toLocaleString("tr-TR")}
                            {" · "}{campaign.redemptionCount}{campaign.totalLimit ? ` / ${campaign.totalLimit}` : ""} kullanıldı
                            {" · "}{live ? "Yayında" : campaign.status === "ended" ? "Bitirildi" : "Süresi doldu"}
                          </small></div>
                        </div>
                        {live && <button className="secondary-button compact-button" type="button" onClick={() => void handleEndCampaign(campaign)}>Bitir</button>}
                      </li>
                    );
                  })}
                </ul>
              )}
            </div>
          </section>
        )}

        {!loading && data && tab === "kyk" && (
          <section className="admin-section" aria-labelledby="kyk-menu-title">
            <div className="section-title-row">
              <div>
                <h2 id="kyk-menu-title">KYK yemek menüsü</h2>
                <p>Aylık listeyi yapıştırın. Her gün ayrı kaydedilir; aynı tarih yeniden yayınlanırsa üzerine yazılır.</p>
              </div>
            </div>
            <form className="admin-card dining-menu-form" onSubmit={handleSaveKykMenu}>
              <label>
                <span className="field-label">Menü metni</span>
                <textarea rows={14} value={kykText} onChange={(event) => setKykText(event.target.value)} placeholder={"1 EKİM 2026\n\nKAHVALTI\n- Haşlanmış yumurta\n- Çay / bitki çayı\n\nAKŞAM YEMEĞİ\n- Mercimek çorbası\n- Tavuk sote"} />
              </label>
              {kykPreview.errors.length > 0 && (
                <div className="inline-message inline-message--error" role="alert">
                  {kykPreview.errors.map((message) => <div key={message}>{message}</div>)}
                </div>
              )}
              {kykPreview.days.length > 0 && (
                <div className="dining-days">
                  {kykPreview.days.map((day) => (
                    <fieldset className="dining-day-card" key={day.date}>
                      <legend>{day.date.split("-").reverse().join(".")}</legend>
                      <p><strong>Kahvaltı</strong></p>
                      <ul>{day.breakfast.map((item) => <li key={item}>{item}</li>)}</ul>
                      <p><strong>Akşam yemeği</strong></p>
                      <ul>{day.dinner.map((item) => <li key={item}>{item}</li>)}</ul>
                    </fieldset>
                  ))}
                </div>
              )}
              <div className="dining-menu-actions">
                <p>{kykPreview.days.length} gün okundu.</p>
                <button className="primary-button compact-button" disabled={savingKyk || kykPreview.days.length === 0 || kykPreview.errors.length > 0}>
                  {savingKyk ? "Yayınlanıyor…" : "KYK menüsünü yayınla"}
                </button>
              </div>
            </form>
          </section>
        )}

        {!loading && data && tab === "ads" && (
          <section className="admin-section" aria-labelledby="home-banner-title">
            <div className="section-title-row">
              <div>
                <h2 id="home-banner-title">Ana sayfa reklamları</h2>
                <p>En fazla 4 reklam, öğrencilerin ana sayfasında hava durumu ve yemek kartlarının altında kayan bir slider'da görünür.</p>
              </div>
              {bannerForSlot(data, bannerSlot)?.updatedAt && <small className="menu-updated-at">Son güncelleme: {formatAdminDate(bannerForSlot(data, bannerSlot)!.updatedAt)}</small>}
            </div>
            <nav className="admin-tabs" aria-label="Reklam alanları">
              {[1, 2, 3, 4].map((slot) => {
                const slotBanner = bannerForSlot(data, slot);
                return (
                  <button key={slot} type="button" className={bannerSlot === slot ? "active" : ""} onClick={() => selectBannerSlot(slot)}>
                    {slot}. reklam {slotBanner?.imageUrl ? <span>{slotBanner.active ? "Yayında" : "Kapalı"}</span> : <span>Boş</span>}
                  </button>
                );
              })}
            </nav>
            <form className="admin-card home-banner-form" onSubmit={handleSaveHomeBanner}>
              <div className="home-banner-preview" aria-label="Reklam önizlemesi">
                {(bannerPreviewUrl || bannerForSlot(data, bannerSlot)?.imageUrl) ? (
                  <img src={bannerPreviewUrl || bannerForSlot(data, bannerSlot)?.imageUrl} alt="Ana sayfa reklam önizlemesi" />
                ) : (
                  <div><strong>1200 × 480 px</strong><span>Reklam önizlemesi burada görünecek</span></div>
                )}
                <small>Reklam</small>
              </div>
              <p className="field-help">5:2 oran · Önerilen 1200×480 px · Minimum 960×384 px · JPG, PNG veya WebP · En fazla 5 MB</p>
              <div className="home-banner-fields">
                <label>
                  <span>Reklam görseli</span>
                  <input type="file" accept="image/jpeg,image/png,image/webp" onChange={(event) => {
                    const file = event.target.files?.[0] ?? null;
                    setBannerFile(file);
                    setBannerPreviewUrl((current) => {
                      if (current) URL.revokeObjectURL(current);
                      return file ? URL.createObjectURL(file) : "";
                    });
                  }} />
                </label>
                <label>
                  <span>İşletme / reklamveren adı</span>
                  <input value={bannerAdvertiserName} onChange={(event) => setBannerAdvertiserName(event.target.value)} maxLength={80} placeholder="Örn. Kampüs Kahve" required />
                </label>
                <label>
                  <span>Yönlendirme bağlantısı</span>
                  <input type="url" value={bannerTargetUrl} onChange={(event) => setBannerTargetUrl(event.target.value)} placeholder="https://… (isteğe bağlı)" />
                </label>
                <label>
                  <span>Başlangıç tarihi</span>
                  <input type="date" value={bannerStartsOn} onChange={(event) => setBannerStartsOn(event.target.value)} required />
                </label>
                <label>
                  <span>Bitiş tarihi</span>
                  <input type="date" value={bannerEndsOn} min={bannerStartsOn} onChange={(event) => setBannerEndsOn(event.target.value)} required />
                </label>
                <label className="home-banner-toggle">
                  <input type="checkbox" checked={bannerActive} onChange={(event) => setBannerActive(event.target.checked)} />
                  <span>Reklam yayında</span>
                </label>
              </div>
              <div className="dining-menu-actions">
                <p>Tarih aralığı dışındayken reklam uygulamada otomatik olarak gizlenir.</p>
                <button className="primary-button compact-button" disabled={savingBanner || !bannerAdvertiserName.trim() || !bannerStartsOn || !bannerEndsOn || (!bannerFile && !bannerForSlot(data, bannerSlot)?.imageUrl)}>
                  {savingBanner ? "Yayınlanıyor…" : "Reklamı kaydet"}
                </button>
              </div>
            </form>
          </section>
        )}

        {!loading && data && tab === "calendar" && (
          <section className="admin-section" aria-labelledby="academic-calendar-title">
            <div className="section-title-row">
              <div><h2 id="academic-calendar-title">Akademik takvim</h2><p>Öğrencilerin uygulamasındaki ortak takvimi ekleyin ve güncelleyin. Filtre yalnızca fakülte/birim bazındadır.</p></div>
              <strong>{data.calendarEvents.length} kayıt</strong>
            </div>
            <form className="admin-card calendar-event-form" onSubmit={handleSaveCalendarEvent}>
              <div className="calendar-form-grid">
                <label><span>Başlık</span><input value={calendarTitle} onChange={(event) => setCalendarTitle(event.target.value)} maxLength={180} required /></label>
                <label><span>Fakülte / birim</span><select value={calendarFaculty} onChange={(event) => setCalendarFaculty(event.target.value)}>{calendarFaculties.map((faculty) => <option key={faculty}>{faculty}</option>)}</select></label>
                <label><span>Başlangıç tarihi</span><input type="date" value={calendarStartDate} onChange={(event) => { setCalendarStartDate(event.target.value); if (!calendarEndDate) setCalendarEndDate(event.target.value); }} required /></label>
                <label><span>Bitiş tarihi</span><input type="date" min={calendarStartDate} value={calendarEndDate} onChange={(event) => setCalendarEndDate(event.target.value)} required /></label>
                <label><span>Akademik yıl</span><input value={calendarAcademicYear} onChange={(event) => setCalendarAcademicYear(event.target.value)} pattern="[0-9]{4}-[0-9]{4}" required /></label>
                <label><span>Tür</span><input value={calendarCategory} onChange={(event) => setCalendarCategory(event.target.value)} maxLength={40} required /></label>
                <label><span>Kaynak PDF sayfası</span><input type="number" min="1" max="999" value={calendarSourcePage} onChange={(event) => setCalendarSourcePage(event.target.value)} placeholder="İsteğe bağlı" /></label>
                <label className="home-banner-toggle"><input type="checkbox" checked={calendarActive} onChange={(event) => setCalendarActive(event.target.checked)} /><span>Uygulamada yayında</span></label>
                <label className="calendar-description"><span>Açıklama</span><textarea rows={3} value={calendarDescription} onChange={(event) => setCalendarDescription(event.target.value)} maxLength={1000} placeholder="Öğrencinin görmesi gereken ek bilgi" /></label>
              </div>
              <div className="dining-menu-actions"><p>{calendarEditingId ? "Seçili kaydı düzenliyorsunuz." : "Yeni kayıt bütün öğrenciler için yayınlanır."}</p><div className="entry-actions">{calendarEditingId && <button type="button" className="quiet-button" onClick={resetCalendarForm}>Vazgeç</button>}<button className="primary-button compact-button" disabled={savingCalendar || !calendarTitle.trim() || !calendarStartDate || !calendarEndDate}>{savingCalendar ? "Kaydediliyor…" : calendarEditingId ? "Değişiklikleri kaydet" : "Takvime ekle"}</button></div></div>
            </form>
            <div className="calendar-admin-list">
              {data.calendarEvents.map((item) => <article className={`admin-card calendar-admin-row ${item.active ? "" : "is-cancelled"}`} key={item.id}><div><span className="entry-kind">{item.faculty}</span><h3>{item.title}</h3><p>{item.startDate}{item.endDate !== item.startDate ? ` – ${item.endDate}` : ""} · {item.category}</p></div><div className="entry-actions"><span className={`status-pill status-pill--${item.active ? "published" : "cancelled"}`}>{item.active ? "Yayında" : "Gizli"}</span><button className="quiet-button" onClick={() => editCalendarEvent(item)}>Düzenle</button></div></article>)}
            </div>
          </section>
        )}

        {!loading && data && tab === "businesses" && (
          <section className="admin-section" aria-labelledby="business-applications-title">
            <div className="section-title-row">
              <div>
                <h2 id="business-applications-title">İşletme başvuruları</h2>
                <p>İşletmeler <a href={STAFF_PANEL_URL}>panel.good4tr.com</a> adresinde Google hesabıyla başvurur. Onay, işletmeyi oluşturur, başvuranı işletme sahibi yapar ve kupon doğrulamayı açar.</p>
              </div>
              <button className="quiet-button" onClick={() => void loadBusinessApplications()}>Yenile</button>
            </div>
            {businessApplications.length === 0 ? (
              <div className="admin-card empty-state"><h3>Bekleyen başvuru yok</h3><p>Yeni işletme başvuruları burada görünecek.</p></div>
            ) : (
              <div className="coupon-review-list">
                {businessApplications.map((application) => {
                  const busy = reviewing === `business-application:${application.id}`;
                  return (
                    <article className="admin-card coupon-review-card application-review-card" key={application.id}>
                      <div className="coupon-review-main">
                        <div className="coupon-review-title">
                          <div><h3>{application.businessName}</h3><p>{application.contactName}</p></div>
                        </div>
                        <div className="coupon-tags">
                          <span><a href={`tel:${application.phone.replace(/\s/g, "")}`}>{application.phone}</a></span>
                          <span>{application.applicantEmail}</span>
                          {application.createdAt && <span>{formatAdminDate(application.createdAt)}</span>}
                        </div>
                      </div>
                      <div className="review-actions">
                        <button className="danger-button" disabled={busy} onClick={() => void handleBusinessApplication(application, "reject")}>Reddet</button>
                        <button className="primary-button compact-button" disabled={busy} onClick={() => void handleBusinessApplication(application, "approve")}>
                          {busy ? "İşleniyor…" : "Onayla"}
                        </button>
                      </div>
                    </article>
                  );
                })}
              </div>
            )}
          </section>
        )}

        {!loading && data && tab === "businesses" && (
          <section className="admin-section admin-business-grid">
            <div className="admin-card form-card">
              <div className="form-card-heading"><div><p className="section-label">Yeni kayıt</p><h2>İşletme oluştur</h2><p>İşletmeyi sisteme ekleyin.</p></div></div>
              <form onSubmit={handleCreateBusiness}>
                <label className="field-label" htmlFor="business-name">İşletme adı</label>
                <input id="business-name" value={businessName} onChange={(event) => setBusinessName(event.target.value)} placeholder="Örn. Good4 Kahve" required />
                <label className="field-label field-label-spaced" htmlFor="legacy-business">Good4Test eşleşmesi</label>
                <select id="legacy-business" value={legacyBusinessId} onChange={(event) => setLegacyBusinessId(event.target.value)}>
                  <option value="">Yeni işletme, eski eşleşme yok</option>
                  {unlinkedLegacyBusinesses.map((business) => <option key={business.id} value={business.id}>{business.name}</option>)}
                </select>
                <p className="field-help">Mevcut mobil kuponları doğrulayacaksa eski işletmeyi seçin.</p>
                <button className="primary-button" disabled={creatingBusiness || !businessName.trim()}>{creatingBusiness ? "Oluşturuluyor…" : "İşletmeyi oluştur"}</button>
              </form>
            </div>

            <div className="admin-card form-card">
              <div className="form-card-heading"><div><p className="section-label">Erişim</p><h2>Yetkili kullanıcı ata</h2><p>İşletme paneline erişim verin.</p></div></div>
              <form onSubmit={handleAssignMember}>
                <label className="field-label" htmlFor="member-business">İşletme</label>
                <select id="member-business" value={memberOrganizationId} onChange={(event) => setMemberOrganizationId(event.target.value)} required>
                  <option value="" disabled>İşletme seçin</option>
                  {data.businesses.map((business) => <option key={business.id} value={business.id}>{business.name}</option>)}
                </select>
                <label className="field-label field-label-spaced" htmlFor="member-email">E-posta</label>
                <input id="member-email" type="email" autoComplete="off" value={memberEmail} onChange={(event) => setMemberEmail(event.target.value)} placeholder="yetkili@isletme.com" required />
                <div className="two-column-fields">
                  <div><label className="field-label" htmlFor="member-name">Ad</label><input id="member-name" value={memberName} onChange={(event) => setMemberName(event.target.value)} placeholder="Yetkili adı" /></div>
                  <div><label className="field-label" htmlFor="member-role">Yetki</label><select id="member-role" value={memberRole} onChange={(event) => setMemberRole(event.target.value as "owner" | "staff")}><option value="owner">İşletme sahibi</option><option value="staff">Personel</option></select></div>
                </div>
                <label className="field-label field-label-spaced" htmlFor="temporary-password">Geçici şifre</label>
                <input id="temporary-password" type="password" autoComplete="new-password" value={temporaryPassword} onChange={(event) => setTemporaryPassword(event.target.value)} placeholder="Yeni hesap için en az 12 karakter" />
                <p className="field-help">E-posta sistemde kayıtlıysa şifre alanını boş bırakabilirsiniz.</p>
                <button className="primary-button" disabled={assigningMember || !memberOrganizationId || !memberEmail.trim()}>{assigningMember ? "Atanıyor…" : "Kullanıcıyı yetkilendir"}</button>
              </form>
            </div>

            <div className="admin-card business-list-card">
              <div className="section-title-row"><div><h2>Aktif işletmeler</h2><p>{data.businesses.length} işletme</p></div></div>
              <div className="business-list">
                {data.businesses.map((business) => (
                  <div key={business.id}><span className="business-avatar">{business.name.slice(0, 1).toLocaleUpperCase("tr-TR")}</span><div><strong>{business.name}</strong><small>{business.legacyTestBusinessId ? "Good4Test bağlı" : "V2 işletmesi"}</small></div></div>
                ))}
              </div>
            </div>
          </section>
        )}

        {!loading && data && tab === "feedback" && (
          <section className="admin-section" aria-labelledby="feedback-title">
            <div className="section-title-row">
              <div><h2 id="feedback-title">Bildirimler ve geri bildirimler</h2><p>İçerik bildirimlerini inceleyin; uygunsuz içeriği yayından kaldırın.</p></div>
              <button className="quiet-button" onClick={() => void refresh(false)}>Yenile</button>
            </div>
            {data.feedback.length === 0 ? (
              <div className="admin-card empty-state"><h3>Henüz geri bildirim yok</h3><p>Öğrencilerin gönderdiği mesajlar burada görünecek.</p></div>
            ) : (
              <div className="feedback-list">
                {[...data.feedback].sort((left, right) => Number(Boolean(right.report && right.status === "new")) - Number(Boolean(left.report && left.status === "new"))).map((item) => (
                  <article className="admin-card feedback-card" key={item.id}>
                    <div className="feedback-card__header">
                      <div>
                        <span className="feedback-source">{item.environment === "v2" ? "V2 uygulama" : "Test uygulaması"}</span>
                        <h3>{item.subject}</h3>
                      </div>
                      <time>{formatAdminDate(item.createdAt)}</time>
                    </div>
                    <p className="feedback-message">{item.message}</p>
                    {item.report && (
                      <div className="coupon-tags">
                        <span>{item.report.kind === "event" ? "Etkinlik bildirimi" : "Kupon bildirimi"}</span>
                        <span>Durum: {item.status === "new" ? "İnceleme bekliyor" : item.status === "resolved" ? "İçerik kaldırıldı" : "İncelendi"}</span>
                      </div>
                    )}
                    <div className="feedback-sender">
                      <strong>{item.userDisplayName || "Good4 kullanıcısı"}</strong>
                      <span>{item.userEmail || item.userId}</span>
                    </div>
                    {item.report && item.status === "new" && (
                      <div className="review-actions">
                        <button className="quiet-button" disabled={reviewing === item.id} onClick={() => void handleContentReport(item, "dismiss")}>İncelendi, işlem yok</button>
                        <button className="danger-button" disabled={reviewing === item.id} onClick={() => void handleContentReport(item, "remove")}>
                          {reviewing === item.id ? "İşleniyor…" : "İçeriği yayından kaldır"}
                        </button>
                      </div>
                    )}
                  </article>
                ))}
              </div>
            )}
          </section>
        )}

        {!loading && data && tab === "communities" && (
          <section className="admin-section" aria-labelledby="community-applications-title">
            <div className="section-title-row">
              <div>
                <h2 id="community-applications-title">Topluluk başvuruları</h2>
                <p>Topluluklar <a href="/topluluk-basvuru">good4tr.com/topluluk-basvuru</a> adresinden Google hesabıyla başvurur. Onay, topluluğu oluşturur ve başvuranı yönetici yapar. Yöneticiler <a href={COMMUNITY_PANEL_URL}>good4tr.com/topluluk-paneli</a> adresinden giriş yapar.</p>
              </div>
              <button className="quiet-button" onClick={() => void loadCommunityApplications()}>Yenile</button>
            </div>
            {communityApplications.length === 0 ? (
              <div className="admin-card empty-state"><h3>Bekleyen başvuru yok</h3><p>Yeni başvurular burada görünecek.</p></div>
            ) : (
              <div className="coupon-review-list">
                {communityApplications.map((application) => {
                  const busy = reviewing === `application:${application.id}`;
                  return (
                    <article className="admin-card coupon-review-card application-review-card" key={application.id}>
                      <div className="coupon-review-main">
                        <div className="coupon-review-title">
                          <div><h3>{application.communityName}</h3><p>{application.university}</p></div>
                        </div>
                        <div className="coupon-tags">
                          <span>{application.applicantName}</span>
                          <span>{application.applicantEmail}</span>
                          {application.createdAt && <span>{formatAdminDate(application.createdAt)}</span>}
                          {application.socialUrl && <span><a href={application.socialUrl} target="_blank" rel="noopener noreferrer">Bağlantıyı aç</a></span>}
                        </div>
                        {application.description && <p className="coupon-description">{application.description}</p>}
                      </div>
                      <div className="review-actions">
                        <button className="danger-button" disabled={busy} onClick={() => void handleCommunityApplication(application, "reject")}>Reddet</button>
                        <button className="primary-button compact-button" disabled={busy} onClick={() => void handleCommunityApplication(application, "approve")}>
                          {busy ? "İşleniyor…" : "Onayla"}
                        </button>
                      </div>
                    </article>
                  );
                })}
              </div>
            )}
          </section>
        )}

        {!loading && data && tab === "communities" && (
          <section className="admin-section admin-business-grid">
            <div className="admin-card form-card">
              <div className="form-card-heading"><div><p className="section-label">Yeni kayıt</p><h2>Topluluk oluştur</h2><p>Topluluğu ve üniversitesini sisteme ekleyin.</p></div></div>
              <form onSubmit={handleCreateCommunity}>
                <label className="field-label" htmlFor="community-name">Topluluk adı</label>
                <input id="community-name" value={communityName} onChange={(event) => setCommunityName(event.target.value)} placeholder="Örn. Kadın Girişimciler Topluluğu" required />
                <label className="field-label field-label-spaced" htmlFor="community-university">Üniversite</label>
                <input id="community-university" value={communityUniversity} onChange={(event) => setCommunityUniversity(event.target.value)} placeholder="Örn. Akdeniz Üniversitesi" required />
                <label className="checkbox-field" style={{ display: "flex", alignItems: "center", gap: "8px", marginTop: "12px", marginBottom: "8px", fontSize: "14px", cursor: "pointer" }}>
                  <input type="checkbox" checked={communityIsTest} onChange={(event) => setCommunityIsTest(event.target.checked)} />
                  <span>Liste dışı / Dahili test olarak oluştur (Öğrencilere gizli)</span>
                </label>
                <button className="primary-button" disabled={creatingCommunity || !communityName.trim() || !communityUniversity.trim()}>{creatingCommunity ? "Oluşturuluyor…" : "Topluluğu oluştur"}</button>
              </form>
            </div>

            <div className="admin-card form-card">
              <div className="form-card-heading"><div><p className="section-label">Erişim</p><h2>Topluluk yöneticisi ata</h2><p>Mevcut hesabı kullanın veya yeni hesap oluşturun.</p></div></div>
              <form onSubmit={handleAssignCommunityManager}>
                <label className="field-label" htmlFor="community-organization">Topluluk</label>
                <select id="community-organization" value={communityOrganizationId} onChange={(event) => setCommunityOrganizationId(event.target.value)} required>
                  <option value="" disabled>Topluluk seçin</option>
                  {data.communities.map((community) => <option key={community.id} value={community.id}>{community.name}</option>)}
                </select>
                <label className="field-label field-label-spaced" htmlFor="community-email">E-posta</label>
                <input id="community-email" type="email" autoComplete="off" value={communityEmail} onChange={(event) => setCommunityEmail(event.target.value)} placeholder="yonetici@topluluk.com" required />
                <label className="field-label field-label-spaced" htmlFor="community-manager-name">Yönetici adı</label>
                <input id="community-manager-name" value={communityManagerName} onChange={(event) => setCommunityManagerName(event.target.value)} placeholder="Yetkili adı" />
                <label className="field-label field-label-spaced" htmlFor="community-temporary-password">Geçici şifre</label>
                <input id="community-temporary-password" type="password" autoComplete="new-password" value={communityTemporaryPassword} onChange={(event) => setCommunityTemporaryPassword(event.target.value)} placeholder="Yeni hesap için en az 12 karakter" />
                <p className="field-help">V2'de kayıtlı hesap için boş bırakın. Eski Good4Test hesabı ilk kez taşınıyorsa geçici şifre gerekir.</p>
                <button className="primary-button" disabled={assigningCommunityManager || !communityOrganizationId || !communityEmail.trim()}>{assigningCommunityManager ? "Atanıyor…" : "Yöneticiyi yetkilendir"}</button>
              </form>
            </div>

            <div className="admin-card business-list-card">
              <div className="section-title-row"><div><h2>Aktif topluluklar</h2><p>{data.communities.length} topluluk</p></div></div>
              <div className="business-list">
                {data.communities.length === 0 ? <div className="empty-state compact-empty"><h3>Henüz topluluk yok</h3></div> : data.communities.map((community) => (
                  (() => {
                    const isListed = community.listed !== false;
                    const isBusy = togglingCommunityId === community.id;
                    return (
                      <div key={community.id} style={{ display: "flex", flexWrap: "wrap", alignItems: "center", justifyContent: "space-between", gap: "12px", gridColumn: "1 / -1", padding: "10px 12px", borderBottom: "1px solid var(--border)" }}>
                        <div style={{ display: "flex", flex: "1 1 220px", alignItems: "center", gap: "10px", minWidth: 0 }}>
                          <span className="business-avatar">{community.name.slice(0, 1).toLocaleUpperCase("tr-TR")}</span>
                          <div style={{ minWidth: 0 }}>
                            <div style={{ display: "flex", alignItems: "center", gap: "8px", flexWrap: "wrap" }}>
                              <strong>{community.name}</strong>
                              <span className={`status-pill ${isListed ? "status-pill--published" : "status-pill--pending"}`}>
                                {isListed ? "Mobilde Yayında" : "Gizli / Test"}
                              </span>
                              {community.runCardEnabled ? <span className="status-pill status-pill--published">Koşu Kartı açık</span> : null}
                            </div>
                            <small>{community.university}{community.legacyTestCommunityId ? " · Good4Test bağlı" : ""}</small>
                          </div>
                        </div>
                        <div style={{ display: "flex", flexWrap: "wrap", justifyContent: "flex-end", gap: "8px", flexShrink: 0 }}>
                          <button
                            type="button"
                            className="quiet-button compact-button"
                            disabled={isBusy}
                            onClick={() => void handleToggleRunCard(community)}
                          >
                            {isBusy ? "İşleniyor…" : community.runCardEnabled ? "Koşu Kartı’nı Kapat" : "Koşu Kartı’nı Aç"}
                          </button>
                          <button
                            type="button"
                            className="quiet-button compact-button"
                            disabled={isBusy}
                            onClick={() => void handleToggleCommunityListing(community)}
                          >
                            {isBusy ? "İşleniyor…" : isListed ? "Mobilde Gizle" : "Mobilde Listele"}
                          </button>
                        </div>
                      </div>
                    );
                  })()
                ))}
              </div>
            </div>
          </section>
        )}

        {visitedSections.has("market") && <div hidden={tab !== "market"}>
          <Suspense fallback={<PanelLoading />}><CampusClosetAdmin active={tab === "market"} onPendingCountChange={setMarketPendingCount} /></Suspense>
        </div>}
        {visitedSections.has("social") && <div hidden={tab !== "social"}>
          <Suspense fallback={<PanelLoading />}><SocialActivitiesAdmin onPendingCountChange={setSocialPendingCount} /></Suspense>
        </div>}
        {!loading && data && tab === "events" && <CampusEventsAdmin />}

        {!loading && data && tab === "audit" && (
          <section className="admin-section" aria-labelledby="audit-title">
            <div className="section-title-row"><div><h2 id="audit-title">İşlem geçmişi</h2><p>Son 50 kritik yönetim işlemi.</p></div><button className="quiet-button" onClick={() => void refresh(false)}>Yenile</button></div>
            <div className="admin-card audit-card">
              {data.audits.length === 0 ? <div className="empty-state compact-empty"><h3>Henüz işlem yok</h3></div> : (
                <div className="audit-list">
                  {data.audits.map((audit) => (
                    <div className="audit-row" key={audit.id}>
                      <span className="audit-dot" />
                      <div><strong>{auditLabels[audit.action] ?? audit.action}</strong><small>{audit.targetId}</small></div>
                      <time>{formatAdminDate(audit.createdAt)}</time>
                    </div>
                  ))}
                </div>
              )}
            </div>
          </section>
        )}

        {data && !loading ? (
          <div className="admin-load-more">
            {tab === "businesses" && businessApplicationsCursor ? <Button disabled={applicationsLoading} onClick={() => void loadMoreApplications("business")}>Daha fazla işletme başvurusu</Button> : null}
            {tab === "communities" && communityApplicationsCursor ? <Button disabled={applicationsLoading} onClick={() => void loadMoreApplications("community")}>Daha fazla topluluk başvurusu</Button> : null}
            {Object.entries(data.nextCursors ?? {})
              .filter(([kind, cursor]) => cursor && (LOAD_MORE_TABS[kind] ?? []).includes(tab))
              .map(([kind, cursor]) => (
                <button type="button" className="quiet-button" key={kind} disabled={loading || paging || legacyLoading} onClick={() => void loadAdminPage(kind, cursor!)}>
                  {LOAD_MORE_LABELS[kind] ?? "Daha fazla kayıt"}
                </button>
              ))}
          </div>
        ) : null}
        </div>
      </div>
    </AdminAppShell>
  );
}

export default function App({ portal = "staff" }: { portal?: PortalEntrance }) {
  const [authReady, setAuthReady] = useState(false);
  const [user, setUser] = useState<User | null>(null);
  const [context, setContext] = useState<PortalContext | null>(null);
  const [contextLoading, setContextLoading] = useState(false);
  const [accessError, setAccessError] = useState("");
  const [requestScope] = useState(createAccountRequestScope);
  const contextRequest = useRef<(() => boolean) | null>(null);

  const loadContext = useCallback((targetUser: User) => {
    setContextLoading(true);
    setAccessError("");
    const requestIsCurrent = requestScope.start(targetUser.uid)!;
    const isCurrent = () => requestIsCurrent() && auth.currentUser?.uid === targetUser.uid;
    contextRequest.current = isCurrent;
    void getPortalContext()
      .then((response) => { if (isCurrent()) setContext(response.data); })
      .catch((error) => { if (isCurrent()) setAccessError(functionErrorMessage(error)); })
      .finally(() => { if (isCurrent()) setContextLoading(false); });
  }, [requestScope]);

  useEffect(() => {
    const unsubscribe = onAuthStateChanged(auth, (nextUser) => {
      requestScope.setAccount(nextUser?.uid ?? null);
      contextRequest.current = null;
      setUser(nextUser);
      setContext(null);
      setAccessError("");
      setAuthReady(true);

      if (!nextUser) {
        setContextLoading(false);
        return;
      }

      loadContext(nextUser);
    });
    return () => { unsubscribe(); requestScope.setAccount(null); contextRequest.current = null; };
  }, [requestScope, loadContext]);

  if (!authReady || contextLoading) {
    return (
      <main className="loading-page">
        <BrandMark compact />
        <span className="spinner spinner--green" />
        <p>Panel hazırlanıyor…</p>
      </main>
    );
  }

  if (!user) {
    return <LoginScreen portal={portal} />;
  }

  if (accessError || !context) {
    return (
      <AccessError
        message={accessError || "İşletme bilgisi bulunamadı."}
        onRetry={user ? () => loadContext(user) : undefined}
      />
    );
  }

  const quizSessionIdParam = typeof window !== "undefined" ? new URLSearchParams(window.location.search).get("quizSessionId") : null;
  if (quizSessionIdParam && (context.portalRole === "community" || context.portalRole === "admin")) {
    const orgId = context.portalRole === "community" ? context.organizationId : "";
    const orgName = context.portalRole === "community" ? context.organizationName : "Good4 Canlı Quiz";
    return (
      <QuizPresenterView
        sessionId={quizSessionIdParam}
        organizationId={orgId}
        organizationName={orgName}
        onClose={() => {
          if (typeof window !== "undefined" && window.opener) {
            window.close();
          } else if (typeof window !== "undefined") {
            const url = new URL(window.location.href);
            url.searchParams.delete("quizSessionId");
            window.history.replaceState({}, "", url.toString());
            window.location.reload();
          }
        }}
      />
    );
  }

  if (context.portalRole === "applicant") {
    // No Good4 role yet: the staff entrance is where businesses apply; communities apply on their own page.
    if (portal === "community") {
      return <AccessError message="Bu Google hesabı henüz bir topluluğa bağlı değil. Topluluğunu eklemek için good4tr.com/topluluk-basvuru adresinden başvur." />;
    }
    const isCurrent = contextRequest.current;
    const setApplication = (application: BusinessApplicationView) => {
      if (isCurrent?.()) setContext({ portalRole: "applicant", businessApplication: application });
    };
    return context.businessApplication
      ? <BusinessPendingPanel user={user} application={context.businessApplication} onChanged={setApplication} describeError={functionErrorMessage} />
      : <BusinessApplicationForm user={user} onSubmitted={setApplication} describeError={functionErrorMessage} />;
  }

  if ((portal === "community") !== (context.portalRole === "community")) {
    return <WrongPortal portal={portal} />;
  }

  if (context.portalRole === "admin") {
    return <AdminPanel key={user.uid} user={user} context={context} />;
  }

  if (context.portalRole === "community") {
    return <CommunityPanel user={user} context={context} />;
  }

  return <VerificationPanel user={user} context={context} />;
}
