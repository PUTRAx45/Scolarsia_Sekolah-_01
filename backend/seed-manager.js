require('dotenv').config();

process.env.FIREBASE_AUTH_EMULATOR_HOST = process.env.FIREBASE_AUTH_EMULATOR_HOST || '127.0.0.1:9099';
process.env.FIRESTORE_EMULATOR_HOST = process.env.FIRESTORE_EMULATOR_HOST || '127.0.0.1:8081';

const admin = require('firebase-admin');

const PROJECT_ID = process.env.GCLOUD_PROJECT || 'demo-kawansekolah';

if (!admin.apps.length) {
  admin.initializeApp({
    projectId: PROJECT_ID
  });
}

const auth = admin.auth();
const db = admin.firestore();

const DUMMY_USERS = [
  { uid: 'admin_01', email: 'admin12@scolarsia.ac.id', name: 'Arif Setiawan, S.Kom.', roles: ['ADMIN'], isSuperAdmin: true, password: '1a2d3m4i5n' },
  { uid: 'guru_01', email: 'guru12@scolarsia.ac.id', name: 'Budi Santoso, S.Pd.', roles: ['GURU', 'WALI_KELAS'], classes: ['X-A'], subjects: ['Matematika', 'Bahasa Indonesia'], password: '1g2u3r4u' },
  { uid: 'wali_01', email: 'walikelas12@scolarsia.ac.id', name: 'Nining Suriyem, M.Pd.', roles: ['WALI_KELAS', 'GURU'], classes: ['X-A'], subjects: ['IPA', 'IPS'], password: '1w2a3l4i' },
  { uid: 'siswa_01', email: 'siswa01@scolarsia.ac.id', name: 'Siswa Demo', roles: ['SISWA'], nis: '', class: 'X-A', isDemo: true, password: '1s2i3w4a' },
  { uid: 'ortu_01', email: 'ortu_siswa01@scolarsia.ac.id', name: 'Orang Tua Demo', roles: ['ORANG_TUA'], studentId: '', childNis: '', isDemo: true, password: '1o2r3a4n5g' }
];

async function seedData() {
  console.log('======================================================');
  console.log(`🌱 [SeedManager] PEMBUATAN AKUN AUTH & DATA FIRESTORE (${PROJECT_ID})`);
  console.log(`   FIREBASE_AUTH_EMULATOR_HOST = ${process.env.FIREBASE_AUTH_EMULATOR_HOST}`);
  console.log(`   FIRESTORE_EMULATOR_HOST     = ${process.env.FIRESTORE_EMULATOR_HOST}`);
  console.log('======================================================');

  const successfulUsers = [];

  // 1. Seed Auth Users (Idempotent)
  for (const u of DUMMY_USERS) {
    try {
      try {
        const existingByEmail = await auth.getUserByEmail(u.email);
        if (existingByEmail.uid !== u.uid) {
          console.warn(`⚠️ [Seed Auth] Email '${u.email}' terikat pada UID lain (${existingByEmail.uid}). Menghapus akun bentrok...`);
          await auth.deleteUser(existingByEmail.uid);
        }
      } catch (err) {
      }

      let isNew = false;
      try {
        await auth.getUser(u.uid);
        await auth.updateUser(u.uid, {
          email: u.email,
          password: u.password,
          displayName: u.name,
          disabled: false
        });
      } catch (err) {
        if (err.code === 'auth/user-not-found') {
          await auth.createUser({
            uid: u.uid,
            email: u.email,
            password: u.password,
            displayName: u.name,
            disabled: false
          });
          isNew = true;
        } else {
          throw err;
        }
      }

      await auth.setCustomUserClaims(u.uid, { isDummy: true, roles: u.roles, isSuperAdmin: u.isSuperAdmin || false, role: u.roles[0].toLowerCase() });
      const statusLabel = isNew ? 'DIBUAT' : 'DIPERBARUI';
      console.log(`✅ [Auth Seed] UID: ${u.uid.padEnd(14)} | Email: ${u.email.padEnd(30)} | Status: ${statusLabel}`);
      successfulUsers.push(u);
    } catch (e) {
      console.error(`❌ [Auth Seed GAGAL] UID: ${u.uid} | Email: ${u.email} | Error: ${e.message}`);
    }
  }

  // Delete leftover demo.semua from Auth emulator if exists
  try {
    const demoSemua = await auth.getUserByEmail('demo.semua@scolarsia.ac.id');
    if (demoSemua) {
      await auth.deleteUser(demoSemua.uid);
      console.log('🗑️ [Auth Seed] Menghapus akun lama demo.semua@scolarsia.ac.id');
    }
  } catch (_e) {}

  // 2. Seed Firestore Collections for Successful Users
  const batch = db.batch();

  for (const u of successfulUsers) {
    const userDocData = {
      uid: u.uid,
      sekolahId: 'sekolah_01',
      nama: u.name,
      namaLengkap: u.name,
      roles: u.roles,
      email: u.email,
      nis: u.nis || '09231',
      noHp: '08123456789',
      aktif: true,
      isActive: true,
      wajibGantiSandi: false,
      namaSekolah: 'SMA Scolarsia 1',
      jenjang: 'SMA',
      kelasDiampu: u.classes || ['X-A'],
      studentIds: u.studentId ? [u.studentId, '09231', 'siswa_01'] : ['09231', 'siswa_01'],
      isDummy: true,
      isSuperAdmin: u.isSuperAdmin || false,
      createdAt: Date.now()
    };

    batch.set(db.collection('pengguna').doc(u.uid), userDocData, { merge: true });
    batch.set(db.collection('users').doc(u.uid), userDocData, { merge: true });
  }

  // Delete demo.semua from Firestore
  batch.delete(db.collection('pengguna').doc('demo_semua_01'));
  batch.delete(db.collection('users').doc('demo_semua_01'));

  // Sekolah & Tahun Ajaran & Periode (SMA X-A)
  batch.set(db.collection('sekolah').doc('sekolah_01'), { id: 'sekolah_01', nama: 'SMA Scolarsia 1', jenjang: 'SMA', isDummy: true });
  batch.set(db.collection('tahunAjaran').doc('ta_2026'), { id: 'ta_2026', sekolahId: 'sekolah_01', nama: '2026/2027', aktif: true, isDummy: true });
  batch.set(db.collection('periode').doc('periode_ganjil'), {
    id: 'periode_ganjil',
    sekolahId: 'sekolah_01',
    nama: 'Semester Ganjil 2026/2027',
    aktif: true,
    bobotTugas: 30,
    bobotUts: 30,
    bobotUas: 40,
    isDummy: true
  });

  await batch.commit();
  console.log('✅ [Firestore Seed] Data pengguna SMA (Kelas X-A) dan metadata sekolah berhasil ditulis ke Firestore.');
}

if (require.main === module) {
  seedData().then(() => {
    console.log('🎉 [SeedManager] Pengecekan dan penyiapan seed data selesai.');
    process.exit(0);
  }).catch(e => {
    console.error('❌ [SeedManager] Gagal menyiapkan seed data:', e);
    process.exit(1);
  });
}

module.exports = { seedData };
