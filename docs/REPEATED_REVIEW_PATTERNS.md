# Tekrarlayan code review hata kalıpları

Bu notlar, 4 ve 5 Ekim 2026 incelemelerinde doğrulanan hata kalıplarından çıkarıldı. Değişen özelliğe uygun bölümü uygulayın. 5 Ekim bulgularının kanıtı ve kapsamı [daily-menu-ratings incelemesinde](code-review-daily-menu-ratings-2026-10-05.md) bulunur.

11 Ekim kupon, okul doğrulama ve panel incelemesinin kapsamı/kanıtı [Can commitleri incelemesinde](code-review-can-2026-10-11.md) bulunur.

## Firestore ve arka plan işleri

- Güvenlik kontrolünü sadece ekranda veya callable girişinde bırakmayın. Her hassas okuma/yazma yolunda hesabın aktifliğini ve gereken rolü sunucuda doğrulayın.
- Firestore transaction dışında alınan snapshot'ı silme/yazma kararında güncel kabul etmeyin. Durumu transaction içinde tekrar okuyup uygunluğu aynı transaction'da doğrulayın.
- Storage veya harici servis temizliğini ana Firestore kaydıyla atomikmiş gibi ele almayın. Kalıcı bir iş kaydı bırakın, başarılı olana kadar tekrar deneyin ve kullanıcıya tamamlanmamış silme için başarı bildirmeyin.
- Sayfalı temizlikte silinen kayıtların sorgu sırasını/cursor'ı kaydırabileceğini hesaba katın. Cursor ile ilerleyin ve boş/bitmiş sayfayı doğru ayırt edin.
- Kota ve eşzamanlı durum geçişlerini ayrı sorgu sayımlarıyla korumayın. Aynı kullanıcı state belgesinde transaction kullanarak oluşturma, yenileme ve yeniden etkinleştirme yollarını seri hale getirin.
- Callable isimleri iki özelliğin ortak API'si olduğunda payload biçimini belirsiz bırakmayın. Şemayı sürümleyin veya açık bir uyarlayıcıda doğrulanmış alanlara göre yönlendirin; aynı export adını iki kere tanımlamayın.

## KMP ve Compose

- Firebase App Check sağlayıcısını Firebase servisleri ilk kez oluşturulmadan önce kurun; platform başlatma kodunu `Application`/uygulama girişinde ve Compose lambda dışında tutun.
- Aynı isimli native bridge'leri farklı özellikler için paylaşmayın. Ortak paketlerde bridge ve arayüz adlarını özellik kapsamına göre ayırın.
- `commonMain` Android API'si veya platform dispatcher'ı kullanmamalı. UI `StateFlow` değerlerini lifecycle-aware collection ile okumalı; iş state'i ve doğrulama ViewModel'de kalmalı.
- Kullanıcıya görünen metinleri Compose kaynaklarına koyun. Repository/API katmanında ham kodları UI metni gibi taşımayın; ekranda lokalize hata sunun.

## Güvenlik ve dal entegrasyonu

- Dal birleştirmeden önce gerçek dal referansını ve merge-base'i doğrulayın. Eski/atasal dal yeni değişiklik getirmeyebilir; App Check gibi istenen özelliğin gerçekten hangi ref'te olduğunu dosya ve commit üzerinden kanıtlayın.
- Aynı FCM cihaz token'ı birden fazla kayıt biçiminde bulunabiliyorsa gönderimi token'a göre tekilleştirin; cihaz bazlı tercih ve sahiplik kontrollerini koruyun.
- App Check kodunun eklenmesi enforcement'ın açıldığı anlamına gelmez. Enforcement, Console ayarı ve canlı token doğrulaması ayrı ve açıkça doğrulanmalıdır.

## 5 Ekim: veri yaşam döngüsü

- Yeni UID bağlantılı koleksiyon veya alt koleksiyon eklendiğinde hesap silme kapsamını aynı değişiklikte izle. Oy belge kimliğinde UID bulunması da kişisel bağlantıdır; yalnız `userId` alanını aramak yeterli değildir.
- Hesap `deleting` olduktan sonra bağlı veriyi cursor ile tara. Oy/kayıt silinmesi ve bağlı sayacın azaltılması aynı transaction'da mevcut kayıt doğrulanarak yapılmalı; tekrar silme sayacı ikinci kez azaltmamalı.
- Geçerli token, aktif hesap anlamına gelmez. Kişisel okumada `disabled`/`deleting` durumları reddedilmeli; genel sayaçların okuma politikası ayrıca korunmalı. Alternatif rules dosyaları varsa sözleşmenin ikisinde de karşılığını kontrol et.

