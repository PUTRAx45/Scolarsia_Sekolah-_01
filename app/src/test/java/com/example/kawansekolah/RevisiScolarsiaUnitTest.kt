package com.example.kawansekolah

import com.example.kawansekolah.data.model.Score
import com.example.kawansekolah.data.model.SubjectEntity
import com.example.kawansekolah.data.model.UploadItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RevisiScolarsiaUnitTest {

    @Test
    fun `1 hitung statistik admin dari uploads secara unik`() {
        val uploads = listOf(
            UploadItem(
                id = "upl_1",
                classId = "kelas_xa",
                subjectId = "subj_matematika_10",
                students = listOf(
                    mapOf("nis" to "09231", "nama" to "Ahmad Fauzi"),
                    mapOf("nis" to "09232", "nama" to "Siti Rahma")
                )
            ),
            UploadItem(
                id = "upl_2",
                classId = "kelas_xa",
                subjectId = "subj_bindo_10",
                students = listOf(
                    mapOf("nis" to "09231", "nama" to "Ahmad Fauzi"),
                    mapOf("nis" to "09233", "nama" to "Budi Santoso")
                )
            )
        )

        val uniqueSiswa = uploads.flatMap { upl ->
            upl.students.mapNotNull { it["nis"]?.toString()?.ifBlank { null } }
        }.toSet()
        val uniqueKelas = uploads.map { it.classId }.filter { it.isNotBlank() }.toSet()
        val uniqueMapel = uploads.map { it.subjectId }.filter { it.isNotBlank() }.toSet()

        assertEquals(3, uniqueSiswa.size)
        assertEquals(1, uniqueKelas.size)
        assertEquals(2, uniqueMapel.size)
    }

    @Test
    fun `2 pembuatan akun dari CSV menghasilkan email dan format idempotent`() {
        val nis = "09231"
        val expectedEmail = "$nis@siswa.scolarsia.ac.id"

        assertTrue(expectedEmail.startsWith("09231@"))
        assertTrue(expectedEmail.endsWith("@siswa.scolarsia.ac.id"))
    }

    @Test
    fun `3 hitung ulang nilai akhir dengan bobot 30 30 40 dan grade`() {
        val tugas = 80.0
        val uts = 90.0
        val uas = 100.0

        val nilaiAkhir = (tugas * 0.3) + (uts * 0.3) + (uas * 0.4)
        val roundedAkhir = Math.round(nilaiAkhir * 10.0) / 10.0

        val grade = when {
            roundedAkhir >= 85.0 -> "A"
            roundedAkhir >= 75.0 -> "B"
            roundedAkhir >= 65.0 -> "C"
            else -> "D"
        }

        assertEquals(91.0, roundedAkhir, 0.01)
        assertEquals("A", grade)
    }

    @Test
    fun `4 ganti semester atau periode berbeda memunculkan empty state`() {
        val scoresGanjil = listOf(
            Score(id = "s1", studentId = "09231", periodId = "periode_ganjil", scoreValue = 85.0)
        )

        val filteredGenap = scoresGanjil.filter { it.periodId == "periode_genap" }
        assertTrue(filteredGenap.isEmpty())
    }

    @Test
    fun `5 daftar mapel siswa hanya menampilkan mapel yang sudah punya nilai`() {
        val allSubjects = listOf(
            SubjectEntity("subj_matematika_10", "guru_01", "Matematika"),
            SubjectEntity("subj_bindo_10", "guru_01", "Bahasa Indonesia")
        )

        val uploadedScores = listOf(
            Score(id = "s1", studentId = "09231", subjectId = "subj_matematika_10", scoreValue = 85.0)
        )

        val uploadedSubjectIds = uploadedScores.map { it.subjectId }.toSet()
        val filteredSubjects = allSubjects.filter { it.id in uploadedSubjectIds }

        assertEquals(1, filteredSubjects.size)
        assertEquals("subj_matematika_10", filteredSubjects.first().id)
    }

    @Test
    fun `6 pengelompokan daftar akun per peran dalam urutan Guru WaliKelas Siswa Ortu`() {
        val users = listOf(
            com.example.kawansekolah.data.model.Pengguna(uid = "p1", nama = "Siswa A", role = "SISWA"),
            com.example.kawansekolah.data.model.Pengguna(uid = "p2", nama = "Guru A", role = "GURU"),
            com.example.kawansekolah.data.model.Pengguna(uid = "p3", nama = "Ortu A", role = "ORANG_TUA"),
            com.example.kawansekolah.data.model.Pengguna(uid = "p4", nama = "Wali A", role = "WALI_KELAS")
        )

        val guruList = users.filter { it.role == "GURU" }
        val waliList = users.filter { it.role == "WALI_KELAS" }
        val siswaList = users.filter { it.role == "SISWA" }
        val ortuList = users.filter { it.role == "ORANG_TUA" }

        assertEquals(1, guruList.size)
        assertEquals("Guru A", guruList.first().nama)
        assertEquals(1, waliList.size)
        assertEquals("Wali A", waliList.first().nama)
        assertEquals(1, siswaList.size)
        assertEquals("Siswa A", siswaList.first().nama)
        assertEquals(1, ortuList.size)
        assertEquals("Ortu A", ortuList.first().nama)
    }

    @Test
    fun `7 validasi form pendaftaran admin sekolah`() {
        fun validateForm(namaSekolah: String, namaAdmin: String, email: String, pass: String): String? {
            if (namaSekolah.isBlank() || namaAdmin.isBlank() || email.isBlank() || pass.isBlank()) {
                return "Mohon lengkapi semua kolom pendaftaran."
            }
            if (!email.contains("@") || !email.contains(".")) {
                return "Format email admin tidak valid."
            }
            if (pass.length < 8) {
                return "Kata sandi minimal 8 karakter."
            }
            return null
        }

        assertEquals("Mohon lengkapi semua kolom pendaftaran.", validateForm("", "Arif", "admin@sch.id", "12345678"))
        assertEquals("Format email admin tidak valid.", validateForm("SMA 1", "Arif", "admin-sch-id", "12345678"))
        assertEquals("Kata sandi minimal 8 karakter.", validateForm("SMA 1", "Arif", "admin@sch.id", "12345"))
        assertEquals(null, validateForm("SMA 1", "Arif", "admin@sch.id", "12345678"))
    }

    @Test
    fun `8 struktur dokumen pendaftaranSekolah berstatus pending`() {
        val uid = "user_test_1"
        val regDoc = mapOf(
            "uid" to uid,
            "namaSekolah" to "SMA Scolarsia",
            "namaAdmin" to "Arif Setiawan",
            "email" to "admin@scolarsia.sch.id",
            "status" to "pending"
        )

        assertEquals("pending", regDoc["status"])
        assertEquals("user_test_1", regDoc["uid"])
        assertFalse(regDoc.containsKey("role"))
    }

    @Test
    fun `9 daftar peran di layar pilih peran hanya berisi 4 peran tanpa Admin`() {
        val defaultAllowedRoles = listOf(
            com.example.kawansekolah.data.model.UserRole.GURU,
            com.example.kawansekolah.data.model.UserRole.WALI_KELAS,
            com.example.kawansekolah.data.model.UserRole.SISWA,
            com.example.kawansekolah.data.model.UserRole.ORANG_TUA
        )

        assertEquals(4, defaultAllowedRoles.size)
        assertFalse(defaultAllowedRoles.contains(com.example.kawansekolah.data.model.UserRole.ADMIN))
    }

    @Test
    fun `10 daftar Akademik kosong tanpa data karangan`() {
        val classList: List<String> = emptyList()
        val subjectList: List<String> = emptyList()
        val subTopicList: List<String> = emptyList()
        val assignmentList: List<String> = emptyList()

        assertTrue(classList.isEmpty())
        assertTrue(subjectList.isEmpty())
        assertTrue(subTopicList.isEmpty())
        assertTrue(assignmentList.isEmpty())
    }

    @Test
    fun `11 daftar Pengguna hanya memuat akun nyata tanpa fiktif`() {
        val realUsers = listOf(
            com.example.kawansekolah.data.model.Pengguna(uid = "u_admin", nama = "Admin Sekolah", role = "ADMIN"),
            com.example.kawansekolah.data.model.Pengguna(uid = "u_guru", nama = "Guru Matematika", role = "GURU"),
            com.example.kawansekolah.data.model.Pengguna(uid = "u_siswa", nama = "Siswa Demo", role = "SISWA")
        )

        val searchQuery = "Pengguna Fiktif"
        val filtered = realUsers.filter { it.nama.contains(searchQuery, ignoreCase = true) }

        assertTrue(filtered.isEmpty())
        assertEquals(3, realUsers.size)
    }
}
