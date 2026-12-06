import { useEffect, useRef, useState } from "react";
import { httpsCallable } from "firebase/functions";
import { functions, getFirestoreDb } from "../firebase";
import { downloadAttendanceCsv, type GateEvent, type GateParticipant, type TeamMember } from "./CommunityEvents";

/**
 * Door work for one event in the community panel: the guest list, manual entry and undo,
 * announcements and the attendance export. Kept out of CommunityPanel so the panel only wires screens.
 */

type ParticipantPage = { participants: GateParticipant[]; nextCursor: string | null };

const getCommunityEventParticipants = httpsCallable<{ eventId: string; cursor?: string; pageSize?: number }, ParticipantPage>(functions, "getCommunityEventParticipants");
const recordEventAttendance = httpsCallable<
  { eventId: string; registrationId: string; method?: "manual"; reason?: string; undo?: boolean },
  { changed: boolean }
>(functions, "recordEventAttendance");
const sendEventMessage = httpsCallable<
  { organizationId: string; eventId: string; body: string; requestId: string },
  { messageId: string }
>(functions, "sendEventMessage");
const createCommunityStaffInvite = httpsCallable<{ organizationId: string }, { code: string; expiresAt: string }>(functions, "createCommunityStaffInvite");
const listCommunityStaff = httpsCallable<{ organizationId: string }, { members: TeamMember[] }>(functions, "listCommunityStaff");
const removeCommunityStaff = httpsCallable<{ organizationId: string; userId: string }, { removed: boolean }>(functions, "removeCommunityStaff");

const EXPORT_PAGE_SIZE = 500;
const EXPORT_LIMIT = 5000;

export type GateMessage = { id: string; body: string; createdAt: string | null };

type Feedback = {
  reportError: (error: unknown) => void;
  notify: (message: string) => void;
  clearFeedback: () => void;
};

export function useEventGate({ organizationId, eventId, active, onAttendanceChange, reportError, notify, clearFeedback }: Feedback & {
  organizationId: string;
  eventId: string;
  /** Only the open detail page loads data. */
  active: boolean;
  /** Keeps the event's counters in step without refetching the whole dashboard. */
  onAttendanceChange: (eventId: string, delta: number) => void;
}) {
  const [participants, setParticipants] = useState<GateParticipant[]>([]);
  const [cursor, setCursor] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);
  const [messages, setMessages] = useState<GateMessage[]>([]);
  const [busy, setBusy] = useState(false);
  const [manualGuest, setManualGuest] = useState<GateParticipant | null>(null);
  const [announceOpen, setAnnounceOpen] = useState(false);
  // One id per announcement: a retry after a lost response reuses it, so students get it once.
  const announcementRequest = useRef<string | null>(null);
  const activeEvent = useRef("");
  const generation = useRef(0);
  const pending = useRef<string | null>(null);

  async function loadParticipants(nextCursor?: string) {
    const requestKey = `${generation.current}:${eventId}:${nextCursor ?? ""}`;
    if (pending.current === requestKey) return;
    pending.current = requestKey;
    const current = generation.current;
    const requestedEvent = eventId;
    setLoading(true);
    try {
      const response = await getCommunityEventParticipants({ eventId: requestedEvent, ...(nextCursor ? { cursor: nextCursor } : {}) });
      if (activeEvent.current !== requestedEvent || generation.current !== current) return;
      setParticipants((list) => nextCursor ? [...list, ...response.data.participants] : response.data.participants);
      setCursor(response.data.nextCursor);
    } catch (error) {
      if (activeEvent.current === requestedEvent && generation.current === current) reportError(error);
    } finally {
      if (pending.current === requestKey) { pending.current = null; setLoading(false); }
    }
  }

  async function loadMessages(requestedEvent: string) {
    try {
      const [{ collection, getDocs, limit, orderBy, query }, database] = await Promise.all([import("firebase/firestore/lite"), getFirestoreDb()]);
      const snapshot = await getDocs(query(collection(database, "events", requestedEvent, "messages"), orderBy("createdAt", "desc"), limit(5)));
      if (activeEvent.current !== requestedEvent) return;
      setMessages(snapshot.docs.map((item) => {
        const createdAt = item.get("createdAt") as { toDate?: () => Date } | undefined;
        return { id: item.id, body: String(item.get("body") ?? ""), createdAt: createdAt?.toDate?.().toISOString() ?? null };
      }));
    } catch { /* Announcements are secondary; the page still works without them. */ }
  }

  useEffect(() => {
    generation.current++;
    pending.current = null;
    activeEvent.current = active ? eventId : "";
    setParticipants([]); setCursor(null); setLoading(false); setMessages([]);
    setManualGuest(null); setAnnounceOpen(false); announcementRequest.current = null;
    if (active && eventId) { void loadParticipants(); void loadMessages(eventId); }
    return () => { activeEvent.current = ""; };
  }, [eventId, active]);

  function patchGuest(id: string, patch: Partial<GateParticipant>) {
    setParticipants((list) => list.map((item) => item.id === id ? { ...item, ...patch } : item));
  }

  async function reloadFirstPage() {
    generation.current++;
    pending.current = null;
    activeEvent.current = eventId;
    await loadParticipants();
  }

  async function admit(reason: string) {
    const guest = manualGuest;
    if (!guest?.id || !eventId || busy) return;
    setBusy(true); clearFeedback();
    try {
      const result = await recordEventAttendance({ eventId, registrationId: guest.id, method: "manual", reason });
      setManualGuest(null);
      if (result.data.changed) {
        patchGuest(guest.id, { checkedIn: true, checkedInAt: new Date().toISOString(), method: "manual", reason, checkedInByMe: true });
        onAttendanceChange(eventId, 1);
        notify(`${guest.displayName} içeri alındı. 10 dakika içinde geri alabilirsin.`);
      } else {
        // Someone else let them in meanwhile; show the real state.
        notify(`${guest.displayName} zaten içeride.`);
        await reloadFirstPage();
      }
    } catch (error) { reportError(error); }
    finally { setBusy(false); }
  }

  async function undo(guest: GateParticipant) {
    if (!guest.id || !eventId || busy) return;
    setBusy(true); clearFeedback();
    try {
      const result = await recordEventAttendance({ eventId, registrationId: guest.id, undo: true });
      if (result.data.changed) {
        patchGuest(guest.id, { checkedIn: false, checkedInAt: null, method: null, reason: null, checkedInByMe: false });
        onAttendanceChange(eventId, -1);
        notify(`${guest.displayName} için giriş geri alındı.`);
      } else {
        notify(`${guest.displayName} için giriş zaten geri alınmış.`);
        await reloadFirstPage();
      }
    } catch (error) { reportError(error); }
    finally { setBusy(false); }
  }

  function openAnnouncement() {
    announcementRequest.current = crypto.randomUUID();
    setAnnounceOpen(true);
  }

  async function sendAnnouncement(body: string) {
    if (!eventId || busy) return;
    const requestId = announcementRequest.current ?? (announcementRequest.current = crypto.randomUUID());
    setBusy(true); clearFeedback();
    try {
      await sendEventMessage({ organizationId, eventId, body, requestId });
      announcementRequest.current = null;
      setAnnounceOpen(false);
      notify("Duyuru kayıtlı öğrencilere gönderildi.");
      await loadMessages(eventId);
    } catch (error) { reportError(error); }
    finally { setBusy(false); }
  }

  async function exportAttendance(event: GateEvent) {
    if (busy) return;
    setBusy(true); clearFeedback();
    try {
      // The list on screen may be partial; the export fetches every registration in large pages.
      const all: GateParticipant[] = [];
      let next: string | null = null;
      do {
        const page: { data: ParticipantPage } = await getCommunityEventParticipants({ eventId: event.id, pageSize: EXPORT_PAGE_SIZE, ...(next ? { cursor: next } : {}) });
        all.push(...page.data.participants);
        next = page.data.nextCursor;
      } while (next && all.length < EXPORT_LIMIT);
      downloadAttendanceCsv(event, all);
      if (next) notify(`Liste çok uzun; ilk ${all.length} kayıt indirildi.`);
    } catch (error) { reportError(error); }
    finally { setBusy(false); }
  }

  return {
    participants, hasMore: Boolean(cursor), loading, messages, busy,
    manualGuest, setManualGuest, announceOpen, openAnnouncement, closeAnnouncement: () => setAnnounceOpen(false),
    loadMore: () => { if (cursor) void loadParticipants(cursor); },
    admit, undo, sendAnnouncement, exportAttendance,
  };
}

