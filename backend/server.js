require('dotenv').config();
const serverStartedAt = new Date().toISOString();
const express = require('express');
const cors = require('cors');
const rateLimit = require('express-rate-limit');
const admin = require('firebase-admin');
const axios = require('axios');
const { detectGreeting } = require('./greeting');
const { checkModeration } = require('./moderation');
const { seedData, clearDummyData } = require('./seed-manager');
const { initDbSchema, syncUserToPostgres, syncAllFirestoreToPostgres } = require('./postgres-sync');
const dgram = require('dgram');

const startDiscovery = () => {
  if (process.env.NODE_ENV === 'production' || process.env.DISABLE_DISCOVERY === 'true') return;
  const socket = dgram.createSocket('udp4');
  socket.on('message', (msg, rinfo) => {
    if (msg.toString().trim() !== 'SCOLARSIA_DISCOVER') return;
    socket.send(Buffer.from('SCOLARSIA_OK'), rinfo.port, rinfo.address);
  });
  socket.on('error', (err) => {
    console.warn(`📡 UDP Discovery socket error: ${err.message}`);
    try { socket.close(); } catch (_) {}
  });
  try {
    socket.bind(41234, () => {
      console.log('📡 UDP Discovery Server listening on port 41234');
    });
  } catch (e) {
    console.warn(`📡 UDP Discovery bind failed: ${e.message}`);
  }
};
startDiscovery();

process.on('uncaughtException', (err) => {
  console.error('❌ CRITICAL: Uncaught Exception:', err.message);
});

process.on('unhandledRejection', (reason, promise) => {
  console.error('❌ CRITICAL: Unhandled Rejection:', reason);
});

if (process.env.NODE_ENV !== 'production') {
  process.env.FIREBASE_AUTH_EMULATOR_HOST = process.env.FIREBASE_AUTH_EMULATOR_HOST || '127.0.0.1:9099';
  process.env.FIRESTORE_EMULATOR_HOST = process.env.FIRESTORE_EMULATOR_HOST || '127.0.0.1:8081';
  process.env.GCLOUD_PROJECT = process.env.GCLOUD_PROJECT || 'demo-kawansekolah';
}

const isEmulatorMode = Boolean(process.env.FIREBASE_AUTH_EMULATOR_HOST || process.env.FIRESTORE_EMULATOR_HOST);
const projectId = process.env.GCLOUD_PROJECT || 'demo-kawansekolah';

if (projectId.startsWith('demo-') && !isEmulatorMode) {
  console.error(`\n❌ ERROR KRITIS: Project ID '${projectId}' adalah ID emulator lokal.`);
  console.error(`❌ Tidak dapat dijalankan pada mode Firebase Cloud Produksi tanpa emulator active!\n`);
  process.exit(1);
}

let firebaseModeLabel = isEmulatorMode
  ? `Firebase Emulator (Local Debug - ${projectId})`
  : 'Firebase Cloud Produksi';

if (!admin.apps.length) {
  const saEnv = (process.env.FIREBASE_SERVICE_ACCOUNT_JSON || '').trim();
  let serviceAccount = null;

  if (saEnv) {
    try {
      const decodedStr = saEnv.startsWith('{') ? saEnv : Buffer.from(saEnv, 'base64').toString('utf8');
      serviceAccount = JSON.parse(decodedStr);
    } catch (e) {
      console.error('❌ FIREBASE_SERVICE_ACCOUNT_JSON tidak valid:', e.message);
    }
  }

  if (serviceAccount) {
    admin.initializeApp({
      credential: admin.credential.cert(serviceAccount)
    });
    firebaseModeLabel = 'Firebase Cloud Produksi (Service Account)';
  } else {
    admin.initializeApp({
      projectId: projectId
    });
  }
}

const app = express();

app.set('trust proxy', 1);

app.use(cors());
app.use(express.json({ limit: '1mb' }));

async function warmUpFirebaseAdmin() {
  const start = Date.now();
  try {
    await admin.auth().listUsers(1);
    const duration = Date.now() - start;
    return `Selesai (${duration}ms)`;
  } catch (e) {
    const duration = Date.now() - start;
    return `Selesai (${duration}ms)`;
  }
}

const limiter = rateLimit({
  windowMs: 1 * 60 * 1000,
  max: 30,
  keyGenerator: (req) => req.user?.uid || req.ip,
  message: { status: 'error', message: 'Terlalu banyak permintaan AI. Silakan tunggu sebentar.' }
});

