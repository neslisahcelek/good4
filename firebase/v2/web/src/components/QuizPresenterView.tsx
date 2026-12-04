import { useCallback, useEffect, useMemo, useState } from "react";
import { httpsCallable } from "firebase/functions";
import { doc, collection, onSnapshot, type Unsubscribe } from "firebase/firestore";
import { functions, getRealtimeFirestoreDb } from "../firebase";
import { quizErrorMessage, quizStrings as s } from "../quizStrings";
import { QuizPresenterLobby } from "./QuizPresenterLobby";
import { QuizPresenterQuestion } from "./QuizPresenterQuestion";
import { QuizPresenterReveal } from "./QuizPresenterReveal";
import { QuizPresenterPodium } from "./QuizPresenterPodium";
import "./QuizPresenter.css";

export type QuizSessionStatus = "lobby" | "question" | "reveal" | "finished" | "cancelled";

export interface QuizSessionDoc {
  organizationId: string;
  quizId: string;
  hostUid: string;
  title: string;
  status: QuizSessionStatus;
  locked: boolean;
  totalQuestions: number;
  currentIndex: number;
  questionStartsAt?: unknown;
  questionEndsAt?: unknown;
  currentQuestion?: {
    index: number;
    type: "multiple_choice" | "true_false";
    text: string;
    options: string[];
    timeLimitSec: number;
  } | null;
  reveal?: {
    index: number;
    correctIndex: number;
    distribution: number[];
    unanswered: number;
    top5?: Array<{ nickname: string; score: number; rank: number }>;
  } | null;
  podium?: Array<{ nickname: string; score: number; rank: number }> | null;
  finishedAt?: unknown;
  expiresAt?: unknown;
}

export interface QuizPlayerItem {
  userId: string;
  nickname: string;
  score: number;
  rank: number;
  correctCount: number;
  status: string;
}

export interface QuizReportView {
  sessionId: string;
  title: string;
  playerCount: number;
  totalQuestions: number;
  finishedAt: unknown;
  ranking: Array<{ rank: number; nickname: string; score: number; correctCount: number }>;
  questions: Array<{
    index: number;
    text: string;
    answered: number;
    correctPercent: number;
    avgElapsedMs: number;
  }>;
}

export interface QuizPresenterViewProps {
  sessionId: string;
  organizationId: string;
  organizationName?: string;
  onClose: () => void;
}

const setQuizLockCallable = httpsCallable<{ sessionId: string; locked: boolean }, { locked: boolean }>(
  functions,
  "setQuizLock",
);
const startQuizGameCallable = httpsCallable<{ sessionId: string }, { status: string }>(
  functions,
  "startQuizGame",
);
const revealQuizQuestionCallable = httpsCallable<
  { sessionId: string; index: number },
  { status: string; alreadyRevealed: boolean }
>(functions, "revealQuizQuestion");
const nextQuizQuestionCallable = httpsCallable<{ sessionId: string }, { status: string }>(
  functions,
  "nextQuizQuestion",
);
const kickQuizPlayerCallable = httpsCallable<{ sessionId: string; playerId: string }, { kicked: boolean }>(
  functions,
  "kickQuizPlayer",
);
const cancelQuizSessionCallable = httpsCallable<{ sessionId: string }, { status: string }>(
  functions,
  "cancelQuizSession",
);
const getQuizReportCallable = httpsCallable<{ sessionId: string }, QuizReportView>(
  functions,
  "getQuizReport",
);

function toMillis(val: unknown): number {
  if (!val) return 0;
  if (typeof val === "object" && val !== null) {
    if ("toMillis" in val && typeof (val as { toMillis: () => number }).toMillis === "function") {
      return (val as { toMillis: () => number }).toMillis();
    }
    if ("seconds" in val && typeof (val as { seconds: number }).seconds === "number") {
      return (val as { seconds: number }).seconds * 1000;
    }
  }
  if (typeof val === "number") return val;
  if (val instanceof Date) return val.getTime();
  const parsed = new Date(String(val)).getTime();
  return isNaN(parsed) ? 0 : parsed;
}

