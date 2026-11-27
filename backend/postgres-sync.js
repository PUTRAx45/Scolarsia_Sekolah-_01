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

async function queryPg(text, params = []) {
  try {
    return await pool.query(text, params);
  } catch (e) {
    console.warn('[PostgreSQL Warning]', e.message);
    return null;
  }
}

async function initDbSchema() {
  try {
    await queryPg('CREATE EXTENSION IF NOT EXISTS pgcrypto;');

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

async function ensureDefaultSchool(sekolahId = 'sekolah_01', adminUid = 'admin_01') {
  await queryPg(
    `
      INSERT INTO sekolah (id, nama, alamat, admin_uid)
      VALUES ($1, 'SMP Scolarsia 1', 'Jl. Pendidikan No. 123', $2)
      ON CONFLICT (id) DO NOTHING;
    `,
    [sekolahId, adminUid]
  );
}

async function syncUserToPostgres(u) {
  const uid = (u.uid || '').trim();
  if (!uid) return;

  const sekolahId = u.sekolahId || u.sekolah_id || 'sekolah_01';
  const email = (u.email || `${uid}@scolarsia.ac.id`).trim().lowercase();
  const nama = u.nama || u.name || u.namaLengkap || 'Pengguna';
  const role = u.role || (Array.isArray(u.roles) && u.roles[0]) || 'SISWA';
  const roles = Array.isArray(u.roles) && u.roles.length > 0 ? u.roles : [role];
  const isSuperAdmin = u.isSuperAdmin === true || u.is_super_admin === true;
  const nis = u.nis || '';
  const noHp = u.noHp || u.no_hp || '';
  const aktif = u.aktif !== false && u.isActive !== false;
  const wajibGantiSandi = u.wajibGantiSandi === true || u.wajib_ganti_sandi === true;
  const rawPassword = typeof (u.pass || u.password) === 'string' && (u.pass || u.password).length > 0
    ? (u.pass || u.password)
    : null;

  await ensureDefaultSchool(sekolahId, 'admin_01');

  if (rawPassword) {
    await queryPg(
      `
        INSERT INTO users (uid, sekolah_id, email, password_hash, nama, role, roles, is_super_admin, nis, no_hp, aktif, wajib_ganti_sandi)
        VALUES ($1, $2, $3, crypt($4, gen_salt('bf')), $5, $6, $7, $8, $9, $10, $11, $12)
        ON CONFLICT (uid) DO UPDATE SET
          sekolah_id = EXCLUDED.sekolah_id,
          email = EXCLUDED.email,
          password_hash = EXCLUDED.password_hash,
          nama = EXCLUDED.nama,
          role = EXCLUDED.role,
          roles = EXCLUDED.roles,
          is_super_admin = EXCLUDED.is_super_admin,
          nis = EXCLUDED.nis,
          no_hp = EXCLUDED.no_hp,
          aktif = EXCLUDED.aktif,
          wajib_ganti_sandi = EXCLUDED.wajib_ganti_sandi;
      `,
      [uid, sekolahId, email, rawPassword, nama, role, roles, isSuperAdmin, nis, noHp, aktif, wajibGantiSandi]
    );
  } else {
    await queryPg(
      `
        INSERT INTO users (uid, sekolah_id, email, password_hash, nama, role, roles, is_super_admin, nis, no_hp, aktif, wajib_ganti_sandi)
        VALUES ($1, $2, $3, '', $4, $5, $6, $7, $8, $9, $10, $11)
        ON CONFLICT (uid) DO UPDATE SET
          sekolah_id = EXCLUDED.sekolah_id,
          email = EXCLUDED.email,
          nama = EXCLUDED.nama,
          role = EXCLUDED.role,
          roles = EXCLUDED.roles,
          is_super_admin = EXCLUDED.is_super_admin,
          nis = EXCLUDED.nis,
          no_hp = EXCLUDED.no_hp,
          aktif = EXCLUDED.aktif,
          wajib_ganti_sandi = EXCLUDED.wajib_ganti_sandi;
      `,
      [uid, sekolahId, email, nama, role, roles, isSuperAdmin, nis, noHp, aktif, wajibGantiSandi]
    );
  }
}

async function syncAllFirestoreToPostgres(firestore) {
  let syncedUsers = 0;
  let syncedDocs = 0;

  try {
    await initDbSchema();
    await ensureDefaultSchool();

    const schoolsSnap = await firestore.collection('sekolah').get();
    for (const doc of schoolsSnap.docs) {
      const s = doc.data();
      await queryPg(
        `
          INSERT INTO sekolah (id, nama, alamat, admin_uid)
          VALUES ($1, $2, $3, $4)
          ON CONFLICT (id) DO UPDATE SET
            nama = EXCLUDED.nama,
            alamat = EXCLUDED.alamat,
            admin_uid = EXCLUDED.admin_uid;
        `,
        [doc.id, s.nama || 'SMP Scolarsia 1', s.alamat || '', s.adminUid || s.admin_uid || 'admin_01']
      );
      syncedDocs++;
    }

    const usersSnap = await firestore.collection('pengguna').get();
    for (const doc of usersSnap.docs) {
      const u = doc.data();
      await syncUserToPostgres({ ...u, uid: doc.id });
      syncedUsers++;
      syncedDocs++;
    }

    const classesSnap = await firestore.collection('kelas').get();
    for (const doc of classesSnap.docs) {
      const c = doc.data();
      await queryPg(
        `
          INSERT INTO kelas (id, sekolah_id, jenjang, nama, wali_kelas_uid)
          VALUES ($1, $2, $3, $4, $5)
          ON CONFLICT (id) DO UPDATE SET
            sekolah_id = EXCLUDED.sekolah_id,
            jenjang = EXCLUDED.jenjang,
            nama = EXCLUDED.nama,
            wali_kelas_uid = EXCLUDED.wali_kelas_uid;
        `,
        [doc.id, c.sekolahId || c.sekolah_id || 'sekolah_01', c.jenjang || 'SMP', c.nama || '9-A', c.waliKelasUid || c.wali_kelas_uid || null]
      );
      syncedDocs++;
    }

    const subjectsSnap = await firestore.collection('subjects').get();
    for (const doc of subjectsSnap.docs) {
      const sub = doc.data();
      const mapelId = doc.id;
      const sekolahId = sub.sekolahId || sub.sekolah_id || 'sekolah_01';

      await queryPg(
        `
          INSERT INTO mapel (id, sekolah_id, nama, category, jenjang, grade)
          VALUES ($1, $2, $3, $4, $5, $6)
          ON CONFLICT (id) DO UPDATE SET
            sekolah_id = EXCLUDED.sekolah_id,
            nama = EXCLUDED.nama,
            category = EXCLUDED.category,
            jenjang = EXCLUDED.jenjang,
            grade = EXCLUDED.grade;
        `,
        [mapelId, sekolahId, sub.name || sub.nama || 'Mata Pelajaran', sub.category || 'Umum', sub.schoolLevel || sub.jenjang || 'SMP', Number(sub.grade) || 9]
      );
      syncedDocs++;

      if (Array.isArray(sub.topics)) {
        for (let i = 0; i < sub.topics.length; i++) {
          const t = sub.topics[i];
          const subMateriId = t.id || `${mapelId}_topic_${i}`;
          await queryPg(
            `
              INSERT INTO sub_materi (id, mapel_id, nama, weight, duration)
              VALUES ($1, $2, $3, $4, $5)
              ON CONFLICT (id) DO UPDATE SET
                mapel_id = EXCLUDED.mapel_id,
                nama = EXCLUDED.nama,
                weight = EXCLUDED.weight,
                duration = EXCLUDED.duration;
            `,
            [subMateriId, mapelId, t.name || t.nama || 'Topik', Number(t.weight) || 1.0, t.duration || '45 Menit']
          );
          syncedDocs++;
        }
      }
    }

    const tasksSnap = await firestore.collection('tugas').get();
    for (const doc of tasksSnap.docs) {
      const t = doc.data();
      await queryPg(
        `
          INSERT INTO tugas (id, subject_name, title, deadline, is_checked)
          VALUES ($1, $2, $3, $4, $5)
          ON CONFLICT (id) DO UPDATE SET
            subject_name = EXCLUDED.subject_name,
            title = EXCLUDED.title,
            deadline = EXCLUDED.deadline,
            is_checked = EXCLUDED.is_checked;
        `,
        [doc.id, t.subjectName || t.subject_name || 'Umum', t.title || t.judul || 'Tugas', t.deadline || '', t.isChecked === true || t.is_checked === true]
      );
      syncedDocs++;
    }

    const periodsSnap = await firestore.collection('periode').get();
    for (const doc of periodsSnap.docs) {
      const p = doc.data();
      await queryPg(
        `
          INSERT INTO periode (id, sekolah_id, nama, aktif, bobot_tugas, bobot_uts, bobot_uas)
          VALUES ($1, $2, $3, $4, $5, $6, $7)
          ON CONFLICT (id) DO UPDATE SET
            sekolah_id = EXCLUDED.sekolah_id,
            nama = EXCLUDED.nama,
            aktif = EXCLUDED.aktif,
            bobot_tugas = EXCLUDED.bobot_tugas,
            bobot_uts = EXCLUDED.bobot_uts,
            bobot_uas = EXCLUDED.bobot_uas;
        `,
        [
          doc.id,
          p.sekolahId || p.sekolah_id || 'sekolah_01',
          p.nama || 'Semester Aktif',
          p.aktif !== false,
          Number(p.bobotTugas ?? p.bobot_tugas ?? 30.0),
          Number(p.bobotUts ?? p.bobot_uts ?? 30.0),
          Number(p.bobotUas ?? p.bobot_uas ?? 40.0)
        ]
      );
      syncedDocs++;
    }

    const gradesSnap = await firestore.collection('nilai').get();
    for (const doc of gradesSnap.docs) {
      const g = doc.data();
      await queryPg(
        `
          INSERT INTO nilai (id, siswa_uid, kelas_id, mapel_id, periode_id, tugas, uts, uas, nilai_akhir)
          VALUES ($1, $2, $3, $4, $5, $6, $7, $8, $9)
          ON CONFLICT (id) DO UPDATE SET
            siswa_uid = EXCLUDED.siswa_uid,
            kelas_id = EXCLUDED.kelas_id,
            mapel_id = EXCLUDED.mapel_id,
            periode_id = EXCLUDED.periode_id,
            tugas = EXCLUDED.tugas,
            uts = EXCLUDED.uts,
            uas = EXCLUDED.uas,
            nilai_akhir = EXCLUDED.nilai_akhir;
        `,
        [
          doc.id,
          g.siswaUid || g.siswa_uid || null,
          g.kelasId || g.kelas_id || null,
          g.mapelId || g.mapel_id || null,
          g.periodeId || g.periode_id || null,
          Number(g.tugas ?? 0),
          Number(g.uts ?? 0),
          Number(g.uas ?? 0),
          g.nilaiAkhir ?? g.nilai_akhir ?? null
        ]
      );
      syncedDocs++;
    }

    const relationsSnap = await firestore.collection('relasi_orang_tua').get();
    for (const doc of relationsSnap.docs) {
      const r = doc.data();
      const ortuUid = r.orangTuaUid || r.orang_tua_uid;
      const siswaUid = r.siswaUid || r.siswa_uid;
      if (ortuUid && siswaUid) {
        await queryPg(
          `
            INSERT INTO relasi_orang_tua (id, orang_tua_uid, siswa_uid)
            VALUES ($1, $2, $3)
            ON CONFLICT (orang_tua_uid, siswa_uid) DO UPDATE SET
              id = EXCLUDED.id;
          `,
          [doc.id, ortuUid, siswaUid]
        );
        syncedDocs++;
      }
    }

    const notifSnap = await firestore.collection('notifikasi').get();
    for (const doc of notifSnap.docs) {
      const n = doc.data();
      await queryPg(
        `
          INSERT INTO notifikasi (id, target_uid, judul, pesan, dibaca)
          VALUES ($1, $2, $3, $4, $5)
          ON CONFLICT (id) DO UPDATE SET
            target_uid = EXCLUDED.target_uid,
            judul = EXCLUDED.judul,
            pesan = EXCLUDED.pesan,
            dibaca = EXCLUDED.dibaca;
        `,
        [doc.id, n.targetUid || n.target_uid || null, n.judul || 'Notifikasi', n.pesan || '', n.dibaca === true]
      );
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