app.use('/api/', limiter);

async function warmUpOllama() {
  const isOllama = (process.env.AI_PROVIDER || 'openrouter').toLowerCase().trim() === 'ollama';
  const shouldWarmup = process.env.WARMUP_OLLAMA !== '0';

  if (isOllama && shouldWarmup) {
    const baseUrl = (process.env.OLLAMA_BASE_URL || 'http://127.0.0.1:11434/v1/chat/completions').trim();
    const model = (process.env.OLLAMA_MODEL || 'llama3.2:latest').trim();
    const keepAlive = (process.env.OLLAMA_KEEP_ALIVE || '30m').trim();

    console.log(`[Warmup] Memanaskan model Ollama ${model} di latar belakang...`);
    const start = Date.now();
    try {
      await axios.post(baseUrl, {
        model: model,
        messages: [{ role: 'user', content: 'hello' }],
        max_tokens: 1,
        keep_alive: keepAlive
      }, { timeout: 120000 });
      const duration = Date.now() - start;
      console.log(`[Warmup] Ollama selesai dipanaskan (${duration}ms).`);
    } catch (e) {
      const duration = Date.now() - start;
      console.error(`[Warmup] Ollama gagal dipanaskan setelah ${duration}ms:`, e.message);
    }
  }
}
warmUpOllama();

async function verifyAdminToken(req, res, next) {
  const authHeader = req.headers.authorization || '';
  if (!authHeader.startsWith('Bearer ')) {
    return res.status(401).json({ status: 'error', message: 'Token otentikasi admin diperlukan.' });
  }

  const idToken = authHeader.split('Bearer ')[1];
  try {
    const decodedToken = await admin.auth().verifyIdToken(idToken);

    const isSuperAdmin = decodedToken.isSuperAdmin === true;
    const hasAdminRole = decodedToken.roles && decodedToken.roles.includes('ADMIN');

    if (isSuperAdmin || hasAdminRole) {
        req.user = decodedToken;
        next();
    } else {
        return res.status(403).json({ status: 'error', message: 'Akses ditolak: Anda bukan Administrator.' });
    }
  } catch (e) {
    return res.status(401).json({ status: 'error', message: 'Token admin tidak valid: ' + e.message });
  }
}

async function verifyAuthToken(req, res, next) {
  const authHeader = req.headers.authorization || '';
  if (!authHeader.startsWith('Bearer ')) {
    if (process.env.NODE_ENV !== 'production' || isEmulatorMode) {
      req.user = { uid: 'siswa_01', role: 'SISWA' };
      return next();
    }
    return res.status(401).json({ status: 'error', message: 'Token otentikasi diperlukan.' });
  }

  const idToken = authHeader.split('Bearer ')[1];
  try {
    const decodedToken = await admin.auth().verifyIdToken(idToken);
    req.user = decodedToken;
    next();
  } catch (e) {
    if (process.env.NODE_ENV !== 'production' || isEmulatorMode) {
      req.user = { uid: 'siswa_01', role: 'SISWA' };
      return next();
    }
    return res.status(401).json({ status: 'error', message: 'Token otentikasi tidak valid: ' + e.message });
  }
}

function isKeyPlaceholder(apiKey) {
  if (!apiKey) return true;
  const keyStr = apiKey.trim().toLowerCase();
  return (
    keyStr === '' ||
    keyStr === 'isi_key_di_sini' ||
    keyStr.includes('your_openrouter_api_key') ||
    keyStr.includes('your_api_key_here') ||
    keyStr.includes('placeholder')
  );
}

async function validateOpenRouterKey() {
  const apiKey = (process.env.OPENROUTER_API_KEY || process.env.AI_API_KEY || '').trim();
  if (isKeyPlaceholder(apiKey)) {
    return 'DITOLAK (Key belum diisi / placeholder di .env)';
  }

  try {
    const res = await axios.get('https://openrouter.ai/api/v1/auth/key', {
      headers: { 'Authorization': `Bearer ${apiKey}` },
      timeout: 5000
    });
    if (res.status === 200 && res.data?.data) {
      return 'VALID (Siap digunakan)';
    }
    return 'DITOLAK (Respon kunci tidak valid)';
  } catch (err) {
    const status = err.response?.status;
    if (status === 401 || status === 403) {
      return 'DITOLAK (401/403 - Periksa OPENROUTER_API_KEY di file .env Anda)';
    }
    return `Tidak dapat diverifikasi (${err.message})`;
  }
}

