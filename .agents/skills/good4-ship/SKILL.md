---
name: good4-ship
description: >-
  Remote'taki son değişiklikleri alır, paralel ajanlarla good4-code-review ve
  mağaza sürüm notlarını hazırlar, çıkan tüm bulguları ve güvenli
  mimari/refactor önerilerini düzeltir, onay alarak Android/iOS versionName,
  MARKETING_VERSION ve build numaralarını yükseltir, onaydan sonra main'e
  pushlayıp master'a merge eder ve Play Console + App Store Connect taslak
  sürümlerini oluşturur. Kullanıcı /good4-ship veya uçtan uca
  incele-düzelt-sürümle-merge-taslak istediğinde kullan.
---

# Good4 Ship (Pull → Parallel Review & Notes → Fix → Bump → Approve → Merge → Store Drafts)

Bu skill, Good4 V2'de tekrarlanan yayın/senkronizasyon akışını tek komutta ve **paralel subagent'larla** hızlı biçimde orkestre eder. Mevcut proje kurallarını tekrarlamaz; [AGENTS.md](../../../AGENTS.md), [good4-code-review](../good4-code-review/SKILL.md), [good4-architecture](../good4-architecture/SKILL.md) ve gerektiğinde [good4-firebase-release](../good4-firebase-release/SKILL.md) rehberlerini doğrudan uygular.

## Güvenlik ve Durma Kuralları

- `master` dalına yapılan her push hem [.github/workflows/android-release.yml](../../../.github/workflows/android-release.yml) akışını (Google Play `internal` kanalına **taslak / `status: draft`** sürüm + `distribution/whatsnew` sürüm notları), hem [.github/workflows/ios-draft-release.yml](../../../.github/workflows/ios-draft-release.yml) akışını (App Store Connect API v1 ile taslak sürüm + `distribution/ios/whatsnew-tr.txt` + Xcode Cloud durum sorgusu), hem de **Xcode Cloud** iOS derlemesini tetikler. **Faz 4'te kullanıcı açık onay vermeden** `git commit`, `git push` veya `git merge` çalıştırma.
- Google Play Console ve App Store Connect'te **yalnızca taslak (draft) sürüm oluştur ve sürüm notlarını kaydet**; asla "İncelemeye Gönder / Submit for Review / Rollout" butonuna basma.
- Kullanıcının önceden var olan yerel değişikliklerini koru; asla geri alma, izinsiz stage etme veya `git add -A` kullanma.
- Xcode üzerinde aktif derleme sürerken dal değiştirme (`git checkout`) veya merge yapma.
- `Package.resolved` diff'inde yalnızca ikili paket kayması (`abseil-cpp-binary` / `grpc-binary`) varsa bunu commit kapsamına alma, revert et. `* 2.*` Finder kopyalarını, keystore, `local.properties`, `.env*`, `google-services*.json` ve `GoogleService-Info*.plist` dosyalarını stage etme.

## Faz 0 — Ön Kontrol ve Remote Senkronizasyon

1. Çalışma ağacını ve dal durumunu kontrol et:
   ```bash
   git status --short
   git branch --show-current
   ```
   - Aktif dal `main` değilse veya tracked çakışma riski varsa dur ve kullanıcıya sor.
2. Remote'u ve etiketleri güncelle:
   ```bash
   git fetch origin --tags --force
   git pull --ff-only origin main
   ```
   - Fast-forward başarısız olursa otomatik rebase/merge yapma, dur ve kullanıcıya sor.
3. Bir önceki `/good4-ship` checkpoint'ini (`ship/last` etiketi → `.git/good4-ship-state.json` → `merge-base origin/master` sırasıyla) oku ve incelenecek commit aralığını belirle:
   ```bash
   node .agents/skills/good4-ship/scripts/checkpoint.mjs read
   ```
   - Çıktıdaki `baseSha..headSha` aralığı (`git log --oneline BASE_SHA..HEAD_SHA`, `git diff --stat BASE_SHA HEAD_SHA`, `git diff BASE_SHA HEAD_SHA`) ana inceleme kapsamıdır.
   - `commitCount == 0` ise ve yerel çalışma ağacında da incelenecek değişiklik yoksa kullanıcıya *"Son checkpoint (`ship/last`) sonrası yeni commit yok"* bilgisini ver ve dur.

## Faz 1 — Paralel Kod İncelemesi ve Mağaza Sürüm Notu Hazırlığı

Hız kazanmak için aşağıdaki iki bağımsız read-only görevi `invoke_subagent` (`TypeName: "research"`) ile **aynı turda paralel** başlat:

1. **Subagent A — `Code Review Specialist` (`research`):**
   - [good4-code-review](../good4-code-review/SKILL.md), `AGENTS.md`, `good4-architecture` ve `docs/REPEATED_REVIEW_PATTERNS.md` kurallarına göre `BASE_SHA..HEAD_SHA` (ve varsa yerel diff) kapsamını eksiksiz inceler.
   - Tüm davranış/güvenlik bulgularını (`Kritik | Yüksek | Orta | Düşük`), güvenli mimari/refactor önerilerini ve varsa **"Backend / Canlı Dağıtım Bağımlılıkları"** başlığını dosya:satır kanıtıyla döner.
