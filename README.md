# ALTOMAX — Guitar Multi Effects (Android)

Aplikasi efek gitar real-time untuk Android. Gitar masuk melalui input mikrofon
splitter TRRS, hasil efek keluar ke earphone / speaker aktif / ampli melalui jack
headphone HP. Semua pemrosesan audio berjalan di perangkat (offline, tanpa internet).

- **Package**: `com.altomedia.altomax`
- **Versi**: 1.0.0
- **minSdk**: 24 (Android 7.0) • **targetSdk**: 34
- **Engine**: Kotlin, DSP float 32-bit, 4x oversampling pada drive/dist/fuzz
- **Latency**: buffer 96 / 128 / 256 frame @ 44.1 / 48 kHz

<p align="center">
  <img src="docs/img/app-effects.png" width="250" alt="Layar efek">
  <img src="docs/img/app-presets.png" width="250" alt="Layar preset">
  <img src="docs/img/app-settings.png" width="250" alt="Layar seting">
</p>

## Fitur

- **14 tipe efek**: Noise Gate, Compressor, Auto-Wah, Overdrive, Distortion,
  Fuzz, Chorus, Flanger, Phaser, Tremolo, EQ 3-band, Delay, Reverb, Cabinet.
- **Pedalboard 9 slot**. Tap pedal kecil untuk memilih, tahan untuk bypass.
- **Tampilan pedal fisik** top-down: chassis logam, 4 knob, LED, footswitch,
  jack IN/OUT, sekrup, dan serigraphy.
- **10 preset pabrik** + simpan / hapus preset sendiri.
- **Noise gate wajib** (master switch) di semua preset.
- **Hum / ground-loop filter**: notch 50 Hz atau 60 Hz + 5 harmonisa, mode AUTO.
- **Rumble filter** 70 Hz, **output limiter**, dan **input gain** 0–36 dB.
- **Output volume** di header dan di Seting.
- **Tombol HUBUNGKAN**: mendeteksi headset/splitter, memilih device input dan
  output secara eksplisit, serta menampilkan status real-time.
- **Navigasi bawah**: EFEK / PRESET / SETING.

<p align="center">
  <img src="docs/img/pedal-drive.png" width="250" alt="Pedal overdrive">
  <img src="docs/img/pedal-chorus.png" width="250" alt="Pedal chorus">
  <img src="docs/img/pedal-dist.png" width="250" alt="Pedal distorsi">
</p>

## Koneksi audio (wajib dibaca)

Gunakan **splitter TRRS 4-pole** (standar CTIA/AHJ):

| Bagian jack | Fungsi |
|---|---|
| Tip | Headphone kiri |
| Ring 1 | Headphone kanan |
| Ring 2 | Input mikrofon (gitar) |
| Sleeve | Ground |

1. Gitar → jack **MIC** splitter.
2. Earphone / speaker aktif / ampli → jack **headphone** splitter.
3. Splitter → jack headset HP.
4. Buka ALTOMAX, tekan **HUBUNGKAN**.
5. Status harus hijau **TERHUBUNG** (input dan output eksternal terdeteksi).

Jika status masih merah:

- Pastikan splitter 4-pole, bukan 3-pole.
- Splitter OMTP (Nokia lama) menukar mic dan ground. Gunakan CTIA/AHJ.
- Tekan **CEK ULANG PERANGKAT**.
- Coba colok ulang; beberapa HP baru mendeteksi device setelah jack masuk penuh.

> Pickup gitar pasif berimpedansi tinggi. Mic input HP dirancang untuk electret
> mic, jadi sinyal gitar bisa kecil. Gunakan adapter gitar-ke-TRRS bila perlu,
> lalu naikkan **INPUT GAIN** sampai meter INPUT sekitar **−18…−6 dB** saat
> gitar dipetik keras.

## Menghilangkan noise dan dengung

- Gate aktif secara default di setiap preset. Setel **THRESH** sampai noise
  hilang saat gitar tidak dipetik, lalu naikkan sedikit agar sustain tidak terpotong.
- **Hum filter** default 50 Hz (listrik Indonesia). Mode **AUTO** mendeteksi
  50/60 Hz sendiri. Kedalaman notch bisa diatur.
- **Rumble filter** 70 Hz membuang getaran body dan angin mikrofon.
- **Jangan mengisi daya saat bermain.** Charger membuat ground loop; notch hum
  membantu, tetapi mencabut charger adalah solusi terbaik.
- Aktifkan mode pesawat bila masih ada noise digital dari sinyal HP.
- Gunakan kabel gitar yang sehat dan hindari menyentuh bagian logam jack.

## Build

Prasyarat:

- JDK 17 atau 21
- Android SDK Platform 34 + Build-Tools 34
- `ANDROID_HOME` atau `local.properties` berisi `sdk.dir=...`

