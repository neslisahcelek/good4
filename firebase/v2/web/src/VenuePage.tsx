import { useEffect, useRef, useState, type FormEvent } from "react";
import "./VenuePage.css";

/**
 * The venue's side of a community coupon, opened from the QR on the community's phone.
 * First visit: a four-field sign-up. After that the page is only the checkout screen where
 * staff type the student's four-digit code. Pure UI for now: `?ornek=` switches sample states,
 * nothing is sent anywhere.
 */

type Offer = { community: string; university: string; title: string; detail: string; until: string };

const SAMPLE_OFFER: Offer = {
  community: "Akdeniz Yazılım ve Teknoloji",
  university: "Akdeniz Üniversitesi",
  title: "Filtre kahvede %20 indirim",
  detail: "Günde en fazla 40 öğrenci · Toplam 300 kullanım",
  until: "31 Aralık’a kadar",
};

type CheckResult =
  | { kind: "ok"; discount: string; title: string; community: string; usedToday: number }
  | { kind: "error"; title: string; body: string };

const SAMPLE_RESULTS: Record<string, CheckResult> = {
  "1234": { kind: "ok", discount: "%20 indirim", title: "Filtre kahve", community: "Akdeniz Yazılım ve Teknoloji", usedToday: 18 },
  "1111": { kind: "error", title: "Bu kodun süresi dolmuş", body: "Kod 10 dakika geçerli. Öğrenci uygulamada yeni kod alabilir." },
  "2222": { kind: "error", title: "Bugün kullanılmış", body: "Bu öğrenci indirimi bugün zaten kullandı. Yarın tekrar kullanabilir." },
};
const NOT_FOUND: CheckResult = { kind: "error", title: "Kod bulunamadı", body: "Rakamları öğrenciyle birlikte kontrol edip tekrar dene." };

export default function VenuePage() {
  const sample = new URLSearchParams(window.location.search).get("ornek") ?? "kayit";
  const [stage, setStage] = useState<"signup" | "checkout">(sample === "kayit" ? "signup" : "checkout");
  const [venueName, setVenueName] = useState(sample === "kayit" ? "" : "Kampüs Kahvecisi");
  return (
    <div className="venue gate-ui">
      {stage === "signup" ? (
        <SignUp offer={SAMPLE_OFFER} onDone={(name) => { setVenueName(name); setStage("checkout"); }} />
      ) : (
        <Checkout venueName={venueName} initial={sample === "onay" ? "1234" : sample === "hata" ? "0000" : ""} />
      )}
    </div>
  );
}

function SignUp({ offer, onDone }: { offer: Offer; onDone: (venueName: string) => void }) {
  const [venue, setVenue] = useState("");
  const [owner, setOwner] = useState("");
  const [email, setEmail] = useState("");
  const [phone, setPhone] = useState("");
  const [accepted, setAccepted] = useState(false);
  const [saving, setSaving] = useState(false);
  const emailOk = /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim());
  const phoneOk = phone.replace(/\D/g, "").length >= 10;
  const ready = venue.trim().length > 1 && owner.trim().split(/\s+/).length >= 2 && emailOk && phoneOk && accepted;

  function submit(event: FormEvent) {
    event.preventDefault();
    if (!ready || saving) return;
    setSaving(true);
    window.setTimeout(() => onDone(venue.trim()), 700);
  }

  return (
    <main className="venue__page">
      <header className="venue__brand">
        <img src="/good4-logo.png" alt="Good4" />
        <span>İşletme</span>
      </header>

      <section className="venue__invite">
        <div className="venue__community">
          <span className="venue__mark">{offer.community.slice(0, 1)}</span>
          <div>
            <strong>{offer.community}</strong>
            <small>{offer.university}</small>
          </div>
        </div>
        <h1>Öğrencilere indirimini Good4’dan sun</h1>
        <p>Bir dakikada kaydol. Öğrenci kasada kodunu söyler, sen buraya yazarsın; başka bir şey gerekmez.</p>
      </section>

      <section className="venue__offer" aria-label="Anlaşılan indirim">
        <span className="venue__offer-label">Anlaştığınız indirim</span>
        <strong>{offer.title}</strong>
        <span>{offer.until} · {offer.detail}</span>
      </section>

      <form className="venue__form" onSubmit={submit} noValidate>
        <Field id="venue" label="İşletme adı" value={venue} onChange={setVenue} placeholder="Örn. Kampüs Kahvecisi" autoComplete="organization" />
        <Field id="owner" label="Adın soyadın" value={owner} onChange={setOwner} placeholder="Örn. Ayşe Demir" autoComplete="name" />
        <Field id="email" label="E-posta" type="email" value={email} onChange={setEmail} placeholder="ornek@mail.com" autoComplete="email" inputMode="email"
          hint={email && !emailOk ? "Geçerli bir e-posta yaz." : undefined} />
        <Field id="phone" label="İletişim numarası" type="tel" value={phone} onChange={setPhone} placeholder="05xx xxx xx xx" autoComplete="tel" inputMode="tel"
          hint={phone && !phoneOk ? "Numarayı alan koduyla birlikte yaz." : undefined} />

        <label className="venue__check">
          <input type="checkbox" checked={accepted} onChange={(event) => setAccepted(event.target.checked)} />
          <span>
            Bu indirimi {offer.community} ile anlaştım. <a href="/uyelik-sozlesmesi" target="_blank" rel="noreferrer">Üyelik sözleşmesini</a> ve{" "}
            <a href="/gizlilik" target="_blank" rel="noreferrer">gizlilik metnini</a> okudum.
          </span>
        </label>

        <button className="venue__primary" type="submit" disabled={!ready || saving}>
          {saving ? "Kaydediliyor…" : "Kaydol ve indirimi başlat"}
        </button>
      </form>
      <p className="venue__footnote">Örnek verilerle gösterilmiştir</p>
    </main>
  );
}

