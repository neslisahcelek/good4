import { useEffect, useMemo, useRef, useState, type ReactNode } from "react";
import { Button, CommunityIcon } from "./CommunityUi";

/**
 * Community event screens in the same language as the mobile app (Luma-like): a square cover,
 * a clear title block, day-grouped event rows and a guest list. Styles live in gate.css under .gate-ui.
 */

export type GateEvent = {
  id: string;
  title: string;
  description: string;
  date: string;
  time: string;
  endDate?: string;
  endTime?: string;
  location: string;
  categoryId?: string;
  capacity: number;
  status: string;
  registrationCount: number;
  attendanceCount: number;
  imageUrl?: string;
  waitlistCount?: number;
};

export type GateParticipant = {
  id?: string;
  userId: string;
  displayName: string;
  registeredAt: string | null;
  checkedIn: boolean;
  checkedInAt?: string | null;
  method?: "qr" | "manual" | null;
  reason?: string | null;
  checkedInByMe?: boolean;
};

export type EventPhase = "draft" | "cancelled" | "live" | "ended" | "upcoming";
export type EventsTab = "upcoming" | "draft" | "past";

const TZ = "Europe/Istanbul";
const UNDO_WINDOW_MS = 10 * 60 * 1000;

export const MANUAL_REASONS: Array<{ id: "phone" | "student_id" | "list"; label: string }> = [
  { id: "phone", label: "Telefonu kapalı veya bilet açılmıyor" },
  { id: "student_id", label: "Öğrenci kimliğiyle doğrulandı" },
  { id: "list", label: "Kayıt listesinden kontrol edildi" },
];

function nowParts() {
  const now = new Date();
  const date = new Intl.DateTimeFormat("en-CA", { timeZone: TZ }).format(now);
  const time = new Intl.DateTimeFormat("en-GB", { timeZone: TZ, hour: "2-digit", minute: "2-digit", hour12: false }).format(now);
  return `${date}T${time}`;
}

function startKey(event: GateEvent) { return `${event.date}T${event.time || "00:00"}`; }
function endKey(event: GateEvent) { return `${event.endDate || event.date}T${event.endTime || event.time || "23:59"}`; }

const DOOR_MARGIN_MS = 2 * 60 * 60 * 1000;
const DEFAULT_DURATION_MS = 2 * 60 * 60 * 1000;

function istanbulMillis(date: string, time: string) { return new Date(`${date}T${time || "00:00"}:00+03:00`).getTime(); }

export function isDoorOpen(event: GateEvent, now = Date.now()): boolean {
  if (!event.date || !event.time) return false;
  const start = istanbulMillis(event.date, event.time);
  const end = event.endTime ? istanbulMillis(event.endDate || event.date, event.endTime) : start + DEFAULT_DURATION_MS;
  return now >= start - DOOR_MARGIN_MS && now <= end + DOOR_MARGIN_MS;
}

export function eventPhase(event: GateEvent, now = nowParts()): EventPhase {
  if (event.status === "draft") return "draft";
  if (event.status === "cancelled") return "cancelled";
  if (endKey(event) <= now) return "ended";
  if (startKey(event) <= now) return "live";
  return "upcoming";
}

export function eventInTab(event: GateEvent, tab: EventsTab): boolean {
  const phase = eventPhase(event);
  if (tab === "draft") return phase === "draft";
  if (tab === "past") return phase === "ended" || phase === "cancelled";
  return phase === "upcoming" || phase === "live";
}

function localDate(date: string) { return new Date(`${date}T12:00:00+03:00`); }

export function dayHeading(date: string): { lead: string; weekday: string } {
  const today = nowParts().slice(0, 10);
  const day = localDate(date);
  const weekday = new Intl.DateTimeFormat("tr-TR", { weekday: "long", timeZone: TZ }).format(day);
  const diff = Math.round((day.getTime() - localDate(today).getTime()) / 86400000);
  const lead = diff === 0 ? "Bugün" : diff === 1 ? "Yarın" : diff === -1 ? "Dün"
    : new Intl.DateTimeFormat("tr-TR", { day: "numeric", month: "long", timeZone: TZ }).format(day);
  return { lead, weekday: weekday.charAt(0).toLocaleUpperCase("tr-TR") + weekday.slice(1) };
}

