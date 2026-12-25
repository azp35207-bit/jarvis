# JARVIS GOD EYE (Samsung Galaxy A32 Android Studio Projesi)

Profesyonel, futuristik **GOD EYE** arayüzlü, Kotlin & Jetpack Compose ile geliştirilmiş Android asistan projesidir.

## 1. Özellikler ve Durum Özeti

- **Tasarım:** Siyah/lacivert tema, turkuaz/mavi ışık efektleri, animasyonlu JARVIS çekirdeği, mini radar ve ses dalgası.
- **Ses:** Türkçe TTS (kadın sesi öncelikli), ayarlanabilir konuşma hızı, görünür mikrofon durumu, Android 14+ uyumlu Foreground Service.
- **Yapay Zekâ:** Pil, RAM, depolama, saat/tarih gibi temel komutlar **çevrimdışı** çalışır. Gelişmiş sohbet için Ayarlar'dan kendi OpenAI uyumlu API URL ve anahtarınızı girebilirsiniz.
- **ALWAYS-ON UYANDIRMA KELİMESİ:**
  - Ayarlar → "Her Zaman Dinle" anahtarı ile açılır.
  - Varsayılan kelime: `jarvis uyan` (değiştirilebilir).
  - Foreground Service + SpeechRecognizer ile sürekli dinleme.
  - Android mikrofon ve bildirim izinlerine uygundur.
  - **Not:** Bu, pratik always-on'dur. Gerçek ultra-düşük güç tüketimli native model (Porcupine vb.) harici SDK ve model dosyası gerektirir; pil tüketimi SpeechRecognizer nedeniyle daha yüksektir.
- **CANLI RTSP KAMERA:**
  - Media3 ExoPlayer + RTSP desteği tamamlandı.
  - Kamera ekleme / silme / canlı izleme (PlayerView) çalışır.
  - Yerel ağ (LAN) RTSP URL'leri desteklenir (`rtsp://192.168.x.x:...`).
  - TCP zorlaması birçok IP kamera ile uyumluluk için açıktır.
- **GÜVENLİ KOD ÇALIŞTIRMA (Windows PC):**
  - Token korumalı yerel Wi-Fi köprüsü.
  - Kullanıcı onayı **olmadan** kod çalıştırılmaz (onay diyaloğu).
  - Windows tarafında tehlikeli kalıplar (os.system, subprocess, eval, shutdown, format vb.) engellenir.
  - Python / PowerShell / CMD desteklenir; timeout ve çıktı sınırlaması vardır.
  - `pc_companion/jarvis_pc_server.py` güncellendi.

## 2. Bilgisayarda Kurulum ve APK Alma (Android Studio)

1. Bu ZIP dosyasını bir klasöre çıkarın.
2. **Android Studio**'yu açıp **Open** diyerek `JarvisGodEye` klasörünü seçin.
3. Gradle senkronizasyonunun tamamlanmasını bekleyin (wrapper gerekirse indirilir).
4. Üst menüden **Build > Build Bundle(s) / APK(s) > Build APK(s)** seçin.
5. Oluşan APK: `app/build/outputs/apk/debug/app-debug.apk`.
6. APK'yı Samsung Galaxy A32 (veya başka Android 8+) telefonunuza yükleyin.

## 3. Windows Companion Server

```bash
pip install flask
set JARVIS_TOKEN=sizin-gizli-tokeniniz
python pc_companion/jarvis_pc_server.py
```

Telefonda Ayarlar'dan aynı IP, port (8765) ve token'ı girin.

## 4. GitHub Actions

`.github/workflows/build-apk.yml` ile otomatik debug APK üretilebilir.

## 5. Sınırlar (Dürüst)

- Ultra-düşük güç native wake-word motoru (Porcupine/Vosk model dosyası) eklenmemiştir; SpeechRecognizer tabanlı continuous listening kullanılır.
- Kod sandbox'ı Windows tarafında kalıp engelleme + timeout + temp dosya ile sınırlıdır; tam container/VM izolasyonu yoktur.
- ONVIF keşif/otomatik bulma yoktur; RTSP URL manuel girilir.