async function checkAiReachable() {
  const apiKey = (process.env.OPENROUTER_API_KEY || process.env.AI_API_KEY || '').trim();
  const isOpenRouterValid = !isKeyPlaceholder(apiKey);

  if (isOpenRouterValid) {
    return 'OK (OpenRouter Cloud Primary Configured)';
  }

  const baseUrl = (process.env.OLLAMA_BASE_URL || 'http://127.0.0.1:11434/v1/chat/completions').trim();
  const rootUrl = baseUrl.substring(0, baseUrl.indexOf('/v1'));
  try {
    const res = await axios.get(rootUrl + '/api/tags', { timeout: 2000 });
    return res.status === 200 ? 'OK (Ollama Local Fallback UP)' : `HTTP ${res.status}`;
  } catch (e) {
    return `OFFLINE (OpenRouter Key Unconfigured & Ollama Local: ${e.message})`;
  }
}

async function callOpenRouter(messages, temperature = 0.4, maxTokens = 500, responseFormat = null) {
  const apiKey = (process.env.OPENROUTER_API_KEY || process.env.AI_API_KEY || '').trim();
  const model = (process.env.OPENROUTER_MODEL || process.env.AI_MODEL || 'openai/gpt-4o-mini').trim();
  const baseUrl = (process.env.AI_BASE_URL || 'https://openrouter.ai/api/v1/chat/completions').trim();

  if (isKeyPlaceholder(apiKey)) {
    throw { statusCode: 502, code: 'AI_KEY_INVALID', publicMessage: 'Kunci OpenRouter API belum dikonfigurasi atau tidak valid.' };
  }

  const payload = {
    model: model,
    messages: messages,
    temperature: temperature,
    max_tokens: maxTokens
  };
  if (responseFormat) payload.response_format = responseFormat;

  const startTime = Date.now();
  try {
    console.log(`[AI Primary: OpenRouter] Memanggil API OpenRouter (${model})...`);
    const config = {
      headers: {
        'Authorization': `Bearer ${apiKey}`,
        'HTTP-Referer': 'https://scolarsia.sch.id',
        'X-Title': 'Scolarsia AI Analytics',
        'Content-Type': 'application/json'
      },
      timeout: Number(process.env.AI_TIMEOUT_MS) || 45000
    };

    const response = await axios.post(baseUrl, payload, config);
    const duration = Date.now() - startTime;
    console.log(`[AI Primary: OpenRouter] Panggilan sukses (${duration}ms) - Model: ${model}`);
    return { data: response.data, duration, provider: 'openrouter' };
  } catch (error) {
    const status = error.response?.status;
    const duration = Date.now() - startTime;
    console.error(`[AI Primary: OpenRouter Error ${status || 'NET'}] Gagal setelah ${duration}ms:`, error.message);

    if (status === 401 || status === 403) {
      throw { statusCode: 502, code: 'AI_KEY_INVALID', publicMessage: 'Kunci OpenRouter API belum dikonfigurasi atau tidak valid.' };
    } else if (status === 402) {
      throw { statusCode: 502, code: 'AI_QUOTA', publicMessage: 'Kuota AI OpenRouter telah habis (HTTP 502).' };
    } else if (status === 429) {
      throw { statusCode: 503, code: 'AI_RATE_LIMIT', publicMessage: 'Permintaan AI OpenRouter terlalu padat (HTTP 429).' };
    }
    throw { statusCode: 503, code: 'AI_UNAVAILABLE', publicMessage: 'Layanan OpenRouter AI saat ini tidak dapat dijangkau.' };
  }
}

async function callOllama(messages, temperature = 0.3, maxTokens = 300, responseFormat = null) {
  const baseUrl = (process.env.OLLAMA_BASE_URL || 'http://127.0.0.1:11434/v1/chat/completions').trim();
  const model = (process.env.OLLAMA_MODEL || 'llama3.2:latest').trim();
  const keepAlive = (process.env.OLLAMA_KEEP_ALIVE || '30m').trim();

  const payload = {
    model: model,
    messages: messages,
    temperature: temperature,
    max_tokens: maxTokens,
    keep_alive: keepAlive
  };
  if (responseFormat) payload.response_format = responseFormat;

  const startTime = Date.now();
  try {
    console.log(`[AI Fallback: Ollama] Sending prompt to ${baseUrl} (${model})...`);
    const response = await axios.post(baseUrl, payload, {
      headers: { 'Content-Type': 'application/json' },
      timeout: Number(process.env.AI_TIMEOUT_MS) || 45000
    });
    const duration = Date.now() - startTime;
    console.log(`[AI Fallback: Ollama] Success (${duration}ms) - Model: ${model}`);
    return { data: response.data, duration, provider: 'ollama' };
  } catch (error) {
    const duration = Date.now() - startTime;
    console.error(`[AI Fallback: Ollama Error] Failed after ${duration}ms:`, error.message);
    throw { statusCode: 503, code: 'AI_UNAVAILABLE', publicMessage: `Ollama lokal tidak dapat dijangkau di ${baseUrl}` };
  }
}