export function timeRange(event: GateEvent): string {
  if (!event.time) return "";
  const end = event.endTime && (!event.endDate || event.endDate === event.date) ? ` – ${event.endTime}` : "";
  return `${event.time}${end}`;
}

function longDate(date: string) {
  return new Intl.DateTimeFormat("tr-TR", { day: "numeric", month: "long", weekday: "long", timeZone: TZ }).format(localDate(date));
}

function clock(value: string | null | undefined) {
  if (!value) return "";
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? "" : new Intl.DateTimeFormat("tr-TR", { hour: "2-digit", minute: "2-digit", timeZone: TZ }).format(date);
}

const PHASE_LABEL: Record<EventPhase, string> = {
  draft: "Taslak", cancelled: "İptal edildi", live: "Şu an", ended: "Bitti", upcoming: "Yayında",
};

export function PhaseTag({ phase }: { phase: EventPhase }) {
  return <span className={`gate-tag gate-tag--${phase}`}><i aria-hidden="true" />{PHASE_LABEL[phase]}</span>;
}

export function EventThumb({ event, size = 64 }: { event: GateEvent; size?: number }) {
  return (
    <span className="gate-thumb" style={{ width: size, height: size }} aria-hidden="true">
      {event.imageUrl ? <><img className="gate-thumb__blur" src={event.imageUrl} alt="" /><img src={event.imageUrl} alt="" /></> : null}
    </span>
  );
}

function CalendarTile({ date }: { date: string }) {
  const day = localDate(date);
  const month = new Intl.DateTimeFormat("tr-TR", { month: "short", timeZone: TZ }).format(day).toLocaleUpperCase("tr-TR");
  return (
    <span className="gate-cal" aria-hidden="true">
      <small>{month.replace(".", "")}</small>
      <b>{new Intl.DateTimeFormat("tr-TR", { day: "numeric", timeZone: TZ }).format(day)}</b>
    </span>
  );
}

function IconTile({ children }: { children: ReactNode }) {
  return <span className="gate-icon-tile" aria-hidden="true">{children}</span>;
}

const PinIcon = () => (
  <svg viewBox="0 0 24 24" width="18" height="18" fill="currentColor"><path d="M12 2a7 7 0 0 0-7 7c0 5.2 7 13 7 13s7-7.8 7-13a7 7 0 0 0-7-7Zm0 9.5A2.5 2.5 0 1 1 12 6.5a2.5 2.5 0 0 1 0 5Z" /></svg>
);

/* ---------- Event list ---------- */

export function EventRow({ event, onOpen, trailing, showDay = false }: { event: GateEvent; onOpen: () => void; trailing?: ReactNode; showDay?: boolean }) {
  const phase = eventPhase(event);
  const full = event.capacity > 0 && event.registrationCount >= event.capacity;
  return (
    <div className="gate-row">
      <button type="button" className="gate-row__main" onClick={onOpen}>
        <EventThumb event={event} />
        <span className="gate-row__text">
          <span className="gate-row__tags">
            {phase !== "upcoming" ? <PhaseTag phase={phase} /> : null}
            {phase === "live" ? <span className="gate-meta-strong">{event.attendanceCount}/{event.registrationCount} içeride</span>
              : phase === "ended" ? <span className="gate-meta">{event.attendanceCount} kişi geldi</span>
                : phase === "upcoming" ? (full ? <span className="gate-tag gate-tag--full">Dolu</span>
                  : <span className="gate-meta">{event.registrationCount}{event.capacity ? `/${event.capacity}` : ""} kayıt</span>) : null}
            {event.waitlistCount ? <span className="gate-meta">· {event.waitlistCount} bekliyor</span> : null}
          </span>
          <strong>{event.title}</strong>
          <span className="gate-meta">{[showDay && event.date ? dayHeading(event.date).lead : "", timeRange(event), event.location].filter(Boolean).join(" · ")}</span>
          {phase === "live" && event.registrationCount > 0 ? (
            <span className="gate-progress"><i style={{ width: `${Math.min(100, (event.attendanceCount / event.registrationCount) * 100)}%` }} /></span>
          ) : null}
        </span>
      </button>
      {trailing}
    </div>
  );
}

