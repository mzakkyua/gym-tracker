# GYM TRACKER --- PRODUCT REQUIREMENTS DOCUMENT

**Dokumen:** Product Brief & PRD\
**Versi:** 1.0\
**Tanggal:** 11 November 2026\
**Status:** Baseline spesifikasi untuk review dan handoff engineering\
**Nama produk:** Gym Tracker (nama kerja; belum final)\
**Platform:** Android native\
**Pemilik keputusan produk:** User / Product Owner

## 1. Ringkasan Produk

Gym Tracker adalah aplikasi Android personal untuk mencatat sesi latihan
gym, menyimpan performa per set, dan memantau perkembangan latihan dari
waktu ke waktu. Aplikasi dirancang local-first, single-user, tanpa akun,
tanpa backend, dan tanpa cloud sync pada MVP.

Pengguna membuat Workout Plan sendiri dari Personal Exercise List,
memilih Plan untuk memulai sesi, mencatat set secara dinamis,
menggunakan Rest Timer, menyimpan Workout Summary, lalu melihat histori,
kalender, statistik, grafik progres, dan Personal Records.

Prinsip utama produk: 1. Catatan workout harus mudah dan cepat
dimasukkan ketika pengguna sedang berlatih. 2. Data historis tidak boleh
rusak akibat perubahan Exercise atau Workout Plan. 3. Statistik dan PR
harus berasal dari data workout tersimpan yang valid. 4. Aplikasi harus
tetap berfungsi tanpa internet. 5. Backup dan restore harus transparan
dan aman terhadap kegagalan.

## 2. Tujuan dan Bukan Tujuan

### 2.1 Tujuan

-   Membuat dan mengelola Workout Plan personal.
-   Mengelola Exercise dan Category buatan pengguna.
-   Mencatat latihan per sesi dan per set.
-   Menyimpan tanggal, waktu, durasi aktif, serta catatan sesi.
-   Menyediakan Previous Performance, Workout History, Calendar,
    Dashboard, Analytics, dan PR.
-   Menyediakan backup otomatis/manual, restore, serta export CSV/XLSX.
-   Menjaga data lokal dan menyediakan kontrol penghapusan yang jelas.

### 2.2 Bukan tujuan MVP

-   Login, registrasi, multi-user, backend, atau cloud sync.
-   Social feed, komunitas, coaching, atau program latihan bawaan.
-   Built-in exercise library.
-   Wear OS, integrasi smartwatch, sensor, GPS, atau Health Connect.
-   Import CSV/Excel umum.
-   Estimated 1RM (ditunda ke fase lanjutan).
-   Perhitungan berat badan pengguna untuk volume Bodyweight.
-   PDF export.

## 3. Pengguna dan Model Produk

-   Satu pengguna pada satu instalasi aplikasi.
-   Tidak ada profil akun atau autentikasi aplikasi.
-   Data utama disimpan di perangkat.
-   Fungsi inti tidak membutuhkan koneksi internet.
-   Keamanan dasar mengandalkan sandbox aplikasi dan keamanan perangkat
    Android.
-   Tidak ada telemetry/analytics pihak ketiga pada MVP kecuali kelak
    disetujui secara eksplisit.

## 4. Navigasi dan Struktur Informasi

Bottom Navigation utama: 1. **Dashboard** --- ringkasan statistik,
kalender aktivitas, recent workout, dan shortcut Start/Resume. 2.
**Workout** --- Workout Plans, Exercise List, Category Management, dan
Start Workout. 3. **History** --- seluruh sesi tersimpan, pencarian,
filter, sorting, dan detail. 4. **Analytics** --- Overall, Exercise
Progress, Volume, dan Personal Records.

Settings diakses dari ikon/menu sekunder, dengan kategori: - General -
Workout - Rest Timer - Data Management - About

Calendar dapat ditampilkan sebagai bagian Dashboard dan dibuka ke
tampilan kalender bulanan penuh.

### 4.1 Aturan navigasi saat workout aktif

-   Workout aktif mengunci Bottom Navigation.
-   Pengguna harus Pause Workout sebelum berpindah ke halaman lain.
-   Ketika paused, sesi bersifat read-only sampai Resume.
-   Saat aplikasi dibuka kembali dan draft ditemukan, pengguna ditawari
    Resume atau Discard.
-   Hanya satu draft aktif diperbolehkan.
-   Dashboard shortcut menampilkan Start Workout atau Resume Workout
    sesuai status draft.

