// Minimaler Webserver fuer website/ (nur lesen) + Vorschaubild-Generator.  node static.cjs <dir> <port>
//   /__gen.html        Generator-Seite (aus dem Scratchpad)
//   POST /__save?id=x  PNG nach <dir>/cosmetics/thumbs/x.png schreiben
const http = require("http"), fs = require("fs"), path = require("path");
const root = path.resolve(process.argv[2]), port = +process.argv[3] || 8931;
const types = { ".html": "text/html; charset=utf-8", ".js": "text/javascript", ".json": "application/json", ".png": "image/png", ".ttf": "font/ttf", ".jxz": "application/octet-stream", ".svg": "image/svg+xml", ".css": "text/css", ".jpg": "image/jpeg", ".webp": "image/webp" };
http.createServer((req, res) => {
  const u = new URL(req.url, "http://x");
  if (u.pathname === "/__gen.html") {
    res.writeHead(200, { "content-type": types[".html"], "cache-control": "no-store" });
    return res.end(fs.readFileSync(path.join(__dirname, "thumbgen.html")));
  }
  if (u.pathname === "/__save" && req.method === "POST") {
    const id = u.searchParams.get("id") || "";
    if (!/^[a-z0-9_]{1,60}$/.test(id)) { res.writeHead(400); return res.end(); }
    const chunks = [];
    req.on("data", (c) => chunks.push(c));
    req.on("end", () => {
      const dir = path.join(root, "cosmetics", "thumbs");
      fs.mkdirSync(dir, { recursive: true });
      fs.writeFileSync(path.join(dir, id + ".png"), Buffer.concat(chunks));
      res.writeHead(200); res.end("ok");
    });
    return;
  }
  const p = path.join(root, decodeURIComponent(u.pathname));
  if (!p.startsWith(root)) { res.writeHead(403); return res.end(); }
  fs.readFile(p, (err, data) => {
    if (err) { res.writeHead(404); return res.end("not found"); }
    res.writeHead(200, { "content-type": types[path.extname(p)] || "application/octet-stream", "cache-control": "no-store" });
    res.end(data);
  });
}).listen(port, "127.0.0.1", () => console.log("http://127.0.0.1:" + port));