2. **Subagent B — `Store Release Notes Specialist` (`research`):**
   - Aynı commit aralığı ve diff'ten kullanıcıya yönelik Türkçe (gerekiyorsa İngilizce) mağaza sürüm notlarını hazırlar:
     - **Google Play Console ("Bu sürümdeki yenilikler"):** En fazla 500 karakter, net ve kullanıcı odaklı.
     - **App Store Connect ("Bu Sürümdeki Yenilikler"):** Kullanıcı odaklı, Good4 marka yazım kurallarına uygun (`Good4'u`, `Good4'un`, `Good4'a`, `Good4'da`).
   - Yeni izin, gizlilik veya mağaza uyumluluğu gerektiren bir değişiklik varsa kısa uyarı notu ekler.

İki subagent döndüğünde tüm bulguları ve hazırlanan taslak sürüm notlarını kısa bir ara mesajla göster; düzeltme yetkisi zaten verildiği için Faz 2'ye geçmeden tekrar onay isteme.

## Faz 2 — Tüm Bulguları Düzeltme, Skill Güncelleme ve Paralel Doğrulama

1. Çıkan **tüm** davranış/güvenlik bulgularını ve kapsam içi güvenli mimari/refactor önerilerini uygula. Kapsam dışı büyük yeniden yazım veya canlı veri değişikliğine taşma.
2. İncelemede kanıtlanan ve mevcut rehberde eksik kalan tekrar kullanılabilir bir hata kalıbı varsa, `good4-code-review` içindeki yetki kapsamında ilgili `.agents/skills/*` ve `docs/REPEATED_REVIEW_PATTERNS.md` kaydını güncelle.
3. Etkilenen bağımsız doğrulamaları mümkün olduğunca **paralel** çalıştır (ortak Gradle/Xcode kilitlerini çakıştırmadan):
   - KMP / Android değişikliklerinde ilgili Gradle derleme/test hedefleri.
   - Firebase kuralları veya functions değişikliklerinde `npm --prefix firebase/v2 run test:rules` ve `npm --prefix firebase/v2 run test:functions`.
   - Çalışmayan veya çalıştırılamayan komutları (ör. Windows ortamında `xcodebuild`) açıkça not et.
4. İncelenen diff'te Cloud Functions, Firestore/Storage kuralları, `firestore.indexes.json` veya `firebase/v2/web` değişikliği varsa ve engelleyici Kritik/Yüksek bulgu kalmadıysa [good4-firebase-release](../good4-firebase-release/SKILL.md) ile etkilenen hedefleri açık `--project` belirterek deploy et ve canlı hazır olma durumunu (`READY` indeksler, yayınlanan fonksiyonlar) doğrula.
5. Son diff'i tekrar gözden geçir; kalan Kritik/Yüksek bulgu olmadığından emin ol.

## Faz 3 — Android ve iOS Sürüm & Build Numaralarını Yükseltme

1. Önce mevcut sürüm ve build numaralarını dosya değiştirmeden oku:
   ```bash
   node .agents/skills/good4-ship/scripts/bump-versions.mjs --dry-run
   ```
2. Kullanıcıdan `versionName` (Android) ve `MARKETING_VERSION` (iOS) için **açık onay / seçim** al (ör. `ask_question` ile):
   - Mevcut sürüm kalsın (yalnızca build numaraları `+1`),
   - Patch artır (`X.Y.(Z+1)` — `--bump-patch`),
   - Minor artır (`X.(Y+1).0` — `--bump-minor`),
   - Özel sürüm gir (`--version X.Y.Z`).
3. Kullanıcının onayladığı seçeneğe göre yardımcı betiği çalıştır:
   ```bash
   # Yalnızca build numaraları +1:
   node .agents/skills/good4-ship/scripts/bump-versions.mjs

   # Build numaraları +1 ve patch sürüm artışı:
   node .agents/skills/good4-ship/scripts/bump-versions.mjs --bump-patch

   # Build numaraları +1 ve açık sürüm numarası:
   node .agents/skills/good4-ship/scripts/bump-versions.mjs --version <X.Y.Z>
   ```
   - `composeApp/build.gradle.kts` → `versionCode` (`.orElse(N)` → `N+1`) ve onaylandıysa `versionName`
   - `iosApp/iosApp.xcodeproj/project.pbxproj` → tüm konfigürasyonlardaki `CURRENT_PROJECT_VERSION` (`M` → `M+1`) ve onaylandıysa `MARKETING_VERSION`
4. Değişikliği doğrula:
   ```bash
   git diff -- composeApp/build.gradle.kts iosApp/iosApp.xcodeproj/project.pbxproj
   ```
   Yalnızca beklenen Android satırlarının ve tüm iOS konfigürasyon satırlarının tutarlı biçimde güncellendiğini teyit et.

## Faz 4 — Merge ve Taslak Sürüm Öncesi Onay Kapısı

