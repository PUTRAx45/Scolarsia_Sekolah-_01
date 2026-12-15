const admin = require('firebase-admin');
const readline = require('readline');

const args = process.argv.slice(2).reduce((acc, arg) => {
  if (arg.startsWith('--')) {
    const [key, value] = arg.slice(2).split('=');
    acc[key] = value || true;
  }
  return acc;
}, {});

const target = (args.target || 'emulator').toLowerCase();
const isCloudTarget = target === 'cloud';

let projectId = args.project || process.env.GCLOUD_PROJECT || (isCloudTarget ? 'kawansekolahai' : 'demo-kawansekolah');
let serviceAccountKeyPath = args.key || process.env.FIREBASE_SERVICE_ACCOUNT_KEY_PATH;

if (!isCloudTarget) {
  const authHost = process.env.FIREBASE_AUTH_EMULATOR_HOST;
  const firestoreHost = process.env.FIRESTORE_EMULATOR_HOST;

  if (!authHost || !firestoreHost) {
    console.error('❌ ERROR KRITIS: Hentikan eksekusi!');
    console.error('Mode emulator memerlukan FIREBASE_AUTH_EMULATOR_HOST dan FIRESTORE_EMULATOR_HOST.');
    process.exit(1);
  }
} else {
  if (!serviceAccountKeyPath) {
    console.error('❌ ERROR KRITIS: Mode cloud memerlukan argumen --key=<path/to/serviceAccount.json>');
    process.exit(1);
  }
}

if (!admin.apps.length) {
  if (isCloudTarget) {
    const serviceAccount = require(serviceAccountKeyPath);
    admin.initializeApp({
      credential: admin.credential.cert(serviceAccount),
      projectId: projectId
    });
  } else {
    admin.initializeApp({ projectId });
  }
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
    roles: ['GURU'],
    isSuperAdmin: false,
    nis: '',
    noHp: '08123456788',
    classesTaught: ['kelas_xa', 'kelas_xb'],
    assignedSubjects: ['subj_matematika_10', 'subj_bindo_10'],
    className: 'kelas_xa'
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
    classesTaught: ['kelas_xa'],
    assignedSubjects: ['subj_ipa_10', 'subj_ips_10'],
    className: 'kelas_xa',
    isHomeroomTeacher: true,
    waliKelasFor: 'kelas_xa'
  },
  {
    uid: 'siswa_01',
    email: 'siswa01@scolarsia.ac.id',
    password: '1s2i3w4a',
    displayName: 'Siswa Demo',
    role: 'SISWA',
    roles: ['SISWA'],
    isSuperAdmin: false,
    isDemo: true,
    nis: '',
    noHp: '08123456786',
    grade: 10,
    className: 'X-A'
  },
  {
    uid: 'ortu_01',
    email: 'ortu_siswa01@scolarsia.ac.id',
    password: '1o2r3a4n5g',
    displayName: 'Orang Tua Demo',
    role: 'ORANG_TUA',
    roles: ['ORANG_TUA'],
    isSuperAdmin: false,
    isDemo: true,
    nis: '',
    childNis: '',
    noHp: '08123456785',
    studentIds: []
  }
];

async function confirmCloudAction() {
  if (!isCloudTarget) return true;
  const rl = readline.createInterface({
    input: process.stdin,
    output: process.stdout
  });

  return new Promise((resolve) => {
    console.log('======================================================');
    console.log(`⚠️  PERINGATAN: Anda akan melakukan seed data ke Firebase CLOUD Produksi (${projectId}).`);
    console.log('    Data yang ada di cloud TIDAK akan dihapus, tetapi akun resmi akan dibuat/diperbarui.');
    console.log('======================================================');
    rl.question('Ketik "YA" untuk melanjutkan eksekusi seed cloud: ', (answer) => {
      rl.close();
      if (answer.trim() === 'YA') {
        resolve(true);
      } else {
        console.log('❌ Eksekusi seed cloud dibatalkan oleh pengguna.');
        resolve(false);
      }
    });
  });
}