export function EventDirectory<T extends GateEvent>({ events, tab, onTab, search, onSearch, onOpen, onCreate, renderActions }: {
  events: T[];
  tab: EventsTab;
  onTab: (tab: EventsTab) => void;
  search: string;
  onSearch: (value: string) => void;
  onOpen: (event: T) => void;
  onCreate: () => void;
  renderActions?: (event: T) => ReactNode;
}) {
  const counts = useMemo(() => ({
    upcoming: events.filter((event) => eventInTab(event, "upcoming")).length,
    draft: events.filter((event) => eventInTab(event, "draft")).length,
    past: events.filter((event) => eventInTab(event, "past")).length,
  }), [events]);
  const needle = search.trim().toLocaleLowerCase("tr-TR");
  const visible = events
    .filter((event) => eventInTab(event, tab))
    .filter((event) => !needle || `${event.title} ${event.location}`.toLocaleLowerCase("tr-TR").includes(needle))
    .sort((a, b) => tab === "past" ? startKey(b).localeCompare(startKey(a)) : startKey(a).localeCompare(startKey(b)));
  const groups: Array<{ date: string; items: T[] }> = [];
  for (const event of visible) {
    const last = groups.at(-1);
    if (last?.date === event.date) last.items.push(event); else groups.push({ date: event.date, items: [event] });
  }
  const empty = {
    upcoming: ["Yaklaşan etkinlik yok", "Yeni bir etkinlik oluşturup takipçilerine duyur."],
    draft: ["Taslak yok", "Yarım kalan etkinlikler burada bekler; hazır olunca yayınlarsın."],
    past: ["Geçmiş etkinlik yok", "Biten ve iptal edilen etkinlikler burada listelenir."],
  }[tab];
  return (
    <div className="gate-directory">
      <div className="gate-directory__bar">
        <div className="gate-segment" role="tablist" aria-label="Etkinlik grupları">
          {(["upcoming", "draft", "past"] as const).map((item) => (
            <button key={item} type="button" role="tab" aria-selected={tab === item} className={tab === item ? "is-active" : ""} onClick={() => onTab(item)}>
              {item === "upcoming" ? "Yaklaşan" : item === "draft" ? "Taslak" : "Geçmiş"}<span>{counts[item]}</span>
            </button>
          ))}
        </div>
        <label className="gate-search">
          <span className="visually-hidden">Etkinliklerde ara</span>
          <input type="search" value={search} onChange={(event) => onSearch(event.target.value)} placeholder="Etkinlik veya konum ara" />
        </label>
      </div>
      {groups.length === 0 ? (
        <div className="gate-empty">
          <IconTile><CommunityIcon name="calendar" /></IconTile>
          <strong>{needle ? "Eşleşen etkinlik yok" : empty[0]}</strong>
          <span>{needle ? "Aramayı değiştirip tekrar dene." : empty[1]}</span>
          {!needle && tab !== "past" ? <Button variant="primary" onClick={onCreate}>Etkinlik oluştur</Button> : null}
        </div>
      ) : groups.map((group) => {
        const heading = dayHeading(group.date);
        return (
          <section key={group.date} className="gate-day">
            <h3>{heading.lead} <span>/ {heading.weekday}</span></h3>
            {group.items.map((event) => (
              <EventRow key={event.id} event={event} onOpen={() => onOpen(event)} trailing={renderActions?.(event)} />
            ))}
          </section>
        );
      })}
    </div>
  );
}

/* ---------- Event detail ---------- */

type GuestFilter = "all" | "arrived" | "waiting";

