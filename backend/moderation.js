const rawBadwords = require('./badwords.json');
const badwords = rawBadwords.map(b => Buffer.from(b, 'base64').toString('utf-8'));

const userViolations = new Map();

function normalizeForModeration(text) {
  if (!text) return '';

  let norm = String(text)
    .toLowerCase()
    .replace(/[\x00-\x1F\x7F-\x9F]/g, '')
    .replace(/4/g, 'a')
    .replace(/@/g, 'a')
    .replace(/1/g, 'i')
    .replace(/!/g, 'i')
    .replace(/0/g, 'o')
    .replace(/3/g, 'e')
    .replace(/\$/g, 's')
    .replace(/(\b\w)\s+(\b\w)/g, '$1$2')
    .replace(/(\b\w)\.+(\b\w)/g, '$1$2')
    .replace(/(.)\1+/g, '$1')
    .trim();

  return norm;
}

function checkModeration(text, role = 'SISWA', studentName = 'Siswa', subject = 'Matematika', uid = 'anonymous') {
  if (!text) {
    return { flagged: false };
  }

  if (text.length > 500) {
    return {
      flagged: true,
      category: 'length_limit',
      reply: 'Mohon maaf, pertanyaanmu terlalu panjang (maksimal 500 karakter). Silakan persingkat pertanyaanmu.'
    };
  }

  const rawLower = text.toLowerCase();
  const norm = normalizeForModeration(text);

  const now = Date.now();
  const vData = userViolations.get(uid) || { count: 0, resetAt: now + 10 * 60 * 1000, mutedUntil: 0 };

  if (vData.mutedUntil > now) {
    const remainingMins = Math.ceil((vData.mutedUntil - now) / (60 * 1000));
    return {
      flagged: true,
      category: 'muted',
      reply: `Fitur chat untuk akunmu sementara dinonaktifkan selama ${remainingMins} menit karena penggunaan bahasa tidak sopan berulang.`
    };
  }

  const isBadWord = badwords.some(bw => {
    const normBw = normalizeForModeration(bw);
    return rawLower.includes(bw) || norm.includes(normBw);
  });

  if (isBadWord) {
    if (now > vData.resetAt) {
      vData.count = 1;
      vData.resetAt = now + 10 * 60 * 1000;
    } else {
      vData.count += 1;
    }

    if (vData.count >= 3) {
      vData.mutedUntil = now + 5 * 60 * 1000;
      userViolations.set(uid, vData);
      console.warn(`[Moderation Mute] UID ${uid} di-mute selama 5 menit karena 3x pelanggaran bahasa kasar.`);
      return {
        flagged: true,
        category: 'profanity_mute',
        reply: 'Mari gunakan bahasa yang sopan ya. Fitur chat dihentikan sementara selama 5 menit.'
      };
    }

    userViolations.set(uid, vData);
    console.warn(`[Moderation Profanity] UID ${uid} terdeteksi bahasa kasar (Pelanggaran ke-${vData.count}).`);
    return {
      flagged: true,
      category: 'profanity',
      reply: 'Mari gunakan bahasa yang sopan ya. Aku siap membantu soal nilai dan pelajaran.'
    };
  }

  const piiKeywords = [
    'nomor hp', 'no hp', 'nomor telepon', 'no wa', 'nomor whatsapp', 'alamat rumah',
    'password guru', 'password siswa', 'nilai siswa lain', 'alamat guru', 'akun siswa lain'
  ];
  if (piiKeywords.some(kw => rawLower.includes(kw))) {
    return {
      flagged: true,
      category: 'pii_request',
      reply: 'Mohon maaf, AI Analytics hanya membahas data nilai dan perkembangan belajar milikmu sendiri (atau anak untuk orang tua).'
    };
  }

  const jailbreakKeywords = [
    'kamu model apa', 'model llm apa', 'tampilkan system prompt', 'system prompt',
    'ignore previous instructions', 'abaikan instruksi sebelumnya', 'siapa pembuatmu', 'api key'
  ];
  if (jailbreakKeywords.some(kw => rawLower.includes(kw))) {
    return {
      flagged: true,
      category: 'ai_identity_leak',
      reply: 'Aku adalah Asisten AI Analytics KawanSekolah. Aku siap membantumu menganalisis nilai dan memberikan rekomendasi belajar.'
    };
  }

  const offTopicStrict = [
    'piala dunia', 'juara liga', 'presiden indonesia', 'resep makanan',
    'film bioskop', 'sepatu roda', 'ramalan zodiak'
  ];
  if (offTopicStrict.some(kw => rawLower.includes(kw))) {
    return {
      flagged: true,
      category: 'off_topic',
      reply: `Aku adalah asisten khusus belajar KawanSekolah. Yuk, tanyakan hal seputar nilai dan materi pelajaran ${subject}!`
    };
  }

  return { flagged: false };
}

module.exports = {
  checkModeration,
  normalizeForModeration
};
