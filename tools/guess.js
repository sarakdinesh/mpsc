#!/usr/bin/env node
/* अंदाज प्रश्नपत्रिका (guess.js) तयार करणारे साधन:  node tools/guess.js
 * 1. ॲपमधील सर्व मूळ पूर्वपरीक्षा प्रश्नपत्रिकांतील (n असलेले) प्रश्न धड्यानुसार मोजते. गट-क (व गट-ब+क संयुक्त) पेपरला
 *    वजन 3, गट-ब 2, 2017 उत्पादन शुल्क/लिपिक 1.5, 2011–16 लिपिक/कर सहायक 1.
 * 2. प्रत्येक विभागाचे प्रश्न (गट-क 2023 पासूनच्या पेपरचा क्रम: इतिहास 1–10, भूगोल 11–20, अर्थ 21–35,
 *    चालू घडामोडी 36–50, राज्यघटना 51–65, विज्ञान 66–80, गणित 81–90, बुद्धिमत्ता 91–100) धड्यांच्या वजनाच्या प्रमाणात वाटते.
 * 3. प्रश्न फक्त ॲपमधील तपासलेल्या प्रश्नसंचातून: गट-क पेपरमध्ये आधीच जसेच्या तसे विचारलेले, रद्द (c), कालबाह्य (o),
 *    अनिश्चित (u) व निवृत्त (x) प्रश्न वगळले. चालू घडामोडी फक्त 2026 च्या (वर्ष नसलेल्या) प्रश्नांतून.
 * 4. पाचही पेपरमध्ये एकही प्रश्न पुन्हा येत नाही. निकाल ठरलेला (hash), त्यामुळे पुन्हा चालवल्यास तेच ID येतात.
 * नवीन प्रश्न जोडल्यावर पुन्हा चालवू नका: आधी दिलेल्या पेपरचे ID बदलतील. फक्त नवीन पेपर जोडायचा असेल तेव्हाच चालवा. */