function Field(props: {
  id: string; label: string; value: string; onChange: (value: string) => void; placeholder: string;
  type?: string; autoComplete?: string; inputMode?: "email" | "tel" | "text"; hint?: string;
}) {
  return (
    <div className="venue__field">
      <label htmlFor={props.id}>{props.label}</label>
      <input
        id={props.id} type={props.type ?? "text"} value={props.value} placeholder={props.placeholder}
        autoComplete={props.autoComplete} inputMode={props.inputMode} onChange={(event) => props.onChange(event.target.value)}
        aria-invalid={props.hint ? true : undefined} aria-describedby={props.hint ? `${props.id}-hint` : undefined}
      />
      {props.hint ? <small id={`${props.id}-hint`}>{props.hint}</small> : null}
    </div>
  );
}

/** The whole screen is the code: four big boxes, checked as soon as the fourth digit lands. */
function Checkout({ venueName, initial }: { venueName: string; initial: string }) {
  const [code, setCode] = useState(initial);
  const [result, setResult] = useState<CheckResult | null>(null);
  const [checking, setChecking] = useState(false);
  const input = useRef<HTMLInputElement>(null);

  useEffect(() => {
    if (code.length !== 4) return;
    setChecking(true);
    const id = window.setTimeout(() => {
      setResult(SAMPLE_RESULTS[code] ?? NOT_FOUND);
      setChecking(false);
    }, 450);
    return () => window.clearTimeout(id);
  }, [code]);

  function reset() {
    setCode("");
    setResult(null);
    window.setTimeout(() => input.current?.focus(), 0);
  }

  if (result?.kind === "ok") {
    return (
      <main className="venue__checkout venue__checkout--ok" aria-live="polite">
        <div className="venue__result">
          <span className="venue__tick" aria-hidden>✓</span>
          <h1>Onaylandı</h1>
          <strong className="venue__discount">{result.discount}</strong>
          <p>{result.title} · {result.community}</p>
          <small>Bugün {result.usedToday}. kullanım</small>
        </div>
        <button className="venue__primary venue__primary--light" onClick={reset} autoFocus>Sıradaki öğrenci</button>
      </main>
    );
  }

  return (
    <main className="venue__checkout">
      <header className="venue__checkout-top">
        <img src="/good4-logo.png" alt="Good4" />
        <span>{venueName}</span>
      </header>
      <div className="venue__code-area">
        <h1>Öğrencinin kodu</h1>
        <p>Öğrenci uygulamadaki 4 haneli kodu söylesin.</p>
        <label className="venue__digits" htmlFor="venue-code" onClick={() => input.current?.focus()}>
          {[0, 1, 2, 3].map((index) => (
            <span key={index} className={`venue__digit${index === code.length && !checking ? " is-active" : ""}${result?.kind === "error" ? " is-error" : ""}`}>
              {code[index] ?? ""}
            </span>
          ))}
          <input
            id="venue-code" ref={input} className="venue__code-input" value={code} autoFocus={!initial}
            inputMode="numeric" autoComplete="one-time-code" pattern="[0-9]*" maxLength={4} aria-label="Öğrencinin 4 haneli kodu"
            onChange={(event) => { setResult(null); setCode(event.target.value.replace(/\D/g, "").slice(0, 4)); }}
          />
        </label>
        <div className="venue__status" aria-live="polite">
          {checking ? <span className="venue__checking">Kontrol ediliyor…</span> : null}
          {result?.kind === "error" ? (
            <div className="venue__error">
              <strong>{result.title}</strong>
              <span>{result.body}</span>
              <button onClick={reset}>Yeniden yaz</button>
            </div>
          ) : null}
        </div>
      </div>
      <p className="venue__footnote">Bu sayfayı ana ekrana ekle, kasada hep açık kalsın. · Örnek verilerle gösterilmiştir</p>
    </main>
  );
}
