---
name: good4-code-review
description: Good4 V2 değişikliklerini güvenlik, doğruluk, KMP uyumu ve mimari regresyonlar açısından inceler. Kullanıcı review istediğinde ve commit/push/PR öncesinde kullan.
---

# Good4 code review

Review yaparken önce `AGENTS.md`, `.agents/skills/good4-architecture/SKILL.md` ve gerekiyorsa `docs/REPEATED_REVIEW_PATTERNS.md` oku. Güncel kod ve diff kanıttır; varsayımla bulgu yazma. Review tamamlanıp bulgular gösterilmeden commit/push yapma.

## İnceleme ve düzeltme niyeti

- Yalnız review talebinde kodu değiştirme; davranış/güvenlik bulgularını ve uygulanabilir mimari/refactor önerilerini raporla.
- Kullanıcı düzeltme veya refactor da istediyse, önce bulguları kısa bir ara mesajla göster, ardından yetkilendirilmiş kapsamda düzelt ve son diff'i yeniden incele. Daha önce verilen düzeltme yetkisi için tekrar onay isteme.
- Commit/push öncesi kontrol, mevcut geliştirme veya düzeltme talebinin parçasıysa kapsam içindeki gerekli düzeltmeleri tamamla; bu yetkiyi ilgisiz refactor veya canlı veri değişikliğine genişletme.
- **Firebase backend deploy yetkisi:** İncelenen diff'te yeni/güncellenen Cloud Functions, Firestore/Storage kuralları, `firestore.indexes.json` veya `firebase/v2/web` hosting değişiklikleri varsa ve backend tarafında engelleyici Kritik/Yüksek bulgu yoksa, yalnız hatırlatma yapmakla yetinme; [good4-firebase-release](../good4-firebase-release/SKILL.md) rehberine uyarak yalnız etkilenen hedefleri açık `--project` ile deploy et ve canlı hazır olma durumunu (`READY` indeksler, yayınlanan fonksiyonlar) doğrula. Kritik/Yüksek güvenlik bulgusu varsa önce düzelt, sonra deploy et.

## İncelemeden skill güncelleme yetkisi

- Kullanıcının Good4 review, düzeltme veya refactor talebi; incelemede kanıtlanan ve mevcut rehberde eksik kalan tekrar kullanılabilir hata kalıplarını bu repodaki ilgili Good4 skill'lerine ve `docs/REPEATED_REVIEW_PATTERNS.md` kaynağına ekleme yetkisini de içerir. Bu dar kapsamlı rehber güncellemesi için ayrıca onay isteme. Yalnız review talebinde uygulama kaynak kodunu değiştirmeme kuralı geçerliliğini korur.
- Önce mevcut kuralı ara; aynı yönlendirmeyi çoğaltma. Yalnız kaynak/diff veya anlamlı doğrulamayla kanıtlanan tetikleyici, etki ve korunacak sözleşmeyi genelleştir; kişisel stil tercihini, varsayımı veya tek seferlik ürün kararını zorunlu kurala dönüştürme. Uzun örnekleri tekrar kalıpları kaynağında tut, ilgili skill'den yönlendir.
- `skill-creator` rehberiyle güncellemenin kapsamını ve referanslarını doğrula; kullanıcıya hangi skill'in neden değiştiğini raporla. Bu yetki commit/push, deploy, canlı veri/ayar, başka repo veya global skill güncelleme yetkisi değildir; yürütme ve dosya sistemi izinlerini genişletmez.

## Kapsam ve kullanıcı değişiklikleri

```bash
git status --short
git diff --stat
git diff
git diff --cached
git ls-files --others --exclude-standard
```

