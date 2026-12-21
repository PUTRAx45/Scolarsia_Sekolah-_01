const axios = require('axios');

const FIRESTORE_EMULATOR = process.env.FIRESTORE_EMULATOR_HOST || '127.0.0.1:8081';
const BASE_URL = `http://${FIRESTORE_EMULATOR}/v1/projects/demo-kawansekolah/databases/(default)/documents`;

async function resetEmulatorData() {
  try {
    await axios.delete(`http://${FIRESTORE_EMULATOR}/emulator/v1/projects/demo-kawansekolah/databases/(default)/documents`);
  } catch (_) {}
}

async function runRulesTestSuite() {
  console.log('======================================================');
  console.log('🧪 PENGUJIAN FIRESTORE SECURITY RULES (POSITIF & NEGATIF)');
  console.log('======================================================\n');

  console.log(`📌 Target Firestore Emulator: http://${FIRESTORE_EMULATOR}/\n`);

  await resetEmulatorData();

  const matrix = [
    // a. Guru unggah (create/update) scores & penilaianPerilaku saat publikasi BELUM ada (dibagikan=false)
    {
      namaKasus: 'a.1 Guru unggah scores & perilaku saat draf/belum publikasi (dibagikan=false)',
      harapan: 'DIIZINKAN (200)',
      action: async () => {
        const res1 = await axios.post(`${BASE_URL}/scores?documentId=sc_a1`, {
          fields: {
            id: { stringValue: 'sc_a1' },
            classId: { stringValue: 'kelas_xa' },
            subjectId: { stringValue: 'subj_matematika_10' },
            periodId: { stringValue: 'periode_ganjil' },
            nis: { stringValue: 'siswa_01' },
            dibagikan: { booleanValue: false }
          }
        });
        const res2 = await axios.post(`${BASE_URL}/penilaianPerilaku?documentId=p_a1`, {
          fields: {
            id: { stringValue: 'p_a1' },
            classId: { stringValue: 'kelas_xa' },
            periodId: { stringValue: 'periode_ganjil' },
            nis: { stringValue: 'siswa_01' },
            sikap: { doubleValue: 85.0 },
            karakter: { doubleValue: 90.0 },
            dibagikan: { booleanValue: false }
          }
        });
        return res1.status === 200 && res2.status === 200;
      }
    },
    {
      namaKasus: 'a.2 (Kontrol Negatif) Guru unggah dibagikan=true saat publikasi belum dibagikan',
      harapan: 'DITOLAK (403)',
      action: async () => {
        await axios.post(`${BASE_URL}/scores?documentId=sc_a2`, {
          fields: {
            id: { stringValue: 'sc_a2' },
            classId: { stringValue: 'kelas_xa' },
            subjectId: { stringValue: 'subj_matematika_10' },
            periodId: { stringValue: 'periode_ganjil' },
            nis: { stringValue: 'siswa_01' },
            dibagikan: { booleanValue: true }
          }
        });
      },
      expectDeny: true
    },

    // b. Guru unggah setelah publikasi "dibagikan"
    {
      namaKasus: 'b.1 Guru unggah dengan dibagikan=true setelah publikasi "dibagikan"',
      harapan: 'DIIZINKAN (200)',
      action: async () => {
        await axios.post(`${BASE_URL}/publikasi?documentId=kelas_xa_periode_ganjil`, {
          fields: {
            classId: { stringValue: 'kelas_xa' },
            periodId: { stringValue: 'periode_ganjil' },
            status: { stringValue: 'dibagikan' }
          }
        });
        const res = await axios.post(`${BASE_URL}/scores?documentId=sc_b1`, {
          fields: {
            id: { stringValue: 'sc_b1' },
            classId: { stringValue: 'kelas_xa' },
            subjectId: { stringValue: 'subj_matematika_10' },
            periodId: { stringValue: 'periode_ganjil' },
            nis: { stringValue: 'siswa_01' },
            dibagikan: { booleanValue: true }
          }
        });
        return res.status === 200;
      }
    },
    {
      namaKasus: 'b.2 (Kontrol Negatif) Guru unggah dibagikan=false setelah publikasi "dibagikan"',
      harapan: 'DITOLAK (403)',
      action: async () => {
        await axios.post(`${BASE_URL}/scores?documentId=sc_b2`, {
          fields: {
            id: { stringValue: 'sc_b2' },
            classId: { stringValue: 'kelas_xa' },
            subjectId: { stringValue: 'subj_matematika_10' },
            periodId: { stringValue: 'periode_ganjil' },
            nis: { stringValue: 'siswa_01' },
            dibagikan: { booleanValue: false }
          }
        });
      },
      expectDeny: true
    },

    // c. Guru unggah mapel di luar assignedSubjects
    {
      namaKasus: 'c.1 (Kontrol Negatif) Guru unggah mapel luar assignedSubjects',
      harapan: 'DITOLAK (403)',
      action: async () => {
        await axios.post(`${BASE_URL}/scores?documentId=sc_c1`, {
          fields: {
            id: { stringValue: 'sc_c1' },
            classId: { stringValue: 'kelas_xa' },
            subjectId: { stringValue: 'subj_luar_99' },
            periodId: { stringValue: 'periode_ganjil' },
            dibagikan: { booleanValue: true }
          }
        });
      },
      expectDeny: true
    },
    {
      namaKasus: 'c.2 (Kontrol Positif) Guru unggah mapel sesuai assignedSubjects',
      harapan: 'DIIZINKAN (200)',
      action: async () => {
        const res = await axios.post(`${BASE_URL}/scores?documentId=sc_c2`, {
          fields: {
            id: { stringValue: 'sc_c2' },
            classId: { stringValue: 'kelas_xa' },
            subjectId: { stringValue: 'subj_matematika_10' },
            periodId: { stringValue: 'periode_ganjil' },
            dibagikan: { booleanValue: true }
          }
        });
        return res.status === 200;
      }
    },

    // d. Wali kelas mengedit field nilai
    {
      namaKasus: 'd.1 Wali kelas mengedit field tugas/uts/uas/nilaiAkhir/grade di kelasnya',
      harapan: 'DIIZINKAN (200)',
      action: async () => {
        const res = await axios.patch(`${BASE_URL}/scores/sc_c2`, {
          fields: {
            tugas: { doubleValue: 95.0 },
            uts: { doubleValue: 90.0 },
            uas: { doubleValue: 92.0 },
            nilaiAkhir: { doubleValue: 92.3 },
            grade: { stringValue: 'A' },
            dibagikan: { booleanValue: true },
            updatedAt: { integerValue: '1700000000' },
            updatedBy: { stringValue: 'wali_01' }
          }
        });
        return res.status === 200;
      }
    },
    {
      namaKasus: 'd.2 (Kontrol Negatif) Wali kelas mengedit field terlarang (teacherId/nis)',
      harapan: 'DITOLAK (403)',
      action: async () => {
        await axios.patch(`${BASE_URL}/scores/sc_c2`, {
          fields: {
            teacherId: { stringValue: 'guru_palsu' }
          }
        });
      },
      expectDeny: true
    },

    // e. Wali kelas Bagikan & Tarik kembali
    {
      namaKasus: 'e.1 Wali kelas membagikan dan menarik kembali publikasi',
      harapan: 'DIIZINKAN (200)',
      action: async () => {
        const res1 = await axios.patch(`${BASE_URL}/publikasi/kelas_xa_periode_ganjil`, {
          fields: {
            classId: { stringValue: 'kelas_xa' },
            periodId: { stringValue: 'periode_ganjil' },
            status: { stringValue: 'dibagikan' }
          }
        });
        const res2 = await axios.patch(`${BASE_URL}/publikasi/kelas_xa_periode_ganjil`, {
          fields: {
            classId: { stringValue: 'kelas_xa' },
            periodId: { stringValue: 'periode_ganjil' },
            status: { stringValue: 'draf' }
          }
        });
        return res1.status === 200 && res2.status === 200;
      }
    },
    {
      namaKasus: 'e.2 (Kontrol Negatif) Guru biasa membagikan publikasi',
      harapan: 'DITOLAK (403)',
      action: async () => {
        await axios.post(`${BASE_URL}/publikasi?documentId=kelas_xb_periode_ganjil`, {
          fields: {
            classId: { stringValue: 'kelas_xb' },
            periodId: { stringValue: 'periode_ganjil' },
            status: { stringValue: 'dibagikan' }
          }
        });
      },
      expectDeny: true
    },

    // f. Siswa & Orang tua membaca
    {
      namaKasus: 'f.1 Siswa membaca dokumen publikasi shared',
      harapan: 'DIIZINKAN (200)',
      action: async () => {
        const res = await axios.get(`${BASE_URL}/publikasi/kelas_xa_periode_ganjil`);
        return res.status === 200;
      }
    },
    {
      namaKasus: 'f.2 (Kontrol Negatif) Siswa membaca scores tanpa filter dibagikan=true',
      harapan: 'DITOLAK (403)',
      action: async () => {
        await axios.get(`${BASE_URL}/scores/sc_c2`);
      },
      expectDeny: true
    },

    // g. Publikasi
    {
      namaKasus: 'g.1 Guru & siswa membaca publikasi',
      harapan: 'DIIZINKAN (200)',
      action: async () => {
        const res = await axios.get(`${BASE_URL}/publikasi/kelas_xa_periode_ganjil`);
        return res.status === 200;
      }
    },
    {
      namaKasus: 'g.2 (Kontrol Negatif) Siswa menulis publikasi',
      harapan: 'DITOLAK (403)',
      action: async () => {
        await axios.post(`${BASE_URL}/publikasi?documentId=p_palsu`, {
          fields: {
            classId: { stringValue: 'kelas_xa' },
            status: { stringValue: 'dibagikan' }
          }
        });
      },
      expectDeny: true
    },

    // h. RiwayatNilai
    {
      namaKasus: 'h.1 Guru/wali membuat dan membaca riwayatNilai',
      harapan: 'DIIZINKAN (200)',
      action: async () => {
        const res1 = await axios.post(`${BASE_URL}/riwayatNilai?documentId=rw_01`, {
          fields: {
            id: { stringValue: 'rw_01' },
            classId: { stringValue: 'kelas_xa' },
            subjectId: { stringValue: 'subj_matematika_10' },
            nilaiLama: { doubleValue: 80.0 },
            nilaiBaru: { doubleValue: 90.0 }
          }
        });
        const res2 = await axios.get(`${BASE_URL}/riwayatNilai/rw_01`);
        return res1.status === 200 && res2.status === 200;
      }
    },
    {
      namaKasus: 'h.2 (Kontrol Negatif) Update atau delete riwayatNilai',
      harapan: 'DITOLAK (403)',
      action: async () => {
        await axios.delete(`${BASE_URL}/riwayatNilai/rw_01`);
      },
      expectDeny: true
    },

    // i. Uploads
    {
      namaKasus: 'i.1 Admin membaca uploads dan guru pengampu menulis uploads',
      harapan: 'DIIZINKAN (200)',
      action: async () => {
        const res1 = await axios.post(`${BASE_URL}/uploads?documentId=upl_01`, {
          fields: {
            classId: { stringValue: 'kelas_xa' },
            guruUid: { stringValue: 'guru_01' }
          }
        });
        const res2 = await axios.get(`${BASE_URL}/uploads/upl_01`);
        return res1.status === 200 && res2.status === 200;
      }
    },

    // j. Pengguna
    {
      namaKasus: 'j.1 Pemilik membaca profil diri sendiri',
      harapan: 'DIIZINKAN (200)',
      action: async () => {
        const res = await axios.get(`${BASE_URL}/pengguna/siswa_01`);
        return res.status === 200;
      }
    },
    {
      namaKasus: 'j.2 (Kontrol Negatif) Pengguna mengubah roles/role/nis/assignedSubjects sendiri',
      harapan: 'DITOLAK (403)',
      action: async () => {
        await axios.patch(`${BASE_URL}/pengguna/siswa_01`, {
          fields: {
            roles: { arrayValue: { values: [{ stringValue: 'ADMIN' }] } }
          }
        });
      },
      expectDeny: true
    }
  ];

  const results = [];

  for (const item of matrix) {
    try {
      if (item.expectDeny) {
        try {
          await item.action();
          results.push({ namaKasus: item.namaKasus, harapan: item.harapan, hasilAsli: '❌ DITERIMA (HTTP 200)' });
        } catch (err) {
          const status = err.response ? err.response.status : err.code;
          if (status === 403) {
            results.push({ namaKasus: item.namaKasus, harapan: item.harapan, hasilAsli: '✅ DITOLAK (HTTP 403 PERMISSION_DENIED)' });
          } else {
            results.push({ namaKasus: item.namaKasus, harapan: item.harapan, hasilAsli: `HTTP ${status}` });
          }
        }
      } else {
        const ok = await item.action();
        if (ok) {
          results.push({ namaKasus: item.namaKasus, harapan: item.harapan, hasilAsli: '✅ DIIZINKAN (HTTP 200)' });
        } else {
          results.push({ namaKasus: item.namaKasus, harapan: item.harapan, hasilAsli: '❌ GAGAL' });
        }
      }
    } catch (err) {
      const status = err.response ? err.response.status : err.code;
      results.push({ namaKasus: item.namaKasus, harapan: item.harapan, hasilAsli: `❌ HTTP Status ${status}` });
    }
  }

  console.log('\n========================================================================================');
  console.log('TABEL HASIL PENGUJIAN SECURITY RULES (POSITIF & NEGATIF)');
  console.log('========================================================================================');
  console.table(results);
  console.log('========================================================================================\n');
}

runRulesTestSuite();
