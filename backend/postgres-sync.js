const { Pool } = require('pg');

const pool = new Pool({
  host: process.env.PGHOST || '127.0.0.1',
  port: Number(process.env.PGPORT) || 5434,
  user: process.env.PGUSER || 'admin',
  password: process.env.PGPASSWORD || 'admin123',
  database: process.env.PGDATABASE || 'postgres',
  connectionTimeoutMillis: 3000,
  idleTimeoutMillis: 10000
});

async function queryPg(text, params) {
  try {
    return await pool.query(text, params);
  } catch (e) {
    console.warn('[PostgreSQL Warning]', e.message);
    return null;
  }
}

async function initDbSchema() {
  try {
    await queryPg(`CREATE EXTENSION IF NOT EXISTS pgcrypto;`);

    await queryPg(`
      CREATE TABLE IF NOT EXISTS sekolah (
          id VARCHAR(50) PRIMARY KEY,
          nama VARCHAR(255) NOT NULL,
          alamat TEXT,
          admin_uid VARCHAR(100),
          created_at BIGINT DEFAULT (EXTRACT(EPOCH FROM NOW()) * 1000)
      );
    `);

    await queryPg(`
      CREATE TABLE IF NOT EXISTS users (
          uid VARCHAR(100) PRIMARY KEY,
          sekolah_id VARCHAR(50) REFERENCES sekolah(id) ON DELETE SET NULL,
          email VARCHAR(255) UNIQUE NOT NULL,
          password_hash VARCHAR(255) DEFAULT '',
          nama VARCHAR(255) NOT NULL,
          role VARCHAR(50) NOT NULL DEFAULT 'SISWA',
          roles TEXT[] DEFAULT '{}',
          is_super_admin BOOLEAN DEFAULT FALSE,
          nis VARCHAR(50),
          no_hp VARCHAR(50),
          aktif BOOLEAN DEFAULT TRUE,
          wajib_ganti_sandi BOOLEAN DEFAULT FALSE,
          created_at BIGINT DEFAULT (EXTRACT(EPOCH FROM NOW()) * 1000)
      );
    `);

    await queryPg(`
      CREATE TABLE IF NOT EXISTS kelas (
          id VARCHAR(50) PRIMARY KEY,
          sekolah_id VARCHAR(50) REFERENCES sekolah(id) ON DELETE CASCADE,
          jenjang VARCHAR(20) DEFAULT 'SMP',
          nama VARCHAR(50) NOT NULL,
          wali_kelas_uid VARCHAR(100) REFERENCES users(uid) ON DELETE SET NULL
      );
    `);

    await queryPg(`
      CREATE TABLE IF NOT EXISTS mapel (
          id VARCHAR(50) PRIMARY KEY,
          sekolah_id VARCHAR(50) REFERENCES sekolah(id) ON DELETE CASCADE,
          nama VARCHAR(100) NOT NULL,
          category VARCHAR(50) DEFAULT 'Eksakta',
          jenjang VARCHAR(20) DEFAULT 'SMP',
          grade INT DEFAULT 9
      );
    `);

    await queryPg(`
      CREATE TABLE IF NOT EXISTS sub_materi (
          id VARCHAR(50) PRIMARY KEY,
          mapel_id VARCHAR(50) REFERENCES mapel(id) ON DELETE CASCADE,
          nama VARCHAR(255) NOT NULL,
          weight NUMERIC(5,2) DEFAULT 1.0,
          duration VARCHAR(50) DEFAULT '45 Menit'
      );
    `);

    await queryPg(`
      CREATE TABLE IF NOT EXISTS tugas (
          id VARCHAR(50) PRIMARY KEY,
          subject_name VARCHAR(100) NOT NULL,
          title VARCHAR(255) NOT NULL,
          deadline VARCHAR(100) NOT NULL,
          is_checked BOOLEAN DEFAULT FALSE
      );
    `);

    await queryPg(`
      CREATE TABLE IF NOT EXISTS periode (
          id VARCHAR(50) PRIMARY KEY,
          sekolah_id VARCHAR(50) REFERENCES sekolah(id) ON DELETE CASCADE,
          nama VARCHAR(100) NOT NULL,
          aktif BOOLEAN DEFAULT TRUE,
          bobot_tugas NUMERIC(5,2) DEFAULT 30.00,
          bobot_uts NUMERIC(5,2) DEFAULT 30.00,
          bobot_uas NUMERIC(5,2) DEFAULT 40.00
      );
    `);

    await queryPg(`
      CREATE TABLE IF NOT EXISTS nilai (
          id VARCHAR(50) PRIMARY KEY,
          siswa_uid VARCHAR(100) REFERENCES users(uid) ON DELETE CASCADE,
          kelas_id VARCHAR(50) REFERENCES kelas(id) ON DELETE CASCADE,
          mapel_id VARCHAR(50) REFERENCES mapel(id) ON DELETE CASCADE,
          periode_id VARCHAR(50) REFERENCES periode(id) ON DELETE CASCADE,
          tugas NUMERIC(5,2) DEFAULT 0.00,
          uts NUMERIC(5,2) DEFAULT 0.00,
          uas NUMERIC(5,2) DEFAULT 0.00,
          nilai_akhir NUMERIC(5,2)
      );
    `);

    await queryPg(`
      CREATE TABLE IF NOT EXISTS relasi_orang_tua (
          id VARCHAR(50) PRIMARY KEY,
          orang_tua_uid VARCHAR(100) REFERENCES users(uid) ON DELETE CASCADE,
          siswa_uid VARCHAR(100) REFERENCES users(uid) ON DELETE CASCADE,
          CONSTRAINT unique_relasi_ortu_siswa UNIQUE (orang_tua_uid, siswa_uid)
      );
    `);

    await queryPg(`
      CREATE TABLE IF NOT EXISTS notifikasi (
          id VARCHAR(50) PRIMARY KEY,
          target_uid VARCHAR(100) REFERENCES users(uid) ON DELETE CASCADE,
          judul VARCHAR(255) NOT NULL,
          pesan TEXT NOT NULL,
          dibaca BOOLEAN DEFAULT FALSE,
          created_at BIGINT DEFAULT (EXTRACT(EPOCH FROM NOW()) * 1000)
      );
    `);

    console.log('✅ [PostgreSQL] Inisialisasi skema DDL selesai (Port 5434).');
  } catch (e) {
    console.warn('⚠️ [PostgreSQL Schema Init Dilewati]:', e.message);
  }
}

