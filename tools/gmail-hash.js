// Prints the GMAIL key for index.html: SHA-256("gc2-gmail|" + lowercase address).
// Usage: node tools/gmail-hash.js someone@gmail.com
const crypto = require("crypto");
for (const a of process.argv.slice(2)) {
  const e = a.trim().toLowerCase();
  console.log(crypto.createHash("sha256").update("gc2-gmail|" + e).digest("hex") + "  " + e);
}