- İncelemeye başlarken gerçek base/head SHA'larını ve commit listesini kaydet. Commit incelemesinde temiz çalışma ağacı, boş unstaged diff veya yalnız son commit yeterli kanıt değildir: hedef aralığın `git log --oneline BASE..HEAD`, `git diff --stat BASE HEAD` ve `git diff BASE HEAD` çıktısını incele. Tek commit için `git show COMMIT`; merge commit için ilgili ebeveynlere göre diff ve birleşmiş son davranışı kontrol et.
- “Remote'tan son gelen” kapsamını remote ref, log ve reflog ile belirle; yerel commitleri, merge'i ve son pull ile gelen commitleri ayır. Kullanıcının kastı daha genişse onu esas al; doğrulanamayan kapsam varsayımını açıkça belirt.
- Değişen dosyaları tüketicileriyle birlikte oku. Repository/DTO/domain → ViewModel/state → UI/navigation → platform actual zincirinde yalnız değişen satırlara bakarak katman sınırlarının korunduğunu varsayma.
- Kullanıcının önceden var olan değişikliklerini ayır. Geri alma, izinsiz stage etme veya `git add -A` kullanma.
- `* 2.*` biçimli Finder kopyalarını ve gizli/yerel yapılandırmaları commit kapsamına alma.
- Her bulgu için değiştirilmiş satıra yakın dosya ve satır belirt; etki ve somut tetiklenme/istismar koşulunu açıkla.

## Güvenlik: repo özel kontrolleri

### Secret ve gizlilik

- Diff'te API key/token/parola/private key/service account/Bearer/`AIza...` benzeri sırları ara. `GoogleService-Info*.plist`, `google-services*.json`, `local.properties`, keystore, `.env*`, Firebase debug logları stage edilmemeli.
- `println`/log'larda token, e-posta, öğrenci numarası, konum veya özel içerik olmadığını kontrol et.
- Yeni kişisel veri `docs/legal` metinleriyle uyumlu mu, veri gereksiz/korumasız mı değerlendir.

### Firestore, Storage ve Cloud Functions

- İlgili kurallar: `firebase/v2/firestore.rules`, `firebase/v2/storage.rules`; toplulukta `firebase/community/*.rules`.
- `allow read/write: if true` veya yalnız `request.auth != null` ile açılan hassas erişim var mı? Sahiplik, `resource`/`request.resource`, alan allowlist'i, tür, uzunluk ve Storage boyut/contentType/path kontrolleri doğru mu?
- Kullanıcı rol, admin/community admin, doğrulama, sayaç veya puan alanını yazabiliyor mu? Başkalarının e-posta/telefon/öğrenci no gibi kişisel verileri listeleme sorgusundan açılıyor mu?
- Kuralların kapsadığı her hassas server/admin SDK callable veya HTTP yolunda auth + aktif hesap + rol + ownership denetimi var mı? Admin SDK rules'u atlar.
- İstemciden gelen UID/role/communityId gibi yetki girdilerine güveniliyor mu; IDOR veya block kontrolü atlanıyor mu? Mesaj/teklif/yanıt iki taraflı block denetimi yapıyor mu?
- Callable girdi şeması sınırlandırılmış mı? Hata stack/başka kullanıcı verisi/secret sızdırıyor mu? Harici çağrılarda SSRF, timeout ve yanıt doğrulaması var mı?
- Silme/cleanup kararı transaction'da güncel state ile mi veriliyor? Hesap önce `deleting` oluyor mu? Storage silmesi için durable retry kaydı var mı ve iş başarılı silmeden kaldırılıyor mu?
- `Promise.all` erken reject'i paralel yüklemeler sürerken cleanup başlatıyor mu? Gerekirse `allSettled` ile hepsinin bitişini bekle ve cleanup başarısızlığını kalıcılaştır.
- Cleanup sayfalaması silinen ilk sayfa yüzünden kilitleniyor mu? Sorgu snapshot'ı transaction'da yeniden doğrulanıyor mu? Kota oluşturma/yenileme/yeniden yayınlama yollarının hepsinde transaction ile korunuyor mu?
- Callable export adı birden çok özelliğin API'siyse payload açık ve doğrulanmış mı; export çakışması var mı?
- **Canlı backend bağımlılığı ve deploy önkoşulu**: Diff'te veya incelenen özellikte yeni bir Firestore koleksiyonu, güvenlik kuralı (`firestore.rules`), bileşik indeks (`firestore.indexes.json`) veya Cloud Function/Callable varsa; mobil istemcinin çalışması için backend deploy'unun zorunlu bir önkoşul olduğunu denetle. İnceleme raporunun başına **"Canlı Dağıtım / Backend Bağımlılıkları"** başlığı aç; hangi kuralların, hangi indekslerin (`READY` durumuna geçmesi gereken) ve hangi fonksiyonların deploy edilmesi gerektiğini açıkça listele. "Deploy edilmediği takdirde mobil istemci `PERMISSION_DENIED` veya eksik indeks (`FAILED_PRECONDITION`) hatasıyla karşılaşacaktır" uyarısını raporla.