async function syncUserToPostgres(u) {
  const uid = u.uid || '';
  if (!uid) return;

  const email = u.email || `${uid}@scolarsia.ac.id`;
  const nama = u.nama || u.name || u.namaLengkap || 'Pengguna';
  const role = u.role || (u.roles && u.roles[0]) || 'SISWA';
  const roles = u.roles || [role];
  const isSuperAdmin = u.isSuperAdmin === true;
  const nis = u.nis || '';
  const noHp = u.noHp || '';
  const aktif = u.aktif !== false && u.isActive !== false;
  const password = u.pass || u.password || '1a2b3c4d';

  await queryPg(`
    INSERT INTO sekolah (id, nama, alamat, admin_uid)
    VALUES ('sekolah_01', 'SMP Scolarsia 1', 'Jl. Pendidikan No. 123', 'admin_01')
    ON CONFLICT (id) DO NOTHING;
  `);

  await queryPg(`
    INSERT INTO users (uid, sekolah_id, email, password_hash, nama, role, roles, is_super_admin, nis, no_hp, aktif)
    VALUES ($1, 'sekolah_01', $2, crypt($3, gen_salt('bf')), $4, $5, $6, $7, $8, $9, $10)
    ON CONFLICT (uid) DO UPDATE SET
      email = EXCLUDED.email,
      nama = EXCLUDED.nama,
      role = EXCLUDED.role,
      roles = EXCLUDED.roles,
      is_super_admin = EXCLUDED.is_super_admin,
      nis = EXCLUDED.nis,
      no_hp = EXCLUDED.no_hp,
      aktif = EXCLUDED.aktif;
  `, [uid, email, password, nama, role, roles, isSuperAdmin, nis, noHp, aktif]);
}