## 5. Functional Requirements

### 5.1 Personal Exercise Management

-   Tidak ada built-in Exercise Library.
-   Pengguna membuat, mengedit, mengarsipkan, memulihkan, dan menghapus
    Exercise.
-   Exercise memiliki ID stabil, nama, tipe, status, timestamp, dan
    relasi Category.
-   Tipe Exercise:
    -   `WEIGHTED`: Weight + Reps.
    -   `BODYWEIGHT`: mode per set: Reps Only, Added Weight, Assisted
        Weight.
    -   `DURATION`: Duration + optional Additional Weight.
-   Nama Exercise unik menggunakan normalized comparison:
    -   trim spasi awal/akhir;
    -   gabungkan whitespace berulang;
    -   perbandingan tidak membedakan kapitalisasi.
-   Exercise archived tetap memesan nama dan tersembunyi dari pemilihan
    Plan baru.
-   Global Rename: perubahan nama memperbarui nama yang ditampilkan di
    seluruh histori yang mengacu pada Exercise ID yang sama.
-   Perubahan tipe berlaku untuk sesi berikutnya; snapshot dan set
    historis mempertahankan tipe/format saat dicatat.
-   Exercise List mendukung List dan Card; List adalah default.
-   Advanced Search mendukung nama, kategori, tipe, dan filter gabungan.
-   Logika filter: OR di dalam kelompok filter yang sama; AND
    antar-kelompok filter.

#### Archive dan permanent delete Exercise

-   Archive menyembunyikan Exercise dari pemilihan Plan baru.
-   Exercise archived yang sudah ada di Plan tetap dapat digunakan dari
    Plan tersebut.
-   Permanent delete menghapus Exercise dari pengelolaan aktif, tetapi
    referensi Plan dan History dipertahankan sebagai
    tombstone/historical reference.
-   Exercise deleted yang masih direferensikan Plan tetap dapat
    digunakan melalui Plan lama; di Plan Builder ditampilkan label
    `Deleted`, detail tidak dapat diedit, dapat dihapus dari Plan, dan
    tidak dapat ditambahkan kembali.
-   Nama Exercise yang dihapus permanen boleh digunakan kembali jika
    tidak ada lagi referensi Plan yang masih dipertahankan. Untuk
    mencegah konflik saat Plan archived dipulihkan, implementasi
    sebaiknya menganggap relasi pada Plan aktif maupun archived sebagai
    referensi yang masih memesan nama sampai relasi tersebut dihapus.
-   ID Exercise lama tidak boleh digunakan ulang.

### 5.2 Categories

-   Category dibuat pengguna; tidak ada kategori bawaan.
-   Satu Exercise dapat memiliki nol, satu, atau banyak Category.
-   Relasi many-to-many.
-   Category opsional saat membuat Exercise.
-   Nama Category normalized unique dengan aturan normalisasi yang sama.
-   Category Management hanya List View.
-   Sorting: Alphabetical atau Custom Ordering (drag & drop).
-   Menghapus Category menghapus Category dan seluruh relasinya, tetapi
    tidak menghapus Exercise maupun History.
-   Nama Category yang dihapus boleh dibuat ulang sebagai Category baru
    dengan ID berbeda.
-   Saat membuat/mengedit Exercise, Category dipilih melalui
    multi-select checklist.
-   Pengguna dapat membuat Category baru langsung dari form Exercise
    melalui modal `Create Category`; setelah berhasil, Category otomatis
    terpilih.

### 5.3 Workout Plans

-   Workout Plan adalah satu-satunya cara memulai workout; tidak ada
    Free Workout.
-   Plan berisi nama dan daftar Exercise terurut; tidak memiliki
    description/notes atau target set/reps/weight.
-   Nama Plan boleh duplikat; ID Plan harus unik.
-   Unlimited Plans dan tidak ada batas produk untuk jumlah Exercise per
    Plan.
-   Plan wajib memiliki minimal satu Exercise untuk disimpan.
-   Exercise yang sama tidak boleh muncul dua kali dalam satu Plan,
    tetapi boleh muncul di beberapa Plan.
-   Plan Builder menggunakan multi-select, pencarian, filter
    kategori/tipe, dan drag & drop.
-   Exercise baru dapat dibuat langsung dari Plan Builder dan otomatis
    ditambahkan ke Personal Exercise List serta dipilih untuk Plan.