## 5 Ekim: asenkron state ve zaman

- İlk okuma yeni yazma sonrası dönebilir. Sonucu uygulamadan istek neslini, kullanıcıyı, gün/öğün veya seçilen topluluğu ve gerekiyorsa yazma sürümünü doğrula. Job iptali tek başına bütün geç dönmeleri önlemez; `CancellationException`'ı yutma.
- Gece yarısında önceki günün ekranından gönderilen oy yeni güne yazılmamalı. İstek gösterilen tarihi taşımalı ve sunucu özellik için geçerli zaman dilimiyle doğrulamalı. Eski istemci uyumluluğuna açıkça karar ver.
- Zamana bağlı buton yalnız composition anında saati okumamalı. Sayfa açıkken açılış saati/gün değişimini ve lifecycle dönüşünü güncelle; sunucu/ViewModel doğrulamasını görsel buton durumuna bırakma.
- Taslaktan yayına geçişte başlangıç alanı değişmese de geçmiş tarih kontrolünü çalıştır. Devam eden yayınlanmış etkinliğin değişmeyen başlangıçla düzenlenmesini bu kuraldan ayır. Çok günlük etkinlik keşfi başlangıçtan sonra da görünmeli; sorgu bitiş tarihini kapsamalı.

## 5 Ekim: form ve liste sözleşmeleri

- Güncellemede alanın gönderilmemesi, boş gönderilmesi ve yeni değer gönderilmesi farklı niyetler olabilir. Kapak kaldırmada boş `imageUrl` sunucuya ulaşmalı; repository'nin boş alanları atlaması mevcut kapağı yanlışlıkla korumamalı.
- Yeni UI düzeninde ilk sayfa ve devam sayfasını her rol için izle. Öğrenci butonunun yalnız yönetici ekranına taşınması sessiz bir erişim regresyonudur. Yeni sayfanın kayıt/katılımcı gözlemleri de başlamalı.
- Form alanları, doğrulama ve pending görsel iş state'inde kalmalı. Sistem geri tuşu ile üst kapatma aynı kaydedilmemiş-değişiklik davranışını kullanmalı. ViewModel state'ini süreç öldürülmesinden sonra kalıcı kurtarma gibi anlatma.
- Yalnız başarılı boş sorgu boş liste/sıfır sayaçtır. Ağ, yetki, decode ve hazır olmayan index hatalarını boş sonuca çevirme. Belge bulunamadı sonucu gerçekten yokluğu temsil ediyorsa ayrı ele al. UI yükleniyor/boş/hata durumlarını kaynak metniyle ayırmalı; hatada yeniden deneme olmalı.

## 5 Ekim: görsel hazırlama

- JPEG'e yeniden kodlama EXIF yön bilgisini kaldırır; decode zaten uygulamıyorsa dönüş/aynayı piksele aktar. Büyük fotoğrafı hedefe göre örnekle ve geçici kaynakları bırak.
- Fotoğraf seçimi sonrası hazırlama tamamlanmadan submit, payload'ın görselsiz kaydedilmesine yol açabilir. Hazırlama/yükleme durumlarını ayır; ilgili kayıt aksiyonunu ve submit yolunu koru.
- Sonradan biten eski seçim yeni seçimi veya kaldırmayı geri almamalı. Seçim nesli ve iptali kontrol et. Galeri/EXIF davranışını yalnız derleme ile doğrulanmış sayma.

## 5 Ekim: yayın ve hazır olma

- Composite index deploy'unun başarılı olması index'in kullanıma hazır olması değildir. Yeni sorguyu kullanan istemci yayınından önce canlı index `READY` olmalı; emülatör index ihtiyacını doğrulamaz.
- 5 Ekim cihaz logunda `events where status==published and endsAt>=...` sorgusu index `CREATING` iken `FAILED_PRECONDITION` verdi. Bu durum “etkinlik yok” diye gösterilmemeli; index hazırlandıktan sonra yeniden deneme sorguyu yenilemeli.
- Deploy'u açık proje ID'siyle yap, ortak servis değişikliklerinin etkilediği exports'ı birlikte kapsa ve her hedefin sonucunu kontrol et. Alternatif rules dosyası aktif `firebase.json` kaynağı değilse yayınlanmış sayılmaz. Backend deploy, mobil uygulama build/mağaza yayını değildir.

## 11 Ekim: kupon, başvuru ve teslimat sözleşmeleri

