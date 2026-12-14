# AgaBridge — Android Uygulaması ve Eklentisi

[![Android](https://img.shields.io/badge/Android-API%2024--36-3DDC84.svg)](https://developer.android.com/)
[![Java](https://img.shields.io/badge/Java-11-orange.svg)](https://openjdk.org/)
[![Encryption](https://img.shields.io/badge/Şifreleme-ECDH%20%2B%20AES--256--GCM-green.svg)](#güvenlik-ve-haberleşme-protokolü)
[![License: GPL v3](https://img.shields.io/badge/Lisans-GPL--3.0-blue.svg)](LICENSE)
[![Desktop Repo](https://img.shields.io/badge/Desktop-AgaBridge%2Fdesktop-blue.svg)](https://github.com/AgaBridge/desktop)

**AgaBridge**, Android telefonlar ile Linux ve Windows bilgisayarlar arasında bulut sunucu kullanmadan doğrudan yerel ağ (Wi-Fi/LAN) veya Bluetooth üzerinden çalışan açık kaynaklı cihaz köprüsüdür.

Bu depo iki ayrı Android modülünü içerir:
1. **`app` (AgaBridge Ana Uygulaması):** Bağlantı, pano, dosya aktarımı, uzak fare/klavye, özelleştirilebilir oyun kolu, medya kontrolü ve ekran yansıtma özelliklerini barındırır.
2. **`plugin` (AgaBridge Plugin):** Hassas Android izinlerini (Erişilebilirlik ve Bildirim Dinleyici) ana uygulamadan izole eden isteğe bağlı yardımcı uygulamadır.

Masaüstü sunucu ve istemci uygulaması [AgaBridge/desktop](https://github.com/AgaBridge/desktop) deposunda yer alır.

---

## İçindekiler

- [Öne Çıkan Özellikler](#öne-çıkan-özellikler)
- [Ana Uygulama ve Eklenti (Plugin) Ayrımı](#ana-uygulama-ve-eklenti-plugin-ayrımı)
- [Güvenlik ve Haberleşme Protokolü](#güvenlik-ve-haberleşme-protokolü)
- [Gereksinimler ve Derleme](#gereksinimler-ve-derleme)
- [Proje Yapısı](#proje-yapısı)
- [Lisans](#lisans)
- [Geliştirme Süreci ve Yapay Zeka Desteği](#geliştirme-süreci-ve-yapay-zeka-desteği)

---

## Öne Çıkan Özellikler

### Bağlantı, QR Eşleştirme ve Arka Plan Servisi
- **Özel QR Kod Okuyucu (`QrScanActivity` & `QrOverlayView`):** Dikey kilitli, dış alanı karartan ve köşe çerçeveli tarayıcı ile masaüstündeki `agabridge://pair?...` kodunu okur.
- **6 Haneli Kod ile Manuel Bağlantı:** Sayı klavyesiyle otomatik tire ekleyen eşleştirme kodu girişi.
- **Otomatik Yerel Ağ Keşfi (`DiscoveryListener`):** Periyodik 3 saniyelik yoklama döngüsü yerine uygulama açılışında ve Wi-Fi ağı geldiğinde (`NetworkCallback`) tek `PROBE` paketi gönderir; masaüstünden `ANNOUNCE` geldiğinde kayıtlı token ile otomatik bağlanır.
- **Bluetooth RFCOMM Bağlantısı:** Wi-Fi/LAN erişiminin olmadığı ortamlarda eşleştirilmiş bilgisayara doğrudan Bluetooth üzerinden bağlanır.
- **Ön Plan Servisi (`BridgeService`):** `foregroundServiceType="dataSync"` ile uygulama arka plandayken TCP/Bluetooth bağlantısını, keşfi, kalıcı geçmişi ve kalıcı bildirim aksiyonlarını (**Panoyu Gönder**, **Bağlantıyı Kes**) ayakta tutar.
- **Bilinçli Kesme Koruması:** Kullanıcı **Bağlantıyı Kes** dediğinde `DISCONNECT` gönderilir ve `auto_connect` devre dışı bırakılır; masaüstü kapandığında ise otomatik yeniden bağlanma açık kalır.
- **Canlı Gecikme Göstergesi:** `PING` / `PONG` ile gerçek zamanlı ağ gecikmesi (ms) takibi.

### Pano Senkronizasyonu
- **Çift Yönlü Anlık Pano Paylaşımı:** Bilgisayar ve telefon arasında metin panosunu senkronize eder ve geçmişi `SharedPreferences` içinde kalıcı olarak saklar.
- **Android 10+ Arka Plan Pano Çözümleri:**
  - Bildirimdeki **Panoyu Gönder** butonuna basıldığında şeffaf ve animasyonsuz `ClipboardTrampolineActivity` anlık odak alarak panoyu okuyup masaüstüne iletir.
  - Uygulama arka plandayken masaüstünden gelen metinler `pendingClipboardText` olarak bekletilir ve uygulama öne geldiğinde (`onWindowFocusChanged`) telefon panosuna kopyalanır.

### Dosya Aktarımı
- **Parçalı Şifreli Transfer:** Masaüstüne dosya gönderir ve masaüstünden gelen dosyaları dahili depolamadaki `received_files/` dizinine alır.
- **Tek Tıkla İndirme:** Kullanıcı **İndir** butonuna bastığında dosya `MediaStore.Downloads` (API 29+) veya genel `Downloads` klasörüne kaydedilir.

### Uzak Fare (Touchpad) ve Klavye
- **Gelişmiş Touchpad Yüzeyi (`TouchpadView`):** Nokta ızgaralı (dot-grid) koyu yüzey, dokunma/basılı tutma geri bildirim halkaları, tek/iki parmak tıklama, iki parmak kaydırma, çift dokun-sürükle ve alt Sol/Sağ tık şeridi.
- **Anlık Uzak Klavye (`RemoteKeyboardInput`):** Sistem klavyesini açarak yazılan metinleri, silme ve Enter gibi özel tuşları anlık `KEY_EVENT` mesajlarıyla bilgisayara iletir.
- **Özel Masaüstü Kısayolları (`ShortcutBinding`):** Kullanıcının tanımladığı klavye kombinasyonlarını (`COMBO|modifiers|key`) tek dokunuşla masaüstüne gönderir.
- **Güvenlik Kilidi:** Masaüstü `MOUSE_STATE` ile izin vermediği sürece touchpad ve klavye kilitli kalır.

### Özelleştirilebilir Oyun Kolu (Gamepad)
- **Yatay Tam Ekran Çoklu-Dokunuşlu Yüzey (`GamepadView`):** `SENSOR_LANDSCAPE` modunda düşük gecikmeli analog çubuklar, dokunmatik bakış alanı (`TOUCH_LOOK`), tetikler (`LT`/`RT`), D-Pad ve aksiyon tuşları.
- **Hazır Düzenler ve Özel Profiller (`GamepadProfile`, `GamepadProfileStore`):**
  - 3 hazır profil: **Konsol**, **GTA**, **PUBG**.
  - Kullanıcı kendi özel oyun kolu profillerini oluşturabilir; her öğenin konumunu, boyutunu (`scale`), şeklini, rengini ve özel klavye kısayol atamalarını düzenleyebilir.
- **Masaüstü İzni:** Masaüstü `GAMEPAD_STATE` izniyle aktifleşir.

### Ekran Yansıtma (`ScreenMirrorService`)
- **Donanım Hızlandırmalı H.264 Akışı:** Android `MediaProjection` + `MediaCodec` (H.264) ile telefon ekranını yakalar ve `AES-256-GCM` şifreli ayrı ikili kanal üzerinden masaüstüne aktarır.
- **Dinamik Kontrol:** Masaüstünden çözünürlük, bitrate, FPS ve keyframe istekleri (`SCREEN_CONTROL`) ile yönetilir.

### Medya Kontrolü ve Bildirimler
- **Masaüstü Medya Kontrolü:** Bilgisayarda çalan şarkının adını, sanatçısını, albüm kapağını ve ilerleme durumunu gösterir; oynat/duraklat, sonraki/önceki parça ve sarma komutları (`MEDIA_COMMAND`) gönderir.
- **Bildirim Geçmişi:** Masaüstünden gelen bildirimleri gösterir ve eklenti aktifse telefon bildirimlerini bilgisayara aktarır.

---

## Ana Uygulama ve Eklenti (Plugin) Ayrımı

Android'de Erişilebilirlik Servisi (`AccessibilityService`) ve Bildirim Dinleyici (`NotificationListenerService`) gibi yüksek hassasiyetli izinler, tüm kullanıcılar için zorunlu değildir. Bu nedenle proje iki ayrı APK olarak yapılandırılmıştır:

- **Ana Uygulama (`com.agamen.agabridge`):** Günlük bağlantı, pano, dosya aktarımı, uzak fare/klavye, oyun kolu ve ekran yansıtma için tek başına çalışır; erişilebilirlik veya bildirim okuma izni istemez.
- **AgaBridge Plugin (`com.agamen.agabridge.plugin`):** Sadece aşağıdaki gelişmiş özellikleri kullanmak isteyenler tarafından ek olarak kurulur ve ana uygulamayla Android `Messenger` IPC (`PluginBridgeClient` ↔ `PluginBridgeService`) üzerinden haberleşir:
  - **Uzaktan Ekran Dokunma Kontrolü (`PluginAccessibilityService`):** Masaüstüne yansıtılan telefon ekranını fare ve klavye ile kontrol edebilme.
  - **Telefon Bildirim ve Arama Aktarımı (`PluginNotificationListener`):** Telefon bildirimlerini, gelen/cevapsız aramaları ve telefon medya durumunu masaüstüne iletebilme.

---

## Güvenlik ve Haberleşme Protokolü

- **Oturum Şifrelemesi (`SessionCrypto`):** Her bağlantıda geçici `ECDH (secp256r1)` anahtar anlaşması + `SHA-256` KDF ile 256-bit AES oturum anahtarı türetilir.
- **Kanal-Bağlı Kimlik Doğrulama:** Eşleştirme kodu veya token, `HMAC-SHA256` tabanlı kanal-bağlı doğrulama kanıtıyla (`channelBinding`) doğrulanır.
- **Replay Korumalı AES-256-GCM:** Her mesaj `ENC:<base64>` zarfında 4 byte yön ön eki + 8 byte artan sayaçlı 96-bit IV ile şifrelenir; tekrar oynatılan paketler reddedilir.
- **İkili Akış Şifrelemesi:** Ekran yansıtma (H.264) akışı oturum anahtarından türetilen ayrı alt anahtar ile şifrelenir.
- **Portlar:** TCP `8765` (veri/kontrol), UDP `8766` (yerel ağ keşfi), Bluetooth RFCOMM UUID `e4c9f8b0-7d2a-4c3e-9a1b-5f6e7d8c9a0b`.

---

## Gereksinimler ve Derleme

### Gereksinimler
- **Android Studio** veya **Android SDK (compileSdk 36)**
- **Java 11** (source/target compatibility; Gradle çalıştırmak için JDK 17+)
- **Minimum Android Sürümü:** Android 7.0 (`minSdk 24`), Hedef: `targetSdk 36`

### APK Derleme

```bash
# Depoyu klonlayın
git clone https://github.com/AgaBridge/android.git
cd android

# Ana uygulama release APK derleme
./gradlew :app:assembleRelease
# Çıktı: app/build/outputs/apk/release/AgaBridge-release.apk

# Eklenti (Plugin) release APK derleme
./gradlew :plugin:assembleRelease
# Çıktı: plugin/build/outputs/apk/release/AgaBridge-Plugin-release.apk

# Her iki modülü birden derleme
./gradlew assembleRelease
```

### İmzalama (Signing)
Release derlemeleri `keystore.properties` dosyası veya `AGABRIDGE_STORE_FILE`, `AGABRIDGE_STORE_PASSWORD`, `AGABRIDGE_KEY_ALIAS`, `AGABRIDGE_KEY_PASSWORD` ortam değişkenleri tanımlıysa bunlarla imzalanır; tanımlı değilse geliştirme kolaylığı için otomatik olarak debug keystore'a düşer.

---

## Proje Yapısı

```text
.
├── app/                                # Ana Android uygulaması (com.agamen.agabridge)
│   ├── build.gradle.kts
│   └── src/main/java/com/agamen/agabridge/
│       ├── MainActivity.java           # Ana arayüz, Bento kartları ve DrawerLayout gezinme
│       ├── QrScanActivity.java         # Özel dikey QR kod tarayıcı
│       ├── ClipboardTrampolineActivity.java
│       ├── model/                      # Pano, dosya, bildirim, kısayol ve oyun kolu profilleri
│       ├── network/                    # LanSyncClient (TCP/BT) ve DiscoveryListener (UDP)
│       ├── protocol/                   # SyncMessage, PairingPayload, SessionCrypto
│       ├── service/                    # BridgeService, ScreenMirrorService, GamepadProfileStore, PluginBridgeClient
│       └── ui/                         # TouchpadView, RemoteKeyboardInput, GamepadView, QrOverlayView, DarkDialogs
├── plugin/                             # İsteğe bağlı eklenti uygulaması (com.agamen.agabridge.plugin)
│   ├── build.gradle.kts
│   └── src/main/java/com/agamen/agabridge/plugin/
│       ├── PluginMainActivity.java     # Eklenti izin ve durum ekranı
│       ├── PluginBridgeService.java    # Ana uygulama ile Messenger IPC servisi
│       ├── PluginAccessibilityService.java
│       ├── PluginNotificationListener.java
│       └── PluginContract.java
└── settings.gradle.kts
```

---

## Lisans

Bu proje **GNU General Public License v3.0 (GPL-3.0)** ile lisanslanmıştır. Ayrıntılar için [LICENSE](LICENSE) dosyasına bakabilirsiniz.

---

## Geliştirme Süreci ve Yapay Zeka Desteği

Bu proje geliştirilirken **yapay zeka araçlarından aktif olarak yardım alınmıştır**. Uygulama mimarisi, ana uygulama ve eklenti (IPC) ayrımı, şifreli haberleşme protokolü (`ECDH` + `AES-256-GCM`), donanım H.264 ekran yansıtma, özel dokunmatik touchpad/oyun kolu bileşenleri, Android arka plan kısıtlamalarına yönelik çözümler ve arayüz tasarımı yapay zeka destekli eşli programlama (AI-assisted development) süreciyle üretilmiş ve gerçek cihazlar üzerinde test edilerek geliştirilmiştir.

Projenin masaüstü tarafı için: [github.com/AgaBridge/desktop](https://github.com/AgaBridge/desktop)