-   Plan dapat diedit, diarsipkan/dipulihkan, dan dihapus permanen.
-   Plan archived tidak dapat digunakan untuk memulai sesi baru sampai
    dipulihkan.
-   Menghapus Plan tidak menghapus Workout History.
-   Perubahan Plan hanya berlaku untuk sesi mendatang.
-   Ketika workout dimulai, aplikasi membuat snapshot nama Plan,
    Exercise ID/name/type, dan urutan. Perubahan Plan atau Exercise
    setelah itu tidak mengubah sesi aktif maupun histori.
-   Jika Plan memiliki Exercise yang telah dihapus permanen, Exercise
    tersebut tetap dapat digunakan dari Plan lama sesuai
    snapshot/referensinya.

### 5.4 Workout Session dan Set Recording

-   Sesi dimulai dengan memilih Plan aktif.
-   Satu sesi aktif pada satu waktu.
-   Saat dimulai, setiap Exercise menampilkan Previous Performance
    paling baru dari sesi tersimpan sebelumnya yang memiliki set valid
    untuk Exercise tersebut.
-   Previous Performance bersifat referensi; input sesi baru tetap
    kosong.
-   Set dinamis: satu baris kosong awal per Exercise; pengguna dapat
    menambah/menghapus set.
-   Penomoran Set diperbarui mengikuti urutan.
-   Tombol Complete Set menandai set selesai dan memulai Rest Timer
    otomatis.
-   Mengedit set Completed tidak mengubah status Completed dan tidak
    me-reset timer.
-   Penghapusan set saat workout aktif langsung dilakukan dengan Undo
    singkat; timer tidak terpengaruh.
-   Bodyweight mode ditentukan per set, bukan per Exercise.
-   Workout Note: satu catatan teks bebas per sesi, maksimal 1.000
    karakter; autosave pada draft; tidak ada note per Exercise.
-   Pengguna boleh melewati Exercise.
-   Exercise dianggap Completed jika memiliki set valid yang tersimpan;
    jika tidak, Skipped. Status tidak dapat diubah manual.
-   Workout tidak dapat disimpan jika tidak memiliki minimal satu set
    valid.
-   Finish Workout membuka Summary; pengguna dapat kembali untuk
    mengedit sebelum Save.
-   Save Workout memerlukan konfirmasi eksplisit.
-   Setelah tersimpan, pengguna tetap di Summary dan dapat memilih Go to
    Dashboard atau View Workout History.

#### Validasi Set saat Finish/Save

-   Set dengan semua field wajib lengkap dan valid otomatis menjadi
    Completed meskipun tombol Complete Set belum ditekan.
-   Set kosong/tidak lengkap tidak masuk data permanen.
-   Jika ada set tidak lengkap, tampilkan peringatan. Pengguna boleh
    melanjutkan; set tidak lengkap diabaikan.
-   Set valid yang belum ditandai Completed otomatis diselesaikan saat
    penyimpanan.
-   Jika tidak ada set valid, penyimpanan ditolak; pengguna harus
    melanjutkan atau membuang draft.
-   Set tidak valid tidak masuk History, statistik, volume, grafik, atau
    PR.

### 5.5 Exercise Input Rules

  Exercise Type / Mode           Required fields         Optional fields
  ------------------------------ ----------------------- -------------------
  Weighted                       Weight, Reps            ---
  Bodyweight / Reps Only         Reps                    ---
  Bodyweight / Added Weight      Added Weight, Reps      ---
  Bodyweight / Assisted Weight   Assisted Weight, Reps   ---
  Duration                       Duration                Additional Weight

-   Weight Weighted boleh `0`; nilai negatif tidak boleh.
-   Added Weight dan Assisted Weight harus lebih besar dari `0`.
-   Reps bilangan bulat positif.
-   Duration minimal 1 detik dan ditampilkan `mm:ss`.
-   Input kosong berbeda dari nilai nol.
-   Weight mendukung maksimal dua angka desimal pada unit tampilan.
-   Unit default kg; pilihan kg/lb.
-   Data disimpan dalam satuan kanonis dengan presisi cukup untuk
    menghindari conversion drift; rekomendasi implementasi: integer
    milligrams.
-   Mengganti unit mengubah tampilan semua histori, bukan nilai dasar
    yang tersimpan.
-   Bodyweight pengguna sendiri tidak direkam pada MVP.

### 5.6 Rest Timer

-   Hybrid: dapat dimulai otomatis setelah Complete Set atau secara
    manual.
