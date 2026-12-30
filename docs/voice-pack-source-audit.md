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
