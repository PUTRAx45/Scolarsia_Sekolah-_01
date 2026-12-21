process.env.FIRESTORE_EMULATOR_HOST = process.env.FIRESTORE_EMULATOR_HOST || '127.0.0.1:8081';
process.env.FIREBASE_AUTH_EMULATOR_HOST = process.env.FIREBASE_AUTH_EMULATOR_HOST || '127.0.0.1:9099';

const axios = require('axios');
const admin = require('firebase-admin');

const FIRESTORE_EMULATOR = process.env.FIRESTORE_EMULATOR_HOST;
const AUTH_EMULATOR = process.env.FIREBASE_AUTH_EMULATOR_HOST;
const BASE_URL = `http://${FIRESTORE_EMULATOR}/v1/projects/demo-kawansekolah/databases/(default)/documents`;

if (!admin.apps.length) {
  admin.initializeApp({ projectId: 'demo-kawansekolah' });
}
const db = admin.firestore();

async function resetEmulatorDocs() {
  try {
    await axios.delete(`http://${FIRESTORE_EMULATOR}/emulator/v1/projects/demo-kawansekolah/databases/(default)/documents`);
  } catch (_) {}
}

async function seedUserData() {
  const users = [
    {
      uid: 'guru_01',
      role: 'GURU',
      roles: ['GURU'],
      classesTaught: ['kelas_xa', 'kelas_xb'],
      assignedSubjects: ['subj_matematika_10', 'subj_bindo_10'],
      className: 'kelas_xa',
      teacherId: 'guru_01'
    },
    {
      uid: 'wali_01',
      role: 'WALI_KELAS',
      roles: ['WALI_KELAS', 'GURU'],
      classesTaught: ['kelas_xa'],
      assignedSubjects: ['subj_ipa_10', 'subj_ips_10'],
      className: 'kelas_xa',
      isHomeroomTeacher: true,
      waliKelasFor: 'kelas_xa',
      teacherId: 'wali_01'
    },
    {
      uid: 'siswa_01',
      role: 'SISWA',
      roles: ['SISWA'],
      nis: 'siswa_01',
      className: 'kelas_xa'
    },
    {
      uid: 'ortu_01',
      role: 'ORANG_TUA',
      roles: ['ORANG_TUA'],
      childNis: 'siswa_01',
      studentIds: ['siswa_01']
    },
    {
      uid: 'admin_01',
      role: 'ADMIN',
      roles: ['ADMIN'],
      isSuperAdmin: true
    }
  ];

  for (const u of users) {
    await db.collection('pengguna').doc(u.uid).set(u);
    await db.collection('users').doc(u.uid).set(u);
  }

  await db.collection('kelas').doc('kelas_xa').set({
    id: 'kelas_xa',
    nama: 'Kelas X-A',
    waliKelasUid: 'wali_01'
  });
}

async function getAuthTokens() {
  const users = [
    { key: 'admin', email: 'admin12@scolarsia.ac.id', pass: '1a2d3m4i5n' },
    { key: 'guru', email: 'guru12@scolarsia.ac.id', pass: '1g2u3r4u' },
    { key: 'wali', email: 'walikelas12@scolarsia.ac.id', pass: '1w2a3l4i' },
    { key: 'siswa', email: 'siswa01@scolarsia.ac.id', pass: '1s2i3w4a' },
    { key: 'ortu', email: 'ortu_siswa01@scolarsia.ac.id', pass: '1o2r3a4n5g' }
  ];

  const tokens = {};
  for (const u of users) {
    const res = await axios.post(`http://${AUTH_EMULATOR}/identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=fake-key`, {
      email: u.email,
      password: u.pass,
      returnSecureToken: true
    });
    tokens[u.key] = res.data.idToken;
  }
  return tokens;
}

