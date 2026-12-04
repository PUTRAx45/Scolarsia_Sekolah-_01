const admin = require('firebase-admin');

const authHost = process.env.FIREBASE_AUTH_EMULATOR_HOST;
const firestoreHost = process.env.FIRESTORE_EMULATOR_HOST;

if (!authHost || !firestoreHost) {
  console.error('❌ ERROR KRITIS: Hentikan eksekusi!');
  console.error('FIREBASE_AUTH_EMULATOR_HOST dan FIRESTORE_EMULATOR_HOST harus di-set pada environment variable.');
  process.exit(1);
}

const projectId = process.env.GCLOUD_PROJECT || 'demo-kawansekolah';

if (!admin.apps.length) {
  admin.initializeApp({ projectId });
}

const auth = admin.auth();
const db = admin.firestore();

const DEMO_USERS = [
  {
    uid: 'admin_01',
    email: 'admin12@scolarsia.ac.id',
    password: '1a2d3m4i5n',
    displayName: 'Arif Setiawan, S.Kom.',
    role: 'ADMIN',
    roles: ['ADMIN'],
    isSuperAdmin: true,
    nis: '',
    noHp: '08123456789'
  },
  {
    uid: 'guru_01',
    email: 'guru12@scolarsia.ac.id',
    password: '1g2u3r4u',
    displayName: 'Budi Santoso, S.Pd.',
    role: 'GURU',
    roles: ['GURU', 'WALI_KELAS'],
    isSuperAdmin: false,
    nis: '',
    noHp: '08123456788',
    classesTaught: ['X-A']
  },
  {
    uid: 'wali_01',
    email: 'walikelas12@scolarsia.ac.id',
    password: '1w2a3l4i',
    displayName: 'Nining Suriyem, M.Pd.',
    role: 'WALI_KELAS',
    roles: ['WALI_KELAS', 'GURU'],
    isSuperAdmin: false,
    nis: '',
    noHp: '08123456787',
    classesTaught: ['X-A']
  },
  {
    uid: 'siswa_01',
    email: 'siswa01@scolarsia.ac.id',
    password: '1s2i3w4a',
    displayName: 'Ahmad Budi',
    role: 'SISWA',
    roles: ['SISWA'],
    isSuperAdmin: false,
    nis: '09231',
    noHp: '08123456786',
    grade: 10,
    className: 'X-A'
  },
  {
    uid: 'ortu_01',
    email: 'ortu_siswa01@scolarsia.ac.id',
    password: '1o2r3a4n5g',
    displayName: 'Bapak Ahmad',
    role: 'ORANG_TUA',
    roles: ['ORANG_TUA'],
    isSuperAdmin: false,
    nis: '',
    noHp: '08123456785',
    childNis: '09231',
    studentIds: ['09231', 'siswa_01']
  }
];

async function seed() {
  console.log(`🌱 [Seed Firebase] Menulis data 5 akun resmi SMA X-A ke Firestore (${projectId})...`);

  for (const u of DEMO_USERS) {
    try {
      let authUser;
      try {
        authUser = await auth.getUser(u.uid);
        await auth.updateUser(u.uid, {
          email: u.email,
          password: u.password,
          displayName: u.displayName,
          disabled: false
        });
      } catch (err) {
        if (err.code === 'auth/user-not-found') {
          authUser = await auth.createUser({
            uid: u.uid,
            email: u.email,
            password: u.password,
            displayName: u.displayName,
            disabled: false
          });
        } else {
          throw err;
        }
      }

      await auth.setCustomUserClaims(u.uid, {
        roles: u.roles,
        role: u.role.toLowerCase(),
        isSuperAdmin: u.isSuperAdmin
      });

      const userDoc = {
        uid: u.uid,
        sekolahId: 'sekolah_01',
        nama: u.displayName,
        namaLengkap: u.displayName,
        email: u.email,
        role: u.role.toLowerCase(),
        roles: u.roles,
        nis: u.nis || '09231',
        childNis: u.childNis || '09231',
        noHp: u.noHp,
        aktif: true,
        isActive: true,
        wajibGantiSandi: false,
        namaSekolah: 'SMA Scolarsia 1',
        jenjang: 'SMA',
        grade: u.grade || 10,
        className: u.className || 'X-A',
        kelasDiampu: u.classesTaught || ['X-A'],
        studentIds: u.studentIds || ['09231'],
        isSuperAdmin: u.isSuperAdmin,
        createdAt: Date.now()
      };

      await db.collection('pengguna').doc(u.uid).set(userDoc, { merge: true });
      await db.collection('users').doc(u.uid).set(userDoc, { merge: true });

      console.log(`   ✅ Akun ${u.email.padEnd(30)} [${u.roles.join(',')}] -> Ok`);
    } catch (e) {
      console.error(`   ❌ Gagal seed ${u.email}:`, e.message);
    }
  }

  // School Metadata
  await db.collection('sekolah').doc('sekolah_01').set({ id: 'sekolah_01', nama: 'SMA Scolarsia 1', jenjang: 'SMA' }, { merge: true });
  await db.collection('tahunAjaran').doc('ta_2026').set({ id: 'ta_2026', sekolahId: 'sekolah_01', nama: '2026/2027', aktif: true }, { merge: true });
  await db.collection('periode').doc('periode_ganjil').set({ id: 'periode_ganjil', sekolahId: 'sekolah_01', nama: 'Semester Ganjil 2026/2027', aktif: true }, { merge: true });

  console.log('🎉 [Seed Firebase] Selesai!');
}

seed().catch(console.error);