```bash
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
./gradlew :app:testDebugUnitTest
```

Hasil:

- Debug: `app/build/outputs/apk/debug/app-debug.apk` (package `.debug`)
- Release: `app/build/outputs/apk/release/app-release.apk`
- Demo audio: `app/build/dsp-demo.wav` (dibuat oleh test)
- Screenshot: `app/build/screens/*.png` (dibuat oleh test Robolectric)

## Signing

Build release ditandatangani dengan identitas:

```
CN=ALTOMEDIA, OU=Developer, O=ALTOMEDIA, L=Karawang, ST=Jawa Barat, C=ID
Alias: kdsmedia
SHA-256: C5:B0:39:68:2F:6D:7A:9C:D0:46:E2:F5:D5:84:2E:77:96:14:3C:2B:36:CB:AB:BB:69:37:79:20:30:D2:E0:F8
```

File keystore dan password **tidak disimpan di repo publik**. Untuk build
release, sediakan secara lokal:

```bash
cp keystore.properties.example keystore.properties
# isi storeFile, storePassword, keyAlias, keyPassword
mkdir -p keystore
cp /path/ALTOMEDIA.jks keystore/
```

`keystore.properties` dan `keystore/` sudah masuk `.gitignore`. Tanpa file
tersebut, gunakan `assembleDebug` atau buat keystore sendiri.

## Arsitektur DSP

Urutan sinyal:

```
input gain → hum notch (5 harmonisa) → HPF 70 Hz → noise gate → compressor
→ auto-wah → overdrive/distortion/fuzz (4x oversampled) → chorus/flanger/phaser/tremolo
→ EQ 3-band → delay → reverb → cabinet → master volume → limiter
```

- Parameter disimpan ternormalisasi 0..1, sehingga preset tetap valid walau
  range diubah. Kontrol waktu/frekuensi memakai pemetaan logaritmik.
- Drive/dist/fuzz memakai saturator 4x oversampling dengan filter anti-imaging.
- Delay memakai interpolasi fractional; indeks dihitung dengan `floor()` agar
  aman untuk delay panjang (bug presisi float sudah diperbaiki).
- Gate memakai hysteresis, hold, attack 0.6 ms, dan release yang bisa diatur.
- Hum filter memakai biquad notch Q=18 pada fundamental + 5 harmonisa.
- Limiter memakai soft-clip ceiling 0.985 dan release 140 ms.
- Audio engine: `AudioRecord` mono (float atau PCM16) → DSP per blok →
  `AudioTrack` stereo, dengan `preferredDevice` eksplisit untuk input dan output.
  Sumber `UNPROCESSED` / `VOICE_RECOGNITION` dipilih agar AGC, noise suppression,
  dan echo cancellation tidak merusak tone gitar.

## Pengujian

```bash
./gradlew :app:testDebugUnitTest
```

22 tes berjalan di JVM:

- Notch 50 Hz menolak hum >35 dB dan tetap melewatkan gitar.
- Hum filter menekan 50 Hz >40 dB.
- Gate menutup noise dan membuka sinyal gitar.
- Compressor menurunkan dinamika; limiter tidak melewati ceiling.
- Delay berbunyi tepat pada waktu yang dipilih; reverb punya ekor yang meluruh.
- Setiap tipe efek dan setiap preset pabrik: finite, bounded, dan audible.
- Preset JSON round-trip; data rusak jatuh ke default dengan aman.
- Demo render 5 preset (31 detik) ditulis sebagai WAV untuk didengarkan.
- Screenshot Robolectric (native graphics) untuk verifikasi tampilan.

## Struktur proyek

```
app/src/main/java/com/altomedia/altomax/
├── MainActivity.kt          # izin, koneksi, lifecycle, dialog
├── audio/
│   ├── AudioEngine.kt       # AudioRecord/AudioTrack, thread DSP, status
│   └── AudioRoute.kt        # deteksi & pemilihan device TRRS/USB
├── dsp/                     # gate, comp, hum, drive, mod, time, tone, chain
├── model/                   # EffectType, ChainConfig, presets, state
└── ui/                      # pedal, knob, mini pedal, nav, 3 layar
```

## Batasan

- Hanya audio **wired** (TRRS / USB). Bluetooth tidak dipakai karena latency
  terlalu besar untuk bermain gitar.
- Input mikrofon HP bukan instrument input; kualitas terbaik didapat dengan
  adapter gitar-ke-TRRS yang benar.
- Latency tergantung perangkat. Pilih buffer **LOW** di Seting bila stabil.
- Audio berhenti saat aplikasi masuk background (kebijakan mikrofon Android).
- Tidak ada perekaman / looper.

## Lisensi

Proyek internal ALTOMEDIA. Hubungi pemilik repo untuk penggunaan komersial.