/** The community's door staff and the one-person invite codes. Managers only. */
export function useCommunityTeam({ organizationId, active, reportError, notify, clearFeedback }: Feedback & {
  organizationId: string;
  active: boolean;
}) {
  const [members, setMembers] = useState<TeamMember[]>([]);
  const [loading, setLoading] = useState(false);
  const [busy, setBusy] = useState(false);
  const [invite, setInvite] = useState<{ code: string; expiresAt: string } | null>(null);
  const [pendingRemoval, setPendingRemoval] = useState<TeamMember | null>(null);
  const loadSeq = useRef(0);

  async function load(targetOrgId = organizationId) {
    const seq = ++loadSeq.current;
    setLoading(true);
    try {
      const result = await listCommunityStaff({ organizationId: targetOrgId });
      if (loadSeq.current === seq) setMembers(result.data.members);
    } catch (error) {
      if (loadSeq.current === seq) reportError(error);
    } finally {
      if (loadSeq.current === seq) setLoading(false);
    }
  }
  useEffect(() => {
    loadSeq.current += 1;
    setMembers([]);
    setInvite(null);
    setPendingRemoval(null);
    if (active) void load(organizationId);
  }, [active, organizationId]);

  async function createInvite() {
    if (busy) return;
    setBusy(true); clearFeedback();
    try { setInvite((await createCommunityStaffInvite({ organizationId })).data); }
    catch (error) { reportError(error); }
    finally { setBusy(false); }
  }

  async function copyInvite() {
    if (!invite) return;
    try { await navigator.clipboard.writeText(invite.code); notify("Davet kodu kopyalandı."); }
    catch { notify("Kopyalanamadı; kodu elle seçip kopyala."); }
  }

  async function remove(member: TeamMember) {
    if (busy) return;
    setBusy(true); clearFeedback();
    try {
      await removeCommunityStaff({ organizationId, userId: member.userId });
      setPendingRemoval(null);
      notify(`${member.displayName} artık görevli değil.`);
      await load();
    } catch (error) { reportError(error); }
    finally { setBusy(false); }
  }

  return { members, loading, busy, invite, pendingRemoval, setPendingRemoval, createInvite, copyInvite, remove };
}
