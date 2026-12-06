# Good4 Xcode Cloud Kurulum ve Bağlantı Rehberi

Bu belge, Good4 Kotlin Multiplatform (KMP) iOS uygulamasının **Xcode Cloud** üzerinde otomatik derlenmesi, arşivlenmesi ve TestFlight / App Store dağıtımına bağlanması için gereken tüm adımları ve yapılandırmaları içerir.

---

## 1. Mimari ve Hazırlıklar

Xcode Cloud standart sanal makineleri (macOS runners) varsayılan olarak **Java (JDK)** içermez. Good4 projesi Kotlin Multiplatform ve Compose Multiplatform kullandığından, iOS arşivleme sırasında Gradle (`embedAndSignAppleFrameworkForXcode`) çalıştırılır.

Bu durum için projede şu altyapı hazırlanmıştır:
1. **`ci_scripts/ci_post_clone.sh`**:
   - Xcode Cloud runner'ında OpenJDK 17'yi otomatik olarak Adoptium üzerinden indirir ve yapılandırır.
   - Gradle için `JAVA_HOME` ve `~/.gradle/gradle.properties` ayarlarını yapar.
   - `./gradlew :composeApp:compileKotlinIosArm64` ile Kotlin derleyicisini önceden ısıtır.
   - SPM paketleri için runner kısıtlarını sıfırlar; paket çözümlemesi Xcode Cloud'un kendi yerel Archive adımı tarafından yönetilir.
2. **`ci_scripts/ci_pre_xcodebuild.sh`**:
   - Gizli olan `GoogleService-Info-Prod.plist` dosyasını Xcode Cloud ortam değişkenindeki (`GOOGLE_SERVICE_INFO_PROD_BASE64`) base64 verisinden üretir.
   - `iosApp/iosApp.xcodeproj/project.pbxproj` içindeki `CURRENT_PROJECT_VERSION` değerini `CI_BUILD_NUMBER` ile dinamik olarak artırır.
3. **`ci_scripts/ci_post_xcodebuild.sh`**:
   - **Apple Xcode Cloud Unicode (NFC/NFD) imza bug'ı koruması**: Apple Developer hesap adında Türkçe/ASCII dışı karakter (`ş`, `Ç` vb.) bulunduğunda Xcode Cloud'un yerleşik uzaktan imzalaması (Cloud-Managed Signing), `codesign --requirements` içine NFD baytları yazarken X.509 sertifikası NFC kaldığı için App Store Connect tüm yüklemeleri `ITMS-90035: Invalid Signature` ile reddeder.
   - Bu betik, arşivleme bittikten sonra geçici bir Keychain'e sizin `Apple Distribution` `.p12` sertifikanızı aktarır, yerel `xcodebuild -exportArchive` ile NFC uyumlu imzalama yapar, `codesign --verify --deep --strict` ile imzayı doğrular ve App Store Connect API Key (`.p8`) ile `.ipa`'yı doğrudan TestFlight / App Store Connect'e yükler.
4. **`iosApp/ci_scripts` symlink**:
   - Xcode Cloud'un projeyi `iosApp/` alt dizininde veya repo kökünde aramasından bağımsız olarak betikleri bulmasını sağlar.
5. **Xcode Build Phase (`[Kotlin] Embed and Sign Apple Framework`)**:
   - Derleme esnasında `JAVA_HOME` kaybolsa dahi kurulan JDK'yı otomatik tespit eder.

---

## 2. Xcode Cloud Workflow Oluşturma Adımları

Xcode Cloud bağlantısı iki yolla başlatılabilir: **Xcode IDE** üzerinden veya **App Store Connect** web arayüzünden.

### Seçenek A: Xcode Üzerinden Bağlantı (Önerilen)
1. Xcode uygulamasında projeyi açın: `iosApp/iosApp.xcodeproj`
2. Üst menüden **Product** > **Xcode Cloud** > **Create Workflow...** seçeneğine tıklayın.
3. Good4 (`com.good4.iosApp`) uygulamasını seçin.
4. Açılan sihirbazda bir sonraki adıma geçip **Edit Workflow** butonuna tıklayın.

