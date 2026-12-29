# Kalp Ritmi (Mobil)

Obsidian'daki **Kalp Ritmi / Ritim** eklentisinin özelliklerini, **Loop Habit Tracker** (iSoron/uhabits) arayüzünü ve motorunu koruyarak adım adım ekleyen kişisel Android uygulaması.

- **Paket:** `com.emreercanx.kalipritmi` (Loop'un `org.isoron.uhabits` paketiyle çakışmaz; Loop'un üzerine kurulmaz)
- **Uygulama adı:** Kalp Ritmi
- **Sürüm:** 0.9.0-kr
- **Temel:** [iSoron/uhabits](https://github.com/iSoron/uhabits) (GPLv3)
- **Lisans:** GPLv3 — `LICENSE.txt` ve `NOTICE.md` korunmuştur.

## Kademe durumu

- [x] **Kademe 0 — İskelet:** yeni kimlik (paket, isim, ikon, versionCode), ayrı imza/veri, Loop'tan bağımsız kurulum. Arayüz ve veri modeli aynen Loop.
- [x] **Kademe 1 — Alışkanlık düzenleme ekranı:** model + DB (migration 27) + düzenleme ekranında "Kalp Ritmi" bölümü (simge, günün bölümü, bırakma, minimum sürüm, hızlı değer, haftalık hedef, belirli günler, şundan sonra, mola)
- [x] **Kademe 2 — Ana liste:** hızlı değer (sayısal hücreye dokununca ekleme, uzun basınca düzenleme), Perfect day / Bugün göstergesi, günün bölümüne göre gruplama, atla (skip) varsayılan açık
- [x] **Kademe 3 — Detay ve analiz:** detay ekranında Kalp Ritmi kartı (güncel/en uzun seri, rozetler, 30 gün skoru, hafta/ay/tümü özeti, son 6 ay ve haftanın günleri trendi, bırakma/minimum/haftalık hedef/hızlı değer/mola bilgileri)
- [x] **Kademe 4 — Notlar:** detay ekranında "Notlarım" bölümü (hızlı not ekleme, düzenleme, silme; SQLite, migration 28)
- [x] **Kademe 5 — Yapılacaklar ve Plan:** menüden "Hızlı yapılacaklar" (etiketli kutular, görev ekle/bitir/düzenle/sil) ve "Plan" (aylık görünüm, her ay tekrarlayan etkinlikler) ekranları; SQLite migration 29
- [x] **Kademe 6 — Hicri takvim + namaz vakitleri:** cihaz içi hesapla namaz vakitleri (16 şehir), Hicri tarih, vakte dokununca namaz alışkanlığını oluşturma/işaretleme
- [x] **Kademe 7 — Obsidian senkronu:** SAF ile Ritim klasörü seçimi, habits.json + log/YYYY-MM.ndjson iki yönlü aktarım
- [x] **Kademe 8 — Yedek ve dışa aktarma:** JSON yedeği ve CSV dışa aktarma (seçilen klasöre)
- [x] **Kademe 9 — Cila:** Türkçe arayüz, menü girişleri, sürüm 0.9.0-kr

## Derleme

```bash
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk
export ANDROID_HOME=/workspace/android-sdk
echo "sdk.dir=$ANDROID_HOME" > local.properties
./gradlew :uhabits-android:assembleDebug
```

APK: `uhabits-android/build/outputs/apk/debug/uhabits-android-debug.apk`

> Not: Loop Habit Tracker'dan türetilmiştir. Orijinal proje: https://github.com/iSoron/uhabits
