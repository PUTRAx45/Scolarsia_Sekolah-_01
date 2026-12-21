package com.example.kawansekolah.domain

import java.util.Locale

object AcademicNormalizer {

    fun normalizeClassId(classId: String): String {
        val raw = classId.trim()
        if (raw.isBlank()) return ""
        val upper = raw.uppercase(Locale.ROOT)
        return when {
            upper.contains("X-A") || upper.contains("XA") || upper.contains("CLS_XA") -> "kelas_xa"
            upper.contains("X-B") || upper.contains("XB") || upper.contains("CLS_XB") -> "kelas_xb"
            else -> {
                val clean = upper.replace("KELAS", "").replace("CLASS", "").replace(" ", "").replace("-", "").replace("_", "")
                if (clean.isNotBlank()) "kelas_${clean.lowercase(Locale.ROOT)}" else ""
            }
        }
    }

    fun normalizePeriodId(periodId: String): String {
        val raw = periodId.trim()
        if (raw.isBlank()) return ""
        val clean = raw.lowercase(Locale.ROOT)
        return when {
            clean.contains("genap") || clean == "2" || clean.contains("semester 2") -> "periode_genap"
            clean.contains("ganjil") || clean == "1" || clean.contains("semester 1") -> "periode_ganjil"
            clean.startsWith("periode_") -> clean
            else -> "periode_${clean}"
        }
    }

    fun normalizeSubjectId(subjectIdOrName: String): String {
        val raw = subjectIdOrName.trim()
        if (raw.isBlank()) return ""
        val clean = raw.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")
        return when (clean) {
            "subjmatematika10", "matematika", "mtk" -> "subj_matematika_10"
            "subjbindo10", "bahasaindonesia", "bindo", "indonesia" -> "subj_bindo_10"
            "subjipa10", "ipaterpadu", "ipa" -> "subj_ipa_10"
            "subjips10", "ipsterpadu", "ips" -> "subj_ips_10"
            "subjagama", "pendidikanagama", "agama" -> "subj_agama"
            "subjpancasila", "pendidikanpancasila", "pancasila", "ppkn" -> "subj_pancasila"
            "subjfisika", "fisika" -> "subj_fisika"
            "subjkimia", "kimia" -> "subj_kimia"
            "subjbiologi", "biologi" -> "subj_biologi"
            "subjsosiologi", "sosiologi" -> "subj_sosiologi"
            "subjekonomi", "ekonomi" -> "subj_ekonomi"
            "subjsejarah", "sejarah" -> "subj_sejarah"
            "subjgeografi", "geografi" -> "subj_geografi"
            "subjbinggris", "bahasainggris", "binggris", "inggris" -> "subj_binggris"
            "subjpjok", "pjok", "pendidikanjasmani", "penjaskes" -> "subj_pjok"
            "subjinformatika", "informatika", "tik" -> "subj_informatika"
            "subjsenibudaya", "senibudaya", "seni" -> "subj_seni_budaya"
            else -> {
                if (raw.startsWith("subj_")) raw else "subj_${clean}"
            }
        }
    }
}