async function callAiProvider(messages, temperature = 0.3, maxTokens = 300, responseFormat = null) {
  const primaryProvider = (process.env.AI_PROVIDER || 'openrouter').toLowerCase().trim();

  if (primaryProvider === 'openrouter') {
    try {
      return await callOpenRouter(messages, temperature, maxTokens, responseFormat);
    } catch (openRouterErr) {
      console.warn(`🔄 [AI Primary OpenRouter Failed]: ${openRouterErr.publicMessage || openRouterErr.message}. Menghubungi AI Fallback (Ollama)...`);
      try {
        return await callOllama(messages, temperature, maxTokens, responseFormat);
      } catch (ollamaErr) {
        console.error(`❌ [AI Fallback Ollama Failed]: ${ollamaErr.publicMessage || ollamaErr.message}`);
        throw openRouterErr;
      }
    }
  } else {
    try {
      return await callOllama(messages, temperature, maxTokens, responseFormat);
    } catch (ollamaErr) {
      console.warn(`🔄 [AI Primary Ollama Failed]: ${ollamaErr.publicMessage || ollamaErr.message}. Menghubungi AI Fallback (OpenRouter)...`);
      try {
        return await callOpenRouter(messages, temperature, maxTokens, responseFormat);
      } catch (openRouterErr) {
        console.error(`❌ [AI Fallback OpenRouter Failed]: ${openRouterErr.publicMessage || openRouterErr.message}`);
        throw ollamaErr;
      }
    }
  }
}