- Kısa kod gibi tekrar kullanılan belge kimliğinde, cleanup sorgusundan sonra kayıt başka kullanıcıya atanabilir. Transaction içinde güncel sahipliği yeniden doğrula. Hesap silmede yalnız `studentId` gibi owner alanlarını değil `redeemedBy` gibi actor alanlarını ve UID içeren kota anahtarlarını da izle; alıcı/genel ortak kotayı sıfırlamak hesap silerek limit aşılmasına yol açar.
- Harici posta isteğinde timeout/transport/5xx, teslim edilmediğinin kanıtı değildir. Kesin reddi belirsiz kabulden ayır; yalnız kanıtlı reddin teslim kotasını geri ver. Geri verilmeyen ayrı deneme limiti bütün callable alias'larında ortak olmalı; kota iadesi servis kesintisinde sınırsız sağlayıcı/Firestore isteği açmamalı.
- Gönderim reservation'ı iptal/disconnect sırasında da kullanılacaksa kendi pencere ve sayaç değerlerini saklamalı. Yeni saat penceresindeki ilk gönderimi iptal ederken eski saatin `sendCount` değerini artırmak, tek isteği yeni pencereye geçmiş limit olarak taşır. Sonuç yazımı ve iptal aynı reservation sözleşmesini kullanmalı; eski kayıt fallback'i pencere eşitliğini kontrol etmelidir.
- Profilsiz başvuru hesabında Firestore aktif-hesap kontrolü yeterli değildir. Gönderimde güncel Firebase Auth `disabled`, onayda hedef hesabın varlığı/aktifliği kontrol edilir. Başvuruyu reddetmek devre dışı/silinmiş hedef için mümkün kalmalı. SDK'nın varsayılan token doğrulamasıyla emulator'daki ek kontrolleri production aktiflik kanıtı olarak eşitleme.
- Yönetici onay kuyruğunda `limit` tek başına erişilebilirlik sağlamaz. Sunucuda sıralama, bütün sıralama alanlarını içeren cursor ve UI devam düğmesi birlikte gerekir; eşit timestamp, sınır belgesinin onaylanması/silinmesi ve son sayfa senaryolarını izle. Admin SDK sorgusunda filtre/sıralamayı cursor sınırından önce kur. Bağımsız işletme seçicisi kendi bounded sayfalarını taşımalı; her kupon devam sayfasında bütün işletmeleri yeniden indirme.
- Sınırlı geçmişten çıkarılan sayaç gerçek toplam değildir. Tam bir aggregate/summary yoksa metin yüklenen kayıtları açıkça ifade etmeli. Süresi dolmuş kuponları yalnız istemcide elemek yıllar içinde okuma biriktirir; server zaman filtresi ve gereken index'i birlikte ele al, çok sayıda henüz bitmemiş kayıt kalıyorsa bu sınırı raporla.
- Nesil kontrolü başarıyla sınırlı kalamaz: eski hata, cursor veya `finally` loading güncellemesi de yeni sekmeyi bozabilir. Aynı UID'ye yeniden giriş ve A→B→A dönüşü yeni nesildir. Yeni refresh loading sahipliğini devralmalı; yazma sonrası refresh yazmadan önce başlayan istekle tekilleştirilmemeli.
- Yeni kupon/başka içerik türünün block kontrolünü ilk liste, featured liste, anlık bloklama ve doğrudan seçimde izle. Yeni bağımsız koleksiyonun hatası çalışan komşu feed'i kapatmamalı; kendi lokalize hata/retry state'ini taşımalı.
- Doğrulama proof'i sheet açılmadan önce yüklenirse, yalnız proof değişimini izleyen effect devam akışını çalıştırmaz. Pending intent/sheet görünürlüğünü de değerlendir. Gece yarısı etiketi kart başına `remember` ile sabitlenmez; tek canlı saat ve lifecycle resume kullanılır.
- Yeni kod biçimini bütün tüketicilere yayarken mevcut geçerli kodların TTL boyunca giriş/normalizasyon/route sözleşmesini koru. Sunucu eski harfli kodu kabul ederken web input'unun harfleri silmesi sessiz uyumluluk kırılmasıdır.
- Production'a bağlı yeni debug scheme/config, minimum sürüm kontrolüne gireceği için güncel uygulama sürümünü taşımalıdır. Paylaşılan kurulum betiğinde geliştiriciye ait mutlak checkout yolu ve varsayılan cihaz kimliği kullanılmaz; kaynak/çıktı ortamı doğrulanır, hedef cihaz açık girdidir. Emülatör testinde güvenlik sınırı tek bir geliştirici portu değil yerel host + açık demo proje olmalıdır.