-   Satu timer global pada satu waktu.
-   Default 3 menit / 180 detik.
-   Preset: 30s, 60s, 90s, 2m, 3m, 5m; custom duration.
-   Pengguna dapat mengubah default dan durasi saat workout aktif.
-   Perubahan default tidak mengubah timer yang sedang berjalan kecuali
    pengguna memilih Apply.
-   Timer mendukung pause, resume, skip, reset.
-   Ketika timer berakhir: notifikasi; tidak auto-restart.
-   Notifikasi Audio, Visual, dan Vibration dapat diatur secara
    independen.
-   Jika timer berjalan dan pengguna menekan Start lagi, tampilkan
    `Restart Timer` atau `Continue Current Timer`.
-   Workout Pause otomatis mem-pause timer dan menyimpan sisa waktu.
-   Workout Resume melanjutkan timer dari sisa waktu.
-   Workout selesai/dibuang menghentikan timer.
-   Timer tetap berjalan saat app berada di background atau di-swipe
    dari Recent Apps.
-   Force Stop oleh pengguna atau kebijakan sistem dapat menghentikan
    alarm; jangan menjanjikan timer tetap berjalan setelah Force Stop.
-   Saat reboot, sistem mencoba memulihkan alarm aktif dari data draft
    yang tersimpan; jika deadline telah lewat, notifikasi dapat
    dikeluarkan setelah sistem mengizinkan.
-   Exact alarm memakai `SCHEDULE_EXACT_ALARM` dengan penjelasan izin
    dan graceful fallback jika ditolak.
-   Android 13+ membutuhkan izin notifikasi untuk menampilkan
    notifikasi; izin ini berbeda dari exact alarm.
-   Android versi 8--12 tidak memiliki runtime notification permission
    yang sama dengan Android 13+.

### 5.7 Pause, Draft, Resume, Discard

-   Workout memiliki Pause & Resume.
-   Active Duration hanya menghitung waktu aktif; waktu pause
    dikecualikan.
-   Saat paused: timer dan Active Duration berhenti; data terlihat
    read-only.
-   Draft autosave mencakup snapshot Plan/Exercise, Set, status, timer,
    note, timestamp, dan active duration.
-   Draft disimpan lokal dan tidak masuk History/Analytics/PR sampai
    Save.
-   Saat app dibuka kembali, tawarkan Resume atau Discard.
-   Discard draft wajib konfirmasi; `Keep Workout` dan
    `Discard Permanently`.
-   Draft tidak dimasukkan ke backup otomatis/manual.
-   Reset All Data menghapus draft.

### 5.8 Workout Summary

Summary memiliki Overview dan Expandable Exercise Details.

Overview: - Nama Plan snapshot. - Tanggal. - Start/End Time. - Active
Duration. - Jumlah Exercise Completed dan Skipped. - Total Set valid. -
Total Reps. - Total Volume. - Personal Records baru. - Workout Note.

Detail per Exercise: - Nama dan tipe snapshot. - Status
Completed/Skipped. - Semua set valid dengan mode, Weight, Reps, Duration
sesuai jenis. - Set yang tidak valid/diabaikan tidak ditampilkan sebagai
performa tersimpan.

### 5.9 Workout History

-   Menampilkan semua sesi tersimpan secara kronologis.
-   Card View default; List View tersedia.
-   Search berdasarkan Plan name.
-   Filter tanggal/rentang tanggal, Plan, dan Exercise.
-   Filter dapat dikombinasikan.
-   Sorting: Newest First (default), Oldest First, Duration, Total
    Volume.
-   Pencarian Exercise lintas sesi.
-   Membuka detail sesi.
-   Edit dan Delete tersedia.
-   Delete memerlukan konfirmasi; setelah delete tampilkan Undo selama 5
    detik. Setelah waktu habis, penghapusan permanen.
-   Delete tidak menghapus Plan/Exercise/Category.
-   Semua statistik, grafik, volume, dan PR dihitung ulang setelah
    edit/delete.

#### Limited History Editing

Boleh: - Mengubah tanggal, Start Time, End Time, Note. - Mengubah nilai
set yang sudah ada. - Mengubah mode Bodyweight per set. - Menambah atau
menghapus Set pada Exercise yang sudah ada.

Tidak boleh: - Menambah, menghapus, atau mengganti Exercise pada sesi. -
Mengubah snapshot Plan. - Mengubah identitas Exercise historis.