export function QuizPresenterView({
  sessionId,
  organizationId: _organizationId,
  organizationName,
  onClose,
}: QuizPresenterViewProps) {
  const [session, setSession] = useState<QuizSessionDoc | null>(null);
  const [players, setPlayers] = useState<QuizPlayerItem[]>([]);
  const [counterShards, setCounterShards] = useState<Record<string, unknown>[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [actionError, setActionError] = useState("");
  const [toastNotice, setToastNotice] = useState("");
  const [busyAction, setBusyAction] = useState(false);

  // Countdown timer state
  const [remainingSeconds, setRemainingSeconds] = useState(20);
  const [totalSeconds, setTotalSeconds] = useState(20);

  // Dialogs & Modals
  const [exitConfirmOpen, setExitConfirmOpen] = useState(false);
  const [cancelConfirmOpen, setCancelConfirmOpen] = useState(false);
  const [reportData, setReportData] = useState<QuizReportView | null>(null);
  const [loadingReport, setLoadingReport] = useState(false);

  // Realtime Firestore listeners
  useEffect(() => {
    let unsubSession: Unsubscribe | null = null;
    let unsubPlayers: Unsubscribe | null = null;
    let unsubCounters: Unsubscribe | null = null;
    let active = true;

    void getRealtimeFirestoreDb()
      .then((db) => {
        if (!active) return;
        const sessionRef = doc(db, "quizSessions", sessionId);
        unsubSession = onSnapshot(
          sessionRef,
          (snap) => {
            if (!snap.exists()) {
              setError(quizErrorMessage("QUIZ_SESSION_NOT_FOUND"));
              setLoading(false);
              return;
            }
            setSession(snap.data() as QuizSessionDoc);
            setLoading(false);
          },
          (err) => {
            console.error("Quiz session listener error:", err);
            setError(quizErrorMessage(err));
            setLoading(false);
          },
        );

        const playersRef = collection(db, "quizSessions", sessionId, "players");
        unsubPlayers = onSnapshot(
          playersRef,
          (snap) => {
            const list: QuizPlayerItem[] = [];
            snap.forEach((d) => {
              const data = d.data();
              list.push({
                userId: d.id,
                nickname: String(data.nickname || ""),
                score: Number(data.score || 0),
                rank: Number(data.rank || 0),
                correctCount: Number(data.correctCount || 0),
                status: String(data.status || "active"),
              });
            });
            setPlayers(list);
          },
          (err) => {
            console.error("Quiz players listener error:", err);
          },
        );

        const countersRef = collection(db, "quizSessions", sessionId, "counters");
        unsubCounters = onSnapshot(
          countersRef,
          (snap) => {
            const shards: Record<string, unknown>[] = [];
            snap.forEach((d) => shards.push(d.data()));
            setCounterShards(shards);
          },
          (err) => {
            console.error("Quiz counters listener error:", err);
          },
        );
      })
      .catch((err) => {
        setError(quizErrorMessage(err));
        setLoading(false);
      });

    return () => {
      active = false;
      unsubSession?.();
      unsubPlayers?.();
      unsubCounters?.();
    };
  }, [sessionId]);

  const activePlayers = useMemo(() => {
    return players.filter((p) => p.status === "active");
  }, [players]);

  // Aggregate answers for the current question
  const answeredCount = useMemo(() => {
    if (!session || session.currentIndex < 0) return 0;
    const key = `a${session.currentIndex}`;
    let total = 0;
    for (const shard of counterShards) {
      const count = shard[key];
      if (typeof count === "number") total += count;
    }
    return total;
  }, [session, counterShards]);

  // Synchronized countdown calculation
  useEffect(() => {
    if (!session || session.status !== "question") return;

    const startsMs = toMillis(session.questionStartsAt);
    const endsMs = toMillis(session.questionEndsAt);
    const calculatedTotal =
      startsMs && endsMs
        ? Math.max(1, Math.round((endsMs - startsMs) / 1000))
        : session.currentQuestion?.timeLimitSec || 20;

    setTotalSeconds(calculatedTotal);

    const updateTimer = () => {
      if (!endsMs) {
        setRemainingSeconds(0);
        return;
      }
      const rem = Math.max(0, Math.ceil((endsMs - Date.now()) / 1000));
      setRemainingSeconds(rem);
    };

    updateTimer();
    const interval = setInterval(updateTimer, 250);
    return () => clearInterval(interval);
  }, [
    session?.status,
    session?.currentIndex,
    session?.questionStartsAt,
    session?.questionEndsAt,
    session?.currentQuestion?.timeLimitSec,
  ]);

  // Action handlers
  const handleToggleLock = useCallback(async () => {
    if (!session || busyAction) return;
    setBusyAction(true);
    setActionError("");
    try {
      await setQuizLockCallable({ sessionId, locked: !session.locked });
    } catch (err) {
      setActionError(quizErrorMessage(err));
    } finally {
      setBusyAction(false);
    }
  }, [session, busyAction, sessionId]);

  const handleStartGame = useCallback(async () => {
    if (!session || busyAction || activePlayers.length === 0) return;
    setBusyAction(true);
    setActionError("");
    try {
      await startQuizGameCallable({ sessionId });
    } catch (err) {
      setActionError(quizErrorMessage(err));
    } finally {
      setBusyAction(false);
    }
  }, [session, busyAction, activePlayers.length, sessionId]);

  const handleEarlyReveal = useCallback(async () => {
    if (!session || busyAction || session.currentIndex < 0) return;
    setBusyAction(true);
    setActionError("");
    try {
      await revealQuizQuestionCallable({ sessionId, index: session.currentIndex });
    } catch (err) {
      setActionError(quizErrorMessage(err));
    } finally {
      setBusyAction(false);
    }
  }, [session, busyAction, sessionId]);

  const handleNextQuestion = useCallback(async () => {
    if (!session || busyAction) return;
    setBusyAction(true);
    setActionError("");
    try {
      await nextQuizQuestionCallable({ sessionId });
    } catch (err) {
      setActionError(quizErrorMessage(err));
    } finally {
      setBusyAction(false);
    }
  }, [session, busyAction, sessionId]);

  const handleKickPlayer = useCallback(
    async (playerId: string) => {
      if (busyAction) return;
      setBusyAction(true);
      setActionError("");
      try {
        await kickQuizPlayerCallable({ sessionId, playerId });
        setToastNotice(s.kickedNotice);
        setTimeout(() => setToastNotice(""), 3000);
      } catch (err) {
        setActionError(quizErrorMessage(err));
      } finally {
        setBusyAction(false);
      }
    },
    [busyAction, sessionId],
  );

  const handleCancelSession = useCallback(async () => {
    if (busyAction) return;
    setBusyAction(true);
    setActionError("");
    try {
      await cancelQuizSessionCallable({ sessionId });
      setToastNotice(s.sessionCancelledNotice);
      setTimeout(() => {
        onClose();
      }, 1000);
    } catch (err) {
      setActionError(quizErrorMessage(err));
      setBusyAction(false);
    }
  }, [busyAction, sessionId, onClose]);

  const handleOpenNewTab = useCallback(() => {
    const url = `${window.location.origin}${window.location.pathname}?quizSessionId=${encodeURIComponent(sessionId)}`;
    window.open(url, "_blank", "noopener,noreferrer");
  }, [sessionId]);

  const handleViewReport = useCallback(async () => {
    setLoadingReport(true);
    setActionError("");
    try {
      const res = await getQuizReportCallable({ sessionId });
      setReportData(res.data);
    } catch (err) {
      setActionError(quizErrorMessage(err));
    } finally {
      setLoadingReport(false);
    }
  }, [sessionId]);

  // Global Keyboard shortcuts: Escape, F, Enter
  useEffect(() => {
    const handleKeyDown = (e: KeyboardEvent) => {
      const activeEl = document.activeElement;
      if (activeEl && (activeEl.tagName === "INPUT" || activeEl.tagName === "TEXTAREA")) {
        return;
      }

      if (e.key === "Escape") {
        e.preventDefault();
        setExitConfirmOpen((prev) => !prev);
        return;
      }

      if (e.key === "f" || e.key === "F") {
        e.preventDefault();
        if (typeof document !== "undefined") {
          if (!document.fullscreenElement) {
            void document.documentElement.requestFullscreen().catch(() => {});
          } else {
            void document.exitFullscreen().catch(() => {});
          }
        }
        return;
      }

      if (e.key === "Enter" || e.code === "Enter") {
        e.preventDefault();
        if (busyAction) return;
        if (session?.status === "lobby") {
          void handleStartGame();
        } else if (session?.status === "question") {
          void handleEarlyReveal();
        } else if (session?.status === "reveal") {
          void handleNextQuestion();
        }
      }
    };

    window.addEventListener("keydown", handleKeyDown);
    return () => window.removeEventListener("keydown", handleKeyDown);
  }, [busyAction, session?.status, handleStartGame, handleEarlyReveal, handleNextQuestion]);

  // Render Loading
  if (loading) {
    return (
      <div className="quiz-presenter quiz-presenter--center">
        <div className="qp-scene" role="status">
          <div className="qp-spinner" />
          <h2 className="qp-scene__title">{s.presenterTitle} hazırlanıyor…</h2>
          <p className="qp-scene__text">Oturum verileri ve katılımcılar yükleniyor</p>
        </div>
      </div>
    );
  }

  // Render Error
  if (error || !session) {
    return (
      <div className="quiz-presenter quiz-presenter--center">
        <div className="qp-scene" role="alert">
          <div className="qp-scene__disc qp-scene__disc--error" aria-hidden="true">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.6" strokeLinecap="round"><path d="M12 6.5v7M12 17.5v.01" /></svg>
          </div>
          <h2 className="qp-scene__title">{error || quizErrorMessage("QUIZ_SESSION_NOT_FOUND")}</h2>
          <button type="button" className="qp-btn qp-btn--secondary" onClick={onClose}>
            {s.exitPresentation}
          </button>
        </div>
      </div>
    );
  }

  // Render Cancelled Phase
  if (session.status === "cancelled") {
    return (
      <div className="quiz-presenter quiz-presenter--center">
        <div className="qp-scene">
          <div className="qp-scene__disc qp-scene__disc--error" aria-hidden="true">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.6" strokeLinecap="round"><circle cx="12" cy="12" r="8" /><path d="M6.5 17.5l11-11" /></svg>
          </div>
          <h2 className="qp-scene__title">{s.sessionCancelledNotice}</h2>
          <p className="qp-scene__text">
            Bu quiz oturumu sonlandırılmıştır. Dilediğiniz zaman panodan yeni bir oturum başlatabilirsiniz.
          </p>
          <button type="button" className="qp-btn qp-btn--secondary" onClick={onClose}>
            {s.exitPresentation}
          </button>
        </div>
      </div>
    );
  }


  const quizTitle = session.title || s.presenterTitle;
  const isLastQuestion =
    session.currentIndex >= 0 && session.currentIndex >= session.totalQuestions - 1;

  return (
    <>
      {/* Toast Notice Banner */}
      {toastNotice ? (
        <div className="qp-toast" role="status">
          {toastNotice}
        </div>
      ) : null}

      {/* Action Error Banner */}
      {actionError ? (
        <div className="qp-toast qp-toast--error" role="alert">
          <span>{actionError}</span>
          <button type="button" className="qp-dialog__close" onClick={() => setActionError("")} aria-label="Kapat">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.6" strokeLinecap="round" aria-hidden="true"><path d="M6 6l12 12M18 6L6 18" /></svg>
          </button>
        </div>
      ) : null}


      {/* Phase 1: Lobby */}
      {session.status === "lobby" ? (
        <QuizPresenterLobby
          title={quizTitle}
          organizationName={organizationName || ""}
          sessionId={sessionId}
          players={activePlayers}
          locked={session.locked}
          onToggleLock={() => void handleToggleLock()}
          onStartGame={() => void handleStartGame()}
          onKickPlayer={(id) => void handleKickPlayer(id)}
          busyAction={busyAction}
          onClose={() => setExitConfirmOpen(true)}
          onNewTab={handleOpenNewTab}
        />
      ) : null}

      {/* Phase 2: Question */}
      {session.status === "question" && session.currentQuestion ? (
        <QuizPresenterQuestion
          question={session.currentQuestion}
          currentIndex={session.currentIndex + 1}
          totalQuestions={session.totalQuestions}
          answeredCount={answeredCount}
          totalPlayers={activePlayers.length}
          remainingSeconds={remainingSeconds}
          totalSeconds={totalSeconds}
          onEarlyReveal={() => void handleEarlyReveal()}
          busyAction={busyAction}
          title={quizTitle}
          organizationName={organizationName || ""}
          onClose={() => setExitConfirmOpen(true)}
          onNewTab={handleOpenNewTab}
        />
      ) : null}

      {/* Phase 3: Reveal */}
      {session.status === "reveal" && session.reveal ? (
        <QuizPresenterReveal
          question={
            session.currentQuestion || {
              index: session.currentIndex,
              type: "multiple_choice",
              text: "",
              options: [],
              timeLimitSec: 20,
            }
          }
          reveal={session.reveal}
          totalPlayers={activePlayers.length}
          isLastQuestion={isLastQuestion}
          onNext={() => void handleNextQuestion()}
          busyAction={busyAction}
          title={quizTitle}
          organizationName={organizationName || ""}
          onClose={() => setExitConfirmOpen(true)}
          onNewTab={handleOpenNewTab}
        />
      ) : null}

      {/* Phase 4: Podium / Finished */}
      {session.status === "finished" ? (
        <QuizPresenterPodium
          podium={session.podium || []}
          players={activePlayers.map((p) => ({
            rank: p.rank,
            nickname: p.nickname,
            score: p.score,
            correctCount: p.correctCount,
          }))}
          onExit={() => setExitConfirmOpen(true)}
          onViewReport={() => void handleViewReport()}
          title={quizTitle}
          organizationName={organizationName || ""}
          onClose={() => setExitConfirmOpen(true)}
          onNewTab={handleOpenNewTab}
        />
      ) : null}

      {/* Exit Confirmation Dialog */}
      {exitConfirmOpen ? (
        <div className="qp-overlay" onClick={() => setExitConfirmOpen(false)}>
          <div className="qp-dialog" role="dialog" aria-modal="true" onClick={(e) => e.stopPropagation()}>
            <h3 className="qp-dialog__title">{s.exitConfirmTitle}</h3>
            <p className="qp-dialog__text">{s.exitConfirmDesc}</p>
            <div className="qp-dialog__actions">
              <button type="button" className="qp-btn qp-btn--primary" onClick={onClose}>
                {s.exitPresentation}
              </button>
              <button
                type="button"
                className="qp-btn qp-btn--danger"
                onClick={() => {
                  setExitConfirmOpen(false);
                  setCancelConfirmOpen(true);
                }}
              >
                {s.cancelSession}
              </button>
              <button type="button" className="qp-btn qp-btn--ghost" onClick={() => setExitConfirmOpen(false)}>
                {s.cancelButton}
              </button>
            </div>
          </div>
        </div>
      ) : null}

      {/* Cancel Session Confirmation Dialog */}
      {cancelConfirmOpen ? (
        <div className="qp-overlay" onClick={() => setCancelConfirmOpen(false)}>
          <div className="qp-dialog" role="alertdialog" aria-modal="true" onClick={(e) => e.stopPropagation()}>
            <h3 className="qp-dialog__title qp-dialog__title--danger">{s.cancelSession}</h3>
            <p className="qp-dialog__text">{s.cancelConfirmDesc}</p>
            <div className="qp-dialog__actions qp-dialog__actions--row">
              <button
                type="button"
                className="qp-btn qp-btn--danger"
                disabled={busyAction}
                onClick={() => void handleCancelSession()}
              >
                {busyAction ? "İptal Ediliyor…" : s.cancelSession}
              </button>
              <button
                type="button"
                className="qp-btn qp-btn--secondary"
                disabled={busyAction}
                onClick={() => setCancelConfirmOpen(false)}
              >
                {s.cancelButton}
              </button>
            </div>
          </div>
        </div>
      ) : null}

      {/* Detailed Report Modal */}
      {reportData ? (
        <div className="qp-overlay" onClick={() => setReportData(null)}>
          <div className="qp-dialog qp-dialog--wide" role="dialog" aria-modal="true" onClick={(e) => e.stopPropagation()}>
            <div className="qp-dialog__head">
              <h3 className="qp-dialog__title">{reportData.title || s.presenterTitle} — Rapor</h3>
              <button type="button" className="qp-dialog__close" onClick={() => setReportData(null)} aria-label="Kapat">
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.6" strokeLinecap="round" aria-hidden="true"><path d="M6 6l12 12M18 6L6 18" /></svg>
              </button>
            </div>

            <div className="qp-stat-grid">
              <div className="qp-stat">
                <span>Toplam Katılımcı</span>
                <strong>{reportData.playerCount}</strong>
              </div>
              <div className="qp-stat">
                <span>Toplam Soru</span>
                <strong>{reportData.totalQuestions}</strong>
              </div>
            </div>

            <h4 className="qp-section-title">Soru Başarı Oranları</h4>
            <div className="qp-report-list">
              {reportData.questions.map((q) => {
                const low = q.correctPercent < 50;
                return (
                  <div key={q.index} className="qp-report-row">
                    <div>
                      <div className="qp-report-row__text">
                        Soru {q.index + 1}: {q.text}
                      </div>
                      <div className="qp-report-row__meta">
                        {q.answered} cevap · Ort. {Math.round(q.avgElapsedMs / 1000)} sn
                      </div>
                    </div>
                    <div className={`qp-report-row__pct ${low ? "qp-report-row__pct--low" : ""}`}>
                      %{q.correctPercent}
                      <small>Başarı</small>
                    </div>
                    <div className={`qp-report-row__bar ${low ? "qp-report-row__bar--low" : ""}`} aria-hidden="true">
                      <i style={{ width: `${Math.max(0, Math.min(100, q.correctPercent))}%` }} />
                    </div>
                  </div>
                );
              })}
            </div>

            <div className="qp-dialog__actions">
              <button type="button" className="qp-btn qp-btn--secondary" onClick={() => setReportData(null)}>
                Kapat
              </button>
            </div>
          </div>
        </div>
      ) : null}
    </>
  );
}