export function EventDetail({
  event, hostName, participants, participantsLoading, hasMoreParticipants, canManage, busy, messages,
  onBack, onEdit, onCancel, onDuplicate, onAnnounce, onExport, onLoadMore, onManualAdmit, onUndo, onCopyLink, linkCopied = false,
}: {
  event: GateEvent;
  hostName: string;
  participants: GateParticipant[];
  participantsLoading: boolean;
  hasMoreParticipants: boolean;
  canManage: boolean;
  busy: boolean;
  messages: Array<{ id: string; body: string; createdAt: string | null }>;
  onBack: () => void;
  onEdit: () => void;
  onCancel: () => void;
  onDuplicate: () => void;
  onAnnounce: () => void;
  onExport: () => void;
  onLoadMore: () => void;
  onManualAdmit: (participant: GateParticipant) => void;
  onUndo: (participant: GateParticipant) => void;
  /** Copies the public good4tr.com/e/{id} page; only offered once the event is published. */
  onCopyLink?: () => void;
  linkCopied?: boolean;
}) {
  const phase = eventPhase(event);
  const ended = phase === "ended";
  // Same window the server enforces: from 2 hours before the start until 2 hours after the end.
  const doorOpen = phase !== "draft" && phase !== "cancelled" && isDoorOpen(event);
  const editable = phase !== "cancelled" && phase !== "ended";
  const [filter, setFilter] = useState<GuestFilter>("all");
  const [search, setSearch] = useState("");
  const [, setTick] = useState(0);
  // Undo buttons expire on their own.
  useEffect(() => { const id = window.setInterval(() => setTick((value) => value + 1), 30000); return () => window.clearInterval(id); }, []);
  const arrived = participants.filter((item) => item.checkedIn).length;
  const waiting = participants.length - arrived;
  const needle = search.trim().toLocaleLowerCase("tr-TR");
  const guests = participants
    .filter((item) => filter === "all" || (filter === "arrived" ? item.checkedIn : !item.checkedIn))
    .filter((item) => !needle || item.displayName.toLocaleLowerCase("tr-TR").includes(needle))
    .sort((a, b) => (b.checkedInAt ?? "").localeCompare(a.checkedInAt ?? ""));
  const registered = event.registrationCount;
  const percent = registered > 0 ? Math.min(100, (event.attendanceCount / registered) * 100) : 0;
  const reasonLabel = (reason?: string | null) => MANUAL_REASONS.find((item) => item.id === reason)?.label;

  return (
    <div className="gate-detail">
      <button type="button" className="gate-back" onClick={onBack}>← Etkinlikler</button>
      <div className="gate-detail__grid">
        <aside className="gate-detail__cover">
          <div className="gate-cover">
            {event.imageUrl ? (
              <><img className="gate-cover__blur" src={event.imageUrl} alt="" /><img src={event.imageUrl} alt={event.title} /></>
            ) : (
              <div className="gate-cover__fallback">
                <small>{hostName.toLocaleUpperCase("tr-TR")}</small>
                <strong>{event.title}</strong>
                <span>{event.date ? `${dayHeading(event.date).lead} · ${event.time}` : ""}</span>
              </div>
            )}
          </div>
          {canManage ? (
            <div className="gate-actions">
              {editable ? <Button variant="primary" onClick={onEdit}>Düzenle</Button> : null}
              {onCopyLink && phase !== "draft" && phase !== "cancelled" ? <Button onClick={onCopyLink}>{linkCopied ? "Link kopyalandı" : "Paylaşım linkini kopyala"}</Button> : null}
              {phase !== "draft" && phase !== "cancelled" && !ended ? <Button onClick={onAnnounce}>Kayıtlılara duyuru</Button> : null}
              <Button onClick={onDuplicate}>Kopyasını oluştur</Button>
              {phase !== "draft" ? <Button onClick={onExport}>Katılım listesi (CSV)</Button> : null}
              {editable ? <Button variant="danger" disabled={busy} onClick={onCancel}>{phase === "draft" ? "Taslağı sil" : "Etkinliği iptal et"}</Button> : null}
            </div>
          ) : null}
        </aside>

        <div className="gate-detail__body">
          <PhaseTag phase={phase} />
          <h1>{event.title}</h1>
          <div className="gate-host"><span>{hostName.slice(0, 1).toLocaleUpperCase("tr-TR")}</span>{hostName}</div>
          <div className="gate-facts">
            {event.date ? (
              <div className="gate-fact"><CalendarTile date={event.date} /><div><strong>{longDate(event.date)}</strong><span>{timeRange(event)}</span></div></div>
            ) : null}
            {event.location ? (
              <div className="gate-fact"><IconTile><PinIcon /></IconTile><div><strong>{event.location}</strong><span>{event.capacity ? `${event.capacity} kontenjan` : "Sınırsız kontenjan"}</span></div></div>
            ) : null}
          </div>

          {phase !== "draft" ? (
            <section className="gate-section">
              <h2>{ended ? "Etkinlik özeti" : "Giriş durumu"}</h2>
              <div className="gate-figures">
                <div><b>{registered}</b><span>Kayıtlı</span></div>
                <div className="is-success"><b>{event.attendanceCount}</b><span>{ended ? "Geldi" : "İçeride"}</span></div>
                <div><b>{Math.max(0, registered - event.attendanceCount)}</b><span>{ended ? "Gelmedi" : "Bekleniyor"}</span></div>
                {event.waitlistCount ? <div><b>{event.waitlistCount}</b><span>Bekleme listesi</span></div> : null}
              </div>
              <div className="gate-progress gate-progress--wide"><i style={{ width: `${percent}%` }} /></div>
              {ended && participants.length > 0 ? (
                <p className="gate-meta">
                  {participants.filter((item) => item.method === "qr").length} kişi QR ile, {participants.filter((item) => item.method === "manual").length} kişi elle giriş yaptı.
                </p>
              ) : null}
            </section>
          ) : (
            <section className="gate-section gate-note">Bu etkinlik henüz taslak; öğrenciler göremez. Düzenle’den yayınlayabilirsin.</section>
          )}

          {messages.length > 0 ? (
            <section className="gate-section">
              <h2>Duyurular</h2>
              {messages.map((message) => (
                <div key={message.id} className="gate-message">
                  <IconTile><CommunityIcon name="megaphone" /></IconTile>
                  <div><small>{hostName}{message.createdAt ? ` · ${clock(message.createdAt)}` : ""}</small><p>{message.body}</p></div>
                </div>
              ))}
            </section>
          ) : null}

          {event.description ? (
            <section className="gate-section"><h2>Hakkında</h2><p className="gate-body">{event.description}</p></section>
          ) : null}

          {phase !== "draft" ? (
            <section className="gate-section">
              <h2>Katılımcılar</h2>
              <div className="gate-guest-tools">
                <div className="gate-segment">
                  {([["all", "Tümü", participants.length], ["arrived", ended ? "Gelenler" : "Gelenler", arrived], ["waiting", ended ? "Gelmeyenler" : "Bekleyenler", waiting]] as const).map(([id, label, count]) => (
                    <button key={id} type="button" className={filter === id ? "is-active" : ""} onClick={() => setFilter(id)}>{label}<span>{count}</span></button>
                  ))}
                </div>
                <label className="gate-search">
                  <span className="visually-hidden">Katılımcı ara</span>
                  <input type="search" value={search} onChange={(item) => setSearch(item.target.value)} placeholder="Öğrenci ara" />
                </label>
              </div>
              {participantsLoading && participants.length === 0 ? <p className="gate-meta" role="status">Katılımcılar yükleniyor…</p> : null}
              {!participantsLoading && guests.length === 0 ? <p className="gate-meta gate-center">{participants.length === 0 ? "Henüz kayıt yok." : "Bu filtrede kimse yok."}</p> : null}
              <div className="gate-guests">
                {guests.map((guest) => {
                  const undoable = guest.checkedIn && guest.checkedInByMe && guest.checkedInAt
                    && Date.now() - new Date(guest.checkedInAt).getTime() < UNDO_WINDOW_MS;
                  return (
                    <div key={guest.userId} className="gate-guest">
                      <span className={`gate-avatar ${guest.checkedIn ? "is-in" : ""}`}>{guest.displayName.slice(0, 2).toLocaleUpperCase("tr-TR")}</span>
                      <div className="gate-guest__text">
                        <strong>{guest.displayName}</strong>
                        <span title={guest.method === "manual" ? reasonLabel(guest.reason) : undefined}>
                          {guest.checkedIn
                            ? `Giriş ${clock(guest.checkedInAt)} · ${guest.method === "manual" ? `Elle${reasonLabel(guest.reason) ? ` (${reasonLabel(guest.reason)})` : ""}` : "QR"}`
                            : `Kayıt ${clock(guest.registeredAt)}`}
                        </span>
                      </div>
                      {undoable ? <button type="button" className="gate-link" onClick={() => onUndo(guest)}>Geri al</button> : null}
                      {!guest.checkedIn && canManage && doorOpen ? (
                        <button type="button" className="gate-link" onClick={() => onManualAdmit(guest)}>Elle giriş</button>
                      ) : null}
                      <span className={`gate-state ${guest.checkedIn ? "is-in" : ""}`}>{guest.checkedIn ? "Geldi" : ended ? "Gelmedi" : "Bekleniyor"}</span>
                    </div>
                  );
                })}
              </div>
              {hasMoreParticipants ? <Button disabled={participantsLoading} onClick={onLoadMore}>Daha fazla katılımcı</Button> : null}
            </section>
          ) : null}
        </div>
      </div>
    </div>
  );
}