### Mobil / KMP

- `commonMain`'de Android API/import, `Dispatchers.Main/IO`, Android lifecycle artifact'ı var mı? Lifecycle-aware collection ve platform actual'ları tamam mı?
- iOS/Android `platformModule` gerçek Auth/Firestore impl bağlıyor mu? iOS Koin, Compose lambda dışında mı? Firebase App Check, servisler kurulmadan önce mi?
- Firestore kullanan yeni DTO iOS serializer map ve timestamp/nested decoder'ına eklendi mi?
- **Xcode SPM ve `Package.resolved` kontrolü**: `Package.resolved` diff'inde yalnızca `abseil-cpp-SwiftPM` -> `abseil-cpp-binary` ve `grpc-ios` -> `grpc-binary` değişimi (ve `boringssl` silinmesi) görülüyorsa, bu bir geliştirme kodu değildir; yerel Xcode'un `FIREBASE_SOURCE_FIRESTORE=1` ortam değişkeni olmadan açılmasıyla SPM'in otomatik ürettiği ikili paket çıktısıdır. Projenin resmi kaynak Firestore ve dSYM sembol sözleşmesini (`docs/ios-firestore-symbols.md`) korumak için bu dosya asla commit edilmemeli, revert edilmelidir.
- **Derleme esnasında Git dalı değiştirmeme**: Xcode üzerinde derleme sürerken (özellikle Gradle `embedAndSignAppleFrameworkForXcode` çalışırken) terminalde branch değiştirme (`git checkout`) veya merge yapılmamalıdır; aksi halde Xcode dosya değişimini algılayıp derlemeyi keser (`PhaseScriptExecution failed with a nonzero exit code`).
- UI gizlemesi tek güvenlik kontrolü mü? Deep link/WebView keyfi URL veya güvensiz JS bridge açıyor mu? ATS/certificate kontrolleri gevşetilmiş mi?
- Token/hassas veri düz metin tercihlerde mi? Yeni izin/entitlement dar kapsamlı ve Info.plist açıklaması ekli mi? Prod/staging flavor doğru Firebase projesine mi bağlı?
- iOS picker gerçek implementasyon mu, placeholder mı?

## Doğruluk, mimari ve kullanıcı deneyimi

- İş kuralı repository/UI içine sızmış mı? Repository yalnız veri erişimi; ViewModel iş/UI state; Composable state tüketip event gönderiyor mu?
- DTO → domain null fallback, `Result.Error` için anlaşılır localized UI hata yolu var mı?
- Filtre/arama değişince eski async sonuçlar veya cursor yeni sayfaya karışabilir mi? Request generation ve cancellation korunuyor mu? Sayfalama hatası görünür ve retry edilebilir mi?
- `StateFlow.update {}` kullanımı, lifecycle-aware collection, lazy list stable key ve ortak component kullanımını denetle.
- Kullanıcı metinleri `strings.xml`'de mi; kategori/status/error etiketleri presentation kaynak kimliğine map ediliyor mu? Compose resource formatında yüzde literal'i (`%%`) doğru mu?
- `!!`, zorla cast, boş/null/index sınırları, tekrar submit, loading/error/empty state, yarış ve yeniden deneme koşullarını kontrol et.
- Route/UserRole/NavGraph/home ve logout akışları tutarlı mı? Tema paleti ve mevcut ortak form/profile/card/button bileşenleri kullanılıyor mu?
- Hata olumsuz veya dayanıklılık sınırında ne olur? Örn. Storage/Firestore kısmi başarısızlık, hesap devre dışı, konuşma cleanup ile eşzamanlı yazı.