Set baru di History dimulai belum lengkap; ketika disimpan, set valid
menjadi Completed dan set tidak lengkap diabaikan setelah peringatan.
Status Exercise dihitung ulang dari keberadaan set valid.

### 5.10 Calendar

-   Tampilan kalender bulanan interaktif.
-   Navigasi bulan sebelumnya/berikutnya dan Month & Year Picker.
-   Hari dengan workout menampilkan dot dan jumlah aktivitas.
-   Mendukung beberapa workout dalam satu hari.
-   Memilih tanggal membuka Bottom Sheet berisi daftar sesi pada tanggal
    tersebut.
-   Memilih sesi membuka Workout Detail.
-   Back navigation kembali ke sumber sebelumnya dan mempertahankan
    konteks jika memungkinkan.
-   Kalender mengikuti tanggal lokal perangkat.

### 5.11 Dashboard

Balanced Dashboard: - Shortcut Start Workout / Resume Workout. -
Statistik All-Time dan periode This Week, This Month, This Year. -
Activity Calendar. - Recent Workout. - Ringkasan frekuensi, set, reps,
volume, dan durasi. - Cards dan charts; Dashboard tetap ringkas,
analisis detail berada di Analytics. - Week start mengikuti locale;
default Indonesia/Monday direkomendasikan.

### 5.12 Progress Analytics

Halaman Analytics memiliki ringkasan di atas dan tab: 1. Overall 2.
Exercise Progress 3. Volume 4. Personal Records

Overall Workout Statistics: - Total sessions. - Total exercises. - Total
sets. - Total reps. - Total volume. - Average duration. - Workout
frequency per week/month.

Exercise Progress: - Metric selector: Weight, Reps, Volume, Duration. -
Date ranges: 7d, 30d, 3m, 6m, 1y, All Time, Custom Date Range. -
Comparison: Previous Session dan Best Performance. - Grafik satu titik
per sesi, bukan per set. - Memilih titik membuka Workout Detail. -
Previous Session = sesi tersimpan paling baru yang memiliki data metrik
relevan. - Best Performance = nilai terbaik di dalam rentang tanggal
aktif; berbeda dari PR all-time. - Global date filter berlaku untuk
semua tab; tab dapat memiliki local override. - Data yang tidak relevan
tidak diisi nol palsu; titik tanpa data metrik tidak dibuat. -
Bodyweight Reps dapat membandingkan Reps Only, Added Weight, Assisted
Weight. - Bodyweight Weight dan Volume hanya menggunakan Added Weight;
Assisted Weight bukan beban yang diangkat. - Duration Weight hanya
menggunakan Additional Weight jika ada. - Exercise type change tidak
mengubah histori lama.

Volume: - Weighted: Weight × Reps per set. - Bodyweight Added Weight:
Added Weight × Reps per set. - Bodyweight Reps Only: tidak menghasilkan
volume. - Bodyweight Assisted Weight: tidak menghasilkan volume. -
Duration: tidak menghasilkan volume, termasuk Duration dengan Additional
Weight. - Total Volume per Exercise per Session = jumlah volume set yang
eligible. - Total Volume Workout = jumlah volume seluruh Exercise pada
sesi. - Nilai kanonis menggunakan kg; tampilan mengikuti unit pilihan
pengguna.

### 5.13 Personal Records

MVP mendukung: - Max Weight: beban tertinggi per set untuk Weighted,
Bodyweight Added Weight, dan Duration Additional Weight. Tidak berlaku
untuk Assisted Weight. Nilai 0 bukan PR baru. - Max Reps: reps tertinggi
per set untuk semua tipe/mode yang memiliki Reps. - Max Volume: total
volume tertinggi satu Exercise dalam satu sesi; hanya jenis/mode yang
menghasilkan volume. - Max Duration: durasi terlama satu set Duration.

Aturan: - Hanya set valid/Completed. - PR dihitung saat workout
disimpan. - Notifikasi PR muncul saat Save dan di Analytics, hanya jika
benar-benar ada PR baru. - Nilai sama dengan PR sebelumnya bukan PR
baru. - Tie tidak menghasilkan notifikasi; pencapaian pertama menjadi
source record. Jika source dihapus/diedit, hitung ulang dan pilih source
valid tertua untuk nilai yang sama. - Edit/delete History memicu
recalculation. - PR dikelompokkan berdasarkan Exercise dan Record
Type. - PR detail memuat nilai, tanggal, Plan, set/reps/duration/volume
context, dan progression history. - Estimated 1RM ditunda ke fase
lanjutan.