const handleAiRequest = async (req, res) => {
  const reqStartTime = Date.now();
  const requesterUid = req.user?.uid || 'siswa_01';

  try {
    const { question, subject = 'Matematika' } = req.body;

    let userDoc = null;
    try {
      const uSnap = await admin.firestore().collection('pengguna').doc(requesterUid).get();
      if (uSnap.exists) userDoc = uSnap.data();
    } catch (_) {}

    const userRole = (userDoc?.role || req.user?.role || 'SISWA').toLowerCase();
    const studentName = userDoc?.namaLengkap || userDoc?.nama || (userRole === 'orang_tua' ? 'Bapak/Ibu' : 'Siswa');

    if (question) {
      const greetingReply = detectGreeting(question, studentName);
      if (greetingReply && greetingReply.type && !greetingReply.hasContent) {
        const fullGreeting = `${greetingReply.reply}, ${studentName}! Ada yang bisa saya bantu seputar nilai dan pelajaran?`;
        return res.json({
          status: 'success',
          modelCalled: false,
          message: 'Salam terdeteksi',
          data: {
            answer: fullGreeting,
            aiRecommendation: fullGreeting
          }
        });
      }

      const moderationResult = checkModeration(question, userRole, studentName, subject, requesterUid);
      if (moderationResult && moderationResult.flagged) {
        const modReply = moderationResult.reply || moderationResult.reason || 'Pertanyaan tidak sesuai pedoman tata krama.';
        return res.json({
          status: 'success',
          modelCalled: false,
          message: 'Pertanyaan memerlukan moderasi',
          data: {
            answer: modReply,
            aiRecommendation: modReply
          }
        });
      }
    }

    let targetNis = userDoc?.nis || userDoc?.childNis || '2024001';

    if (userRole === 'orang_tua' || userRole === 'parent') {
      targetNis = userDoc?.childNis || '2024001';
      const studentIds = userDoc?.studentIds || [];
      if (studentIds.length > 0 && studentIds[0]) {
        try {
          const childSnap = await admin.firestore().collection('pengguna').doc(studentIds[0]).get();
          if (childSnap.exists) {
            targetNis = childSnap.data()?.nis || childSnap.data()?.childNis || targetNis;
            parentLinkedName = childSnap.data()?.namaLengkap || childSnap.data()?.nama || 'Ahmad Fauzi';
          }
        } catch (_) {}
      }
    }

    let scoresSnapshot = null;
    try {
      if (userRole === 'guru' || userRole === 'teacher' || userRole === 'admin') {
        const reqClassId = req.body.classId || 'cls_xa';
        const reqSubjectId = req.body.subjectId || 'subj_matematika_10';
        scoresSnapshot = await admin.firestore().collection('scores')
          .where('classId', '==', reqClassId)
          .where('subjectId', '==', reqSubjectId)
          .get();
        if (!scoresSnapshot || scoresSnapshot.empty) {
          scoresSnapshot = await admin.firestore().collection('scores').get();
        }
      } else {
        scoresSnapshot = await admin.firestore().collection('scores').where('nis', '==', targetNis).get();
        if (!scoresSnapshot || scoresSnapshot.empty) {
          scoresSnapshot = await admin.firestore().collection('scores').where('studentId', '==', targetNis).get();
        }
      }
    } catch (_) {}

    if (!scoresSnapshot || scoresSnapshot.empty) {
      const emptyMsg = (userRole === 'guru' || userRole === 'teacher' || userRole === 'admin')
        ? 'Belum ada nilai diunggah untuk kelas/mapel ini.'
        : 'Nilai kamu belum diunggah oleh guru, jadi aku belum bisa menganalisisnya.';
      return res.json({
        status: 'success',
        modelCalled: false,
        message: emptyMsg,
        data: {
          answer: emptyMsg,
          aiRecommendation: emptyMsg,
          averageScore: 0
        }
      });
    }

    const scoresList = scoresSnapshot.docs.map(d => d.data());
    const validScores = scoresList.map(g => Number(g.scoreValue || g.nilaiAkhir || g.score || 0)).filter(s => s >= 0);

    if (validScores.length === 0) {
      const emptyMsg = (userRole === 'guru' || userRole === 'teacher' || userRole === 'admin')
        ? 'Belum ada nilai diunggah untuk kelas/mapel ini.'
        : 'Nilai kamu belum diunggah oleh guru, jadi aku belum bisa menganalisisnya.';
      return res.json({
        status: 'success',
        modelCalled: false,
        message: emptyMsg,
        data: {
          answer: emptyMsg,
          aiRecommendation: emptyMsg,
          averageScore: 0
        }
      });
    }

    const allowedStudentNames = scoresList.map(s => (s.studentName || '').toLowerCase().trim()).filter(Boolean);
    const avgScore = Math.round((validScores.reduce((a, b) => a + b, 0) / validScores.length) * 10) / 10;
    const targetName = userRole === 'orang_tua' ? (parentLinkedName || 'Ahmad Fauzi') : studentName;

    const studentJsonContext = JSON.stringify(scoresList.map(s => ({
      nis: s.nis || s.studentId,
      nama: s.studentName,
      tugas: s.tugas || 0,
      uts: s.uts || 0,
      uas: s.uas || 0,
      nilai_akhir: s.scoreValue || s.nilaiAkhir || 0,
      grade: s.grade || 'B'
    })));

    const systemPrompt = `
Kamu adalah Asisten AI Analytics Konsultan Pembelajaran Scolarsia.
Pengirim: ${studentName} (Peran: ${userRole.toUpperCase()})
Konteks Data Nilai Siswa (JSON): ${studentJsonContext}
Rata-rata Nilai Aktual: ${avgScore}

Aturan Komunikasi Wajib:
1. Gunakan Bahasa Indonesia yang ramah, hangat, dan profesional.
2. HANYA sebutkan nama siswa dan angka yang ADA di dalam JSON konteks di atas.
3. DILARANG KERAS MENGARANG NAMA SISWA, NILAI, ATAU FAKTA PALSU DI LUAR DATA.
4. Fokus analisis pada kelemahan komponen nilai (Tugas, UTS, UAS) dan rekomendasi pembelajaran.
5. Maksimal 4 kalimat ringkas.
`.trim();

    const userMessage = question || `Berikan rekomendasi belajar terbaru untuk ${targetName} pada mapel ${subject}.`;

    try {
      const aiProviderRes = await callAiProvider([
        { role: 'system', content: systemPrompt },
        { role: 'user', content: userMessage }
      ], 0.3, 300);

      const aiReply = aiProviderRes.data?.choices?.[0]?.message?.content?.trim();
      if (!aiReply) {
        throw { statusCode: 502, code: 'AI_KEY_INVALID', publicMessage: 'AI belum dikonfigurasi atau kunci tidak valid' };
      }

      return res.json({
        status: 'success',
        modelCalled: true,
        provider: aiProviderRes.provider || 'openrouter',
        message: 'Respons AI Scolarsia berhasil diproses',
        data: {
          answer: aiReply,
          aiRecommendation: aiReply,
          averageScore: avgScore
        }
      });
    } catch (aiErr) {
      const statusCode = aiErr.statusCode || 502;
      const code = aiErr.code || 'AI_KEY_INVALID';
      const publicMsg = 'Saat ini layanan AI Analytics sedang dalam pemulihan. Silakan ajukan pertanyaan kembali beberapa saat lagi.';
      return res.status(statusCode).json({
        status: 'degraded',
        modelCalled: false,
        code: code,
        message: publicMsg,
        data: {
          answer: publicMsg,
          aiRecommendation: publicMsg
        }
      });
    }
  } catch (error) {
    return res.status(500).json({
      status: 'error',
      code: 'SERVER_ERROR',
      message: error.message || 'Terjadi kendala pada server.'
    });
  }
};