## Liste performansı ve cache incelemesi

- İlk giriş, hızlı kategori dönüşü, başarılı boş kategori ve sayfalama sonrası geri dönüşü izle. Güncel cache varken ağ/loading tekrarı, yalnız ilk sayfaya geri düşme veya listeyle uyumsuz cursor var mı?
- Lifecycle ve tab effect aynı isteği başlatıyor mu; feed'in içerdiği status için her filtrede fazladan özet çağrısı var mı? Paylaşılan isteğin tüketici iptalinde ve geç dönüşünde davranışını kontrol et.
- Yenileme/özet sonucu profil veya şart kabulü yazmasını geri alabilir mi? Hesap/kampüs değişimi ve yazma sonrası cache invalidation ile sonuç neslini birlikte incele.
- Cache doluyken yenileme ve devam sayfası hatası kullanıcıya gösteriliyor mu; cursor korunarak tekrar denenebiliyor mu? Başarılı boş sonuç ile henüz yüklenmemiş state ayrılıyor mu?

## Mimari ve refactor geçişi

Davranış/güvenlik incelemesinden sonra değişen kodda bakım ve proje kuralları açısından ayrı bir geçiş yap. Derlemenin geçmesi veya kritik bulgu olmaması bu geçişin yerine geçmez.

- UI'daki platform/minimum sürüm seçimi, kullanıcı metni fallback'i ve iş doğrulaması gibi kararların state/ViewModel'de hazırlanıp hazırlanmadığını denetle. Dinamik metin + lokalize fallback gerektiğinde mevcut `UiText` pattern'ini kullan; UI yalnız hazır state'i göstermeli.
- ViewModel'de mevcut state'e bağlı `value = value.copy(...)` atamalarını `update { current -> ... }` kuralıyla karşılaştır. Gerçek bir yarış kanıtı yoksa bunu davranış hatası diye sunma; proje kuralı ve bakım gerekçesini belirt.
- Ortak bileşen fırsatlarını, anlamlı bağımsız UI bölümlerini ve Preview'ın gerçek tema/state ile çalışmasını incele. Sırf fonksiyon uzun diye bölme veya tek kullanım için gereksiz soyutlama önerme.
- Build/flavor dosyalarında etkisiz ifadeleri, yanlışlıkla yinelenmiş DSL satırlarını ve etkilenen kodun derleme uyarılarını incele. Derlemeyi bozmayan artık satırları da uygun düşük önemle raporla. Null kontrolünden sonra gereksiz safe-call gibi temizlikleri yalnız değişen kapsam ve somut bakım faydası varsa belirt.
- Proje kuralı ihlali veya somut bakım maliyeti varsa dosya/satır, gerekçe ve küçük bir düzeltme önerisi ver. Kişisel stil tercihlerini bulguya dönüştürme; mimari borcu güvenlik hatası gibi derecelendirme.

## Bulgulardan türetilen senaryolar

Değişen alana göre [tekrarlayan hata kalıplarının](../../../docs/REPEATED_REVIEW_PATTERNS.md) ilgili bölümlerini (5 Ekim, 11 Ekim, 11 Kasım, 3 Aralık, 6 Aralık, 16 Aralık) oku ve somut tetikleyiciyi kaynak üzerinden izle:

- Yetki ve kota sırası: organizasyon/kaynak bazlı rate-limit yetki doğrulamasından (`requireCommunityManager` vb.) önce tüketilmemeli; aksi halde yetkisiz kullanıcılar hedef kotayı doldurabilir.
- Daraltılmış rol (`staff` / `staffOnlyIds`) izolasyonu: `isActiveOrganizationMember(...)` yerine `hasOrganizationAccess(...)` geçişi `quizSessions` dahil tüm koleksiyonlarda ve hem `firestore.rules` hem `firestore.bounded.rules` içinde doğrulanmalı; istemci yönetici korumaları da `staffOnlyIds` ayrımını taşımalı.
- Sistem çubuğu ve yeni rotalar: karanlık/tam ekran sistem çubuğu görünümü `NavHost` geçişlerinde referans sayacı veya kök state ile korunmalı; `Route.kt`'ye eklenen her rota `AnalyticsScreen` ve `NavGraph` ekran eşlemesine bağlanmalı; boş-durum "göz at" aksiyonu geldiği ekrana `popBackStack()` yapmak yerine gerçek keşif rotasına gitmeli.
- Parse, quiz ve web kapı senkronizasyonu: liste yanıtlarında `Instant::parse` `runCatching` ile korunmalı; quiz soru geçişinde `isSubmittingAnswer` temizlenip bitmiş/iptal oturumlarda gereksiz saat senkronizasyonu yapılmamalı; web panelde `undo` penceresi sunucunun kapı penceresiyle eşleşmeli ve `changed: false` dönüşünde satır yenilenmeli.
- Yeni UID bağlantılı koleksiyon: hesap silme taraması, transaction'da sayaç azaltma ve tekrar silme; özel okumada `disabled`/`deleting` hesabın reddi. Normal ve bounded kurallar kullanılıyorsa ikisini de kontrol et.
- Asenkron okuma/yazma: ilk okuma yeni oy sonrası dönüyor; gün, kullanıcı veya seçilen topluluk değişiyor. İş iptali yanında sonucu uygulamadan önce nesil/sürüm doğrulamasını denetle.
- Zaman: ekran açılış saatini ve gece yarısını açık halde geçiyor; geçmiş taslak başlangıcı değiştirilmeden yayına alınıyor; çok günlük etkinlik başladıktan sonra hâlâ bitmemiş durumda.
- Form/liste: kapağın kaldırılması, görsel hazırlanırken submit, sistem geri tuşu ve öğrenci/yönetici devam sayfası. Kontrolün yeni UI yolunda erişilebilir olduğunu doğrula.
- Zorunlu güncelleme/navigasyon kilidi: Android geri tuşu, iOS geri hareketi, push/deep link, mağazadan dönüş ve lifecycle resume yollarını izle. Flag/minimum sürüm değişince yeniden değerlendirme, timeout/okuma hatası, iptal ve cache davranışını hem ilk açılışta hem kilit ekranında kontrol et; soft ve force update politikalarını birbirine karıştırma.
- Hata/boş sonuç: ağ/izin/decode hatası boş liste veya sıfır sayaca çevrilmemeli. İlk sayfa ve devam sayfası için görünür hata ve yeniden deneme olmalı.
- Rol-kapsam ayrımı, overlay ve form slotları: yalnız `student` rolüne açık callable'larda `!canManage` kontrolü tek başına yetmez (`ROLE_NOT_ALLOWED` ve `enabled: false` kalıcı hata banner'ına dönmemeli; çağrı `access` çözüldükten sonra yapılmalı); `Box` ile üstüne çizilen tam ekran overlay'lerde `.pointerInput(Unit) {}` tap-through koruması olmalı; doğrulama enum'una eklenen her yeni alanın (slot dahil) formda `fieldErrors` gösterimi bulunmalı.

