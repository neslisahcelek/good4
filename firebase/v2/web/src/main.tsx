import { lazy, StrictMode, Suspense } from "react";
import { createRoot } from "react-dom/client";
import "./styles.css";

// Only download the page being opened. In particular, public/legal pages do not
// belong on the panel's critical path (and the landing page does not need Auth).
const App = lazy(() => import("./App"));
const MembershipAgreement = lazy(() => import("./MembershipAgreement"));
const PrivacyPolicy = lazy(() => import("./PrivacyPolicy"));
const AccountDeletion = lazy(() => import("./AccountDeletion"));
const Good4PrivacyPolicy = lazy(() => import("./Good4PrivacyPolicy"));
const CommunityApplicationPage = lazy(() => import("./CommunityApplication"));
const DownloadPage = lazy(() => import("./DownloadPage"));
const LandingPage = lazy(() => import("./LandingPage"));
const CampusEmailLinkPage = lazy(() => import("./CampusEmailLinkPage"));
const QuizJoinBridgePage = lazy(() => import("./QuizJoinBridgePage"));
const VenuePage = lazy(() => import("./VenuePage"));

const normalizedPath = window.location.pathname.replace(/\/$/, "") || "/";
const isPrivacyPage = normalizedPath === "/gizlilik" || normalizedPath === "/privacy";
const isAgreementPage = normalizedPath === "/uyelik-sozlesmesi" || normalizedPath === "/terms";
const isAccountDeletionPage = normalizedPath === "/hesabimi-sil";
const isStandalonePrivacyPolicy = normalizedPath === "/gizlilik-politikasi";
const isCommunityApplicationPage = normalizedPath === "/topluluk-basvuru";
const isDownloadPage = normalizedPath === "/indir";
const isCampusEmailLinkPage = normalizedPath === "/campus-email-verification";
// A venue signs up from the QR on a community's phone, then uses the same address as its checkout.
// Sample-data UI only (nothing is sent yet), so it stays off production builds until it is wired up.
const isVenuePage = import.meta.env.DEV && (normalizedPath === "/mekan" || normalizedPath.startsWith("/mekan/"));
const isQuizBridgePage = normalizedPath === "/quiz" || normalizedPath.startsWith("/quiz/");
// Community managers have their own entrance at /topluluk-paneli, on any host.
const isCommunityPortalPage = normalizedPath === "/topluluk-paneli" || normalizedPath.startsWith("/topluluk-paneli/");
// The staff panel lives on panel.good4tr.com, under /admin, and on admin.* hosts;
// every other unknown address, including the bare domain, shows the landing page.
const isAdminPage = !isCommunityPortalPage && (normalizedPath === "/admin" || normalizedPath.startsWith("/admin/")
  || window.location.hostname === "panel.good4tr.com"
  || window.location.hostname.startsWith("admin."));
if (isAdminPage) document.title = "Good4 Yönetim Paneli";
if (isCommunityPortalPage) document.title = "Good4 Topluluk Paneli";

createRoot(document.getElementById("root")!).render(
  <StrictMode>
    <Suspense fallback={<main className="loading-page" role="status" aria-label="Good4"><span className="spinner spinner--green" /></main>}>
      {isVenuePage ? (
        <VenuePage />
      ) : isQuizBridgePage ? (
        <QuizJoinBridgePage />
      ) : isCampusEmailLinkPage ? (
        <CampusEmailLinkPage />
      ) : isDownloadPage ? (
        <DownloadPage />
      ) : isCommunityApplicationPage ? (
        <CommunityApplicationPage />
      ) : isStandalonePrivacyPolicy ? (
        <Good4PrivacyPolicy />
      ) : isAccountDeletionPage ? (
        <AccountDeletion />
      ) : isAgreementPage ? (
        <MembershipAgreement />
      ) : isPrivacyPage ? (
        <PrivacyPolicy />
      ) : isCommunityPortalPage ? (
        <App portal="community" />
      ) : isAdminPage ? (
        <App />
      ) : (
        <LandingPage />
      )}
    </Suspense>
  </StrictMode>,
);