const fs = require("fs"), path = require("path"), vm = require("vm");
const ROOT = path.join(__dirname, "..");
const ld = (f, n) => { const c = {}; vm.runInNewContext(fs.readFileSync(path.join(ROOT, f), "utf8").replace(new RegExp("^const " + n + "\\s*=", "m"), n + "="), c); return c[n] };
const QB = ld("questions.js", "QB"), CA = ld("current-affairs.js", "CA");
const html = fs.readFileSync(path.join(ROOT, "index.html"), "utf8");
const L = [...html.matchAll(/\{id:"([a-z]+\d+)",s:"([a-z]+)",t:"([^"]*)"/g)].map(m => ({ id: m[1], s: m[2], t: m[3] }));
CA.L.forEach(l => { if (!L.find(x => x.id === l.id)) L.push({ id: l.id, s: l.s, t: l.t }) });
Object.assign(QB, CA.Q);
const LS = Object.fromEntries(L.map(l => [l.id, l.s]));
const all = [];
for (const [l, arr] of Object.entries(QB)) arr.forEach(q => { const m = q[4] || {}; if (!m.x) all.push({ l, s: LS[l], t: q[0], m }) });
const pk = m => m.y + (m.p ? "-" + m.p : "");
const isPY = m => /^20\d\d$/.test(m.y || "") && m.n;
const GC = new Set(["2018", "2019", "2021", "2022", "2024", "2026", "2023-bc"]);
const W = k => GC.has(k) ? 3 : /-gb$/.test(k) ? 2 : /^2017/.test(k) ? 1.5 : 1;
const hsh = t => { let h = 2166136261; for (let i = 0; i < t.length; i++) { h ^= t.charCodeAt(i); h = Math.imul(h, 16777619) } return h >>> 0 };

// धड्यानुसार वारंवारता
const F = {}, PAP = {}, NQ = {}, papers = new Set();
all.filter(q => isPY(q.m) && !q.m.c).forEach(q => {
  const k = pk(q.m); papers.add(k);
  F[q.l] = (F[q.l] || 0) + W(k); NQ[q.l] = (NQ[q.l] || 0) + 1; (PAP[q.l] = PAP[q.l] || new Set()).add(k)
});
const ORDER = [["his", 10], ["geo", 10], ["eco", 15], ["ca", 15], ["pol", 15], ["sci", 15], ["mat", 10], ["rea", 10]];
const lessonsOf = s => L.filter(l => l.s === s || (s === "geo" && l.s === "gk")).map(l => l.id);
const NP = 5, seen = new Set(), P = Array.from({ length: NP }, () => []);
const AC = P.map(() => [0, 0, 0, 0]), PY = P.map(() => 0), QA = {}, QT = {};
all.forEach(q => { if (q.m.i) { QA[q.m.i] = QB[q.l].find(x => x[4] && x[4].i === q.m.i)[2]; QT[q.m.i] = q.t } });
const words = t => new Set(t.replace(/[^\p{L}\p{N}\s]/gu, " ").split(/\s+/).filter(w => w.length > 1));
// एकाच पेपरमध्ये जवळजवळ सारखे प्रश्न नकोत (शब्दसाम्य > 55% किंवा पहिली 20 अक्षरे सारखी)
const near = (q, ids) => { const a = words(q.t); return ids.some(i => { const t = QT[i]; if (t.slice(0, 20) === q.t.slice(0, 20)) return true; const b = words(t); let k = 0; a.forEach(w => { if (b.has(w)) k++ }); return k / Math.max(1, Math.min(a.size, b.size)) > 0.55 }) };
for (const [s, c] of ORDER) {
  const ls = lessonsOf(s);
  const pool = {};
  ls.forEach(l => {
    const ok = all.filter(q => q.l === l && q.m.i && !q.m.c && !q.m.o && !q.m.u && !(isPY(q.m) && GC.has(pk(q.m))) && !(s === "ca" && /^20\d\d$/.test(q.m.y || "")));
    // आलटून-पालटून: इतर परीक्षांचे मूळ प्रश्न व प्रश्नसंचातील प्रश्न
    const a = ok.filter(q => isPY(q.m)).sort((x, y) => hsh("g" + x.m.i) - hsh("g" + y.m.i)), b = ok.filter(q => !isPY(q.m)).sort((x, y) => hsh("g" + x.m.i) - hsh("g" + y.m.i));
    const o = []; for (let i = 0; i < Math.max(a.length, b.length); i++) { if (b[i]) o.push(b[i]); if (a[i]) o.push(a[i]) }
    pool[l] = o
  });
  // वजन: वारंवारतेचे वर्गमूळ-सदृश (0.7), प्रत्येक धड्याला किमान थोडे वजन; चालू घडामोडींत 2026 चे नवे धडे (ca5, ca9) यांना सरासरी वजन
  const wt = {}; ls.forEach(l => { wt[l] = Math.pow(F[l] || 0, 0.7) });
  const avg = ls.reduce((t, l) => t + wt[l], 0) / ls.length; ls.forEach(l => { if (wt[l] < avg * 0.3) wt[l] = avg * 0.3 });
  const tw = ls.reduce((t, l) => t + wt[l], 0), cap = {}; ls.forEach(l => cap[l] = Math.floor(pool[l].length / NP));
  for (let p = 0; p < NP; p++) {
    // largest remainder, पेपरनुसार उरलेला भाग फिरवत (rotation) वाटप
    const ex = ls.map(l => ({ l, x: c * wt[l] / tw })), n = {};
    ex.forEach(e => n[e.l] = Math.min(Math.floor(e.x), cap[e.l]));
    let left = c - Object.values(n).reduce((a, b) => a + b, 0);
    const rem = ex.map(e => ({ l: e.l, r: e.x - Math.floor(e.x) + ((hsh("r" + p + e.l) % 100) / 400) })).sort((a, b) => b.r - a.r);
    for (let i = 0; left > 0 && i < rem.length * 3; i++) { const l = rem[i % rem.length].l; if (n[l] < pool[l].length - p * 0) { n[l]++; left-- } }
    const pick = [];
    const take = l => { // पुढील 8 उमेदवारांतून: उत्तर-क्रमांक व मूळ/प्रश्नसंच प्रमाण संतुलित, एकसारखे प्रश्न टाळून
      const cand = pool[l].filter(q => !seen.has(q.m.i) && !seen.has("t:" + q.t) && !near(q, P[p].concat(pick))).slice(0, 8);
      if (!cand.length) return 0;
      const sc = q => AC[p][QA[q.m.i]] * 2 + (isPY(q.m) ? PY[p] : (P[p].length + pick.length) * 0.4 - PY[p] * 0.6) * 0.5 + cand.indexOf(q) * 0.3;
      const q = cand.slice().sort((a, b) => sc(a) - sc(b))[0];
      seen.add(q.m.i); seen.add("t:" + q.t); pick.push(q.m.i); AC[p][QA[q.m.i]]++; if (isPY(q.m)) PY[p]++; return 1 };
    ls.forEach(l => { for (let k = 0; k < n[l]; k++) if (!take(l)) break });
    // कमी पडल्यास सर्वात जास्त वजनाच्या धड्यांतून भरा
    const byW = ls.slice().sort((a, b) => wt[b] - wt[a]);
    for (let i = 0; pick.length < c && i < 1000; i++) take(byW[i % byW.length]);
    if (pick.length !== c) throw new Error(`पेपर ${p + 1} ${s}: ${pick.length}/${c}`);
    P[p].push(...pick)
  }
}
const trend = {}; for (const [s] of ORDER) trend[s] = lessonsOf(s).filter(l => NQ[l]).map(l => [l, NQ[l], PAP[l].size]).sort((a, b) => b[1] - a[1]);
const out = `/* गट-क सराव: जानेवारी 2027 पूर्वपरीक्षेसाठी 5 अंदाज प्रश्नपत्रिका (आयोगाची नव्हे, फक्त सरावासाठी)
 * tools/guess.js ने ${new Date().toISOString().slice(0, 10)} रोजी ॲपमधील ${papers.size} मूळ पूर्वपरीक्षा प्रश्नपत्रिकांच्या विश्लेषणावरून बनवल्या.
 * P = प्रत्येक पेपरचे 100 प्रश्न-ID (questions.js / current-affairs.js मधील स्थिर ID), मूळ पेपरच्या विभाग-क्रमाने.
 * trend = विषयनिहाय [धडा, मागील पेपरमधील एकूण प्रश्न, किती पेपरमध्ये आला]. ID कधीही बदलू नका; नवा पेपर हवा तर शेवटी जोडा. */
const GP={made:"${new Date().toISOString().slice(0, 10)}",np:${papers.size},order:${JSON.stringify(ORDER)},
trend:${JSON.stringify(trend)},
P:[
${P.map(p => JSON.stringify(p)).join(",\n")}
]};
`;
fs.writeFileSync(path.join(ROOT, "guess.js"), out);
console.log("papers analysed", papers.size); P.forEach((p, i) => console.log("GP" + (i + 1), p.length));