### 5.14 Date & Time

-   Start/End Time otomatis mengikuti waktu perangkat.
-   User dapat mengoreksi tanggal/waktu pada History.
-   Future date tidak diperbolehkan.
-   Sesi boleh melewati tengah malam.
-   End Time tidak boleh sebelum Start Time.
-   Active Duration disimpan terpisah dan tidak berubah hanya karena
    koreksi tanggal/waktu.
-   Simpan instant dan zona/offset lokal yang relevan agar histori
    stabil saat zona waktu perangkat berubah.

### 5.15 Backup & Restore

Backup otomatis: - Setelah setiap workout berhasil disimpan. - Backup
harian saat aplikasi pertama kali dibuka pada hari tersebut jika belum
ada backup sukses hari itu. - Maksimal 7 backup otomatis (rolling
retention). - Backup baru harus berhasil sebelum backup lama dihapus. -
Backup gagal tidak membatalkan penyimpanan workout. - Tampilkan
peringatan dan jadwalkan retry; WorkManager dapat digunakan untuk
retry. - Backup internal app storage. - Tidak dienkripsi; tampilkan
peringatan bahwa file dapat dibaca jika diakses pihak lain.

Manual backup: - Disimpan di lokasi yang dipilih pengguna melalui
Android Storage Access Framework. - User-accessible storage seperti
Documents/Downloads. - Tidak dienkripsi. - Tidak menyertakan Draft atau
App Settings. - Mencakup data permanen: History, Plans, Exercises,
Categories, Set Details, PR/historical references.

Format backup: - Ekstensi khusus `.gymbackup`. - Paket ZIP berisi
manifest, data, schema version, app version, createdAt, dan checksum. -
Restore hanya melalui aplikasi. - Tidak sama dengan CSV/XLSX export.

Restore: - Validasi format, versi, kelengkapan, checksum sebelum
menyentuh data aktif. - Tampilkan metadata dan jumlah data. - Replace
All, bukan merge. - Buat Safety Backup sebelum restore. - Restore
dilakukan secara atomic/transaksional. - Jika berhasil, Safety Backup
sementara dihapus. - Jika gagal, rollback dan pertahankan Safety
Backup. - Backup dari format versi lebih baru yang tidak kompatibel
ditolak. - Izin Android tidak ikut dipulihkan.

### 5.16 Export

-   Format: CSV dan Excel `.xlsx`.
-   Full Export dan Selective Export.
-   Selective Export hanya satu filter per ekspor: Date Range OR Workout
    Plan OR Exercise.
-   Excel satu workbook, enam sheet: Workout History, Workout Plans,
    Exercises, Categories, Set Details, Personal Records.
-   CSV menghasilkan file terpisah per tipe data dan dikemas dalam ZIP.
-   Full Export mempertahankan konteks historis, termasuk archived
    entities dan tombstone/historical references yang masih dibutuhkan.
-   Data yang sudah tidak memiliki referensi dan tidak diperlukan untuk
    histori tidak perlu diekspor.
-   Selective Export menyertakan relasi minimum yang diperlukan untuk
    memahami data hasil ekspor.
-   Kolom menggunakan nama Inggris; tanggal ISO 8601; angka numerik;
    berat menggunakan unit tampilan yang dipilih; ID mempertahankan
    relasi.
-   Tidak ada import CSV/Excel pada MVP.
-   Export tidak mengubah data asli.

### 5.17 Settings & Onboarding

Settings Overview dengan kategori General, Workout, Rest Timer, Data
Management, About.

General: - Theme: System Default (default), Light, Dark; perubahan
langsung. - Language: Bahasa Indonesia (default) dan English. -
User-generated data (Exercise/Plan/Notes) tidak diterjemahkan. - Weight
Unit: kg default, lb tersedia.

Workout: - Preferensi workout yang relevan; tidak menyimpan target
set/reps/weight pada Plan.

Rest Timer: - Default 3 menit. - Preset/custom duration. - Audio,
Visual, Vibration independently configurable.

Data Management: - Automatic Backup status. - Manual Backup. -
Restore. - Export. - Reset All Data.

About: - App version, build info, legal/privacy information.

First-run Setup Wizard: - Opsional dan dapat dilewati. - Steps: Welcome,
Language, Theme, Weight Unit, Workout Preferences, Finish. - Default
jika dilewati: Bahasa Indonesia, System Theme, kg, Rest Timer 3 menit. -
Tidak muncul setiap kali aplikasi dibuka; semua pengaturan tersedia di
Settings.