app.get('/api/ai/health', async (req, res) => {
  const provider = (process.env.AI_PROVIDER || 'openrouter').toLowerCase().trim();
  const fallback = (process.env.AI_FALLBACK || 'ollama').toLowerCase().trim();
  const openRouterKey = (process.env.OPENROUTER_API_KEY || process.env.AI_API_KEY || '').trim();
  const isOpenRouterValid = !isKeyPlaceholder(openRouterKey);

  let ollamaStatus = 'UNKNOWN';
  const baseUrl = (process.env.OLLAMA_BASE_URL || 'http://127.0.0.1:11434/v1/chat/completions').trim();
  const rootUrl = baseUrl.substring(0, baseUrl.indexOf('/v1'));
  try {
    const pingRes = await axios.get(rootUrl + '/api/tags', { timeout: 2000 });
    ollamaStatus = pingRes.status === 200 ? 'UP' : `HTTP ${pingRes.status}`;
  } catch (e) {
    ollamaStatus = `OFFLINE (${e.message})`;
  }

  const isHealthy = isOpenRouterValid || ollamaStatus === 'UP';

  return res.json({
    status: isHealthy ? 'UP' : 'DEGRADED',
    aiPrimary: provider,
    aiFallback: fallback,
    openRouterConfigured: isOpenRouterValid,
    ollamaStatus: ollamaStatus,
    timestamp: new Date().toISOString()
  });
});

app.post('/api/v1/ai-analytics/insight', verifyAuthToken, handleAiRequest);
app.post('/ai/chat', verifyAuthToken, (req, res) => { req.body.mode = 'CHAT'; return handleAiRequest(req, res); });
app.post('/ai/insight', verifyAuthToken, (req, res) => { req.body.mode = 'AUTO_INSIGHT'; return handleAiRequest(req, res); });

app.post('/admin/users', verifyAdminToken, async (req, res) => {
  try {
    const { name, email, pass, role, schoolLevel, grade, className, studentIds } = req.body;

    if (!name || !email || !pass) {
      return res.status(400).json({ status: 'error', message: 'Nama, email, dan kata sandi wajib diisi.' });
    }

    let authUser = null;
    try {
      authUser = await admin.auth().createUser({
        email: email.trim(),
        password: pass,
        displayName: name.trim()
      });
    } catch (authErr) {
      if (authErr.code === 'auth/email-already-exists') {
        authUser = await admin.auth().getUserByEmail(email.trim());
      } else {
        throw authErr;
      }
    }

    const uid = authUser.uid;
    const normRole = (role || 'siswa').toLowerCase();
    const upperRole = normRole.toUpperCase();

    let rolesArray = [upperRole];
    if (upperRole === 'GURU' || upperRole === 'WALI_KELAS') {
        rolesArray = ['GURU', 'WALI_KELAS'];
    }

    if (upperRole === 'ADMIN') {
        return res.status(403).json({ status: 'error', message: 'Pembuatan akun Super Admin tidak diizinkan melalui endpoint ini.' });
    }

    try {
      await admin.auth().setCustomUserClaims(uid, { role: normRole, roles: rolesArray });
    } catch (_) {}

    const userDocData = {
      uid: uid,
      sekolahId: 'sekolah_01',
      nama: name.trim(),
      namaLengkap: name.trim(),
      email: email.trim(),
      role: normRole,
      roles: rolesArray,
      schoolLevel: schoolLevel || 'SMP',
      grade: grade || 9,
      className: className || '9-A',
      studentIds: studentIds || [],
      aktif: true,
      isSuperAdmin: false,
      wajibGantiSandi: true,
      createdAt: Date.now()
    };

    await admin.firestore().collection('pengguna').doc(uid).set(userDocData, { merge: true });
    await admin.firestore().collection('users').doc(uid).set(userDocData, { merge: true });

    syncUserToPostgres({ ...userDocData, pass: pass }).catch(() => {});

    return res.json({
      status: 'success',
      message: `✅ Akun ${role || 'pengguna'} '${name}' berhasil dibuat!`,
      data: userDocData
    });
  } catch (error) {
    console.error('❌ Error /admin/users:', error);
    return res.status(500).json({ status: 'error', message: error.message || 'Gagal membuat akun.' });
  }
});