## 11 Kasım: Canlı backend bağımlılıkları ve Xcode SPM sözleşmeleri

- **Yeni Firestore Koleksiyonu, Kural ve İndeks Bağımlılıkları:** Mobil istemciye yeni bir veri kaynağı veya özellik eklendiğinde (ör. Kampüs Etkinlikleri `campusEvents`), istemci kodunun doğru yazılması yetmez. `firestore.rules`, `firestore.indexes.json` ve ilgili Cloud Functions fonksiyonları canlı Firebase projesine (`good4tr-v2`) deploy edilmeden mobil uygulama `PERMISSION_DENIED` veya indeks eksikliği (`FAILED_PRECONDITION`) hatası alarak kullanıcıya "yüklenemedi" hatası verir. Code review ve commit öncesi kontrollerde bu backend deploy gereksinimi raporda açık bir operasyonel önkoşul olarak belirtilmelidir.
- **`Package.resolved` Otomatik Çözümleme Tuzağı:** Yerel Xcode veya `xcodebuild`, ortamda `FIREBASE_SOURCE_FIRESTORE=1` tanımlı olmadan açıldığında Firebase'in resmi binary paketlerini çeker ve `Package.resolved` dosyasını otomatik olarak (`abseil-cpp-binary`, `grpc-binary`) değiştirip `boringssl`'i siler. Bu diff yanıltıcıdır; projede dSYM sembol eksikliğini önlemek için kullanılan kaynak kod derleme sözleşmesini (`docs/ios-firestore-symbols.md`) bozar. Asla commit edilmemeli, `git checkout` / `git restore` ile geri alınmalıdır.
- **Xcode Derlemesi Sırasında Git İşlemleri:** Xcode arka planda derleme yaparken (özellikle Gradle `embedAndSignAppleFrameworkForXcode` çalışırken) terminalde branch checkout/merge yapıldığında Gradle süreci iptal edilir (`client disconnection detected`) ve `PhaseScriptExecution failed with a nonzero exit code` hatası oluşur. Derleme bitene kadar dosya sistemi ve git dalı stabil tutulmalıdır.

## 3 Aralık: panel bütçesi ve kapı penceresi

- Yeni panel işlemi eklerken her callable'ın `limitRequest` grubunu ve dakikalık bütçesini kontrol et. Açılış, liste ve detay aynı küçük grubu (ör. `panel`, 6/dk) paylaşıyorsa her işlem sonrası "listeyi + sayaçları yeniden çek" deseni birkaç tıklamada `resource-exhausted` üretir; sayfalı dışa aktarma da yarıda kalır. İş yükü olan okumaları ayrı gruba al, dışa aktarmada sınırlı büyük sayfa kullan, yazma sonrası sayaçları yerelde güncelle.
- Kanıt gerektirmeyen yazma yollarında (elle giriş, yönetici onayı) zaman ve durum sınırı istemcide değil sunucuda olmalı. Katılım kaydı etkinlik başlangıcından kısa süre önce açılıp bitişten kısa süre sonra kapanmalı; pencere dışı reddi için negatif test ekle ve web/mobil düğmesini aynı pencereye bağla.
- Tekrar denenebilen bildirim/duyuru çağrısında idempotency kimliği tıklama başına değil işlem başına üretilmeli; zaman aşımı sonrası tekrar deneme aynı kimliği kullanmalı.

## 6 Aralık: yetki-kota sırası, rol izolasyonu, sistem çubuğu ve ekran geçişleri

