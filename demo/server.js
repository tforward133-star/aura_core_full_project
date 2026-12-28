#!/usr/bin/env node
// AuraOS demo loopback server.
//
// Usage:
//   node demo/server.js            (port 3000, or the next free port)
//   node demo/server.js 8080       (pick a port)
// Then open http://127.0.0.1:3000/ in a browser.
//
// It uses only Node.js built-in modules. No install step is needed.
// It binds to 127.0.0.1 (this computer only) and serves files from
// this folder only.

'use strict';

const http = require('http');
const fs = require('fs');
const path = require('path');

const ROOT = __dirname;
const HOST = '127.0.0.1';
const BASE_PORT = Number(process.argv[2] || process.env.PORT || 3000);

const MIME = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'text/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.txt': 'text/plain; charset=utf-8',
  '.png': 'image/png',
  '.jpg': 'image/jpeg',
  '.jpeg': 'image/jpeg',
  '.gif': 'image/gif',
  '.webp': 'image/webp',
  '.svg': 'image/svg+xml',
  '.ico': 'image/x-icon'
};

function send(res, status, body) {
  res.writeHead(status, {
    'Content-Type': 'text/plain; charset=utf-8',
    'Content-Length': Buffer.byteLength(body),
    'X-Content-Type-Options': 'nosniff'
  });
  res.end(body);
}

// Map a URL path to a file inside ROOT, or return null.
function resolveFile(urlPath) {
  let rel;
  try {
    rel = decodeURIComponent(urlPath.split('?')[0]);
  } catch {
    return null;
  }
  if (!rel.startsWith('/')) return null;
  if (rel === '/favicon.ico') rel = '/aura_icon.png';
  if (rel.endsWith('/')) rel += 'index.html';
  const target = path.resolve(ROOT, '.' + path.sep + rel);
  if (target !== ROOT && !target.startsWith(ROOT + path.sep)) return null;
  const parts = path.relative(ROOT, target).split(path.sep);
  if (parts.some((part) => part.startsWith('.'))) return null;
  return target;
}

const server = http.createServer((req, res) => {
  if (req.method !== 'GET' && req.method !== 'HEAD') {
    res.setHeader('Allow', 'GET, HEAD');
    return send(res, 405, 'Method not allowed');
  }
  const target = resolveFile(req.url || '/');
  if (!target) return send(res, 403, 'Forbidden');

  fs.stat(target, (err, st) => {
    if (err || !st.isFile()) return send(res, 404, 'Not found');
    const type = MIME[path.extname(target).toLowerCase()] || 'application/octet-stream';
    res.writeHead(200, {
      'Content-Type': type,
      'Content-Length': st.size,
      'X-Content-Type-Options': 'nosniff',
      'Cache-Control': 'no-store'
    });
    if (req.method === 'HEAD') return res.end();
    fs.createReadStream(target)
      .on('error', () => res.destroy())
      .pipe(res);
  });
});

function listen(port, attemptsLeft) {
  const onError = (err) => {
    if (err.code === 'EADDRINUSE' && attemptsLeft > 0) {
      return listen(port + 1, attemptsLeft - 1);
    }
    console.error('Cannot start demo server: ' + err.message);
    process.exit(1);
  };
  server.once('error', onError);
  server.listen(port, HOST, () => {
    server.removeListener('error', onError);
    console.log('AuraOS demo server');
    console.log('Open:  http://' + HOST + ':' + port + '/');
    console.log('Files: ' + ROOT);
    console.log('Press Ctrl+C to stop.');
  });
}

if (!Number.isInteger(BASE_PORT) || BASE_PORT < 1 || BASE_PORT > 65535) {
  console.error('Port must be a number from 1 to 65535.');
  process.exit(1);
}

listen(BASE_PORT, 10);