### 5.18 Reset All Data

-   Settings → Data Management → Reset All Data.
-   Dua tahap konfirmasi.
-   Menghapus Workout History, Plans, Exercises, Categories, PR, active
    draft, dan seluruh automatic backups internal.
-   Mempertahankan App Settings.
-   Manual backup files di luar app storage tidak ikut dihapus.
-   Dialog harus menjelaskan dampak sebelum konfirmasi akhir.

## 6. Non-Functional Requirements

### Reliability

-   Autosave draft dan atomic save.
-   Tidak ada destructive DB migration.
-   Database migration wajib diuji.
-   Restore harus atomic dan tervalidasi.
-   Tidak boleh kehilangan sesi tersimpan akibat backup gagal.

### Performance

-   List/search/filter harus responsif untuk ribuan sesi dan set.
-   Statistik dihitung melalui query/index yang sesuai; hindari query
    per item (N+1).
-   Grafik menggunakan data agregat per sesi.
-   Paginasi/lazy loading untuk History bila diperlukan.

### Privacy & Security

-   Data disimpan dalam app-private storage.
-   Tidak ada akun/server/cloud sync pada MVP.
-   Tidak menambahkan INTERNET permission tanpa kebutuhan yang
    disetujui.
-   Tidak mengirim data workout ke analytics/telemetry pihak ketiga.
-   Backup tidak dienkripsi dan harus diberi warning.
-   Android Auto Backup dan device transfer dinonaktifkan secara
    eksplisit melalui konfigurasi sesuai versi Android.
-   Reset All Data menghapus automatic backups.

### Accessibility & UX

-   Kontras memadai untuk Light/Dark.
-   Target sentuh cukup besar untuk penggunaan di gym.
-   Input angka mudah digunakan.
-   Status set tidak hanya dibedakan dengan warna; gunakan ikon/label.
-   Dialog konfirmasi untuk tindakan destruktif.
-   Empty/error/loading states jelas.
-   Dukungan Bahasa Indonesia dan English.

## 7. Rekomendasi Keputusan UX yang Tidak Memerlukan Gate Tambahan

Berikut keputusan implementasi yang direkomendasikan dan bukan keputusan
eksplisit yang sudah disetujui: - Material 3 dengan visual sederhana,
kontras tinggi, dan komponen yang mudah digunakan saat latihan. - Bottom
Navigation 4 menu; Settings sekunder. - Minggu dimulai Senin untuk
locale Indonesia. - PR tie menggunakan pencapaian valid paling awal;
tidak memicu notifikasi jika nilainya sama. - Saat mengedit History,
perubahan disimpan melalui tombol Save Changes dan satu transaksi. -
Undo Delete 5 detik. - Search/filter state dipertahankan saat kembali
dari detail. - Backup/export menggunakan Android Storage Access
Framework. - Gunakan tombstone untuk Exercise/Plan yang sudah dihapus
tetapi masih direferensikan. - Tidak menambahkan fitur sosial, target
workout, atau rekomendasi latihan otomatis pada MVP.

## 8. Milestone Implementasi

Seluruh milestone di bawah merupakan urutan engineering untuk
menyelesaikan MVP; bukan pemotongan scope produk.

1.  **Foundation:** project setup, design system, navigation, Room,
    DataStore, migration, domain enums.
2.  **Master Data:** Exercise, Category, Workout Plan, archive/delete,
    normalized uniqueness, Plan Builder.
3.  **Workout Engine:** start snapshot, dynamic sets, validation, draft
    autosave, pause/resume, timer, summary/save.
4.  **History & Calendar:** history search/filter/sort, limited editing,
    deletion/undo, calendar.
5.  **Analytics:** aggregations, Previous Performance, charts, volume,
    PR calculation and history.
6.  **Data Management:** automatic/manual backup, restore safety,
    CSV/XLSX export, reset.
7.  **Settings & Polish:** onboarding, theme, language, unit,
    notification permissions, accessibility.
8.  **Release QA:** migration tests, backup/restore tests, timer
    background tests, performance, regression, release build.

## 9. Acceptance Criteria --- Release Gate

