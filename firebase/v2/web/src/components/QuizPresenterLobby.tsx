import { useEffect, useState } from "react";
import QRCode from "qrcode";
import { quizStrings as s } from "../quizStrings";
import { QuizPresenterTopBar, avatarInitial, getAvatarTone } from "./QuizPresenterTopBar";
import "./QuizPresenter.css";

export interface QuizPresenterLobbyProps {
  title: string;
  organizationName: string;
  sessionId: string;
  players: Array<{ userId: string; nickname: string }>;
  locked: boolean;
  onToggleLock: () => void;
  onStartGame: () => void;
  onKickPlayer: (userId: string) => void;
  busyAction?: boolean;
  onFullscreen?: () => void;
  onClose?: () => void;
  isFullscreen?: boolean;
  onNewTab?: () => void;
}

export function QuizPresenterLobby({
  title,
  organizationName,
  sessionId,
  players,
  locked,
  onToggleLock,
  onStartGame,
  onKickPlayer,
  busyAction = false,
  onFullscreen,
  onClose,
  isFullscreen,
  onNewTab,
}: QuizPresenterLobbyProps) {
  const [qrDataUrl, setQrDataUrl] = useState<string>("");
  const [copied, setCopied] = useState(false);

  // Generate QR code for the session
  useEffect(() => {
    let active = true;
    const joinUrl = `https://good4tr-v2.web.app/quiz?session=${encodeURIComponent(sessionId)}`;

    QRCode.toDataURL(joinUrl, {
      width: 280,
      margin: 1,
      color: {
        dark: "#14201A",
        light: "#FFFFFF",
      },
      errorCorrectionLevel: "M",
    })
      .then((url) => {
        if (active) setQrDataUrl(url);
      })
      .catch((err) => {
        console.error("QR Code generation error:", err);
      });

    return () => {
      active = false;
    };
  }, [sessionId]);

  // Keyboard shortcut: Space starts the game
  useEffect(() => {
    const handleKeyDown = (e: KeyboardEvent) => {
      if (e.code === "Space" || e.key === " ") {
        const activeEl = document.activeElement;
        if (activeEl && (activeEl.tagName === "INPUT" || activeEl.tagName === "TEXTAREA")) {
          return;
        }
        e.preventDefault();
        if (!busyAction && players.length > 0) {
          onStartGame();
        }
      }
    };

    window.addEventListener("keydown", handleKeyDown);
    return () => window.removeEventListener("keydown", handleKeyDown);
  }, [busyAction, onStartGame, players.length]);

  const handleCopySessionCode = () => {
    if (typeof navigator !== "undefined" && navigator.clipboard) {
      void navigator.clipboard.writeText(sessionId).then(() => {
        setCopied(true);
        setTimeout(() => setCopied(false), 2000);
      });
    }
  };

  return (
    <div className="quiz-presenter" role="region" aria-label="Canlı Quiz Lobisi">
      {/* Top Bar */}
      <QuizPresenterTopBar
        title={title}
        organizationName={organizationName}
        totalPlayers={players.length}
        locked={locked}
        onToggleLock={onToggleLock}
        onFullscreen={onFullscreen}
        onNewTab={onNewTab}
        onClose={onClose}
        isFullscreen={isFullscreen}
      />

      {/* Main Body */}
      <main className="quiz-presenter__body">
        <div className="presenter-lobby">
          <div className="presenter-lobby__grid">
            {/* Sol Kolon: QR Kod ve Katılım Yönergeleri */}
            <section className="lobby-join-panel" aria-label="Katılım Bilgileri">
              <div className="lobby-qr-card">
                {qrDataUrl ? (
                  <img
                    src={qrDataUrl}
                    alt={`Good4 Canlı Quiz QR Kod - Oturum: ${sessionId}`}
                    className="lobby-qr-image"
                  />
                ) : (
                  <div className="lobby-qr-loading">QR Yükleniyor…</div>
                )}
              </div>

              <div className="lobby-session-box">
                <div className="lobby-session-label">{s.presenterSessionCode}</div>
                <button
                  type="button"
                  className="lobby-session-code"
                  onClick={handleCopySessionCode}
                  title="Oturum kodunu kopyala"
                >
                  {sessionId}
                  {copied ? <span className="lobby-session-copied">Kopyalandı</span> : null}
                </button>
              </div>

              <div className="lobby-instructions">
                <div className="lobby-instructions__title">
                  {s.presenterHowToJoin}
                </div>
                <div className="lobby-step-item">
                  <span className="lobby-step-badge">1</span>
                  <span>{s.presenterStep1}</span>
                </div>
                <div className="lobby-step-item">
                  <span className="lobby-step-badge">2</span>
                  <span>{s.presenterStep2}</span>
                </div>
              </div>
            </section>

            {/* Sağ Kolon: Katılımcı Çipleri ve Yönetim */}
            <section className="lobby-players-panel" aria-label="Katılımcı Listesi">
              <div className="lobby-players-header">
                <h2 className="lobby-players-title">
                  <span>{s.presenterLobbyHeading}</span>
                  <span className="lobby-players-count">{s.presenterPlayersCount(players.length)}</span>
                </h2>

                <button
                  type="button"
                  className="qp-btn qp-btn--secondary qp-btn--small"
                  onClick={onToggleLock}
                  disabled={busyAction}
                  title={locked ? s.presenterUnlockLobby : s.presenterLockLobby}
                >
                  <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" aria-hidden="true">
                    <rect x="4" y="11" width="16" height="10" rx="2" />
                    <path d={locked ? "M8 11V7a4 4 0 0 1 8 0v4" : "M8 11V7a4 4 0 0 1 7.7-1.5"} />
                  </svg>
                  {locked ? s.presenterUnlockLobby : s.presenterLockLobby}
                </button>
              </div>

              {players.length === 0 ? (
                <div className="lobby-empty-players">
                  <div className="lobby-empty-pulse" aria-hidden="true">
                    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round">
                      <circle cx="9" cy="8" r="3.5" />
                      <path d="M2.5 20a6.5 6.5 0 0 1 13 0" />
                      <path d="M16 4.6a3.5 3.5 0 0 1 0 6.8M18.5 14a6.5 6.5 0 0 1 3 6" />
                    </svg>
                  </div>
                  <div className="lobby-empty-text">{s.presenterWaitingForPlayers}</div>
                </div>
              ) : (
                <div className="lobby-players-grid">
                  {players.map((player) => {

                    return (
                      <div
                        key={player.userId}
                        className="player-chip"
                        title={player.nickname}
                      >
                        <span className="player-chip__avatar" style={getAvatarTone(player.nickname)}>
                          {avatarInitial(player.nickname)}
                        </span>
                        <span className="player-chip__name">{player.nickname}</span>
                        <button
                          type="button"
                          className="kick-btn"
                          onClick={(e) => {
                            e.stopPropagation();
                            onKickPlayer(player.userId);
                          }}
                          aria-label={`${player.nickname} ${s.presenterKickPlayer}`}
                          title={`${player.nickname} isimli katılımcıyı çıkar`}
                        >
                          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.6" strokeLinecap="round" aria-hidden="true">
                            <path d="M6 6l12 12M18 6L6 18" />
                          </svg>
                        </button>
                      </div>
                    );
                  })}
                </div>
              )}
            </section>
          </div>

          {/* Alt Kısım: Oyunu Başlat Butonu */}
          <footer className="lobby-footer">
            <button
              type="button"
              className="qp-btn qp-btn--primary qp-btn--large"
              onClick={onStartGame}
              disabled={busyAction || players.length === 0}
              aria-label={s.presenterStartGame}
            >
              <span>{s.presenterStartGame}</span>
            </button>
          </footer>
        </div>
      </main>
    </div>
  );
}