### Seçenek B: App Store Connect Üzerinden Bağlantı
1. [App Store Connect](https://appstoreconnect.apple.com/)'e giriş yapın.
2. **Uygulamalarım** > **Good4** sayfasına gidin.
3. Üst sekmeden **Xcode Cloud** sekmesini seçin.
4. **Get Started** / **Create Workflow** butonuna tıklayın.

---

## 3. Workflow Ayarları (Adım Adım)

Aşağıdaki yapılandırmayı uygulayın:

### 3.1 General (Genel)
- **Workflow Name**: `Good4 Prod Release` (veya `Archive - iOS`)
- **Primary Repository**: Projenin bağlı olduğu GitHub deposu (`good4`)
- **Project or Workspace**: `iosApp/iosApp.xcodeproj`
- **Restrict Editing**: Yalnızca yöneticiler düzenleyebilir olarak seçilebilir.

### 3.2 Start Conditions (Tetikleyiciler)
- **Branch Changes**:
  - **Source Branch**: `master` veya `main`
  - **Change Type**: `Push Files`
  - *İsteğe bağlı olarak PR (Pull Request) veya Tag tetikleyicisi de eklenebilir.*

### 3.3 Actions (İşlemler)
1. Mevcut eylemi **Archive** olarak ayarlayın (veya yeni bir eylem ekleyip **Archive** seçin):
   - **Platform**: `iOS`
   - **Scheme**: `iosApp Prod`
   - **Deployment / Distribution Preparation**: **`None`**
     > [!IMPORTANT]
     > **Distribution Preparation mutlaka `None` olmalıdır.** `App Store Connect` seçili bırakılırsa Xcode Cloud kendi uzaktan imzalamasını çalıştırır ve Türkçe karakterli (`ş`, `Ç`) sertifika adında Apple'ın NFC/NFD hatası yüzünden `90035: Invalid Signature` alır. İmzalama ve App Store Connect yüklemesini `ci_scripts/ci_post_xcodebuild.sh` üstlenir.

### 3.4 Post-Actions (İşlem Sonrası)
- Xcode Cloud üzerindeki **TestFlight Internal Testing** post-action'ını kaldırın (`Distribution Preparation: None` ile uyumlu değildir).
- Bunun yerine App Store Connect → **TestFlight** → **Internal Testing (`Good4`)** grubunda **Enable automatic distribution** seçeneğinin açık olmasını sağlayın; `ci_post_xcodebuild.sh` ile yüklenen her yeni build otomatik olarak test grubuna dağıtılır.

---

## 4. Gerekli Ortam Değişkenleri (Environment Variables)

Xcode Cloud panelinde **Environment** sekmesine gidin ve aşağıdaki değişkenleri ekleyin:

| Anahtar (Key) | Değer (Value) | Gizli (Secret) | Açıklama |
| :--- | :--- | :---: | :--- |
| `GOOGLE_SERVICE_INFO_PROD_BASE64` | *`<Base64 Değeri>`* | **Evet** | Firebase Prod konfigürasyonunun base64 içeriği. |
| `FIREBASE_SOURCE_FIRESTORE` | `1` | **Hayır** | Firestore ve C++ kütüphanelerinin kaynak kodundan derlenip dSYM üretmesini sağlar. |
| `IOS_DIST_CERT_P12_BASE64` | *`<Base64 .p12>`* | **Evet** | Keychain Access'ten dışa aktarılan `Apple Distribution` sertifikası + private key (`.p12`). |
| `IOS_DIST_CERT_PASSWORD` | *`<Parola>`* | **Evet** | `.p12` dosyasını dışa aktarırken belirlenen parola. |
| `ASC_API_KEY_P8_BASE64` | *`<Base64 .p8>`* | **Evet** | App Store Connect API Key (`.p8`, **App Manager** veya **Admin** yetkili). |
| `ASC_API_KEY_ID` | *`<Key ID>`* | **Hayır** | App Store Connect API Key ID (ör. `ABC123DEF4`). |
| `ASC_API_ISSUER_ID` | *`<Issuer ID>`* | **Hayır** | App Store Connect API Issuer ID (UUID). |
| `IOS_PROVISIONING_PROFILE_BASE64` | *`<Base64 .mobileprovision>`* | **Evet** | *(Opsiyonel)* Verilirse manuel App Store profiliyle imzalar; verilmezse API Key ile otomatik profil çekilir. |

> [!IMPORTANT]
> **Base64 Değerlerini Hazırlama (macOS Terminal):**
> ```bash
> base64 -i iosApp/GoogleService-Info-Prod.plist | tr -d '\n' | pbcopy
> base64 -i AppleDistribution.p12 | tr -d '\n' | pbcopy
> base64 -i AuthKey_XXXXXXXXXX.p8 | tr -d '\n' | pbcopy
> ```
> Her bir değeri Xcode Cloud **Environment** alanına yapıştırın ve hassas olanlarda **Secret** kutucuğunu işaretleyin.

---

## 5. GitHub Repository İzinleri (App Store Connect GitHub App)

Eğer deponuz daha önce Xcode Cloud'a bağlanmadıysa:
1. Xcode Cloud kurulumu sırasında Apple, GitHub üzerinde **Apple Xcode Cloud** uygulamasını yetkilendirmenizi isteyecektir.
2. Açılan GitHub sayfasında `good4` deposuna erişim izni verin (**Grant Access**).
3. Yetkilendirme tamamlandıktan sonra Xcode Cloud depoyu otomatik olarak doğrulayacaktır.

---

## 6. Derlemeyi Başlatma ve Doğrulama

1. Workflow kaydedildikten sonra **Start Build** butonuna basarak çalıştırmayı tetikleyin.
2. Derleme adımlarını izleyin:
   - **Clone**: Depo klonlanır.
   - **ci_post_clone**: OpenJDK 17 kurulur, Gradle ısıtılır (`compileKotlinIosArm64`).
   - **ci_pre_xcodebuild**: `GoogleService-Info-Prod.plist` üretilir ve build numarası güncellenir.
   - **xcodebuild (Archive)**: SPM paketleri çözülür, KMP framework'ü derlenir, MapLibre & Firestore sembolleri eklenir ve `.xcarchive` üretilir (`Distribution Preparation: None`).
   - **ci_post_xcodebuild**: Geçici Keychain'e aktarılan `Apple Distribution` `.p12` sertifikasıyla yerel `xcodebuild -exportArchive` çalıştırılır, `codesign --verify --deep --strict` ile NFC imza doğrulaması yapılır ve `xcrun altool --upload-package` ile App Store Connect / TestFlight'a yüklenir.
