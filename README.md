# MBAREP FINANCE MONITOR PRO
**Enterprise Financial Command Center** by PT MBAREP JAYA TRANS

```
 __  __ ______   ___  ____  _____ ____  
|  \/  |  _ \ \ V / / |/ / _ \| ____|  _ \ 
| |\/| | |_) \ V /| ' / (_) | |_ | |_) |
| |  | |  _ < | | | . \___/|  _| |  __/ 
|_|  |_|_| \_\|_| |_|\_\   |_|   |_|    

DIREKTUR: Kiki Dafit Pratama
BIDANG: Travel | Carter | Rental | Pariwisata
```

## 🎯 Tujuan Utama
Memonitor seluruh transaksi masuk dari aplikasi perbankan, e-wallet, merchant, QRIS, dan pembayaran digital dengan notifikasi Android realtime, server backend, dashboard command center, dan analitik keuangan enterprise-grade.

## 📊 Stack Technology
- **Backend**: Node.js + Express + Socket.IO + Prisma + PostgreSQL + Redis
- **Frontend**: React 18 + TypeScript + Vite + Tailwind CSS
- **Mobile**: Android Kotlin + Notification Listener Service
- **Android**: Kotlin + Notification Listener Service
- **Real-time**: Socket.IO WebSocket
- **Deployment**: Replit + Cloudflare Tunnel
- **Observability**: Winston Logger + Prometheus Ready

## 📁 Struktur Monorepo
```
mbarep-finance-monitor-pro/
├── backend/                    # Express API Server
├── frontend/                   # React Dashboard
├── android/                    # Notification Collector
├── docs/                       # Documentation
├── docker/                     # Docker Configuration
├── scripts/                    # Setup Scripts
├── .replit
├── replit.nix
└── README.md
```

## 🚀 Quick Start

### Installation
```bash
cd mbarep-finance-monitor-pro
npm run install:all
cp .env.example .env
npm run db:migrate
npm run db:seed
npm run dev
```

## 🏢 Company Info
**PT MBAREP JAYA TRANS**
- Direktur: Kiki Dafit Pratama
- Bidang: Travel, Carter, Rental Mobil, Pariwisata
- Platform: MBAREP FINANCE MONITOR PRO
- Versi aplikasi Android: 3.7

**Built with ❤️ for Enterprise Financial Management**
## Android APK and release signing

The Android app is built by GitHub Actions from `android/`. The workflow runs parser unit tests, Android Lint for debug/release, builds both variants, and verifies the bundled chime. The current Android announcement implementation uses the device's Android TextToSpeech engine; the optional Edge Worker path also uses neural text-to-speech (`id-ID-GadisNeural`). Neither path is a genuine human recording. The repository does not contain a complete licensed human-recorded Indonesian transaction voice pack.

### Owner-controlled release signing

The repository does **not** contain a signing key. To produce an installable, permanently signed release APK, the owner must create and safely back up a private Android upload/release keystore, then add these four repository Actions secrets:

- `ANDROID_KEYSTORE_BASE64`: Base64-encoded keystore file.
- `ANDROID_KEYSTORE_PASSWORD`: keystore password.
- `ANDROID_KEY_ALIAS`: key alias.
- `ANDROID_KEY_PASSWORD`: key password.

Only add a keystore that the owner has securely backed up in at least two private locations. Never commit the keystore, passwords, or base64 contents to the repository or share them in chat. The workflow writes the keystore only to the temporary GitHub runner and removes it after the job. When all four secrets exist, it signs and verifies `app-release.apk`; if the secrets are missing or invalid, the workflow now fails closed and does not publish an unsigned release artifact.

GitHub Actions: https://github.com/ptmbarepjayatrans-sketch/mbarep-finance-monitor-pro/actions

### Voice implementation status

The current `LocalFemaleTts.kt` implementation calls Android `TextToSpeech`. The optional Edge Worker uses a neural TTS voice, which is also synthetic speech, not a human recording. The remote path sends announcement text to the configured external voice service; do not enable it for sensitive transaction content until its data handling and privacy terms have been reviewed. The local Android voice can vary by the speech engine installed on each phone. Do not describe this implementation as a genuine recorded female voice. Replacing it with human-recorded Indonesian prompts requires licensed source recordings for the required phrases and number pronunciation, plus an on-device playback/mixing implementation and device tests. The source review and licensing caveats are tracked in [the human voice source audit](docs/voice-pack-source-audit.md). Candidate clips are not bundled until their spoken content, speaker consistency, audio quality, and redistribution rights are verified. Until those assets exist, the human-voice requirement is not complete.

### Device validation still required

CI compilation does not replace physical testing. Verify voice pronunciation and perceived quality, RAM/thermal/battery usage, queue behavior during notification bursts, alarm-volume behavior, notification-listener recovery, and background operation on the target OPPO A53 / Android 10 before production use. Android may stop listener operation after Force Stop or if notification access is revoked.
