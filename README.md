# LnD Compliance API

Prototipe REST API Backend untuk modul **Mandatory Compliance Training & Certification** pada platform Learning & Development (L&D) Corporate University (CorpU). Setiap karyawan diwajibkan menyelesaikan pelatihan kepatuhan (Anti-Money Laundering / APU-PPT) sebelum masa berlakunya habis. API ini mencakup login pengguna, halaman utama, profil pengguna, jumlah user yang sedang login secara real-time berbasis Redis (*Real-Time Logged-In User Counter*), pendaftaran karyawan ke pelatihan, pengiriman nilai akhir pelatihan, dan ringkasan kepatuhan karyawan.

Fokus desain: **konsistensi data transaksi, jejak audit (audit trail), serta keamanan aplikasi sesuai standar perbankan**.

Sesuai dokumen uji teknis, cakupannya adalah **backend saja**. Kontrak respons setiap endpoint bisa dicoba dan diuji lewat Postman, lihat [Pengujian API dengan Postman](#pengujian-api-dengan-postman).

---

## Daftar Isi

- [Tech Stack](#tech-stack)
- [Menjalankan Aplikasi](#menjalankan-aplikasi)
- [Akun dan Data Seeder Awal](#akun-dan-data-seeder-awal)
- [Peta Port](#peta-port)
- [Autentikasi & Sesi Pengguna](#autentikasi--sesi-pengguna)
- [Endpoint API](#endpoint-api)
- [Aturan Bisnis dan Asumsi](#aturan-bisnis-dan-asumsi)
- [Catatan Desain](#catatan-desain)
- [Pengujian](#pengujian)
- [Pengujian API dengan Postman](#pengujian-api-dengan-postman)
- [CI/CD (Jenkins)](#cicd-jenkins)
- [Struktur Proyek](#struktur-proyek)
- [Pengembangan Selanjutnya](#pengembangan-selanjutnya)

---

## Tech Stack

| Area | Teknologi |
|---|---|
| Bahasa / Runtime | Java 25 (LTS) |
| Framework | Spring Boot 4.2 (Spring Web MVC, Spring Data JPA, Spring Security 7, Bean Validation, Actuator) |
| Database relasional | PostgreSQL 17 (runtime), H2 in-memory (test) |
| Redis | Redis 7 (sesi aktif dan Real-Time Logged-In User Counter) |
| Build | Maven (wrapper sudah disertakan) |
| Container | Docker multi-stage build, Docker Compose |
| CI/CD | Jenkins (declarative pipeline berbasis Docker) |
| Pengujian | JUnit 5, Mockito, Spring Boot Test, Postman |

---

## Menjalankan Aplikasi

### Opsi 1: Docker Compose (disarankan)

Kebutuhan: Docker Desktop, atau Docker Engine + Compose v2.

```bash
cp .env.example .env          # lalu ubah nilainya, terutama DB_PASSWORD
docker compose up -d --build
docker compose ps             # tunggu sampai postgres, redis, dan app berstatus "healthy"
curl http://localhost:8081/actuator/health
```

Aplikasi berjalan di **http://localhost:8081**. Data seeder awal otomatis dimasukkan saat pertama kali start.

Untuk mengembalikan data ke kondisi awal:

```bash
docker compose down -v        # -v menghapus volume database
docker compose up -d
```

### Opsi 2: Dari source (pengembangan)

```bash
docker compose up -d postgres redis
./mvnw spring-boot:run        # Windows: .\mvnw.cmd spring-boot:run
```

Aplikasi berjalan di **http://localhost:8080** dan memakai PostgreSQL serta Redis dari container.

Aplikasi yang dijalankan dari source tidak membaca file `.env`. Jika `DB_PASSWORD` di `.env` diubah dari default, set nilai yang sama sebelum menjalankan:

```bash
export DB_PASSWORD=<nilai di .env>        # PowerShell: $env:DB_PASSWORD="<nilai di .env>"
./mvnw spring-boot:run
```

### Menjalankan test

```bash
./mvnw test
```

Test memakai database H2 terisolasi untuk setiap Spring context, sehingga tidak membutuhkan PostgreSQL maupun Redis.

---

## Akun dan Data Seeder Awal

Semua akun memakai password **`Password123!`** (disimpan sebagai `passwordHash` BCrypt).

| NIP | Nama | Role | Kegunaan saat pengujian |
|---|---|---|---|
| `ADM001` | Admin CorpU | `LEARNING_ADMIN` | Mendaftarkan karyawan ke pelatihan, melihat jumlah user yang sedang login, melihat ringkasan kepatuhan karyawan mana pun |
| `EMP001` | Budi Santoso | `EMPLOYEE` | Alur utama: didaftarkan ke pelatihan lalu mengirimkan nilai akhir |
| `EMP002` | Siti Rahayu | `EMPLOYEE` | Skenario akses ditolak (403) dan status `NOT_ASSIGNED` |
| `EMP003` | Andi Wijaya | `EMPLOYEE` | Pernah lulus 13 bulan lalu, sehingga statusnya kini `EXPIRED` (kedaluwarsa) |

| Kode kursus (`code`) | Judul (`title`) | Wajib (`isMandatory`) | Nilai lulus (`passingScore`) | Masa berlaku (`validityMonths`) |
|---|---|---|---|---|
| `APU-PPT-2026` | Anti Pencucian Uang & Pencegahan Pendanaan Terorisme 2026 | ya | 80 | 12 bulan |
| `SOFT-COMM-101` | Effective Business Communication | tidak | 70 | 24 bulan |

---

## Peta Port

| Komponen | Dari source | Docker Compose (dev) | Staging (deploy oleh Jenkins) |
|---|---|---|---|
| Aplikasi | 8080 | 8081 | 8082 |
| PostgreSQL | - | 5437 | 5438 |
| Redis | - | 6379 | 6381 |
| Jenkins UI | - | - | 8091 |

Di dalam jaringan Compose, aplikasi selalu terhubung ke `postgres:5432` dan `redis:6379`. Port di tabel hanya berlaku dari luar container. PostgreSQL dan Redis hanya di-bind ke `127.0.0.1`, sehingga tidak bisa diakses dari perangkat lain di jaringan.

---

## Autentikasi & Sesi Pengguna

1. Panggil `POST /api/auth/login` dengan NIP dan password.
2. Sertakan token yang diterima di setiap request terproteksi:

```
Authorization: Bearer <token>
```

Token berupa **opaque token** (UUID acak) yang disimpan di Redis. Berbeda dengan JWT, token ini tidak berisi data apa pun dan bisa dicabut seketika.

- **TTL sesi:** 15 menit (`app.session.ttl-minutes`) dengan **sliding expiration**. Setiap request yang terautentikasi memperpanjang sesi aktif, sehingga aktivitas biasa berfungsi sebagai *heartbeat*.
- **Satu sesi aktif per pengguna:** login ulang mencabut token sebelumnya.
- **Logout:** `POST /api/auth/logout` menghapus sesi aktif saat itu juga.

> Header `X-User-Nip` / `X-User-Role` yang disebut dokumen sebagai alternatif jika tidak menggunakan sistem token penuh **sengaja tidak didukung**, karena proyek ini memakai token penuh. Header seperti itu bisa diisi bebas oleh siapa pun, sehingga mempercayainya berarti siapa saja bisa mengaku sebagai `LEARNING_ADMIN`. Request yang hanya mengandalkan header tersebut akan mendapat `401`.

---

## Endpoint API

| # | Nama (sesuai dokumen) | Method & Path | Aturan akses | Sukses | Kasus error |
|---|---|---|---|---|---|
| 1 | Login Pengguna | `POST /api/auth/login` | Publik | `200` token + nip, name, role | `400` body tidak valid, `401` NIP **atau** password salah (pesan sama) |
| - | Logout | `POST /api/auth/logout` | Terautentikasi | `204` | `401` |
| 2 | Halaman Utama / Dashboard | `GET /api/home` | Terautentikasi | `200` sapaan, ringkasan status kepatuhan pelatihan wajib, jumlah user yang sedang login | `401` |
| 3 | Profil Pengguna | `GET /api/profile` | Terautentikasi | `200` profil + status sesi aktif | `401` |
| 4 | Jumlah User Sedang Login Real-Time | `GET /api/metrics/logged-in-users` | `LEARNING_ADMIN` | `200` jumlah user, waktu pengambilan data (timestamp / window TTL) | `401`, `403` |
| 5 | Mendaftarkan Karyawan ke Pelatihan | `POST /api/enrollments` | `LEARNING_ADMIN` | `201` enrollment (`ASSIGNED`) | `400`, `401`, `403`, `404` karyawan/kursus, `409` duplikasi enrollment aktif |
| 6 | Mengirimkan Nilai Akhir Pelatihan | `POST /api/enrollments/{id}/submit-score` | `EMPLOYEE` pemilik enrollment | `200` enrollment terbaru | `400` nilai di luar 0-100 atau id tidak valid, `401`, `403` bukan pemilik / bukan employee, `404`, `409` sudah `COMPLETED`/`EXPIRED` atau update bersamaan |
| 7 | Melihat Ringkasan Kepatuhan Karyawan | `GET /api/employees/{nip}/compliance-summary` | `LEARNING_ADMIN` (semua NIP), `EMPLOYEE` (NIP sendiri) | `200` status kepatuhan keseluruhan + status per kursus wajib | `401`, `403`, `404` (hanya admin) |
| - | Health check | `GET /actuator/health` | Publik | `200` dengan `"status":"UP"` | - |

### Format error

Semua error yang ditangani aplikasi, baik dari filter keamanan (401/403) maupun dari controller, memakai bentuk yang sama:

```json
{
  "timestamp": "2026-12-10T01:59:35.515Z",
  "status": 409,
  "error": "Conflict",
  "message": "Employee EMP001 already has an active enrollment for course APU-PPT-2026",
  "path": "/api/enrollments"
}
```

Stack trace tidak pernah dikirim ke client. Error yang tidak terduga mengembalikan pesan `500` umum dan detailnya hanya dicatat di log server.

---

## Aturan Bisnis dan Asumsi

Beberapa perilaku tidak dijelaskan rinci di dokumen. Berikut keputusan yang diambil beserta alasannya.

| Topik | Keputusan | Alasan |
|---|---|---|
| **Duplikasi enrollment aktif** | Enrollment dianggap aktif jika berstatus `ASSIGNED`, `IN_PROGRESS`, atau `COMPLETED` dengan `expiredAt` yang belum lewat. Pendaftaran baru untuk kombinasi karyawan dan kursus yang sama ditolak dengan `409` selama masih ada yang aktif. | Dokumen menulis "cegah duplikasi enrollment **aktif**", yang berarti ada enrollment tidak aktif. Kursus punya masa berlaku, jadi karyawan harus bisa **didaftarkan ulang (recertification) setelah kedaluwarsa**. |
| **Status EXPIRED** | Status yang tersimpan tetap `COMPLETED`, tetapi **ditandai sebagai `EXPIRED`** saat `expiredAt` sudah melewati waktu sekarang. | Dihitung saat dibaca, sehingga tidak perlu scheduler dan hasilnya selalu mutakhir. |
| **Kursus wajib yang belum pernah di-assign** | Ditampilkan di ringkasan kepatuhan karyawan sebagai `NOT_ASSIGNED` dan dihitung `NON_COMPLIANT`. | Jika ringkasan hanya disusun dari enrollment, karyawan tanpa enrollment sama sekali akan dinyatakan `COMPLIANT` (daftar kosong otomatis memenuhi "semua selesai"). Karena itu ringkasan dimulai dari **seluruh pelatihan wajib** (`isMandatory = true`). `NOT_ASSIGNED` hanya ada di DTO respons, tidak pernah disimpan di database. |
| **Beberapa enrollment untuk satu kursus** | Enrollment terbaru (id terbesar) yang menentukan status. | Mendukung riwayat recertification. |
| **Mengirimkan nilai akhir pelatihan** | Diizinkan dari status `ASSIGNED` atau `IN_PROGRESS`. `score >= passingScore` menghasilkan `COMPLETED` dengan `completedAt = now()` dan `expiredAt = completedAt + validityMonths`. `score < passingScore` menghasilkan `IN_PROGRESS`, dan peserta boleh mengulang tanpa batas. | Sesuai dokumen, yang hanya menolak status `COMPLETED` dan `EXPIRED`. Tidak ada endpoint "mulai kursus" terpisah, untuk menghindari over-engineering. |
| **Status kepatuhan keseluruhan** | `COMPLIANT` hanya jika semua pelatihan wajib berstatus `COMPLETED` dan belum kedaluwarsa. Selain itu `NON_COMPLIANT`. | Sesuai dokumen. Berlaku untuk semua role, termasuk `LEARNING_ADMIN`, karena admin juga karyawan. |
| **Jumlah kursus wajib aktif/selesai/kedaluwarsa (halaman utama)** | Ringkasan pelatihan wajib **milik pengguna yang sedang login**: `totalMandatory`, `completed` (selesai), `expired` (kedaluwarsa), dan `pending` (ASSIGNED, IN_PROGRESS, atau belum di-assign). Angka ini terpisah dari `activeUsers` (jumlah user yang sedang login dari Redis). | Dokumen meminta "jumlah kursus wajib aktif/selesai/kedaluwarsa" tanpa definisi. "Aktif" dipetakan ke kursus wajib yang belum selesai (`pending`), dengan `totalMandatory` sebagai pembanding. |
| **Batasi eksposur metrik/detail sesuai role (halaman utama)** | EMPLOYEE hanya melihat jumlah user yang sedang login. `LEARNING_ADMIN` juga melihat detail waktu pengambilan data dan window TTL. | Sesuai dokumen. |
| **Urutan cek akses ringkasan kepatuhan karyawan** | EMPLOYEE yang meminta NIP orang lain mendapat `403` **sebelum** NIP dicari di database. | Jika NIP tidak terdaftar menghasilkan `404` sedangkan NIP terdaftar menghasilkan `403`, karyawan bisa menebak NIP mana yang ada. Login memakai prinsip yang sama: satu pesan untuk NIP salah maupun password salah. |

---

## Catatan Desain

### Pemisahan layer

```
controller  -> layer HTTP yang tipis: validasi (@Valid), cek role (@PreAuthorize), delegasi ke service
service     -> aturan bisnis, transaksi, audit
repository  -> query Spring Data JPA
entity      -> pemetaan JPA
dto         -> record request/response; entity tidak pernah dikembalikan langsung
security    -> filter token, session service Redis, handler 401/403
exception   -> ApiException + global exception handler
```

Respons selalu dibangun dari DTO record, sehingga data sensitif seperti `passwordHash` tidak punya jalur ke client.

### Redis: sesi aktif dan Real-Time Logged-In User Counter

| Key | Tipe | Isi | TTL / expiration |
|---|---|---|---|
| `session:{token}` | Hash | `nip`, `role` | 15 menit, diperpanjang di setiap request |
| `user_session:{nip}` | String | token yang sedang aktif | 15 menit (menjamin satu sesi aktif per pengguna) |
| `active_users` | Sorted Set (ZSET) | member = NIP, score = waktu kedaluwarsa sesi (epoch ms) | Expired score dibersihkan saat dibaca |

Cara menghitung jumlah user yang sedang login: `ZREMRANGEBYSCORE active_users 0 <sekarang>` lalu `ZCARD active_users`. Sesi yang idle/kedaluwarsa otomatis terhitung keluar tanpa cleanup manual. Yang dihitung adalah **unique logged-in user**, bukan jumlah sesi.

### Transaksi dan jejak audit (audit trail)

`POST /api/enrollments/{id}/submit-score` berjalan dalam satu method `@Transactional`: perubahan Enrollment dan penyimpanan `AuditLog` berjalan dalam satu transaksi atomik. `AuditService` **tidak memakai try/catch**, sehingga jika pencatatan AuditLog gagal, exception naik ke atas dan perubahan Enrollment di-rollback. `SubmitScoreRollbackTest` membuktikannya dengan memaksa penyimpanan AuditLog gagal lalu membaca ulang enrollment dari database.

Login **tidak** transaksional, supaya audit `LOGIN_FAILED` tetap tersimpan walaupun request berakhir dengan `401`.

Aksi (`action`) yang dicatat ke AuditLog: `LOGIN_SUCCESS`, `LOGIN_FAILED`, `LOGOUT`, `ENROLL_CREATED`, `SCORE_SUBMITTED`. Setiap entri berisi `performedBy` (NIP pengguna). Entri yang mengubah data juga berisi `oldValue` dan `newValue`, yaitu ringkasan status/nilai sebelum dan sesudah perubahan (misalnya `status=ASSIGNED,score=null` menjadi `status=COMPLETED,score=85`). Token dan password tidak pernah ditulis ke AuditLog maupun log aplikasi.

### Optimistic Locking

`Enrollment` memakai `@Version` (Optimistic Locking). Dua update bersamaan pada enrollment yang sama tidak bisa saling menimpa diam-diam: update kedua gagal dengan `409 Conflict`.

### Keamanan

- Password disimpan sebagai `passwordHash` BCrypt. Untuk NIP yang tidak terdaftar tetap dijalankan perbandingan terhadap hash dummy, sehingga waktu respons tidak membocorkan apakah NIP atau password yang salah.
- Spring Security stateless (tanpa `HttpSession` dan cookie, sehingga proteksi CSRF tidak relevan) dengan otorisasi *deny by default*.
- Kontrol akses (`401` / `403`) dengan respons JSON yang seragam. Header keamanan (`X-Frame-Options`, `X-Content-Type-Options`, `Cache-Control: no-store`) ada di setiap respons.
- Validasi input di semua request body, dengan batas panjang yang mengikuti ukuran kolom.
- Container aplikasi berjalan sebagai user non-root. Container Jenkins untuk staging lokal berjalan sebagai root karena membutuhkan akses ke Docker socket host.
- Kredensial diambil dari environment variable (`.env`, tidak pernah di-commit) atau Jenkins Credentials. Nilai default di `application.yaml` dan `docker-compose.yml` hanya untuk pengembangan lokal.
- PostgreSQL dan Redis hanya di-bind ke `127.0.0.1`.

---

## Pengujian

### Test otomatis (JUnit)

| Kelas test | Jenis | Yang dibuktikan |
|---|---|---|
| `EnrollmentServiceTest` | Unit (Mockito, tanpa Spring) | Lulus / tidak lulus / tepat di batas `passingScore`, perhitungan `expiredAt`, `403` bukan pemilik, `409` enrollment sudah `COMPLETED`, `409` duplikasi enrollment aktif, `404` kursus tidak ditemukan, isi AuditLog |
| `SubmitScoreRollbackTest` | Integrasi (Spring + H2) | Kegagalan penyimpanan AuditLog me-rollback perubahan Enrollment |
| `RepositoryIntegrationTest` | Integrasi (Spring + H2) | Data seeder awal, penyimpanan `passwordHash` BCrypt, query enrollment aktif, strategi fetch tanpa error lazy-loading |
| `LndComplianceApplicationTests` | Smoke | Application context berhasil start |

```bash
./mvnw test                                  # semua test
./mvnw test -Dtest=SubmitScoreRollbackTest   # hanya bukti rollback
```

---

## Pengujian API dengan Postman

File [`postman/lnd-compliance.postman_collection.json`](postman/lnd-compliance.postman_collection.json) berisi **49 request** untuk ketujuh endpoint (ditambah logout dan health check), mencakup kasus sukses dan kasus gagal utama setiap endpoint, dengan **187 assertion otomatis**.

**Tidak perlu input apa pun setelah import.** Request pertama otomatis mencari alamat aplikasi dan memastikan data masih dalam kondisi awal. Token dan ID enrollment disimpan otomatis dari satu request ke request berikutnya, sehingga seluruh collection bisa dijalankan dalam satu kali run.

### Langkah 1: Siapkan aplikasi dengan data seeder awal

Collection membuat enrollment baru, jadi jalankan terhadap database yang baru di-seed:

```bash
docker compose down -v
docker compose up -d --build
docker compose ps             # tunggu sampai postgres, redis, dan app berstatus "healthy"
```

### Langkah 2: Import collection ke Postman

1. Buka Postman, klik **Import** di kiri atas.
2. Pilih file `postman/lnd-compliance.postman_collection.json`, lalu klik **Import**.
3. Collection **LnD Compliance API** muncul di sidebar *Collections*, berisi 10 folder bernomor `00` sampai `09`.

### Langkah 3: Jalankan seluruh test

1. Klik ikon **⋯** di samping nama collection, lalu pilih **Run collection**.
2. Pastikan semua request tercentang dan urutannya tidak diubah (folder `00` sampai `09`).
3. Klik **Run LnD Compliance API**.
4. Hasil yang diharapkan: semua request dan assertion berstatus **Passed**.

Yang dilakukan request pertama (`00 - Persiapan`) secara otomatis:

- **Mendeteksi alamat aplikasi** dengan mencoba berurutan `http://localhost:8081` (Docker Compose), `http://localhost:8080` (dari source), lalu `http://localhost:8082` (staging). Alamat pertama yang merespons disimpan ke variabel `baseUrl` dan dipakai oleh semua request. Jika aplikasi tidak berjalan di 8081, console Postman akan menampilkan *connection refused* untuk port yang dicoba. Itu normal.
- **Memastikan data masih kondisi awal.** Jika data sudah pernah dipakai, run berhenti di request pertama dengan pesan *"Data sudah pernah dipakai. Reset dulu: docker compose down -v lalu docker compose up -d"*. Ini mencegah puluhan kegagalan palsu akibat data lama.

| Folder | Yang diuji |
|---|---|
| 00 - Persiapan | Health check, deteksi alamat aplikasi, dan cek data awal |
| 01 - Login Pengguna | Login 4 akun, password salah dan NIP tidak terdaftar menghasilkan pesan identik, validasi 400, JSON rusak, akses tanpa token dan dengan token tidak valid |
| 02 - Halaman Utama & Profil Pengguna | Detail profil tanpa `passwordHash`, status sesi aktif, ringkasan status kepatuhan pelatihan wajib, eksposur detail sesuai role |
| 03 - Jumlah User Sedang Login Real-Time | 403 untuk EMPLOYEE, unique logged-in user untuk `LEARNING_ADMIN` |
| 04 - Ringkasan Kepatuhan Karyawan (kondisi awal) | `EXPIRED`, `NOT_ASSIGNED`, kursus non-wajib tidak tampil, 403 sebelum 404 |
| 05 - Mendaftarkan Karyawan ke Pelatihan | 403, 400, 404, 201 `ASSIGNED`, 409 duplikasi enrollment aktif, recertification setelah kedaluwarsa |
| 06 - Mengirimkan Nilai Akhir Pelatihan | 403 bukan pemilik dan admin, 400 rentang nilai dan id, 404, `IN_PROGRESS`, `COMPLETED` dengan `expiredAt` +12 bulan, 409 submit ulang |
| 07 - Ringkasan Kepatuhan Karyawan (setelah lulus) | `COMPLIANT` di ringkasan kepatuhan dan halaman utama, enrollment terbaru yang dipakai |
| 08 - Format Error | 404 path tidak dikenal, 405 method salah |
| 09 - Sesi Aktif & Logout | Satu sesi aktif per pengguna (token lama dicabut), logout, akses setelah logout, jumlah user yang sedang login berkurang, lalu token EMP001 dipulihkan |

Setiap respons error juga diperiksa oleh test di level collection untuk memastikan formatnya selalu `ErrorResponse` standar.

### Mencoba endpoint satu per satu

Setiap request juga bisa dikirim manual dengan tombol **Send**, tanpa harus menjalankan login lebih dulu. Jika token akun yang dipakai request masih kosong, atau sudah tidak dipakai lebih dari 14 menit (TTL sesi 15 menit), collection otomatis login ulang dengan akun tersebut sebelum request dikirim.

Perlu diingat, sebagian test bergantung pada kondisi data dan urutan:

- Request di folder `05` sampai `07` mengubah data (membuat enrollment dan mengirimkan nilai). Setelah satu run penuh, mengirim ulang request seperti *Nilai 70 -> IN_PROGRESS* akan mendapat `409`, karena enrollment-nya sudah `COMPLETED`. Itu perilaku API yang benar, bukan error. Untuk mengulang dari awal, reset database seperti di langkah 1.
- Folder `09 - Sesi Aktif & Logout` sengaja mencabut dan me-logout token EMP001 untuk menguji kebijakan satu sesi aktif. Jalankan folder ini secara berurutan, bukan per request.

---

## CI/CD (Jenkins)

`Jenkinsfile` mendefinisikan declarative pipeline untuk branch `main`:

```
Checkout -> Test -> Build Image -> Deploy Staging -> Smoke Test
```

**Pemicu:** Jenkins memeriksa branch `main` sekitar setiap 3 menit (*Poll SCM*) dan berjalan setiap ada commit baru di `main`.

| Stage | Isi |
|---|---|
| Test | `docker build --target test`: menjalankan semua test di image JDK yang sama dengan yang dipakai untuk build. Jika gagal, pipeline berhenti. Laporan JUnit dipublikasikan di Jenkins. |
| Build Image | Membangun image runtime dengan tag nomor build dan `latest`. |
| Deploy Staging | `docker compose -p lnd-staging up -d --wait` dengan port, volume database, dan password DB tersendiri dari Jenkins Credentials (`lnd-staging-db-password`). |
| Smoke Test | Memeriksa `/actuator/health` dan melakukan login sungguhan terhadap stack staging yang baru di-deploy. |
| Post | Jika gagal, menampilkan log aplikasi staging. Selalu menghapus image test dan image tak bertag. |

Semua langkah build berjalan lewat Docker, sehingga Jenkins tidak membutuhkan JDK sendiri.

### Setup Jenkins

```bash
docker compose -f jenkins/docker-compose.yml up -d --build    # UI di http://localhost:8091
docker exec lnd-jenkins cat /var/jenkins_home/secrets/initialAdminPassword
```

1. Pilih *Install suggested plugins* dan buat user admin.
2. Tambahkan credential **Secret text** dengan ID `lnd-staging-db-password`.
3. Buat job **Pipeline**: *Pipeline script from SCM*, Git, repo ini, branch `*/main`, script path `Jenkinsfile`.
4. Jalankan **Build Now** sekali. Build pertama ini sekaligus mengaktifkan Poll SCM.

---

## Struktur Proyek

```
.
├── Dockerfile                  # multi-stage: deps -> test -> build -> runtime (JRE, non-root)
├── docker-compose.yml          # postgres + redis + app (dipakai ulang untuk staging dengan -p lnd-staging)
├── Jenkinsfile                 # pipeline CI/CD
├── jenkins/                    # image Jenkins + Docker CLI dan file compose-nya
├── postman/                    # Postman collection (semua endpoint dan test case)
├── .env.example                # template environment variable
└── src
    ├── main/java/com/corpu/lnd
    │   ├── config/             # SecurityConfig, PasswordEncoderConfig, DataSeeder
    │   ├── controller/         # Auth, Home, Profile, Metrics, Enrollment, Compliance
    │   ├── dto/                # record request/response
    │   ├── entity/             # Employee, Course, Enrollment, AuditLog, enum
    │   ├── exception/          # ApiException, GlobalExceptionHandler
    │   ├── repository/         # repository Spring Data JPA
    │   ├── security/           # TokenAuthFilter, SessionService, handler 401/403
    │   └── service/            # Auth, Enrollment, Compliance, Home, Profile, Metrics, Audit
    └── test/java/com/corpu/lnd # unit test dan integration test
```

---

## Pengembangan Selanjutnya

### Real-Time Logged-In User Counter dengan WebSocket + STOMP

Saat ini jumlah user yang sedang login dibaca dengan cara **pull**: client memanggil `GET /api/metrics/logged-in-users` atau `GET /api/home`, sehingga dashboard harus melakukan polling berkala agar angkanya terlihat bergerak. Pengembangan berikutnya adalah mengubahnya menjadi **push** dengan WebSocket dan protokol STOMP: server langsung mengirim angka terbaru ke semua dashboard `LEARNING_ADMIN` yang terhubung setiap kali ada pengguna yang login, logout, atau sesi aktifnya kedaluwarsa. Hasilnya, angka di layar selalu mutakhir tanpa beban polling ke server, dan endpoint REST yang ada tetap dipakai untuk mengambil nilai awal.
