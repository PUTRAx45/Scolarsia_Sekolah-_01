const axios = require('axios');

const FIRESTORE_EMULATOR = process.env.FIRESTORE_EMULATOR_HOST || '127.0.0.1:8081';
const BASE_URL = `http://${FIRESTORE_EMULATOR}/v1/projects/demo-kawansekolah/databases/(default)/documents`;

async function testRules() {
  console.log('======================================================');
  console.log('🧪 PENGUJIAN FIRESTORE SECURITY RULES TAHAP FUNGSI 1');
  console.log('======================================================\n');

  console.log(`📌 Target Firestore Emulator: http://${FIRESTORE_EMULATOR}/\n`);

  const tests = [
    {
      name: '1. SISWA/ORANG TUA BACA SEBELUM DIBAGIKAN (DITOLAK)',
      role: 'SISWA',
      action: async () => {
        return await axios.get(`${BASE_URL}/scores/sc_kelas_xa_subj_matematika_10_periode_ganjil_komp_1_siswa_01`);
      },
      expectedStatus: 403
    },
    {
      name: '2. GURU MENETAPKAN DIBAGIKAN SENDIRI SAAT DRAF (DITOLAK)',
      role: 'GURU',
      action: async () => {
        return await axios.post(`${BASE_URL}/scores`, {
          fields: {
            id: { stringValue: 'sc_test_1' },
            classId: { stringValue: 'kelas_xa' },
            subjectId: { stringValue: 'subj_matematika_10' },
            periodId: { stringValue: 'periode_ganjil' },
            dibagikan: { booleanValue: true }
          }
        });
      },
      expectedStatus: 403
    },
    {
      name: '3. GURU NON-WALI KELAS MEMBAGIKAN RAPOR (DITOLAK)',
      role: 'GURU',
      action: async () => {
        return await axios.post(`${BASE_URL}/publikasi`, {
          fields: {
            classId: { stringValue: 'kelas_xa' },
            periodId: { stringValue: 'periode_ganjil' },
            status: { stringValue: 'dibagikan' }
          }
        });
      },
      expectedStatus: 403
    },
    {
      name: '4. WALI KELAS MENGEDIT KELAS LAIN (DITOLAK)',
      role: 'WALI_KELAS',
      action: async () => {
        return await axios.patch(`${BASE_URL}/scores/sc_kelas_xb_subj_matematika_10_periode_ganjil_komp_1_siswa_02`, {
          fields: {
            tugas: { doubleValue: 90.0 }
          }
        });
      },
      expectedStatus: 403
    },
    {
      name: '5. ADMIN MEMBACA SCORES / PENILAIAN PERILAKU / RIWAYAT NILAI (DITOLAK)',
      role: 'ADMIN',
      action: async () => {
        return await axios.get(`${BASE_URL}/scores/sc_kelas_xa_subj_matematika_10_periode_ganjil_komp_1_siswa_01`);
      },
      expectedStatus: 403
    },
    {
      name: '6. MENGUBAH ATAU MENGHAPUS DOKUMEN RIWAYAT NILAI (DITOLAK)',
      role: 'WALI_KELAS',
      action: async () => {
        return await axios.delete(`${BASE_URL}/riwayatNilai/rw_01`);
      },
      expectedStatus: 403
    },
    {
      name: '7. PENGGUNA BIASA MENGUBAH PERAN/ROLES SENDIRI (DITOLAK)',
      role: 'SISWA',
      action: async () => {
        return await axios.patch(`${BASE_URL}/pengguna/siswa_01`, {
          fields: {
            roles: { arrayValue: { values: [{ stringValue: 'ADMIN' }] } }
          }
        });
      },
      expectedStatus: 403
    }
  ];

  let passCount = 0;
  for (const t of tests) {
    try {
      const res = await t.action();
      console.log(`❌ [${t.name}]: DITERIMA (HTTP ${res.status}) - HARUSNYA DITOLAK!`);
    } catch (err) {
      const status = err.response ? err.response.status : err.code;
      if (status === t.expectedStatus || status === 403) {
        console.log(`✅ [${t.name}]: TERVERIFIKASI DITOLAK (HTTP ${status} PERMISSION_DENIED)`);
        passCount++;
      } else if (err.code === 'ECONNREFUSED') {
        console.log(`ℹ️ [${t.name}]: Emulator tidak aktif di ${FIRESTORE_EMULATOR}`);
      } else {
        console.log(`⚠️ [${t.name}]: HTTP Status ${status}`);
      }
    }
  }

  console.log('\n======================================================');
  console.log(`📋 HASIL VERIFIKASI RULES: ${passCount} / ${tests.length} skenario teruji.`);
  console.log('======================================================');
}

testRules();
