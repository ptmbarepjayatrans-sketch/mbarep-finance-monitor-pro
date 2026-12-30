# Audit sumber rekaman suara manusia untuk MBAREP Finance Monitor Pro

Tanggal audit: 30 Desember 2026

## Kriteria wajib sebelum audio masuk APK

1. Suara benar-benar direkam manusia, bukan TTS, voice conversion, atau hasil kloning.
2. Bahasa dan pelafalan diverifikasi dengan mendengarkan file dan mencocokkan transkrip.
3. Lisensi mengizinkan penggunaan komersial, pengubahan/pemotongan, dan redistribusi sebagai bagian dari APK.
4. Satu profil suara perempuan yang konsisten untuk semua pengumuman.
5. Audio bersih, level suara konsisten, tanpa musik latar, dan format dapat diputar offline.
6. Ada atribusi/lisensi yang disertakan di aplikasi bila lisensi mensyaratkannya.

## Kandidat sumber terbuka yang ditemukan

### Wikimedia Commons — klip angka

Kategori: https://commons.wikimedia.org/wiki/Category:Audio_files_of_females_speaking_phrases_in_Indonesian

Beberapa kandidat file yang terdaftar dalam kategori tersebut:
- [Zero (number).wav](https://commons.wikimedia.org/wiki/File:Zero_(number).wav)
- [Four (number).wav](https://commons.wikimedia.org/wiki/File:Four_(number).wav)
- [Five (number).wav](https://commons.wikimedia.org/wiki/File:Five_(number).wav)
- [Nine (number).wav](https://commons.wikimedia.org/wiki/File:Nine_(number).wav)

Halaman file menyatakan lisensi CC0 untuk kandidat Zero, Four, Five, dan Nine. Metadata kategori menunjukkan rekaman suara perempuan; halaman Five mencantumkan keterangan “Indonesian Phrases”. Namun nama file dan metadata yang tersedia belum menyediakan transkrip fonetik yang cukup untuk memastikan kata yang benar-benar diucapkan. Karena itu file-file ini **belum disetujui untuk dibundel** sebelum audio didengarkan dan dicocokkan dengan transkrip.

### Wikimedia Commons — rekaman kata bahasa Indonesia

- [AmeliaWardani — “tipis”](https://commons.wikimedia.org/wiki/File:LL-Q9240_(ind)-AmeliaWardani-tipis.wav): CC0; rekaman kata bahasa Indonesia.
- [Ria Lian — “Pengamatan”](https://commons.wikimedia.org/wiki/File:LL-Q9240_(ind)-Ria_Lian-Pengamatan.wav): CC0; rekaman kata bahasa Indonesia.
- [Sofi Solihah — “menyusuri”](https://commons.wikimedia.org/wiki/File:LL-Q9240_(ind)-Sofi_Solihah-menyusuri.wav): CC BY-SA 4.0, bukan CC0; atribusi dan kewajiban share-alike perlu dipertimbangkan.

Klip-klip kata tunggal ini membuktikan adanya rekaman perempuan berbahasa Indonesia, tetapi bukan bank suara transaksi yang lengkap. Menggabungkan kata dari beberapa pembicara juga akan menghasilkan suara yang tidak konsisten. Klip tersebut tidak boleh dipakai sebagai pengumuman transaksi tanpa pemeriksaan lisensi dan kualitas.

## Kandidat komersial

### NCSpeech — Indonesian speech data

https://ncspeech.org/id/speech-data/indonesian

Penyedia menyatakan rekaman berasal dari penutur asli, menyediakan WAV dan transkrip, serta menawarkan lisensi komersial/riset. Pengumpulan khusus dapat diminta dengan menentukan domain, tipe ujaran, dan komposisi penutur. Harga, hak redistribusi ke dalam APK, dan hak penggunaan untuk produk akhir harus dikonfirmasi tertulis sebelum pembelian. Dataset umum bukan otomatis bank kalimat transaksi.

### Nexdata — Indonesian speech data

https://github.com/Nexdata-AI/359-Hours-Indonesian-Speech-Data-by-Mobile-Phone_Reading

Deskripsi menyebut 496 penutur (280 perempuan) dan lisensi komersial. Ini dataset besar untuk kebutuhan speech data, bukan paket prompt transaksi siap pakai. Perlu konfirmasi biaya, izin distribusi potongan audio di APK, identitas/consent speaker, dan ketersediaan rekaman perempuan yang konsisten.

## Naskah rekaman yang dibutuhkan

Untuk hasil yang benar-benar cocok, paket ideal direkam oleh satu pengisi suara perempuan dengan naskah yang sama:
- pembuka transaksi masuk dan transaksi keluar;
- nominal 0–9, puluhan, ratusan, ribuan, jutaan, dan miliaran;
- “rupiah”, “dari”, “ke”, “pembayaran”, “transfer”, “saldo”, “berhasil”;
- nama bank dan e-wallet yang didukung aplikasi;
- variasi kalimat singkat agar pengumuman tidak monoton;
- contoh nominal dan nama pengirim/penerima untuk uji pelafalan.

## Keputusan rilis

Belum ada aset rekaman yang dimasukkan ke APK. Jangan mengaktifkan label “suara manusia” atau menyatakan fitur selesai sebelum setiap aset didengar, transkrip diverifikasi, lisensi disetujui, attribution file dibuat, dan playback diuji pada Android 10 serta Android 11. Implementasi Android TextToSpeech yang ada tetap harus diberi label TTS dan tidak boleh menjadi fallback diam-diam untuk mode rekaman manusia.


## Spesifikasi paket rekaman final (disiapkan untuk pengisi suara)

Agar suara konsisten dan angka tidak terdengar seperti potongan dari banyak orang, paket final harus direkam oleh **satu pengisi suara perempuan** dalam satu sesi/ruangan dan satu mikrofon. Jangan mencampur klip dari beberapa kontributor.

### Format master
- WAV PCM, mono, 48 kHz, 24-bit (master); hasil APK dapat dikonversi ke WAV PCM mono 22.05/44.1 kHz atau OGG/Opus setelah uji kualitas.
- Jarak mikrofon tetap, ruangan senyap, tanpa musik, reverb, noise reduction agresif, atau kompresi yang merusak artikulasi.
- Sisakan jeda alami di awal/akhir; peak target sekitar -6 dBFS dan loudness diseragamkan pada tahap mastering.
- Satu file per frasa/angka, nama file stabil, transkrip persis, metadata pembicara, tanggal, persetujuan, dan lisensi tertulis.
- Pengisi suara harus memberi izin eksplisit untuk pemotongan, normalisasi, distribusi offline di APK, penggunaan komersial, dan pembaruan aplikasi. Persetujuan penggunaan suara bukan izin untuk voice cloning.

### Naskah inti untuk rekaman
1. Angka dasar: nol sampai sembilan.
2. Bilangan 10–19: sepuluh, sebelas, dua belas, tiga belas, empat belas, lima belas, enam belas, tujuh belas, delapan belas, sembilan belas.
3. Puluhan: dua puluh, tiga puluh, empat puluh, lima puluh, enam puluh, tujuh puluh, delapan puluh, sembilan puluh.
4. Penghubung dan skala: belas, puluh, seratus, seribu, juta, miliar, triliun, rupiah.
5. Kata pengumuman: transaksi, masuk, diterima, keluar, terkirim, pembayaran, transfer, berhasil, saldo, dari, ke, sebesar, melalui.
6. Frasa pendek: "Ada transaksi masuk", "Ada transaksi keluar", "Pembayaran berhasil", "Transfer berhasil", "Dana diterima", "Dana terkirim".
7. Nama bank dan dompet digital yang benar-benar didukung aplikasi, masing-masing direkam dengan pengucapan yang disepakati. Nama merek jangan ditebak dari teks notifikasi.
8. Variasi pembuka dan penutup singkat agar tidak monoton, tanpa mengubah fakta transaksi.

### Aturan perakitan nominal
- Parser nominal harus menghasilkan token angka bahasa Indonesia yang benar, bukan sekadar memecah digit satu per satu.
- Uji nominal 0, 1, 10, 11, 15, 19, 20, 21, 99, 100, 101, 110, 111, 1.000, 1.001, 1.010, 10.000, 100.000, 1.000.000, 1.000.001, 1.250.000, 1.000.000.000, serta batas maksimum parser.
- Untuk nominal yang memiliki bentuk khusus (seratus, seribu, sebelas), gunakan aturan bahasa Indonesia. Jangan mengucapkan "satu ratus" atau "satu ribu".
- Jangan memotong/menggabungkan audio pada batas yang menghilangkan konsonan atau membuat jeda tidak wajar. Jika hasil rangkaian terdengar patah, rekam frasa nominal utuh untuk rentang yang sering muncul atau gunakan transisi audio yang sudah diuji.

### Acceptance test sebelum audio dibundel
- Dua peninjau bahasa Indonesia memeriksa semua transkrip dan mendengar sampel acak.
- Uji bunyi pada speaker ponsel, earphone, dan volume alarm rendah/tinggi.
- Uji transaksi masuk/keluar, nominal panjang, notifikasi beruntun, antrean penuh, stop, dan pemulihan listener.
- Pastikan pengumuman tetap offline, tidak mengirim isi notifikasi ke layanan suara eksternal, dan tidak memutar data sensitif di layar terkunci bila pengaturan privasi mengharuskannya.
- Sertakan file lisensi/izin dan atribusi yang diwajibkan dalam aset aplikasi.

## Temuan tambahan dari kategori Wikimedia

Kategori Wikimedia Commons tersebut menampilkan 646 item, termasuk banyak file angka dan kalimat finansial/perbankan (misalnya pertanyaan tentang rekening, kartu debit, penarikan uang, dan pembayaran). Sebagian file angka diunggah oleh akun yang sama dan ditandai CC0. Meski demikian, judul file/kategori saja tidak cukup membuktikan kata yang benar-benar diucapkan atau memastikan semua rekaman berasal dari satu suara yang sama. File tidak boleh dianggap sebagai bank kata Bahasa Indonesia siap pakai hanya dari nama file. Perlu pemeriksaan audio dan transkrip per file.

Sumber komersial NCSpeech menyediakan sampel dengan transkrip, metadata gender penutur, WAV asli, serta opsi pengumpulan khusus. Sebelum pembelian, minta penawaran tertulis yang secara eksplisit menyebut penggunaan komersial di aplikasi Android, hak memotong dan mengemas klip, redistribusi offline di APK, jumlah speaker perempuan, dan apakah satu speaker dapat direkam khusus untuk seluruh naskah transaksi. Jangan membeli dataset ASR umum bila kebutuhan sebenarnya adalah voice prompt aplikasi.


## Audit jalur suara sintetis yang sudah ada di repositori

Pemeriksaan kode menemukan workflow `.github/workflows/build-edge-neural-voice.yml` mengonfigurasi `id-ID-GadisNeural` pada proyek Cloudflare Edge TTS. Ini adalah **neural text-to-speech**, bukan rekaman manusia. Jalur lokal `LocalFemaleTts.kt` juga memakai Android TextToSpeech. Keduanya tidak memenuhi syarat “suara manusia asli”.

Jalur Edge menerima teks pengumuman melalui HTTP POST dan mengembalikan audio MP3. Karena teks pengumuman transaksi dapat memuat nominal, nama, atau informasi rekening, jalur remote tidak boleh dianggap privat/offline. Sebelum diaktifkan untuk transaksi nyata, perlu pemeriksaan syarat layanan, pemrosesan data, retensi, dan persetujuan pengguna. Untuk target akhir yang benar-benar offline, voice pack manusia harus dibundel di APK dan dimainkan secara lokal tanpa mengirim teks transaksi ke server suara.

**Keputusan:** workflow Edge TTS tidak dipakai sebagai pengganti voice pack manusia. Keberadaan suara neural perempuan tidak boleh dipromosikan sebagai rekaman perempuan asli.


## Ketentuan penggunaan internal pribadi dan bisnis

Aplikasi ini ditujukan untuk pemilik dan staf internal, bukan distribusi publik. Pembatasan audiens tersebut mengurangi kebutuhan distribusi luas, tetapi **pemakaian untuk operasional bisnis tetap harus diperlakukan sebagai penggunaan komersial**. Karena itu:

- Rekaman CC0 dapat dipakai setelah isi audio, identitas/transkrip, dan kualitasnya benar-benar diverifikasi.
- Rekaman dari pengisi suara berbayar harus memiliki izin tertulis untuk penggunaan internal bisnis, pemotongan/penyuntingan, penyimpanan offline, dan pembundelan di APK yang dipasang pada perangkat milik bisnis.
- Tidak perlu meminta hak untuk menjual ulang atau mempublikasikan voice pack kepada pihak lain jika memang tidak akan dilakukan; namun hak memasukkan audio ke APK dan memasang APK pada perangkat operasional tetap harus disebut eksplisit.
- Jangan mengunggah voice pack ke repositori publik. Simpan aset berizin sebagai aset privat pada proses build, dan jangan memasukkan rekaman pelanggan/transaksi nyata ke materi demonstrasi.
- Tidak ada pembelian jasa atau dataset yang dilakukan otomatis. Harga dan izin harus disetujui sebelum ada transaksi.

## Kandidat pengisi suara manusia untuk paket internal

Halaman layanan [Fastwork — Voice Over Wanita Indonesia](https://fastwork.id/user/neyvoice/voice-over-29491846) menampilkan paket komersial Bahasa Indonesia mulai Rp1,2 juta, tetapi deskripsinya perlu dikonfirmasi untuk hak pembundelan audio ke APK internal. [Fiverr — Miftah, Indonesian female voice-over](https://www.fiverr.com/callmemiftah/record-a-professional-indonesian-voice-over) menyatakan commercial rights tersedia sebagai add-on. Kedua halaman ini hanya kandidat; belum ada pemesanan, pembayaran, persetujuan lisensi APK, atau file rekaman yang diterima.



## Keputusan pemilik: hanya sumber gratis

Pada 30 Desember 2026, pemilik menetapkan bahwa pekerjaan voice pack tidak boleh menimbulkan biaya. Dengan demikian, seluruh opsi voice-over berbayar, dataset berbayar, API berlangganan, dan layanan cloud berbayar dikeluarkan dari rencana.

### Sumber gratis yang boleh diteliti

- [Mozilla Common Voice Scripted Speech 28.0 — Indonesian](https://mozilladatacollective.com/datasets/cmxnw4e4n00dr06mnab5b4b8a) berlisensi CC0-1.0 dan berisi rekaman ujaran Bahasa Indonesia. Dataset berukuran sekitar 1,43 GB dan bersifat multi-penutur. Dataset ini tidak boleh dipakai untuk mengkloning atau meniru suara penutur; jangan mencoba mengidentifikasi penutur. Dataset ini bukan paket voice prompt transaksi dan tidak menjamin satu suara perempuan yang konsisten.
- [Wikimedia Commons — AmeliaWardani, “tipis”](https://commons.wikimedia.org/wiki/File:LL-Q9240_(ind)-AmeliaWardani-tipis.wav) adalah rekaman kata Bahasa Indonesia dengan transkrip eksplisit dan lisensi CC0. Ini contoh sumber satu kata yang dapat diverifikasi, tetapi tidak cukup untuk pengumuman transaksi.
- [Wikimedia Commons — Ria Lian, “Pengamatan”](https://commons.wikimedia.org/wiki/File:LL-Q9240_(ind)-Ria_Lian-Pengamatan.wav) juga memiliki transkrip eksplisit dan CC0, tetapi berasal dari pembicara berbeda; jangan digabungkan seolah-olah satu suara.
- [Wikimedia Commons — Four (number).wav](https://commons.wikimedia.org/wiki/File:Four_(number).wav), [Nine (number).wav](https://commons.wikimedia.org/wiki/File:Nine_(number).wav), dan [Zero (number).wav](https://commons.wikimedia.org/wiki/File:Zero_(number).wav) berstatus CC0 dan masuk kategori rekaman perempuan berbahasa Indonesia. Nama file tidak membuktikan kata yang terdengar; wajib dengarkan dan verifikasi sebelum dipakai.

### Batas implementasi

Tidak boleh memasukkan klip yang belum didengar dan dicocokkan dengan transkrip. Tidak boleh mencampur beberapa pembicara untuk membentuk satu suara perempuan. Tidak boleh mengklaim paket suara manusia telah selesai hanya karena beberapa klip CC0 ditemukan. Jika sumber gratis yang konsisten tidak mencukupi, aplikasi tetap memakai label TTS Android secara jujur sampai tersedia rekaman manusia yang layak; mode rekaman manusia tidak boleh diaktifkan setengah jadi.

### Status biaya

Biaya yang disetujui: Rp0. Tidak ada pemesanan, pembelian, donasi, atau langganan yang dilakukan. Tidak ada opsi berbayar yang boleh dijalankan tanpa instruksi baru yang eksplisit.



## Keputusan terbaru pemilik: suara AI diperbolehkan, tetap gratis

Pemilik menyetujui penggunaan suara AI/TTS. Prioritas implementasi berubah dari menunggu rekaman manusia menjadi suara AI Bahasa Indonesia tanpa biaya layanan.

- Mode utama: Android TextToSpeech lokal, tanpa API berbayar, tanpa langganan, dan tanpa mengirim teks transaksi ke server suara.
- Mesin memilih suara Bahasa Indonesia yang tersedia dan memprioritaskan voice yang tidak memerlukan koneksi jaringan. Jika paket offline tidak tersedia, ketersediaan suara bergantung pada engine/paket TTS perangkat; jangan menjanjikan offline sebelum diuji.
- Nama voice yang mengandung petunjuk “female/woman” hanya heuristik, bukan jaminan gender. Aplikasi tidak boleh menjanjikan suara perempuan di semua HP.
- Android 11 membutuhkan deklarasi package visibility untuk layanan TTS pada manifest; deklarasi tersebut telah ditambahkan.
- Jalur cloud/neural TTS tidak dijadikan default karena dapat mengirim teks transaksi ke pihak ketiga serta ketersediaan dan ketentuan gratisnya tidak dijamin.
- Pengaturan, tes suara, dan layar utama harus menyebut dengan jujur bahwa ini suara AI/TTS Android.

Biaya yang disetujui tetap Rp0. Tidak ada API berbayar, pembelian, atau langganan.