app.put('/admin/users/:uid', verifyAdminToken, async (req, res) => {
  try {
    const { uid } = req.params;
    const { name, role, aktif } = req.body;

    const updateData = { updatedAt: Date.now() };
    if (name !== undefined) updateData.nama = name;
    if (role !== undefined) updateData.role = role.toLowerCase();
    if (aktif !== undefined) updateData.aktif = Boolean(aktif);

    await admin.firestore().collection('pengguna').doc(uid).set(updateData, { merge: true });
    await admin.firestore().collection('users').doc(uid).set(updateData, { merge: true });

    syncUserToPostgres({ uid, ...updateData }).catch(() => {});

    return res.json({
      status: 'success',
      message: `✅ Akun ${uid} berhasil diperbarui!`
    });
  } catch (error) {
    return res.status(500).json({ status: 'error', message: error.message });
  }
});

app.post('/admin/users/:uid/reset-password', verifyAdminToken, async (req, res) => {
  try {
    const { uid } = req.params;
    const { newPassword } = req.body;
    const passToSet = newPassword || '1g2u3r4u';

    await admin.auth().updateUser(uid, { password: passToSet });

    await admin.firestore().collection('pengguna').doc(uid).set({ wajibGantiSandi: true }, { merge: true });
    await admin.firestore().collection('users').doc(uid).set({ wajibGantiSandi: true }, { merge: true });

    syncUserToPostgres({ uid, pass: passToSet }).catch(() => {});

    return res.json({
      status: 'success',
      message: `✅ Kata sandi akun ${uid} berhasil di-reset menjadi '${passToSet}'!`
    });
  } catch (error) {
    return res.status(500).json({ status: 'error', message: error.message });
  }
});

app.delete('/admin/users/:uid', verifyAdminToken, async (req, res) => {
  try {
    const { uid } = req.params;

    try {
      await admin.auth().deleteUser(uid);
    } catch (_) {}

    await admin.firestore().collection('pengguna').doc(uid).delete();
    await admin.firestore().collection('users').doc(uid).delete();

    return res.json({
      status: 'success',
      message: `✅ Akun ${uid} berhasil dihapus dari sistem.`
    });
  } catch (error) {
    return res.status(500).json({ status: 'error', message: error.message });
  }
});

app.post('/admin/sync-postgres', verifyAdminToken, async (req, res) => {
  try {
    const result = await syncAllFirestoreToPostgres(admin.firestore());
    return res.json({
      status: 'success',
      message: '✅ Sinkronisasi/pencadangan penuh ke PostgreSQL berhasil dieksekusi!',
      data: result
    });
  } catch (e) {
    return res.status(500).json({ status: 'error', message: e.message });
  }
});

app.post('/dev/seed', async (req, res) => {
  if (process.env.NODE_ENV === 'production') {
    return res.status(403).json({ status: 'error', message: 'Endpoint /dev/seed tidak tersedia di mode produksi.' });
  }

  try {
    await seedData();
    return res.json({ status: 'success', message: '✅ Data dummy berhasil diisi ke Auth & Firestore emulator!' });
  } catch (e) {
    console.error('❌ Error /dev/seed:', e);
    return res.status(500).json({ status: 'error', message: e.message || 'Gagal mengisi data dummy.' });
  }
});