MVP belum siap rilis jika salah satu kriteria berikut gagal: - Aplikasi
berjalan offline dan tanpa akun. - Exercise/Category/Plan CRUD sesuai
aturan nama dan referensi. - Plan snapshot melindungi sesi aktif dan
historis dari perubahan master. - Set dinamis dan semua mode input
tervalidasi. - Incomplete set ditangani sesuai aturan; sesi tanpa set
valid tidak dapat disimpan. - Draft pulih setelah process
death/relaunch. - Pause menghentikan Active Duration dan Rest Timer. -
Timer akurat berbasis timestamp dan memiliki graceful fallback izin. -
History edit/delete memperbarui statistik dan PR. - Volume dan PR sesuai
definisi. - Calendar dan dashboard menampilkan data konsisten. - Backup
otomatis mempertahankan 7 versi dan tidak menghapus backup lama saat
backup baru gagal. - Restore invalid tidak mengubah database aktif. -
Restore valid Replace All dan rollback jika gagal. - Reset menghapus
seluruh automatic backups tetapi mempertahankan settings. - CSV/XLSX
export menjaga relasi dan konteks historis. - Tidak ada destructive
migration.

## 10. Risiko dan Hal yang Harus Divalidasi Saat Engineering

1.  **Exact alarm & Google Play policy:** implementasi harus
    memverifikasi kelayakan penggunaan `SCHEDULE_EXACT_ALARM`,
    menjelaskan izin, dan menyediakan fallback.
2.  **Force Stop:** tidak dapat dijanjikan timer tetap berjalan setelah
    pengguna melakukan Force Stop. Scope yang dijanjikan adalah swipe
    away/background normal.
3.  **OEM battery management:** beberapa vendor dapat membatasi
    background/notification; dokumentasikan keterbatasan dan uji
    perangkat nyata.
4.  **Backup unencrypted:** pengguna harus memahami risiko file dapat
    dibaca pihak lain.
5.  **D2D Auto Backup:** `allowBackup=false` saja belum tentu cukup pada
    semua OEM; konfigurasi cloud dan device-transfer harus diuji.
6.  **XLSX library:** lakukan spike teknis untuk memilih library yang
    kompatibel dan tidak membebani memori Android.
7.  **Chart library:** pilih library Compose yang aktif dipelihara atau
    implementasi Canvas sederhana setelah evaluasi.
8.  **Historical references:** tombstone dan snapshot harus dirancang
    sebelum implementasi permanent delete.

## 11. Status Keputusan

### Confirmed by Product Owner

-   Local-first single-user, tanpa login/backend/cloud sync.
-   Plan-only workout.
-   Personal Exercise List; custom categories; multi-category; category
    optional.
-   Normalized unique Exercise dan Category names.
-   Global Rename Exercise; future-only Exercise type changes.
-   Workout Plan snapshots dan historical preservation.
-   Dynamic sets; manual completion + valid auto-completion at save.
-   Bodyweight mode per set.
-   Volume and PR rules; four PR types including Max Duration.
-   Previous Performance and metric comparability rules.
-   Rest Timer behavior and exact-alarm permission preference.
-   Android minimum API 26.
-   Navigation locked while active workout.
-   Draft discard confirmation; no empty workout save.
-   Plan historical snapshot.
-   Backup scope excludes draft/settings; daily/after-save; 7 backups;
    no encryption.
-   Restore Replace All with Safety Backup.
-   Export CSV/XLSX and historical context.
-   Archived Plan cannot start new workout.
-   Plan requires at least one Exercise.
-   Future date prohibited.
-   History Limited Editing; add/delete sets allowed, Exercise structure
    locked.
-   Exercise status derived from valid sets.
-   Workout delete Undo 5 seconds.
-   Weight 0 allowed for Weighted.
-   Android Auto Backup disabled.
-   Reset All Data clears automatic backups and retains settings.

### Recommended, Not Yet Formally Approved

-   Kotlin + Compose + Material 3 + Room + MVVM + Repository.
-   Hilt, DataStore, WorkManager, Navigation Compose.
-   Target SDK 36 for Play distribution as of 11 Nov 2026.
-   UI visual language, chart library, XLSX library.
-   Exact PR tie source selection.
-   Unicode normalization details.
-   Week starts Monday.
-   Detailed numeric upper bounds.
-   Final app name, package ID, icon, and store metadata.

## 12. Product Definition of Done

Product discovery baseline is complete enough to begin technical spikes
and implementation planning. The PRD is not a substitute for design
mockups or code-level API contracts. Engineering must implement against
this PRD, record deviations, and request Product Owner approval for
scope-changing trade-offs.