async function runSeed() {
  const confirmed = await confirmCloudAction();
  if (!confirmed) {
    process.exit(0);
  }

  console.log('======================================================');
  console.log(`🔥 [Firebase Seed] Target: ${isCloudTarget ? 'CLOUD PRODUKSI' : 'EMULATOR LOCAL'} (${projectId})`);
  if (!isCloudTarget) {
    console.log(`   AUTH HOST      : ${process.env.FIREBASE_AUTH_EMULATOR_HOST}`);
    console.log(`   FIRESTORE HOST : ${process.env.FIRESTORE_EMULATOR_HOST}`);
  }
  console.log('======================================================');

  let processedUsersCount = 0;
  let processedDocsCount = 0;

  for (const user of DEMO_USERS) {
    try {
      if (!isCloudTarget) {
        try {
          const existingByEmail = await auth.getUserByEmail(user.email);
          if (existingByEmail.uid !== user.uid) {
            await auth.deleteUser(existingByEmail.uid);
          }
        } catch (_) {}
      }

      try {
        await auth.getUser(user.uid);
        await auth.updateUser(user.uid, {
          email: user.email,
          password: user.password,
          displayName: user.displayName,
          disabled: false
        });
      } catch (err) {
        if (err.code === 'auth/user-not-found') {
          await auth.createUser({
            uid: user.uid,
            email: user.email,
            password: user.password,
            displayName: user.displayName,
            disabled: false
          });
        } else {
          throw err;
        }
      }

      await auth.setCustomUserClaims(user.uid, {
        roles: user.roles,
        role: user.role.toLowerCase(),
        isSuperAdmin: user.isSuperAdmin
      });

      processedUsersCount++;
    } catch (e) {
      console.error(`❌ Gagal seed Auth user ${user.email}:`, e.message);
    }
  }

  const batch = db.batch();

  batch.set(db.collection('sekolah').doc('sekolah_01'), {
    id: 'sekolah_01',
    nama: 'SMA Scolarsia 1',
    alamat: 'Jl. Pendidikan No. 123',
    adminUid: 'admin_01',
    createdAt: Date.now()
  }, { merge: true });
  processedDocsCount++;

  for (const user of DEMO_USERS) {
    const userDocData = {
      uid: user.uid,
      sekolahId: 'sekolah_01',
      nama: user.displayName,
      namaLengkap: user.displayName,
      email: user.email,
      role: user.role,
      roles: user.roles,
      isSuperAdmin: user.isSuperAdmin,
      nis: user.nis || '',
      childNis: user.childNis || '',
      noHp: user.noHp || '',
      aktif: true,
      wajibGantiSandi: false,
      schoolLevel: 'SMA',
      grade: user.grade || 10,
      className: user.className || 'kelas_xa',
      classesTaught: user.classesTaught || [],
      assignedSubjects: user.assignedSubjects || [],
      isHomeroomTeacher: user.isHomeroomTeacher || false,
      waliKelasFor: user.waliKelasFor || '',
      studentIds: user.studentIds || [],
      teacherId: user.role === 'GURU' || user.role === 'WALI_KELAS' ? user.uid : ''
    };

    batch.set(db.collection('pengguna').doc(user.uid), userDocData, { merge: true });
    batch.set(db.collection('users').doc(user.uid), userDocData, { merge: true });
    processedDocsCount += 2;
  }

  batch.set(db.collection('tahunAjaran').doc('ta_2026'), {
    id: 'ta_2026',
    sekolahId: 'sekolah_01',
    nama: '2026/2027',
    aktif: true
  }, { merge: true });
  processedDocsCount++;

  batch.set(db.collection('kelas').doc('kelas_xa'), {
    id: 'kelas_xa',
    sekolahId: 'sekolah_01',
    jenjang: 'SMA',
    nama: 'Kelas X-A',
    waliKelasUid: 'wali_01'
  }, { merge: true });
  batch.set(db.collection('kelas').doc('kelas_xb'), {
    id: 'kelas_xb',
    sekolahId: 'sekolah_01',
    jenjang: 'SMA',
    nama: 'Kelas X-B',
    waliKelasUid: 'guru_01'
  }, { merge: true });
  processedDocsCount += 2;

  const mapelList = [
    { id: 'subj_matematika_10', nama: 'Matematika' },
    { id: 'subj_bindo_10', nama: 'Bahasa Indonesia' },
    { id: 'subj_ipa_10', nama: 'IPA' },
    { id: 'subj_ips_10', nama: 'IPS' }
  ];
  for (const m of mapelList) {
    batch.set(db.collection('mapel').doc(m.id), {
      id: m.id,
      sekolahId: 'sekolah_01',
      nama: m.nama,
      jenjang: 'SMA'
    }, { merge: true });
    processedDocsCount++;
  }

  const subMateriList = [
    { id: 'sub_aritmatika', mapelId: 'subj_matematika_10', nama: 'Aritmatika' },
    { id: 'sub_aljabar', mapelId: 'subj_matematika_10', nama: 'Aljabar' },
    { id: 'sub_geometri', mapelId: 'subj_matematika_10', nama: 'Geometri' }
  ];
  for (const sm of subMateriList) {
    batch.set(db.collection('subMateri').doc(sm.id), sm, { merge: true });
    processedDocsCount++;
  }

  batch.set(db.collection('periode').doc('periode_ganjil'), {
    id: 'periode_ganjil',
    sekolahId: 'sekolah_01',
    nama: 'Semester Ganjil 2026/2027',
    aktif: true,
    bobotTugas: 30.0,
    bobotUts: 30.0,
    bobotUas: 40.0
  }, { merge: true });
  processedDocsCount++;

  batch.set(db.collection('relasiOrangTua').doc('relasi_01'), {
    id: 'relasi_01',
    orangTuaUid: 'ortu_01',
    siswaUid: 'siswa_01'
  }, { merge: true });
  processedDocsCount++;

  batch.set(db.collection('teaching_profiles').doc('guru_01'), {
    teacherId: 'guru_01',
    fullName: 'Budi Santoso, S.Pd.',
    schoolName: 'SMA Scolarsia 1',
    schoolLevel: 'SMA',
    classesTaught: ['X-A', 'X-B'],
    assignedSubjects: ['subj_matematika_10', 'subj_bindo_10'],
    profileComplete: true
  }, { merge: true });
  batch.set(db.collection('teaching_profiles').doc('wali_01'), {
    teacherId: 'wali_01',
    fullName: 'Nining Suriyem, M.Pd.',
    schoolName: 'SMA Scolarsia 1',
    schoolLevel: 'SMA',
    classesTaught: ['X-A'],
    assignedSubjects: ['subj_ipa_10', 'subj_ips_10'],
    profileComplete: true
  }, { merge: true });
  processedDocsCount += 2;

  const penugasanList = [
    { id: 'pen_guru_mat', teacherId: 'guru_01', classId: 'kelas_xa', subjectId: 'subj_matematika_10' },
    { id: 'pen_guru_bindo', teacherId: 'guru_01', classId: 'kelas_xa', subjectId: 'subj_bindo_10' },
    { id: 'pen_wali_ipa', teacherId: 'wali_01', classId: 'kelas_xa', subjectId: 'subj_ipa_10' },
    { id: 'pen_wali_ips', teacherId: 'wali_01', classId: 'kelas_xa', subjectId: 'subj_ips_10' }
  ];
  for (const pen of penugasanList) {
    batch.set(db.collection('penugasan').doc(pen.id), pen, { merge: true });
    processedDocsCount++;
  }

  const subjectsEntityList = [
    { id: 'subj_matematika_10', teacherId: 'guru_01', name: 'Matematika', schoolLevel: 'SMA', grade: 10 },
    { id: 'subj_bindo_10', teacherId: 'guru_01', name: 'Bahasa Indonesia', schoolLevel: 'SMA', grade: 10 },
    { id: 'subj_ipa_10', teacherId: 'wali_01', name: 'IPA', schoolLevel: 'SMA', grade: 10 },
    { id: 'subj_ips_10', teacherId: 'wali_01', name: 'IPS', schoolLevel: 'SMA', grade: 10 }
  ];
  for (const s of subjectsEntityList) {
    batch.set(db.collection('subjects').doc(s.id), s, { merge: true });
    processedDocsCount++;
  }

  await batch.commit();

  console.log('======================================================');
  console.log(`✅ [Firebase Seed Sukses] Selesai Memproses:`);
  console.log(`   - Akun Auth Diproses     : ${processedUsersCount} user`);
  console.log(`   - Dokumen Firestore Set  : ${processedDocsCount} dokumen`);
  console.log('======================================================');
}

runSeed().catch(e => {
  console.error('❌ Gagal menjalankan Firebase Seed:', e);
  process.exit(1);
});
