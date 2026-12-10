# LnD Compliance API

Prototipe REST API backend untuk modul **Mandatory Compliance Training & Certification** pada platform Learning & Development Corporate University (CorpU). Setiap karyawan wajib menyelesaikan pelatihan kepatuhan (Anti-Money Laundering / APU-PPT) sebelum masa berlaku sertifikasinya habis. API ini mencakup login, halaman utama, profil, penghitung user login _real-time_ berbasis Redis, pendaftaran pelatihan, pengiriman nilai, dan ringkasan kepatuhan.

Fokus desain: **konsistensi data transaksi, jejak audit yang lengkap, dan kontrol akses sesuai standar perbankan**.

Sesuai dokumen uji teknis, cakupannya adalah **backend saja**. Kontrak respons setiap endpoint bisa dicoba dan diuji lewat Postman, lihat [Pengujian API dengan Postman](#pengujian-api-dengan-postman).

---

## Daftar Isi

- [Tech Stack](#tech-stack)
- [Menjalankan Aplikasi](#menjalankan-aplikasi)
- [Akun dan Data Awal](#akun-dan-data-awal)
- [Peta Port](#peta-port)
- [Autentikasi](#autentikasi)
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

| Area                  | Teknologi                                                                                       |
| --------------------- | ----------------------------------------------------------------------------------------------- |
| Bahasa / Runtime      | Java 25 (LTS)                                                                                   |
| Framework             | Spring Boot 4.2 (Spring Web MVC, Spring Data JPA, Spring Security 7, Bean Validation, Actuator) |
| Database              | PostgreSQL 17 (runtime), H2 in-memory (test)                                                    |
| Session store / cache | Redis 7                                                                                         |
| Build                 | Maven (wrapper sudah disertakan)                                                                |
| Container             | Docker multi-stage build, Docker Compose                                                        |
| CI/CD                 | Jenkins (declarative pipeline berbasis Docker)                                                  |
| Pengujian             | JUnit 5, Mockito, Spring Boot Test, Postman                                                     |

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

Aplikasi berjalan di **http://localhost:8081**. Data awal (seed) otomatis dimasukkan saat pertama kali start.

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

### Menjalankan test

```bash
./mvnw test
```

Test memakai database H2 terisolasi untuk setiap Spring context, sehingga tidak membutuhkan PostgreSQL maupun Redis.

---

## Akun dan Data Awal

Semua akun memakai password **`Password123!`** (disimpan sebagai hash BCrypt).

| NIP      | Nama         | Role             | Kegunaan saat pengujian                                                      |
| -------- | ------------ | ---------------- | ---------------------------------------------------------------------------- |
| `ADM001` | Admin CorpU  | `LEARNING_ADMIN` | Mendaftarkan karyawan, melihat metrik, melihat ringkasan kepatuhan siapa pun |
| `EMP001` | Budi Santoso | `EMPLOYEE`       | Alur utama: didaftarkan lalu mengirim nilai                                  |
| `EMP002` | Siti Rahayu  | `EMPLOYEE`       | Skenario akses ditolak (403) dan status `NOT_ASSIGNED`                       |
| `EMP003` | Andi Wijaya  | `EMPLOYEE`       | Pernah lulus 13 bulan lalu, sehingga sertifikasinya kini `EXPIRED`           |

| Kode kursus     | Judul                                                     | Wajib | Nilai lulus | Masa berlaku |
| --------------- | --------------------------------------------------------- | ----- | ----------- | ------------ |
| `APU-PPT-2026`  | Anti Pencucian Uang & Pencegahan Pendanaan Terorisme 2026 | ya    | 80          | 12 bulan     |
| `SOFT-COMM-101` | Effective Business Communication                          | tidak | 70          | 24 bulan     |

---

## Peta Port

| Komponen   | Dari source | Docker Compose (dev) | Staging (deploy oleh Jenkins) |
| ---------- | ----------- | -------------------- | ----------------------------- |
| Aplikasi   | 8080        | 8081                 | 8082                          |
| PostgreSQL | -           | 5437                 | 5438                          |
| Redis      | -           | 6379                 | 6381                          |
| Jenkins UI | -           | -                    | 8091                          |

Di dalam jaringan Compose, aplikasi selalu terhubung ke `postgres:5432` dan `redis:6379`. Port di tabel hanya berlaku dari luar container. PostgreSQL dan Redis hanya di-bind ke `127.0.0.1`, sehingga tidak bisa diakses dari perangkat lain di jaringan.

---

## Autentikasi

1. Panggil `POST /api/auth/login` dengan NIP dan password.
2. Sertakan token yang diterima di setiap request terproteksi:

```
Authorization: Bearer <token>
```

Token berupa **UUID acak (opaque token)** yang disimpan di Redis. Berbeda dengan JWT, token ini tidak berisi data apa pun dan bisa dicabut seketika.

- **TTL sesi:** 15 menit (`app.session.ttl-minutes`) dengan **sliding expiration**. Setiap request yang terautentikasi memperpanjang sesi, sehingga aktivitas biasa berfungsi sebagai _heartbeat_.
- **Satu sesi aktif per user:** login ulang mencabut token sebelumnya.
- **Logout:** `POST /api/auth/logout` menghapus sesi saat itu juga.

> Header `X-User-Nip` / `X-User-Role` yang disebut dokumen sebagai alternatif **sengaja tidak didukung**. Header seperti itu bisa diisi bebas oleh siapa pun, sehingga mempercayainya berarti siapa saja bisa mengaku sebagai `LEARNING_ADMIN`. Request yang hanya mengandalkan header tersebut akan mendapat `401`.

---

## Endpoint API

| #   | Method & Path                                 | Akses                                                  | Sukses                                        | Kasus error                                                                                                                                                |
| --- | --------------------------------------------- | ------------------------------------------------------ | --------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 1   | `POST /api/auth/login`                        | Publik                                                 | `200` token + nip, name, role                 | `400` body tidak valid, `401` NIP **atau** password salah (pesan sama)                                                                                     |
| -   | `POST /api/auth/logout`                       | Terautentikasi                                         | `204`                                         | `401`                                                                                                                                                      |
| 2   | `GET /api/home`                               | Terautentikasi                                         | `200` sapaan, ringkasan kepatuhan, user aktif | `401`                                                                                                                                                      |
| 3   | `GET /api/profile`                            | Terautentikasi                                         | `200` profil + status sesi                    | `401`                                                                                                                                                      |
| 4   | `GET /api/metrics/logged-in-users`            | `LEARNING_ADMIN`                                       | `200` jumlah, window, timestamp               | `401`, `403`                                                                                                                                               |
| 5   | `POST /api/enrollments`                       | `LEARNING_ADMIN`                                       | `201` enrollment (`ASSIGNED`)                 | `400`, `401`, `403`, `404` karyawan/kursus, `409` duplikat aktif                                                                                           |
| 6   | `POST /api/enrollments/{id}/submit-score`     | `EMPLOYEE` pemilik enrollment                          | `200` enrollment terbaru                      | `400` nilai di luar 0-100 atau id tidak valid, `401`, `403` bukan pemilik / bukan employee, `404`, `409` sudah `COMPLETED`/`EXPIRED` atau update bersamaan |
| 7   | `GET /api/employees/{nip}/compliance-summary` | `LEARNING_ADMIN` (semua NIP), `EMPLOYEE` (NIP sendiri) | `200` ringkasan + item per kursus             | `401`, `403`, `404` (hanya admin)                                                                                                                          |
| -   | `GET /actuator/health`                        | Publik                                                 | `200` `{"status":"UP"}`                       | -                                                                                                                                                          |

### Format error

Semua error, baik dari filter keamanan maupun dari controller, memakai bentuk yang sama:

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

| Topik                                        | Keputusan                                                                                                                                                                                                                                                               | Alasan                                                                                                                                                                                                                                                                                             |
| -------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| **Enrollment "aktif"** (cek duplikat)        | Enrollment dianggap aktif jika berstatus `ASSIGNED`, `IN_PROGRESS`, atau `COMPLETED` dengan `expiredAt` yang belum lewat. Pendaftaran baru untuk karyawan dan kursus yang sama ditolak dengan `409` selama masih ada yang aktif.                                        | Dokumen menulis "cegah duplikasi enrollment **aktif**", yang berarti ada enrollment tidak aktif. Kursus punya masa berlaku, jadi karyawan harus bisa **didaftarkan ulang (recertification) setelah kedaluwarsa**.                                                                                  |
| **Status EXPIRED**                           | Status yang tersimpan tetap `COMPLETED`, tetapi **dilaporkan sebagai `EXPIRED`** jika `expiredAt <= sekarang`.                                                                                                                                                          | Dihitung saat dibaca, sehingga tidak perlu scheduler dan hasilnya selalu mutakhir.                                                                                                                                                                                                                 |
| **Kursus wajib yang belum pernah di-assign** | Ditampilkan di ringkasan kepatuhan sebagai `NOT_ASSIGNED` dan dihitung **tidak patuh**.                                                                                                                                                                                 | Jika laporan hanya disusun dari enrollment, karyawan tanpa enrollment sama sekali akan dinyatakan "patuh" (daftar kosong otomatis memenuhi "semua selesai"). Karena itu laporan dimulai dari **seluruh kursus wajib**. `NOT_ASSIGNED` hanya ada di DTO respons, tidak pernah disimpan di database. |
| **Beberapa enrollment untuk satu kursus**    | Enrollment terbaru (id terbesar) yang menentukan status.                                                                                                                                                                                                                | Mendukung riwayat recertification.                                                                                                                                                                                                                                                                 |
| **Pengiriman nilai**                         | Diizinkan dari status `ASSIGNED` atau `IN_PROGRESS`. `score >= passingScore` menghasilkan `COMPLETED` dengan `completedAt = sekarang` dan `expiredAt = completedAt + validityMonths`. Di bawah nilai lulus menghasilkan `IN_PROGRESS`, dan boleh mengulang tanpa batas. | Sesuai teks dokumen, yang hanya menolak `COMPLETED` dan `EXPIRED`. Tidak ada endpoint "mulai kursus" terpisah, untuk menghindari over-engineering.                                                                                                                                                 |
| **Status kepatuhan keseluruhan**             | `COMPLIANT` hanya jika semua kursus wajib berstatus `COMPLETED` dan belum kedaluwarsa.                                                                                                                                                                                  | Sesuai dokumen. Berlaku untuk semua role, termasuk `LEARNING_ADMIN`, karena admin juga karyawan.                                                                                                                                                                                                   |
| **Eksposur di halaman utama**                | EMPLOYEE hanya melihat jumlah user aktif. Admin juga melihat detail monitoring (window dan waktu pengambilan).                                                                                                                                                          | "Batasi eksposur metrik sesuai role" di dokumen.                                                                                                                                                                                                                                                   |
| **Urutan cek akses ringkasan kepatuhan**     | EMPLOYEE yang meminta NIP orang lain mendapat `403` **sebelum** NIP dicari di database.                                                                                                                                                                                 | Jika NIP tidak terdaftar menghasilkan `404` sedangkan NIP terdaftar menghasilkan `403`, karyawan bisa menebak NIP mana yang ada. Login memakai prinsip yang sama: satu pesan untuk NIP salah maupun password salah.                                                                                |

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

Respons selalu dibangun dari DTO record, sehingga field sensitif seperti `passwordHash` tidak punya jalur ke client.

### Redis: sesi dan penghitung real-time

| Key                  | Tipe       | Isi                                                | Kedaluwarsa                              |
| -------------------- | ---------- | -------------------------------------------------- | ---------------------------------------- |
| `session:{token}`    | Hash       | `nip`, `role`                                      | 15 menit, diperpanjang di setiap request |
| `user_session:{nip}` | String     | token yang sedang aktif                            | 15 menit (menjamin satu sesi aktif)      |
| `active_users`       | Sorted Set | member = NIP, score = waktu kedaluwarsa (epoch ms) | Member basi dibuang saat dibaca          |

Cara menghitung: `ZREMRANGEBYSCORE active_users 0 <sekarang>` lalu `ZCARD active_users`. Sesi yang idle otomatis keluar dari hitungan tanpa job pembersih. Yang dihitung adalah **user unik**, bukan jumlah sesi.

### Transaksi dan jejak audit

`POST /api/enrollments/{id}/submit-score` berjalan dalam satu method `@Transactional`: perubahan enrollment dan insert `AuditLog` di-commit bersama, atau tidak sama sekali. `AuditService` **tidak memakai try/catch**, sehingga kegagalan audit naik ke atas dan membatalkan perubahan enrollment. `SubmitScoreRollbackTest` membuktikannya dengan memaksa insert audit gagal lalu membaca ulang enrollment dari database.

Login **tidak** transaksional, supaya audit `LOGIN_FAILED` tetap tersimpan walaupun request berakhir dengan `401`.

Aksi yang diaudit: `LOGIN_SUCCESS`, `LOGIN_FAILED`, `LOGOUT`, `ENROLL_CREATED`, `SCORE_SUBMITTED`. Setiap entri berisi `performedBy` dan ringkasan sebelum/sesudah (misalnya `status=ASSIGNED,score=null` menjadi `status=COMPLETED,score=85`). Token dan password tidak pernah ditulis ke audit log maupun log aplikasi.

### Konkurensi

`Enrollment` memakai `@Version` (optimistic locking). Dua update bersamaan pada enrollment yang sama tidak bisa saling menimpa diam-diam: update kedua gagal dengan `409 Conflict`.

### Ringkasan keamanan

- Password di-hash dengan BCrypt. Untuk NIP yang tidak terdaftar tetap dijalankan perbandingan terhadap hash dummy, sehingga waktu respons tidak membocorkan NIP mana yang ada.
- Spring Security stateless (tanpa `HttpSession` dan cookie, sehingga proteksi CSRF tidak relevan) dengan otorisasi _deny by default_.
- Respons `401` / `403` berformat JSON yang seragam. Header keamanan (`X-Frame-Options`, `X-Content-Type-Options`, `Cache-Control: no-store`) ada di setiap respons.
- Validasi input di semua request body, dengan batas panjang yang mengikuti ukuran kolom.
- Container berjalan sebagai user non-root. Kredensial berasal dari environment variable (`.env`, tidak pernah di-commit) atau Jenkins Credentials. PostgreSQL dan Redis hanya di-bind ke `127.0.0.1`.

---

## Pengujian

### Test otomatis (JUnit)

| Kelas test                      | Jenis                        | Yang dibuktikan                                                                                                                                                                   |
| ------------------------------- | ---------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `EnrollmentServiceTest`         | Unit (Mockito, tanpa Spring) | Lulus / gagal / tepat di batas nilai lulus, perhitungan `expiredAt`, `403` bukan pemilik, `409` enrollment sudah selesai, `409` duplikat aktif, `404` kursus tidak ada, isi audit |
| `SubmitScoreRollbackTest`       | Integrasi (Spring + H2)      | Kegagalan insert audit membatalkan perubahan enrollment                                                                                                                           |
| `RepositoryIntegrationTest`     | Integrasi (Spring + H2)      | Seeder, penyimpanan BCrypt, query "enrollment aktif", strategi fetch tanpa error lazy-loading                                                                                     |
| `LndComplianceApplicationTests` | Smoke                        | Application context berhasil start                                                                                                                                                |

```bash
./mvnw test                                  # semua test
./mvnw test -Dtest=SubmitScoreRollbackTest   # hanya bukti rollback
```

---

## Pengujian API dengan Postman

File [`postman/lnd-compliance.postman_collection.json`](postman/lnd-compliance.postman_collection.json) berisi **49 request** untuk ketujuh endpoint (ditambah logout dan health) beserta seluruh kasus sukses dan gagal, dengan **187 assertion otomatis**.

**Tidak perlu input apa pun setelah import.** Request pertama otomatis mencari alamat aplikasi dan memastikan data masih dalam kondisi awal. Token dan ID enrollment disimpan otomatis dari satu request ke request berikutnya, sehingga seluruh collection bisa dijalankan dalam satu kali run.

### Langkah 1: Siapkan aplikasi dengan data awal

Collection membuat enrollment baru, jadi jalankan terhadap database yang baru di-seed:

```bash
docker compose down -v
docker compose up -d --build
docker compose ps             # tunggu sampai postgres, redis, dan app berstatus "healthy"
```

### Langkah 2: Import collection ke Postman

1. Buka Postman, klik **Import** di kiri atas.
2. Pilih file `postman/lnd-compliance.postman_collection.json`, lalu klik **Import**.
3. Collection **LnD Compliance API** muncul di sidebar _Collections_, berisi 10 folder bernomor `00` sampai `09`.

### Langkah 3: Jalankan seluruh test

1. Klik ikon **⋯** di samping nama collection, lalu pilih **Run collection**.
2. Pastikan semua request tercentang dan urutannya tidak diubah (folder `00` sampai `09`).
3. Klik **Run LnD Compliance API**.
4. Hasil yang diharapkan: semua request dan assertion berstatus **Passed**.

Yang dilakukan request pertama (`00 - Persiapan`) secara otomatis:

- **Mendeteksi alamat aplikasi** dengan mencoba berurutan `http://localhost:8081` (Docker Compose), `http://localhost:8080` (dari source), lalu `http://localhost:8082` (staging). Alamat pertama yang merespons disimpan ke variabel `baseUrl` dan dipakai oleh semua request. Jika aplikasi tidak berjalan di 8081, console Postman akan menampilkan _connection refused_ untuk port yang dicoba. Itu normal.
- **Memastikan data masih kondisi awal.** Jika data sudah pernah dipakai, run berhenti di request pertama dengan pesan _"Data sudah pernah dipakai. Reset dulu: docker compose down -v lalu docker compose up -d"_. Ini mencegah puluhan kegagalan palsu akibat data lama.

| Folder                                   | Yang diuji                                                                                                                                                |
| ---------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 00 - Persiapan                           | Health check, deteksi alamat aplikasi, dan cek data awal                                                                                                  |
| 01 - Autentikasi                         | Login 4 akun, password salah dan NIP tidak terdaftar menghasilkan pesan identik, validasi 400, JSON rusak, akses tanpa token dan dengan token tidak valid |
| 02 - Profil & Halaman Utama              | Field profil, tanpa `passwordHash`, status sesi, ringkasan kepatuhan, detail monitoring hanya untuk admin                                                 |
| 03 - Metrik User Login                   | 403 untuk EMPLOYEE, jumlah user unik untuk ADMIN                                                                                                          |
| 04 - Ringkasan Kepatuhan (awal)          | `EXPIRED`, `NOT_ASSIGNED`, kursus non-wajib tidak tampil, 403 sebelum 404                                                                                 |
| 05 - Pendaftaran Pelatihan               | 403, 400, 404, 201 `ASSIGNED`, 409 duplikat aktif, recertification setelah expired                                                                        |
| 06 - Pengiriman Nilai                    | 403 bukan pemilik dan admin, 400 rentang nilai dan id, 404, `IN_PROGRESS`, `COMPLETED` dengan `expiredAt` +12 bulan, 409 submit ulang                     |
| 07 - Ringkasan Kepatuhan (setelah lulus) | `COMPLIANT` di ringkasan dan halaman utama, enrollment terbaru yang dipakai                                                                               |
| 08 - Format Error                        | 404 path tidak dikenal, 405 method salah                                                                                                                  |
| 09 - Siklus Sesi                         | Satu sesi aktif (token lama dicabut), logout, akses setelah logout, counter user aktif berkurang, lalu token EMP001 dipulihkan                            |

Setiap respons error juga diperiksa oleh test di level collection untuk memastikan formatnya selalu `ErrorResponse` standar.

### Mencoba endpoint satu per satu

Setiap request juga bisa dikirim manual dengan tombol **Send**, tanpa harus menjalankan login lebih dulu. Jika token akun yang dipakai request masih kosong, atau sudah tidak dipakai lebih dari 14 menit (TTL sesi 15 menit), collection otomatis login ulang dengan akun tersebut sebelum request dikirim.

Perlu diingat, sebagian test bergantung pada kondisi data dan urutan:

- Request di folder `05` sampai `07` mengubah data (membuat enrollment dan mengirim nilai). Setelah satu run penuh, mengirim ulang request seperti _Nilai 70 -> IN_PROGRESS_ akan mendapat `409`, karena enrollment-nya sudah `COMPLETED`. Itu perilaku API yang benar, bukan error. Untuk mengulang dari awal, reset database seperti di langkah 1.
- Folder `09 - Siklus Sesi` sengaja mencabut dan me-logout token EMP001 untuk menguji kebijakan satu sesi aktif. Jalankan folder ini secara berurutan, bukan per request.

---

## CI/CD (Jenkins)

`Jenkinsfile` mendefinisikan declarative pipeline untuk branch `main`:

```
Checkout -> Test -> Build Image -> Deploy Staging -> Smoke Test
```

**Pemicu:** Jenkins memeriksa branch `main` sekitar setiap 3 menit (_Poll SCM_) dan berjalan setiap ada commit baru di `main`, yaitu setelah sebuah Pull Request di-merge.

| Stage          | Isi                                                                                                                                                                                  |
| -------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| Test           | `docker build --target test`: menjalankan semua test di image JDK yang sama dengan yang dipakai untuk build. Jika gagal, pipeline berhenti. Laporan JUnit dipublikasikan di Jenkins. |
| Build Image    | Membangun image runtime dengan tag nomor build dan `latest`.                                                                                                                         |
| Deploy Staging | `docker compose -p lnd-staging up -d --wait` dengan port, volume database, dan password DB tersendiri dari Jenkins Credentials (`lnd-staging-db-password`).                          |
| Smoke Test     | Memeriksa `/actuator/health` dan melakukan login sungguhan terhadap stack staging yang baru di-deploy.                                                                               |
| Post           | Jika gagal, menampilkan log aplikasi staging. Selalu menghapus image test dan image tak bertag.                                                                                      |

Semua langkah build berjalan lewat Docker, sehingga Jenkins tidak membutuhkan JDK sendiri.

### Setup Jenkins

```bash
docker compose -f jenkins/docker-compose.yml up -d --build    # UI di http://localhost:8091
docker exec lnd-jenkins cat /var/jenkins_home/secrets/initialAdminPassword
```

1. Pilih _Install suggested plugins_ dan buat user admin.
2. Tambahkan credential **Secret text** dengan ID `lnd-staging-db-password`.
3. Buat job **Pipeline**: _Pipeline script from SCM_, Git, repo ini, branch `*/main`, script path `Jenkinsfile`.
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

### Penghitung user login real-time dengan WebSocket + STOMP

Saat ini jumlah user yang sedang login dibaca dengan cara **pull**: client memanggil `GET /api/metrics/logged-in-users` atau `GET /api/home`, sehingga dashboard harus melakukan polling berkala agar angkanya terlihat bergerak. Pengembangan berikutnya adalah mengubahnya menjadi **push** dengan WebSocket dan protokol STOMP: server langsung mengirim angka terbaru ke semua dashboard admin yang terhubung setiap kali ada user yang login, logout, atau sesinya kedaluwarsa. Hasilnya, angka di layar selalu mutakhir tanpa beban polling ke server, dan endpoint REST yang ada tetap dipakai untuk mengambil nilai awal.
