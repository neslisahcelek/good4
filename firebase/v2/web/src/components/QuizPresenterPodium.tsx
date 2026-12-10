import { quizStrings as s } from "../quizStrings";
import { QuizPresenterTopBar, avatarInitial, getAvatarTone } from "./QuizPresenterTopBar";
import "./QuizPresenter.css";

export interface QuizPresenterPodiumProps {
  podium: Array<{ rank: number; nickname: string; score: number }>;
  players: Array<{
    rank: number;
    nickname: string;
    score: number;
    correctCount: number;
  }>;
  onExit: () => void;
  onViewReport?: () => void;
  title?: string;
  organizationName?: string;
  onFullscreen?: () => void;
  onClose?: () => void;
  isFullscreen?: boolean;
  onNewTab?: () => void;
}

function formatScore(score: number): string {
  return new Intl.NumberFormat("tr-TR").format(score);
}

export function QuizPresenterPodium({
  podium,
  players,
  onExit,
  onViewReport,
  title,
  organizationName,
  onFullscreen,
  onClose,
  isFullscreen,
  onNewTab,
}: QuizPresenterPodiumProps) {
  // Find top 3 winners for the podium
  const rank1 = podium.find((p) => p.rank === 1) || podium[0];
  const rank2 = podium.find((p) => p.rank === 2) || podium[1];
  const rank3 = podium.find((p) => p.rank === 3) || podium[2];

  // Player docs arrive in Firestore id order: rank the table by score, ties share a place.
  const ranked = [...players].sort(
    (a, b) => b.score - a.score || a.nickname.localeCompare(b.nickname, "tr")
  );
  const rankOf = (index: number): number => {
    let i = index;
    while (i > 0 && ranked[i - 1].score === ranked[index].score) i--;
    return i + 1;
  };

  const renderColumn = (
    entry: { nickname: string; score: number } | undefined,
    place: 1 | 2 | 3,
    tone: "gold" | "silver" | "bronze"
  ) => (
    <div className={`podium-column podium-column--rank${place}`}>
      {entry ? (
        <div className="podium-user-bubble">
          <span className="podium-avatar" style={getAvatarTone(entry.nickname)}>
            {avatarInitial(entry.nickname)}
          </span>
          <div className="podium-player-name">{entry.nickname}</div>
          <div className="podium-player-score">{formatScore(entry.score)} Puan</div>
        </div>
      ) : null}
      <div className={`podium-pedestal podium-pedestal--${tone} ${entry ? "" : "podium-pedestal--empty"}`}>
        <span className="podium-step-number">{place}</span>
      </div>
    </div>
  );

  return (
    <div className="quiz-presenter" role="region" aria-label="Final Podyumu ve Sıralama">
      {/* Top Bar */}
      <QuizPresenterTopBar
        title={title}
        organizationName={organizationName}
        totalPlayers={players.length}
        onFullscreen={onFullscreen}
        onNewTab={onNewTab}
        onClose={onClose || onExit}
        isFullscreen={isFullscreen}
      />

      {/* Main Body */}
      <main className="quiz-presenter__body">
        <div className="presenter-podium">
          {/* Hero Celebration Heading */}
          <div className="podium-hero">
            <h1 className="podium-hero-title">{s.presenterPodiumHeading}</h1>
            <p className="podium-hero-subtitle">
              Yarışmayı başarıyla tamamlayan tüm katılımcıları tebrik ederiz!
            </p>
          </div>

          {/* Podium: 2nd left, 1st centre, 3rd right */}
          <section className="podium-stage" aria-label="İlk 3 Podyumu">
            {renderColumn(rank2, 2, "silver")}
            {renderColumn(rank1, 1, "gold")}
            {renderColumn(rank3, 3, "bronze")}
          </section>

          {/* Tam Katılımcı Sıralama Tablosu */}
          <section className="presenter-leaderboard-card" aria-label={s.presenterLeaderboardHeading}>
            <div className="presenter-leaderboard-title">
              <span>{s.presenterLeaderboardHeading}</span>
              <span className="presenter-leaderboard-count">
                {s.presenterPlayersCount(players.length)}
              </span>
            </div>

            <div className="presenter-table-wrap">
              <table className="presenter-table">
                <thead>
                  <tr>
                    <th>{s.presenterRankHeader}</th>
                    <th>{s.presenterPlayerHeader}</th>
                    <th>{s.presenterCorrectCountHeader}</th>
                    <th className="is-num">{s.presenterScoreHeader}</th>
                  </tr>
                </thead>
                <tbody>
                  {ranked.map((p, idx) => {
                    const rank = rankOf(idx);
                    const badgeClass = rank <= 3 ? `presenter-rank-badge--${rank}` : "presenter-rank-badge--normal";
                    return (
                      <tr key={`${p.nickname}-${idx}`} className={rank === 1 ? "is-top" : undefined}>
                        <td>
                          <span className={`presenter-rank-badge ${badgeClass}`}>{rank}</span>
                        </td>
                        <td>
                          <div className="presenter-player-cell">
                            <span className="player-chip__avatar" style={getAvatarTone(p.nickname)}>
                              {avatarInitial(p.nickname)}
                            </span>
                            <span>{p.nickname}</span>
                          </div>
                        </td>
                        <td>
                          <span className="presenter-correct-cell">{p.correctCount} Doğru</span>
                        </td>
                        <td className="is-num">
                          <span className="presenter-score-cell">{formatScore(p.score)} P</span>
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          </section>

          {/* Alt Aksiyon Butonları */}
          <footer className="podium-actions">
            <button type="button" className="qp-btn qp-btn--secondary" onClick={onExit}>
              {s.presenterExit}
            </button>
            {onViewReport ? (
              <button type="button" className="qp-btn qp-btn--primary" onClick={onViewReport}>
                {s.presenterReport}
              </button>
            ) : null}
          </footer>
        </div>
      </main>
    </div>
  );
}
