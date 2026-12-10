# SCOLARSIA PROJECT RULES & FILE LOCKING POLICY

## 1. ATURAN PENGUNCIAN BERKAS (FROZEN FILES POLICY)
Seluruh file yang terdaftar di dalam `FROZEN_FILES.txt` bersifat **TERKUNCI (FROZEN)**.
File terkunci tersebut **TIDAK BOLEH** diubah, dipindah, atau dihapus tanpa persetujuan tertulis eksplisit dari **Putra** di dalam chat dengan kalimat presisi:
> `"SAYA SETUJUI PERUBAHAN: <nama file>"`

### Prosedur Perubahan File Terkunci:
1. Jika sebuah perbaikan bug/fitur memerlukan perubahan pada file terkunci:
   - **BERHENTI SEKETIKA**.
   - Jelaskan nama file, alasan keperluan perubahan, serta rancangan potongan `git diff` yang diusulkan.
   - Tunggu konfirmasi tertulis dari Putra sebelum menyentuh file tersebut.

## 2. ATURAN KEAMANAN & INTEGRITAS GIT
- Dilarang keras menggunakan `git commit --no-verify`.
- Dilarang keras mengubah berkas di dalam `.git/hooks`.
- Dilarang keras mengedit berkas `FROZEN_FILES.txt`, `AGENTS.md`, atau `CLAUDE.md` tanpa persetujuan Putra.
- Dilarang keras membuat data siswa/nilai fiktif/buatan.
- Dilarang keras melaporkan hasil pengujian yang tidak benar-benar dieksekusi dari lingkungan proyek.