`git commit`, `git push`, `git merge` veya mağaza paneli işlemleri çalıştırmadan önce dur ve kullanıcıya tek bir özette şunları sunup **açık onay** iste:

- **Alınan / incelenen kapsam:** `BASE_SHA..HEAD_SHA` ve commit listesi.
- **Düzeltilen bulgular & iyileştirmeler:** Uygulanan tüm davranış/güvenlik düzeltmeleri, mimari/refactor değişiklikleri ve güncellenen skill'ler.
- **Doğrulama & Firebase deploy:** Çalıştırılan test/derleme/deploy komutları ve sonuçları (varsa ortam kısıtları).
- **Yeni sürüm ve build numaraları:** `versionName / MARKETING_VERSION` durumu ve `Android N -> N+1`, `iOS M -> M+1`.
- **Hazırlanan mağaza sürüm notları:** Google Play Console ve App Store Connect için taslak "Yenilikler" metinleri.
- **Stage edilecek dosyalar ve önerilen commit mesajı:** Mevcut repo stiline uygun (ör. `fix(<alan>): <özet> (Android N+1, iOS M+1)` veya `chore(release): bump mobile versions to X.Y.Z (Android N+1, iOS M+1)`).
- **Yayın uyarısı:** `master` push'unun hem Google Play `internal` kanalına **taslak (`status: draft`)** AAB yükleyen `android-release.yml` workflow'unu hem de **Xcode Cloud** iOS build akışını tetikleyeceği ve ardından panellerde taslak sürümlerin hazırlanacağı.

## Faz 5 — Sürüm Notlarını Yazma, Commit, `main` Push ve `master` Merge & Push

Kullanıcı onay verdikten sonra sırayla uygula:

1. Onaylanan mağaza sürüm notlarını repo dosyalarına yaz:
   - `distribution/whatsnew/whatsnew-tr-TR` (Google Play — en fazla 500 karakter)
   - `distribution/ios/whatsnew-tr.txt` (App Store Connect)
2. Yalnızca onaylanan dosyaları (sürüm notu dosyaları dahil) açık yollarıyla `git add` ile stage et.
3. Staged diff üzerinde son secret ve dosya kontrolünü yap:
   ```bash
   git diff --cached --stat
   ```
4. `main` üzerinde commit at ve pushla:
   ```bash
   git commit -m "<onaylanan-mesaj>"
   git push origin main
   ```
5. `master` dalını güncelle, `main`'i merge et ve pushla:
   ```bash
   git fetch origin master
   git checkout master
   git pull --ff-only origin master
   git merge --no-ff main -m "Merge branch 'main' into master"
   git push origin master
   ```
   - Merge conflict veya `--ff-only` hatası çıkarsa zorlama; durumu kullanıcıya raporla.
6. Çalışma dalını tekrar `main`'e döndür ve son yayınlanan commit'i checkpoint olarak kaydet (yerel `.git/good4-ship-state.json` + remote `ship/last` etiketi):
   ```bash
   git checkout main
   node .agents/skills/good4-ship/scripts/checkpoint.mjs save --main-sha <MAIN_SHA> --master-sha <MASTER_SHA> --version <X.Y.Z> --android <N+1> --ios <M+1> --push-tag
   ```

## Faz 6 — Tarayıcısız API Takibi (Google Play Console, App Store Connect & Xcode Cloud)

`master` push'u tamamlandıktan sonra mağaza taslak sürüm workflow'larını **tarayıcı açmadan**, doğrudan GitHub CLI (`gh`) ile paralel takip et:

1. **Google Play Console (`android-release.yml`):**
   - `gh run list --workflow=android-release.yml --limit 1 --json databaseId,status,conclusion,url` ile `status: draft` + `distribution/whatsnew` yüklemesinin başladığını/sonucunu doğrula.
2. **App Store Connect & Xcode Cloud (`ios-draft-release.yml`):**
   - `gh run list --workflow=ios-draft-release.yml --limit 1 --json databaseId,status,conclusion,url` ile App Store Connect API v1 (`asc-draft-release.mjs`) çalışmasının sonucunu doğrula (yaklaşık 10–20 sn sürer; bittiğinde `gh run view <id> --log` ile `PREPARE_FOR_SUBMISSION` taslağı, `whatsNew` güncellemesi ve Xcode Cloud son build durumunu oku).
   - Eğer `ASC_API_KEY_*` GitHub Secrets henüz tanımlanmadığı için uyarı verildiyse bunu kullanıcıya açıkça bildir; kullanıcı açıkça isterse yalnızca bu durumda `browser` subagent fallback'ini öner.
   - Xcode Cloud build'i tamamlandıktan sonra yeni build'i taslak sürüme otomatik bağlamak için `gh workflow run ios-draft-release.yml -f attach_build=true` çalıştırılabileceğini not et.

Final özetinde `main` commit SHA'sı, `master` merge commit SHA'sı, `ship/last` checkpoint bilgisi, yeni Android/iOS sürüm & build numaraları, `android-release.yml` ve `ios-draft-release.yml` run linkleri ile App Store Connect / Xcode Cloud durumunu birlikte raporla.