async function syncAllFirestoreToPostgres(firestore) {
  let syncedUsers = 0;
  let syncedDocs = 0;

  try {
    await initDbSchema();

    const usersSnap = await firestore.collection('pengguna').get();
    for (const doc of usersSnap.docs) {
      const u = doc.data();
      await syncUserToPostgres({ ...u, uid: doc.id });
      syncedUsers++;
      syncedDocs++;
    }

    const schoolsSnap = await firestore.collection('sekolah').get();
    for (const doc of schoolsSnap.docs) {
      const s = doc.data();
      await queryPg(`
        INSERT INTO sekolah (id, nama, alamat, admin_uid)
        VALUES ($1, $2, $3, $4)
        ON CONFLICT (id) DO UPDATE SET nama = EXCLUDED.nama, alamat = EXCLUDED.alamat, admin_uid = EXCLUDED.admin_uid;
      `, [doc.id, s.nama || 'SMP Scolarsia 1', s.alamat || '', s.adminUid || 'admin_01']);
      syncedDocs++;
    }

    const classesSnap = await firestore.collection('kelas').get();
    for (const doc of classesSnap.docs) {
      const c = doc.data();
      await queryPg(`
        INSERT INTO kelas (id, sekolah_id, jenjang, nama, wali_kelas_uid)
        VALUES ($1, $2, $3, $4, $5)
        ON CONFLICT (id) DO UPDATE SET jenjang = EXCLUDED.jenjang, nama = EXCLUDED.nama, wali_kelas_uid = EXCLUDED.wali_kelas_uid;
      `, [doc.id, c.sekolahId || 'sekolah_01', c.jenjang || 'SMP', c.nama || '9-A', c.waliKelasUid || null]);
      syncedDocs++;
    }

    const subjectsSnap = await firestore.collection('subjects').get();
    for (const doc of subjectsSnap.docs) {
      const sub = doc.data();
      await queryPg(`
        INSERT INTO mapel (id, sekolah_id, nama, category, jenjang, grade)
        VALUES ($1, $2, $3, $4, $5, $6)
        ON CONFLICT (id) DO UPDATE SET nama = EXCLUDED.nama, category = EXCLUDED.category, jenjang = EXCLUDED.jenjang, grade = EXCLUDED.grade;
      `, [doc.id, 'sekolah_01', sub.name || 'Matematika', sub.category || 'Eksakta', sub.schoolLevel || 'SMP', sub.grade || 9]);
      syncedDocs++;
    }

    const notifSnap = await firestore.collection('notifikasi').get();
    for (const doc of notifSnap.docs) {
      const n = doc.data();
      await queryPg(`
        INSERT INTO notifikasi (id, target_uid, judul, pesan, dibaca)
        VALUES ($1, $2, $3, $4, $5)
        ON CONFLICT (id) DO UPDATE SET judul = EXCLUDED.judul, pesan = EXCLUDED.pesan, dibaca = EXCLUDED.dibaca;
      `, [doc.id, n.targetUid || 'siswa_01', n.judul || 'Notifikasi', n.pesan || '', n.dibaca === true]);
      syncedDocs++;
    }

    return { status: 'success', syncedUsers, syncedDocs };
  } catch (e) {
    return { status: 'warning', message: e.message, syncedUsers, syncedDocs };
  }
}

module.exports = {
  pool,
  queryPg,
  initDbSchema,
  syncUserToPostgres,
  syncAllFirestoreToPostgres
};
