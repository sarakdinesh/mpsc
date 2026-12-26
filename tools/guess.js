#!/usr/bin/env node
/* अंदाज प्रश्नपत्रिका (guess.js) तयार करणारे साधन:  node tools/guess.js
 * 1. ॲपमधील सर्व मूळ पूर्वपरीक्षा प्रश्नपत्रिकांतील (n असलेले) प्रश्न धड्यानुसार मोजते. गट-क (व गट-ब+क संयुक्त) पेपरला
 *    वजन 3, गट-ब 2, 2017 उत्पादन शुल्क/लिपिक 1.5, 2011–16 लिपिक/कर सहायक 1.
 * 2. प्रत्येक विभागाचे प्रश्न (गट-क 2023 पासूनच्या पेपरचा क्रम: इतिहास 1–10, भूगोल 11–20, अर्थ 21–35,
 *    चालू घडामोडी 36–50, राज्यघटना 51–65, विज्ञान 66–80, गणित 81–90, बुद्धिमत्ता 91–100) धड्यांच्या वजनाच्या प्रमाणात वाटते.
 * 3. प्रश्नप्रकार: 2017 पासूनच्या गट-क/गट-ब/संयुक्त पेपरमध्ये प्रत्येक विषयात थेट, विधाने, जोड्या व 'चुकीचे कोणते' यांचे जे
 *    प्रमाण होते, ते प्रत्येक नव्या पेपरमध्ये शक्य तितके राखते.
 * 4. लेव्हल: प्रत्येक नव्या पेपरमध्ये 100 पैकी किमान 80 प्रश्न 'परीक्षा लेव्हलचे' असतात, म्हणजे आयोगाच्या परीक्षांतील मूळ प्रश्न
 *    किंवा विधाने/जोड्या/'चुकीचे कोणते' प्रकारचे प्रश्न. कमी पडल्यास साधन त्रुटी देते.
 *    वगळले: रद्द (c), कालबाह्य (o), अनिश्चित (u), निवृत्त (x). चालू घडामोडी फक्त वर्ष नसलेल्या (2026 च्या) प्रश्नांतून.
 *    RES मधील शेवटचे दोन गट-क पेपर (2024, जाने. 2026) वेळ लावून स्वतःची चाचणी घेण्यासाठी राखीव: त्यांचे प्रश्न घेत नाही.
 * 5. guess.js मधील आधीचे पेपर जसेच्या तसे राहतात; फक्त NP पूर्ण होईपर्यंत नवे पेपर शेवटी जोडते. कोणत्याही दोन पेपरमध्ये
 *    एकही प्रश्न पुन्हा नाही. निकाल ठरलेला (hash). नवे पेपर हवे असतील तर NP वाढवून चालवा; दिलेले पेपर बदलत नाहीत. */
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
const NP = 25;
const OLD = fs.existsSync(path.join(ROOT, "guess.js")) ? ld("guess.js", "GP") : { P: [] };
const P = OLD.P.map(p => [...p]), N0 = P.length;
const byId = Object.fromEntries(all.filter(q => q.m.i).map(q => [q.m.i, q]));
const fmtOf = t => /जोड्या/.test(t) ? "jod" : /विधान|\n\(?[अa1i]/.test(t) ? "vid" : /नाही\?|चुकी|अयोग्य|असत्य|नाहीत/.test(t) ? "neg" : "dir";
const secOf = q => q.s === "gk" ? "geo" : q.s;
all.forEach(q => { q.f = fmtOf(q.t); if (q.m.i) q.a = QB[q.l].find(x => x[4] && x[4].i === q.m.i)[2] });
// मागील पेपरमधील प्रश्नप्रकारांचे प्रमाण
const FR = {}; for (const [s] of ORDER) { const a = all.filter(q => secOf(q) === s && isPY(q.m) && +q.m.y >= 2017 && !/-(ct|ta|si|m)$/.test(pk(q.m))); FR[s] = {}; ["dir", "vid", "neg", "jod"].forEach(f => FR[s][f] = a.filter(q => q.f === f).length / Math.max(1, a.length)) }
const words = t => new Set(t.replace(/[^\p{L}\p{M}\p{N}\s]/gu, " ").split(/\s+/).filter(w => w.length > 2 && !/^(खालील|विधाने|विचारात|घ्या|वरीलपैकी|कोणते|कोणती|कोणता|विधान|बरोबर|आहे|आहेत|खालीलपैकी|योग्य|जोड्या|लावा|पर्याय|निवडा)$/.test(w)));
all.forEach(q => q.w = words(q.t));
// एकाच पेपरमध्ये जवळजवळ सारखे प्रश्न नकोत
const near = (q, ids) => ids.some(i => { const b = byId[i]; if (!b) return false; let k = 0; q.w.forEach(w => { if (b.w.has(w)) k++ }); return k >= 2 && k / Math.max(1, Math.min(q.w.size, b.w.size)) > 0.55 });
const RES = new Set(["2024", "2026"]);
const real = q => isPY(q.m) || q.f !== "dir"; // परीक्षा लेव्हल
const seen = new Set(P.flat()); [...seen].forEach(i => { if (byId[i]) seen.add("t:" + byId[i].t) });
const NN = NP - N0; if (NN <= 0) { console.log("नवे पेपर नाहीत"); process.exit(0) }
for (let i = 0; i < NN; i++) P.push([]);
const AC = P.map(() => [0, 0, 0, 0]), gcUsed = [];
for (const [s, c] of ORDER) {
  const ls = lessonsOf(s), pool = {}, isGC = q => isPY(q.m) && GC.has(pk(q.m));
  ls.forEach(l => { const st = new Set(); pool[l] = all.filter(q => q.l === l && q.m.i && !q.m.c && !q.m.o && !q.m.u && !(isPY(q.m) && RES.has(pk(q.m))) && !seen.has(q.m.i) && !seen.has("t:" + q.t) && !st.has(q.t) && !(s === "ca" && /^20\d\d$/.test(q.m.y || "")) && st.add(q.t)) });
  // धड्याचे वजन: मागील पेपरमधील वारंवारता^0.7; चालू घडामोडींत (नवे धडे असल्याने) उपलब्ध प्रश्नांच्या प्रमाणात
  const wt = {}; ls.forEach(l => { wt[l] = s === "ca" ? pool[l].length : Math.pow(F[l] || 0, 0.7) });
  const avg = ls.reduce((t, l) => t + wt[l], 0) / ls.length; if (s !== "ca") ls.forEach(l => { if (wt[l] < avg * 0.3) wt[l] = avg * 0.3 });
  // 20 पेपरसाठी एकूण जागा धड्यांत वाटणे (धड्यातील उपलब्ध प्रश्नांच्या 92% पर्यंत)
  // आधी परीक्षा लेव्हलचे प्रश्न; विषयात ते पुरेसे नसतील तरच सरळ (एका ओळीचे) प्रश्नसंचातील प्रश्न
  const RL = {}; ls.forEach(l => RL[l] = pool[l].filter(real).length);
  const cap = {}, al = {}, realCap = ls.reduce((t, l) => t + RL[l], 0) * 0.97; ls.forEach(l => { cap[l] = s !== "ca" && realCap >= c * NN ? RL[l] : Math.floor(pool[l].length * 0.92); al[l] = 0 });
  if (s !== "ca" && realCap < c * NN) ls.forEach(l => { wt[l] = Math.max(wt[l] * 0.3, RL[l] / ls.reduce((t, x) => t + RL[x], 0) * ls.reduce((t, x) => t + wt[x], 0)) });
  for (let k = 0; k < c * NN; k++) { const l = ls.filter(l => al[l] < cap[l]).sort((a, b) => (al[a] + 0.5) / wt[a] - (al[b] + 0.5) / wt[b])[0]; if (!l) throw new Error(s + ": प्रश्न कमी"); al[l]++ }
  // एका धड्याच्या जागा सलग पेपरांत वाटल्या जातात, त्यामुळे प्रत्येक पेपरला समान व अचूक c जागा
  const slots = []; let i = 0; ls.forEach(l => { for (let k = 0; k < al[l]; k++) slots.push({ l, p: N0 + (i++ % NN) }) });
  const got = P.map(() => []), fc = P.map(() => ({ dir: 0, vid: 0, neg: 0, jod: 0 }));
  const put = (l, p, loose, only) => {
    const cand = pool[l].filter(q => !seen.has(q.m.i) && (!only || real(q)) && (loose || !near(q, P[p].concat(got[p])))); if (!cand.length) return 0;
    const left = {}; cand.forEach(q => left[q.f] = (left[q.f] || 0) + 1);
    const sc = q => (fc[p][q.f] + 0.5) / (FR[s][q.f] * c + 0.05) * 2.5 + (real(q) ? 0 : 6) + (isPY(q.m) ? 0 : 0.8) + AC[p][q.a] * 0.25 + (hsh("n" + q.m.i) % 100) / 200;
    const q = cand.sort((a, b) => sc(a) - sc(b))[0];
    seen.add(q.m.i); got[p].push(q.m.i); fc[p][q.f]++; AC[p][q.a]++; if (isGC(q)) gcUsed.push(q.m.i); return 1 };
  const miss = []; slots.forEach(x => { if (!put(x.l, x.p, 0, s !== "ca")) miss.push(x) });
  // दुसरी फेरी: त्याच विषयाच्या इतर धड्यांतील परीक्षा लेव्हलचे प्रश्न, मग सरळ प्रश्न
  miss.forEach(x => { const o = ls.slice().sort((a, b) => pool[b].filter(q => !seen.has(q.m.i)).length - pool[a].filter(q => !seen.has(q.m.i)).length); if (!o.some(l => put(l, x.p, 0, 1)) && !o.some(l => put(l, x.p)) && !o.some(l => put(l, x.p, 1))) throw new Error(s + ": प्रश्न कमी") });
  // समतोल: परीक्षा लेव्हलचे प्रश्न सर्व नव्या पेपरमध्ये समान वाटणे (जास्त असलेल्या पेपरशी अदलाबदल)
  const rc = p => got[p].filter(i => real(byId[i])).length, idx = P.map((_, k) => k).slice(N0);
  for (let g = 0; g < 500; g++) {
    const o = idx.slice().sort((a, b) => rc(b) - rc(a) || a - b), hi = o[0], lo = o[o.length - 1]; if (rc(hi) - rc(lo) < 2) break;
    let best = null;
    for (const h of o.filter(k => rc(k) - rc(lo) >= 2)) for (const x of got[h]) if (real(byId[x])) for (const y of got[lo]) if (!real(byId[y])) {
      const A = P[h].concat(got[h]).filter(i => i !== x), B = P[lo].concat(got[lo]).filter(i => i !== y);
      const sc = (byId[x].a === byId[y].a ? 0 : 1) + (byId[x].l === byId[y].l ? 0 : 0.5) + (hsh(x + y) % 100) / 1000;
      if ((!best || sc < best.sc) && !near(byId[y], A) && !near(byId[x], B)) best = { sc, h, x, y } }
    if (!best) break;
    const { h, x, y } = best; got[h][got[h].indexOf(x)] = y; got[lo][got[lo].indexOf(y)] = x;
    AC[h][byId[x].a]--; AC[h][byId[y].a]++; AC[lo][byId[y].a]--; AC[lo][byId[x].a]++;
  }
  for (let p = N0; p < NP; p++) { if (got[p].length !== c) throw new Error(`पेपर ${p + 1} ${s}: ${got[p].length}/${c}`); got[p].sort((a, b) => ls.indexOf(byId[a].l) - ls.indexOf(byId[b].l) || hsh(a) - hsh(b)); P[p].push(...got[p]) }
}
const trend = {}; for (const [s] of ORDER) trend[s] = lessonsOf(s).filter(l => NQ[l]).map(l => [l, NQ[l], PAP[l].size]).sort((a, b) => b[1] - a[1]);
const today = new Date().toISOString().slice(0, 10);
const FP = Object.fromEntries(ORDER.map(([s]) => [s, ["dir", "vid", "neg", "jod"].map(f => Math.round(FR[s][f] * 100))]));
const out = `/* गट-क सराव: जानेवारी 2027 पूर्वपरीक्षेसाठी ${NP} अंदाज प्रश्नपत्रिका (आयोगाची नव्हे, फक्त सरावासाठी)
 * tools/guess.js ने ॲपमधील ${papers.size} मूळ पूर्वपरीक्षा प्रश्नपत्रिकांच्या विश्लेषणावरून बनवल्या (शेवटची भर ${today}).
 * P = प्रत्येक पेपरचे 100 प्रश्न-ID (questions.js / current-affairs.js मधील स्थिर ID), मूळ पेपरच्या विभाग-क्रमाने.
 * trend = विषयनिहाय [धडा, मागील पेपरमधील एकूण प्रश्न, किती पेपरमध्ये आला]. fmt = विषयनिहाय मागील पेपरमधील
 * [थेट, विधाने, 'चुकीचे कोणते', जोड्या] यांचे %. org = पेपरनुसार आयोगाचे मूळ प्रश्न; lvl = परीक्षा लेव्हलचे एकूण प्रश्न. ID कधीही बदलू नका; नवा पेपर हवा तर शेवटी जोडा. */
const GP={made:"${today}",np:${papers.size},order:${JSON.stringify(ORDER)},
fmt:${JSON.stringify(FP)},
trend:${JSON.stringify(trend)},
org:${JSON.stringify(P.map(p => p.filter(x => isPY(byId[x].m)).length))},
lvl:${JSON.stringify(P.map(p => p.filter(x => real(byId[x])).length))},
P:[
${P.map(p => JSON.stringify(p)).join(",\n")}
]};
`;
fs.writeFileSync(path.join(ROOT, "guess.js"), out);
console.log("papers analysed", papers.size, "| गट-क मध्ये आधी आलेले", gcUsed.length);
const lv = P.map(p => p.filter(x => real(byId[x])).length), org = P.map(p => p.filter(x => isPY(byId[x].m)).length);
if (Math.min(...lv.slice(N0)) < 80) { console.error("परीक्षा लेव्हल 80 पेक्षा कमी:", lv.slice(N0).join()); process.exitCode = 1 }
P.forEach((p, i) => { const f = { dir: 0, vid: 0, neg: 0, jod: 0 }; p.forEach(x => f[byId[x].f]++); console.log("GP" + (i + 1), p.length, JSON.stringify(f), i < N0 ? "(आधीचा)" : AC[i].join("/"), "मूळ", org[i], "लेव्हल", lv[i]) });