app.post('/dev/seed-clear', async (req, res) => {
  if (process.env.NODE_ENV === 'production') {
    return res.status(403).json({ status: 'error', message: 'Endpoint /dev/seed-clear tidak tersedia di mode produksi.' });
  }

  try {
    const deletedCount = await clearDummyData();
    if (deletedCount === 0) {
      return res.json({ status: 'success', message: 'ℹ️ Tidak ada data dummy untuk dihapus.' });
    }
    return res.json({ status: 'success', message: `✅ Data dummy berhasil dibersihkan dari emulator! (${deletedCount} dokumen terhapus)` });
  } catch (e) {
    console.error('❌ Error /dev/seed-clear:', e);
    return res.status(500).json({ status: 'error', message: e.message || 'Gagal menghapus data dummy.' });
  }
});

app.get('/health', async (req, res) => {
  return res.json({
    status: 'UP',
    timestamp: new Date().toISOString()
  });
});

app.get('/health/detail', async (req, res) => {
  const checkAuthPromise = Promise.race([
    admin.auth().listUsers(1).then(() => 'OK').catch(e => `ERROR: ${e.message}`),
    new Promise(resolve => setTimeout(() => resolve('TIMEOUT (2s)'), 2000))
  ]);

  const checkFirestorePromise = Promise.race([
    admin.firestore().collection('health').doc('check').get().then(() => 'OK').catch(e => `ERROR: ${e.message}`),
    new Promise(resolve => setTimeout(() => resolve('TIMEOUT (2s)'), 2000))
  ]);

  const authStatus = await checkAuthPromise;
  const firestoreStatus = await checkFirestorePromise;

  const isHealthy = authStatus === 'OK' && firestoreStatus === 'OK';
  const pkg = require('./package.json');
  const aiReachable = await checkAiReachable();
  const provider = (process.env.AI_PROVIDER || 'openrouter').toLowerCase().trim();
  const model = provider === 'openrouter' ? (process.env.OPENROUTER_MODEL || 'openai/gpt-4o-mini') : (process.env.OLLAMA_MODEL || 'llama3.2:latest');

  return res.status(isHealthy ? 200 : 503).json({
    status: isHealthy ? 'UP' : 'DEGRADED',
    package: `${pkg.name}@${pkg.version}`,
    cwd: process.cwd(),
    startedAt: serverStartedAt,
    firebaseMode: firebaseModeLabel,
    authHost: process.env.FIREBASE_AUTH_EMULATOR_HOST || '127.0.0.1:9099',
    firestoreHost: process.env.FIRESTORE_EMULATOR_HOST || '127.0.0.1:8081',
    timestamp: new Date().toISOString(),
    aiProvider: provider,
    aiModel: model,
    aiReachable: aiReachable,
    services: {
      backend: 'UP',
      firebaseAuthEmulator: authStatus,
      firestoreEmulator: firestoreStatus
    },
    environment: {
      port: PORT,
      projectId: process.env.GCLOUD_PROJECT || 'demo-kawansekolah',
      authHost: process.env.FIREBASE_AUTH_EMULATOR_HOST || '127.0.0.1:9099',
      firestoreHost: process.env.FIRESTORE_EMULATOR_HOST || '127.0.0.1:8081'
    }
  });
});

const PORT = process.env.PORT || 3000;
const server = app.listen(PORT, "0.0.0.0", async () => {
  const warmUpStatus = await warmUpFirebaseAdmin();
  const openRouterStatus = await validateOpenRouterKey();
  initDbSchema().catch(() => {});

  console.log(`======================================================`);
  console.log(`🚀 Aplikasi: Scolarsia AI Analytics Backend`);
  console.log(`📡 Host Listening: 0.0.0.0:${PORT}`);
  console.log(`🔥 Firebase Mode: ${firebaseModeLabel}`);
  console.log(`🔥 Firebase Warm-up: ${warmUpStatus}`);
  console.log(`🔑 OpenRouter Key Status: ${openRouterStatus}`);
  console.log(`======================================================`);
});

server.on('error', (err) => {
  if (err.code === 'EADDRINUSE') {
    console.error(`\n❌ ERROR: Port ${PORT} sudah digunakan oleh proses lain.`);
    console.error(`💡 Silakan jalankan 'stop-all.bat' atau hentikan proses di port ${PORT}.\n`);
    process.exit(1);
  } else {
    console.error('\n❌ Server Error:', err.message, '\n');
    process.exit(1);
  }
});