/* ---------- Dialogs ---------- */

export function GateDialog({ open, title, description, onClose, children, busy = false }: {
  open: boolean; title: string; description?: string; onClose: () => void; children: ReactNode; busy?: boolean;
}) {
  const panel = useRef<HTMLDivElement>(null);
  useEffect(() => {
    if (!open) return;
    panel.current?.querySelector<HTMLElement>("button, textarea, input")?.focus();
    const onKey = (event: KeyboardEvent) => { if (event.key === "Escape" && !busy) onClose(); };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [open, busy, onClose]);
  if (!open) return null;
  return (
    <div className="gate-modal" role="presentation" onMouseDown={(event) => { if (event.target === event.currentTarget && !busy) onClose(); }}>
      <div ref={panel} className="gate-modal__panel" role="dialog" aria-modal="true" aria-label={title}>
        <h2>{title}</h2>
        {description ? <p className="gate-meta">{description}</p> : null}
        {children}
      </div>
    </div>
  );
}

export function ManualAdmitDialog({ guest, busy, onAdmit, onClose }: {
  guest: GateParticipant | null; busy: boolean; onAdmit: (reason: string) => void; onClose: () => void;
}) {
  return (
    <GateDialog open={Boolean(guest)} busy={busy} onClose={onClose} title={`${guest?.displayName ?? ""} için elle giriş`}
      description="Bilet okutulamıyorsa sebebi seç; giriş kaydına yazılır.">
      <div className="gate-choice">
        {MANUAL_REASONS.map((reason) => (
          <button key={reason.id} type="button" disabled={busy} onClick={() => onAdmit(reason.id)}>{reason.label}</button>
        ))}
      </div>
      <div className="gate-modal__actions"><Button disabled={busy} onClick={onClose}>Vazgeç</Button></div>
    </GateDialog>
  );
}

export const ANNOUNCEMENT_LIMIT = 280;

export function AnnouncementDialog({ open, registered, busy, onSend, onClose }: {
  open: boolean; registered: number; busy: boolean; onSend: (body: string) => void; onClose: () => void;
}) {
  const [body, setBody] = useState("");
  useEffect(() => { if (open) setBody(""); }, [open]);
  return (
    <GateDialog open={open} busy={busy} onClose={onClose} title="Kayıtlılara duyuru"
      description={`${registered} kişiye bildirim olarak gider ve etkinlik sayfasında görünür. Günde en fazla 3 duyuru.`}>
      <textarea className="gate-textarea" value={body} maxLength={ANNOUNCEMENT_LIMIT} rows={4}
        placeholder="Örn. Salon değişti, B Blok 204’te buluşuyoruz." onChange={(event) => setBody(event.target.value)} />
      <small className="gate-counter">{body.length}/{ANNOUNCEMENT_LIMIT}</small>
      <div className="gate-modal__actions">
        <Button disabled={busy} onClick={onClose}>Vazgeç</Button>
        <Button variant="primary" disabled={busy || !body.trim()} onClick={() => onSend(body.trim())}>{busy ? "Gönderiliyor…" : `${registered} kişiye gönder`}</Button>
      </div>
    </GateDialog>
  );
}

export function GateConfirm({ open, title, description, confirmLabel, destructive, busy, onConfirm, onClose }: {
  open: boolean; title: string; description: string; confirmLabel: string; destructive?: boolean; busy: boolean; onConfirm: () => void; onClose: () => void;
}) {
  return (
    <GateDialog open={open} busy={busy} onClose={onClose} title={title} description={description}>
      <div className="gate-modal__actions">
        <Button disabled={busy} onClick={onClose}>Vazgeç</Button>
        <Button variant={destructive ? "danger" : "primary"} disabled={busy} onClick={onConfirm}>{busy ? "İşleniyor…" : confirmLabel}</Button>
      </div>
    </GateDialog>
  );
}

/* ---------- Team ---------- */

export type TeamMember = { userId: string; displayName: string; role: "manager" | "staff" };

export function TeamPage({ members, loading, invite, busy, onCreateInvite, onCopyInvite, onRemove }: {
  members: TeamMember[];
  loading: boolean;
  invite: { code: string; expiresAt: string } | null;
  busy: boolean;
  onCreateInvite: () => void;
  onCopyInvite: () => void;
  onRemove: (member: TeamMember) => void;
}) {
  return (
    <div className="gate-team">
      <header className="gate-page-head">
        <h1>Kapı görevlileri</h1>
        <p>Görevliler yalnızca bu topluluğun etkinliklerinde Good4 uygulamasıyla QR okutabilir; etkinlik düzenleyemez, duyuru gönderemez.</p>
      </header>
      <div className="gate-team__grid">
        <section className="gate-card">
          <h2>Ekip</h2>
          {loading ? <p className="gate-meta" role="status">Yükleniyor…</p> : null}
          {members.map((member) => (
            <div key={member.userId} className="gate-guest">
              <span className="gate-avatar">{member.displayName.slice(0, 2).toLocaleUpperCase("tr-TR")}</span>
              <div className="gate-guest__text"><strong>{member.displayName}</strong><span>{member.role === "manager" ? "Yönetici" : "Kapı görevlisi"}</span></div>
              {member.role === "staff" ? <button type="button" className="gate-link gate-link--danger" disabled={busy} onClick={() => onRemove(member)}>Çıkar</button> : null}
            </div>
          ))}
        </section>
        <section className="gate-card">
          <h2>Görevli davet et</h2>
          <p className="gate-meta">Tek kişilik bir davet kodu oluştur. Görevli Good4 uygulamasında Profil → Görevli kodu gir ekranına yazar. Kod 24 saat geçerlidir.</p>
          {invite ? (
            <div className="gate-invite">
              <code>{invite.code}</code>
              <span className="gate-meta">Son geçerlilik: {new Intl.DateTimeFormat("tr-TR", { dateStyle: "medium", timeStyle: "short", timeZone: TZ }).format(new Date(invite.expiresAt))}</span>
              <div className="gate-modal__actions">
                <Button onClick={onCopyInvite}>Kodu kopyala</Button>
                <Button variant="primary" disabled={busy} onClick={onCreateInvite}>Yeni kod</Button>
              </div>
            </div>
          ) : (
            <Button variant="primary" disabled={busy} onClick={onCreateInvite}>{busy ? "Oluşturuluyor…" : "Davet kodu oluştur"}</Button>
          )}
        </section>
      </div>
    </div>
  );
}

/* ---------- Export ---------- */

export function downloadAttendanceCsv(event: GateEvent, participants: GateParticipant[]) {
  const cell = (value: string) => {
    // Neutralise spreadsheet formulas in student-provided names.
    const safe = /^[=+\-@\t\r]/.test(value) ? `'${value}` : value;
    return `"${safe.replaceAll("\"", "\"\"")}"`;
  };
  const rows = [
    ["Ad Soyad", "Kayıt zamanı", "Durum", "Giriş saati", "Giriş şekli", "Elle giriş sebebi"],
    ...participants.map((item) => [
      item.displayName,
      item.registeredAt ? new Date(item.registeredAt).toLocaleString("tr-TR", { timeZone: TZ }) : "",
      item.checkedIn ? "Geldi" : "Gelmedi",
      clock(item.checkedInAt),
      item.checkedIn ? (item.method === "manual" ? "Elle" : "QR") : "",
      MANUAL_REASONS.find((reason) => reason.id === item.reason)?.label ?? "",
    ]),
  ];
  const csv = "﻿" + rows.map((row) => row.map(cell).join(";")).join("\r\n");
  const url = URL.createObjectURL(new Blob([csv], { type: "text/csv;charset=utf-8" }));
  const link = document.createElement("a");
  link.href = url;
  link.download = `${event.title.replace(/[^\p{L}\p{N}]+/gu, "-").replace(/^-|-$/g, "") || "etkinlik"}-katilim.csv`;
  link.click();
  URL.revokeObjectURL(url);
}