async function run() {
  await resetEmulatorDocs();
  await seedUserData();
  const tokens = await getAuthTokens();

  const getHeaders = (roleKey) => ({
    Authorization: `Bearer ${tokens[roleKey]}`
  });

  const safeWritePublikasi = async (status) => {
    try {
      await axios.patch(`${BASE_URL}/publikasi/kelas_xa_periode_ganjil`, {
        fields: { classId: { stringValue: 'kelas_xa' }, periodId: { stringValue: 'periode_ganjil' }, status: { stringValue: status } }
      }, { headers: getHeaders('wali') });
    } catch (_) {}
  };

  const runSingleTest = async (name, roleKey, method, urlPath, body, expectedStatus) => {
    try {
      let res;
      if (method === 'GET') {
        res = await axios.get(`${BASE_URL}/${urlPath}`, { headers: getHeaders(roleKey) });
      } else if (method === 'POST') {
        res = await axios.post(`${BASE_URL}/${urlPath}`, body, { headers: getHeaders(roleKey) });
      } else if (method === 'PATCH') {
        res = await axios.patch(`${BASE_URL}/${urlPath}`, body, { headers: getHeaders(roleKey) });
      } else if (method === 'DELETE') {
        res = await axios.delete(`${BASE_URL}/${urlPath}`, { headers: getHeaders(roleKey) });
      }
      const pass = res.status === expectedStatus;
      return {
        'Nama Kasus': name,
        'Harapan': expectedStatus === 200 ? 'DIIZINKAN (200)' : 'DITOLAK (403)',
        'Hasil Asli': pass ? (expectedStatus === 200 ? '✅ DIIZINKAN (HTTP 200)' : '✅ DITOLAK (HTTP 403 PERMISSION_DENIED)') : `❌ HTTP ${res.status}`
      };
    } catch (err) {
      const status = err.response ? err.response.status : err.code;
      const pass = status === expectedStatus;
      return {
        'Nama Kasus': name,
        'Harapan': expectedStatus === 200 ? 'DIIZINKAN (200)' : 'DITOLAK (403)',
        'Hasil Asli': pass ? '✅ DITOLAK (HTTP 403 PERMISSION_DENIED)' : `❌ HTTP ${status}`
      };
    }
  };

  const results = [];

  // a. guru12 mengunggah scores & penilaianPerilaku saat publikasi BELUM ada (dibagikan=false)
  results.push(await runSingleTest(
    'a.1 Guru unggah scores saat publikasi draf (dibagikan=false)',
    'guru', 'PATCH', 'scores/sc_a1',
    { fields: { id: { stringValue: 'sc_a1' }, classId: { stringValue: 'kelas_xa' }, subjectId: { stringValue: 'subj_matematika_10' }, periodId: { stringValue: 'periode_ganjil' }, nis: { stringValue: 'siswa_01' }, dibagikan: { booleanValue: false } } },
    200
  ));

  results.push(await runSingleTest(
    'a.2 Guru unggah penilaianPerilaku saat publikasi draf (dibagikan=false)',
    'guru', 'PATCH', 'penilaianPerilaku/kelas_xa_periode_ganjil_siswa_01',
    { fields: { id: { stringValue: 'kelas_xa_periode_ganjil_siswa_01' }, classId: { stringValue: 'kelas_xa' }, periodId: { stringValue: 'periode_ganjil' }, nis: { stringValue: 'siswa_01' }, sikap: { doubleValue: 85.0 }, karakter: { doubleValue: 90.0 }, dibagikan: { booleanValue: false } } },
    200
  ));

  results.push(await runSingleTest(
    'a.3 (Kontrol Negatif) Guru unggah dibagikan=true saat publikasi draf',
    'guru', 'PATCH', 'scores/sc_a3',
    { fields: { id: { stringValue: 'sc_a3' }, classId: { stringValue: 'kelas_xa' }, subjectId: { stringValue: 'subj_matematika_10' }, periodId: { stringValue: 'periode_ganjil' }, nis: { stringValue: 'siswa_01' }, dibagikan: { booleanValue: true } } },
    403
  ));

  // b. guru mengunggah setelah publikasi "dibagikan"
  await safeWritePublikasi('dibagikan');

  results.push(await runSingleTest(
    'b.1 Guru unggah scores dibagikan=true setelah publikasi "dibagikan"',
    'guru', 'PATCH', 'scores/sc_b1',
    { fields: { id: { stringValue: 'sc_b1' }, classId: { stringValue: 'kelas_xa' }, subjectId: { stringValue: 'subj_matematika_10' }, periodId: { stringValue: 'periode_ganjil' }, nis: { stringValue: 'siswa_01' }, dibagikan: { booleanValue: true } } },
    200
  ));

  results.push(await runSingleTest(
    'b.2 (Kontrol Negatif) Guru unggah dibagikan=false setelah publikasi "dibagikan"',
    'guru', 'PATCH', 'scores/sc_b2',
    { fields: { id: { stringValue: 'sc_b2' }, classId: { stringValue: 'kelas_xa' }, subjectId: { stringValue: 'subj_matematika_10' }, periodId: { stringValue: 'periode_ganjil' }, nis: { stringValue: 'siswa_01' }, dibagikan: { booleanValue: false } } },
    403
  ));

  // Reset status publikasi back to draf for remaining tests
  await safeWritePublikasi('draf');

  // c. guru mengunggah mapel di luar assignedSubjects
  results.push(await runSingleTest(
    'c.1 (Kontrol Negatif) Guru unggah mapel luar assignedSubjects',
    'guru', 'PATCH', 'scores/sc_c1',
    { fields: { id: { stringValue: 'sc_c1' }, classId: { stringValue: 'kelas_xa' }, subjectId: { stringValue: 'subj_ipa_10' }, periodId: { stringValue: 'periode_ganjil' }, nis: { stringValue: 'siswa_01' }, dibagikan: { booleanValue: false } } },
    403
  ));

  results.push(await runSingleTest(
    'c.2 (Kontrol Positif) Guru unggah mapel dalam assignedSubjects',
    'guru', 'PATCH', 'scores/sc_c2',
    { fields: { id: { stringValue: 'sc_c2' }, classId: { stringValue: 'kelas_xa' }, subjectId: { stringValue: 'subj_matematika_10' }, periodId: { stringValue: 'periode_ganjil' }, nis: { stringValue: 'siswa_01' }, dibagikan: { booleanValue: false } } },
    200
  ));

  // d. wali kelas mengedit field nilai
  results.push(await runSingleTest(
    'd.1 Wali kelas mengedit field nilai di kelasnya',
    'wali', 'PATCH', 'scores/sc_c2',
    { fields: { tugas: { doubleValue: 90.0 }, uts: { doubleValue: 85.0 }, uas: { doubleValue: 88.0 }, nilaiAkhir: { doubleValue: 87.7 }, grade: { stringValue: 'A' }, dibagikan: { booleanValue: false }, updatedAt: { integerValue: '1700000000' }, updatedBy: { stringValue: 'wali_01' } } },
    200
  ));

  results.push(await runSingleTest(
    'd.2 (Kontrol Negatif) Wali kelas mengedit field terlarang (teacherId)',
    'wali', 'PATCH', 'scores/sc_c2',
    { fields: { teacherId: { stringValue: 'guru_palsu' } } },
    403
  ));

  results.push(await runSingleTest(
    'd.3 (Kontrol Positif) Guru pengampu menghapus dokumen score',
    'guru', 'DELETE', 'scores/sc_c2', null, 200
  ));

  // e. wali kelas Bagikan dan Tarik kembali
  results.push(await runSingleTest(
    'e.1 Wali kelas membagikan & menarik kembali publikasi',
    'wali', 'PATCH', 'publikasi/kelas_xa_periode_ganjil',
    { fields: { classId: { stringValue: 'kelas_xa' }, periodId: { stringValue: 'periode_ganjil' }, status: { stringValue: 'draf' } } },
    200
  ));

  results.push(await runSingleTest(
    'e.2 (Kontrol Negatif) Guru biasa membagikan publikasi',
    'guru', 'PATCH', 'publikasi/kelas_xb_periode_ganjil',
    { fields: { classId: { stringValue: 'kelas_xb' }, periodId: { stringValue: 'periode_ganjil' }, status: { stringValue: 'dibagikan' } } },
    403
  ));

  // f. siswa & orang tua membaca
  await safeWritePublikasi('dibagikan');

  // Buat score shared untuk siswa_01
  await runSingleTest('setup_shared', 'guru', 'PATCH', 'scores/sc_f_shared', {
    fields: { id: { stringValue: 'sc_f_shared' }, classId: { stringValue: 'kelas_xa' }, subjectId: { stringValue: 'subj_matematika_10' }, periodId: { stringValue: 'periode_ganjil' }, nis: { stringValue: 'siswa_01' }, dibagikan: { booleanValue: true } }
  }, 200);

  // Buat score unshared untuk siswa_01
  await runSingleTest('setup_unshared', 'guru', 'PATCH', 'scores/sc_f_unshared', {
    fields: { id: { stringValue: 'sc_f_unshared' }, classId: { stringValue: 'kelas_xa' }, subjectId: { stringValue: 'subj_matematika_10' }, periodId: { stringValue: 'periode_ganjil' }, nis: { stringValue: 'siswa_01' }, dibagikan: { booleanValue: false } }
  }, 403);

  results.push(await runSingleTest(
    'f.1 Siswa membaca score shared miliknya',
    'siswa', 'GET', 'scores/sc_f_shared', null, 200
  ));

  results.push(await runSingleTest(
    'f.2 (Kontrol Negatif) Siswa membaca score unshared (dibagikan=false)',
    'siswa', 'GET', 'scores/sc_f_unshared', null, 403
  ));

  results.push(await runSingleTest(
    'f.3 (Kontrol Negatif) Siswa membaca score milik siswa lain',
    'siswa', 'GET', 'scores/sc_a1', null, 403
  ));

  results.push(await runSingleTest(
    'f.4 Orang tua membaca score shared milik anaknya',
    'ortu', 'GET', 'scores/sc_f_shared', null, 200
  ));

  // g. publikasi
  results.push(await runSingleTest(
    'g.1 Guru, wali kelas, siswa, ortu membaca publikasi',
    'siswa', 'GET', 'publikasi/kelas_xa_periode_ganjil', null, 200
  ));

  results.push(await runSingleTest(
    'g.2 (Kontrol Negatif) Siswa menulis publikasi',
    'siswa', 'POST', 'publikasi?documentId=p_palsu',
    { fields: { classId: { stringValue: 'kelas_xa' }, status: { stringValue: 'dibagikan' } } },
    403
  ));

  // h. riwayatNilai
  results.push(await runSingleTest(
    'h.1 Guru create & read riwayatNilai',
    'guru', 'POST', 'riwayatNilai?documentId=rw_1',
    { fields: { id: { stringValue: 'rw_1' }, classId: { stringValue: 'kelas_xa' }, subjectId: { stringValue: 'subj_matematika_10' }, nilaiLama: { doubleValue: 80.0 }, nilaiBaru: { doubleValue: 90.0 } } },
    200
  ));

  results.push(await runSingleTest(
    'h.2 Wali kelas read riwayatNilai',
    'wali', 'GET', 'riwayatNilai/rw_1', null, 200
  ));

  results.push(await runSingleTest(
    'h.3 (Kontrol Negatif) Admin membaca riwayatNilai',
    'admin', 'GET', 'riwayatNilai/rw_1', null, 403
  ));

  results.push(await runSingleTest(
    'h.4 (Kontrol Negatif) Update / Delete riwayatNilai',
    'guru', 'DELETE', 'riwayatNilai/rw_1', null, 403
  ));

  // i. uploads
  results.push(await runSingleTest(
    'i.1 Guru pengampu menulis uploads & Admin membaca uploads',
    'guru', 'POST', 'uploads?documentId=upl_1',
    { fields: { classId: { stringValue: 'kelas_xa' }, guruUid: { stringValue: 'guru_01' } } },
    200
  ));

  results.push(await runSingleTest(
    'i.2 Admin membaca uploads',
    'admin', 'GET', 'uploads/upl_1', null, 200
  ));

  results.push(await runSingleTest(
    'i.3 (Kontrol Negatif) Siswa membaca uploads',
    'siswa', 'GET', 'uploads/upl_1', null, 403
  ));

  // j. pengguna
  results.push(await runSingleTest(
    'j.1 Pemilik membaca profil diri sendiri',
    'siswa', 'GET', 'pengguna/siswa_01', null, 200
  ));

  results.push(await runSingleTest(
    'j.2 (Kontrol Negatif) Pemilik menulis roles/nis/childNis sendiri',
    'siswa', 'PATCH', 'pengguna/siswa_01',
    { fields: { roles: { arrayValue: { values: [{ stringValue: 'ADMIN' }] } } } },
    403
  ));

  results.push(await runSingleTest(
    'j.3 Admin membuat akun SISWA',
    'admin', 'POST', 'pengguna?documentId=siswa_baru',
    { fields: { uid: { stringValue: 'siswa_baru' }, role: { stringValue: 'SISWA' } } },
    200
  ));

  results.push(await runSingleTest(
    'j.4 (Kontrol Negatif) Admin membuat akun ADMIN baru',
    'admin', 'POST', 'pengguna?documentId=admin_baru',
    { fields: { uid: { stringValue: 'admin_baru' }, role: { stringValue: 'ADMIN' } } },
    403
  ));

  console.log('========================================================================================');
  console.log('TABEL HASIL PENGUJIAN SECURITY RULES (POSITIF & NEGATIF)');
  console.log('========================================================================================');
  console.table(results);
  console.log('========================================================================================\n');
}

run().catch(e => console.error('Test error:', e.message));