Görsel değişikliğinde [good4-media](../good4-media/SKILL.md) içindeki dönüşüm ve hazırlama kontrollerini uygula. Sorgu/index değişikliğinde deploy sonucunu emülatör testinden çıkarma; etkilenen Firebase backend hedeflerini (kurallar, indeksler, fonksiyonlar ve gerekiyorsa web hosting) engelleyici Kritik/Yüksek bulgu yoksa [good4-firebase-release](../good4-firebase-release/SKILL.md) üzerinden deploy edip canlı hazır olma durumunu doğrula.

## Secret taraması için örnek

```bash
git diff --cached -U0 | grep -nEi 'api[_-]?key|secret|token|password|passwd|private[_-]?key|BEGIN [A-Z ]*PRIVATE|AIza[0-9A-Za-z_-]{20,}|service[_-]?account|client[_-]?secret'
```

Stage edilmiş diff yoksa aynı kontrolü incelemenin diff kapsamına göre staged/unstaged diff üzerinde yap.

## Doğrulama

- Yalnız değişiklikle ilgili mevcut test/derleme komutlarını seç; test/verify kullanıcı tarafından istenmediyse yeni test ekleme veya tüm suite'i gereksiz çalıştırma.
- Firebase kuralları/functions değişikliklerinde uygunsa `npm --prefix firebase/v2 run test:rules` ve `npm --prefix firebase/v2 run test:functions`.
- KMP değişikliğinde ilgili hedefi kullan; ör. `./gradlew :composeApp:compileKotlinIosSimulatorArm64` veya etkilenen Android/common target.
- Bağımlılık değişikliğinde paket kaynağı/sürümünü gözden geçir; Node production bağımlılıkları için uygun olduğunda `npm audit --omit=dev`.
- Çalışmayan/çalıştırılmayan komutları ve kısıtları açıkça yaz. Komutu çalıştırmadıysan başarılı gibi gösterme.
- Güvenlik kuralı değişince mevcut kural testlerini incele; yeni yetki reddi için negatif test eksikliğini bulgu olarak belirt.

## Rapor

Yeni Firestore kuralı, indeksi veya Cloud Function gerektiren mobil/istemci değişikliklerinde, raporun en başında **"Backend / Canlı Dağıtım Bağımlılıkları"** başlığı aç; deploy edilmesi gereken kuralları, `READY` olması gereken bileşik indeksleri ve Cloud Functions fonksiyonlarını listele. Eksik deploy durumunda istemcinin alacağı hatayı (`PERMISSION_DENIED`, `FAILED_PRECONDITION`) açıkça hatırlat.

Önce yalnızca düzeltilmesi gereken bulguları önem sırasıyla yaz:

`[Kritik|Yüksek|Orta|Düşük] dosya:satır — Sorun, gerçekleşme koşulu/etkisi ve uygulanabilir düzeltme.`

Davranış/güvenlik bulgularından sonra varsa “Mimari/refactor” önerilerini aynı dosya/satır kanıtıyla ayrı raporla; commit'i engellememeleri bunları atlamak için gerekçe değildir. Öneri varsa genel “Bulgu yok” yerine “Davranış/güvenlik bulgusu yok; mimari/refactor önerileri var” de.

Sonra base/head, incelenen commitler, kontroller ve sınırlamaları özetle. Her iki geçişte de bulgu yoksa açıkça “Bulgu yok” de ve hangi ana alanları kontrol ettiğini belirt. Düzeltme yapıldıysa neyin düzeltildiğini, doğrulamayı ve kalan önerileri belirt; yalnız review yapıldıysa bulguların henüz uygulanmadığını açıkça yaz. Commit öncesi review ise kullanıcı değişikliklerini, güvenlik bulgularını, diğer bulguları, çalıştırılan kontrolleri ve “commit'e hazır / önce düzelt” kararını ayrı başlıklarla raporla. Kritik/Yüksek bulgu varken commit atma.