- **Yetki kontrolü, paylaşılan rate-limit kotasından önce gelmeli:** Organizasyon veya hedef kaynak bazlı rate-limit (`staffInvites:${organizationId}` gibi) yetki doğrulamasından (`requireCommunityManager` vb.) önce çalıştırılmamalı; aksi halde yetkisiz kullanıcılar başarısız çağrılarla hedef topluluğun kotasını tüketebilir.
- **Daraltılmış rol (`staff` / `staffOnlyIds`) izolasyonunu tüm kurallarda ve istemci korumalarında doğrula:** Yeni sınırlı rol eklendiğinde `isActiveOrganizationMember(...)` yerine `hasOrganizationAccess(...)` geçişi `quizSessions` dahil tüm koleksiyonlarda ve hem `firestore.rules` hem `firestore.bounded.rules` içinde eksiksiz uygulanmalı; istemci tarafı yönetici korumaları (`requireManager`, ViewModel `change` vb.) da `staffOnlyIds` ayrımını taşımalı.
- **Sistem çubuğu görünümünü ekran bazlı tekil `DisposableEffect` ile yönetme:** `NavHost` geçişinde yeni ekran composition'a girerken önceki ekranın `onDispose` bloğu eski `previous` durumunu geri yükleyip karanlık modda status bar ikonlarını bozabilir. Referans sayacı kullan veya tek kök `LaunchedEffect(isDarkMode)` ile yönet.
- **Yeni rota eklerken analytics takibi ve boş-durum hedefini unutma:** `Route.kt`'ye eklenen her rota aynı değişiklikte `AnalyticsScreen` ve `NavGraph` ekran eşlemesine eklenmeli; boş durumdaki "göz at / keşfet" aksiyonu geldiği ekrana `popBackStack()` yapmak yerine gerçek keşif rotasına yönlendirmeli.
- **Zamanlı akışlar, tarih parse ve panel geri alma senkronizasyonu:** Liste/API parse katmanında `Instant::parse` `runCatching` ile korunmalı (tek bozuk kayıt tüm listeyi düşürmemeli); quiz gibi soru geçişli ekranlarda yeni soruya geçerken `isSubmittingAnswer` temizlenip eski sorunun geç dönen yanıtı yok sayılmalı ve `finished`/`cancelled` oturumda gereksiz saat senkronizasyonu yapılmamalı; web panelde `undo` penceresi sunucunun kapı penceresiyle (`doorOpen`) eşleşmeli, `changed: false` durumunda liste yenilenmeli ve organizasyon değişiminde hook state'i sıfırlanıp stale-response koruması uygulanmalı.
- **Yeni ekranlarda kaynak/key/@Preview disiplini:** `LazyRow`/`LazyColumn` `items(...)` çağrılarında `key` belirtilmeli, süre ekleri ve sabit etiketler `strings.xml` üzerinden alınmalı (`Res.string.time_second_suffix` vb.), önemli yeni ekranlarda `@Preview` unutulmamalı.

## 16 Aralık: rol-kapsam ayrımı, overlay dokunma sızıntısı, form slot hatası ve görsel dışa aktarım

- **Kaynak bazlı erişim (`canManage`) global kullanıcı rolü (`student`) değildir:** Sunucuda yalnız `student` rolüne açık callable'lar (`getMyRunCard` vb.) istemcide yalnız `!canManage` kontrolüyle çağrıldığında, başka bir topluluğun yöneticisi veya admin/işletme hesabı o topluluğu açtığında `ROLE_NOT_ALLOWED` alır ve ekranda kalıcı hata banner'ı görür. İstemci çağrıyı erişim (`access`) çözüldükten sonra yapmalı, `ROLE_NOT_ALLOWED` dönüşünü ve sunucunun `enabled: false` yanıtını yeniden denenebilir yükleme hatası gibi değil özelliğin kapalı/uygulanamaz durumu olarak ele almalıdır.
- **Tam ekran `Box` overlay'lerinde tap-through koruması zorunludur:** `NavHost` rotası yerine mevcut sayfanın üstüne `Box` ile çizilen tam ekran katmanlar (`RunCardPage`, `CampusCatsApp` vb.) kök `Box` üzerinde `.pointerInput(Unit) {}` (veya eşdeğer dokunma yakalayıcı) olmadan başlık ve boş padding alanlarındaki dokunuşları alttaki ekrana geçirir; her tam ekran overlay hem dokunma yalıtımı hem geri tuşu (`BackHandler`) taşımalıdır.
- **Form doğrulama enum'una eklenen her alanın UI'da hata yuvası olmalı:** `EventField` gibi bir doğrulama haritasına yeni alan eklendiğinde (özellikle alan forma opsiyonel composable slot olarak geçiliyorsa, ör. `stickerRow`), ilgili satırın altında `fieldErrors[...]` gösterimi unutulmamalıdır; aksi halde çoklu hata durumunda üst banner toplam sayı verirken hatalı satır vurgusuz kalır.
- **Android görsel dışa aktarımında main thread ve geçici `HARDWARE` kopyası:** `GraphicsLayer.toImageBitmap()` Android 8+'ta `HARDWARE` bitmap döndürebilir. `ARGB_8888` kopyalama, PNG sıkıştırma ve dosya/MediaStore yazımı `Dispatchers.Main` üzerinde yapılmamalı, arka plan iş parçacığına alınmalı; `copy(...)` null dönüşüne karşı korunmalı ve yeni oluşturulan geçici kopya `finally` bloğunda `recycle()` edilmelidir (`startActivity` ve UI callback'leri ana iş parçacığına post edilir).
