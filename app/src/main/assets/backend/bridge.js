const http = require('http');
const fs = require('fs');
const path = require('path');
const { spawn } = require('child_process');

const PORT = 3000;
let currentModel = 'gemini-2.5-pro';
let messageCount = 0;

const AVAILABLE_MODELS = [
    'gemini-2.5-pro',
    'gemini-2.5-flash',
    'gemini-2.0-flash'
];

function sendJSON(res, status, data) {
    res.writeHead(status, {
        'Content-Type': 'application/json; charset=utf-8',
        'Access-Control-Allow-Origin': '*',
        'Access-Control-Allow-Methods': 'GET, POST, OPTIONS',
        'Access-Control-Allow-Headers': 'Content-Type'
    });
    res.end(JSON.stringify(data));
}

function readBody(req) {
    return new Promise((resolve, reject) => {
        let body = '';
        req.on('data', chunk => body += chunk.toString());
        req.on('end', () => {
            try {
                resolve(body ? JSON.parse(body) : {});
            } catch (e) {
                reject(e);
            }
        });
    });
}

const server = http.createServer(async (req, res) => {
    // WebView üçün CORS preflight
    if (req.method === 'OPTIONS') {
        res.writeHead(204, {
            'Access-Control-Allow-Origin': '*',
            'Access-Control-Allow-Methods': 'GET, POST, OPTIONS',
            'Access-Control-Allow-Headers': 'Content-Type'
        });
        return res.end();
    }

    const urlObj = new URL(req.url, `http://127.0.0.1:${PORT}`);
    const pathname = urlObj.pathname;

    try {
        // 1. Aktiv modelləri qaytar
        if (req.method === 'GET' && pathname === '/api/models') {
            return sendJSON(res, 200, {
                current: currentModel,
                models: AVAILABLE_MODELS
            });
        }

        // 2. Modeli dəyiş
        if (req.method === 'POST' && pathname === '/api/model') {
            const body = await readBody(req);
            if (body.model) currentModel = body.model;
            return sendJSON(res, 200, { ok: true, current: currentModel });
        }

        // 3. Qovluq və faylları siyahıla
        if (req.method === 'GET' && pathname === '/api/files') {
            const targetPath = urlObj.searchParams.get('path') || '/sdcard';
            if (!fs.existsSync(targetPath)) {
                return sendJSON(res, 404, { error: 'Qovluq tapılmadı' });
            }
            const items = fs.readdirSync(targetPath, { withFileTypes: true }).map(dirent => ({
                name: dirent.name,
                isDir: dirent.isDirectory(),
                path: path.join(targetPath, dirent.name)
            }));
            // Əvvəlcə qovluqlar, sonra fayllar
            items.sort((a, b) => (b.isDir - a.isDir) || a.name.localeCompare(b.name));
            return sendJSON(res, 200, { path: targetPath, items });
        }

        // 4. Sessiya statistikası
        if (req.method === 'GET' && pathname === '/api/stats') {
            return sendJSON(res, 200, {
                model: currentModel,
                messagesSent: messageCount,
                status: 'online'
            });
        }

        // 5. Gemini CLI-a mesaj göndər
        if (req.method === 'POST' && pathname === '/api/chat') {
            const body = await readBody(req);
            const message = body.message || '';
            const cwd = (body.cwd && fs.existsSync(body.cwd)) ? body.cwd : process.env.HOME;

            if (!message.trim()) {
                return sendJSON(res, 400, { error: 'Boş mesaj göndərilə bilməz' });
            }

            messageCount++;

            const child = spawn('gemini', ['-m', currentModel, '-p', message], {
                cwd: cwd,
                env: process.env
            });

            let stdout = '';
            let stderr = '';

            child.stdout.on('data', d => stdout += d.toString());
            child.stderr.on('data', d => stderr += d.toString());

            child.on('close', code => {
                sendJSON(res, 200, {
                    reply: stdout.trim() || stderr.trim() || 'Cavab alınmadı.',
                    exitCode: code
                });
            });

            child.on('error', err => {
                sendJSON(res, 500, { error: 'Gemini CLI işə düşmədi: ' + err.message });
            });
            return;
        }

        sendJSON(res, 404, { error: 'Endpoint tapılmadı' });
    } catch (err) {
        sendJSON(res, 500, { error: err.message });
    }
});

server.listen(PORT, '127.0.0.1', () => {
    console.log(`[Gemini CLIM] Bridge server http://127.0.0.1:${PORT} ünvanında hazırdır.`);
});
