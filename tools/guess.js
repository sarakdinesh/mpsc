#!/usr/bin/env node
/* अंदाज प्रश्नपत्रिका (guess.js) तयार करणारे साधन:  node tools/guess.js
 * 1. ॲपमधील सर्व मूळ पूर्वपरीक्षा प्रश्नपत्रिकांतील (n असलेले) प्रश्न धड्यानुसार मोजते. गट-क (व गट-ब+क संयुक्त) पेपरला
 *    वजन 3, गट-ब 2, 2017 उत्पादन शुल्क/लिपिक 1.5, 2011–16 लिपिक/कर सहायक 1.
 * 2. प्रत्येक विभागाचे प्रश्न (गट-क 2023 पासूनच्या पेपरचा क्रम: इतिहास 1–10, भूगोल 11–20, अर्थ 21–35,
 *    चालू घडामोडी 36–50, राज्यघटना 51–65, विज्ञान 66–80, गणित 81–90, बुद्धिमत्ता 91–100) धड्यांच्या वजनाच्या प्रमाणात वाटते.
 * 3. प्रश्नप्रकार: 2017 पासूनच्या गट-क/गट-ब/संयुक्त पेपरमध्ये प्रत्येक विषयात थेट, विधाने, जोड्या व 'चुकीचे कोणते' यांचे जे
 *    प्रमाण होते, ते प्रत्येक पेपरमध्ये शक्य तितके राखते.
 * 4. एकही जुना प्रश्न नाही: आयोगाच्या परीक्षांतील प्रश्न (y असलेले) घेत नाही, आणि त्यांच्याशी शब्दरचना व उत्तर दोन्ही जुळणारे
 *    (sameAsPY) प्रश्नही वगळते. तसेच रद्द (c), कालबाह्य (o), अनिश्चित (u), निवृत्त (x) वगळते.
 * 6. गणित व बुद्धिमत्ता: खऱ्या पेपरसारखे मोठे शाब्दिक प्रश्न व आकृत्यांचे प्रश्न (खालील PAT) शेवटच्या टप्प्यात घालते. प्रत्येक
 *    पेपरमध्ये गणिताची 1 व बुद्धिमत्तेच्या 2 आकृत्या; त्यांच्या बदल्यात वजनापेक्षा जास्त झालेल्या धड्यातील सर्वात लहान प्रश्न काढते.
 * 5. कोणत्याही दोन पेपरमध्ये एकही प्रश्न पुन्हा नाही. निकाल ठरलेला (hash). ॲपमध्ये या पेपरच्या निकालाची कळ 'gn1'..'gn25' आहे
 *    ('gp..' = 26 डिसेंबर 2026 पूर्वीचे 5 पेपर, ते बदलले). पेपर प्रकाशित झाल्यावर पुन्हा तयार करू नका; वापरकर्ते ते सोडवतात.
 *    प्रमाण सुधारायचे असल्यास "node tools/guess.js tune" (मोजक्या प्रश्नांची अदलाबदल). */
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

// मूळ पेपरच्या धर्तीचे खास प्रश्न: f = आकृती (img/gn), t = मोठे शाब्दिक. "धडा-पासून-पर्यंत"
const span = t => t.split(" ").flatMap(r => { const [l, a, b] = r.split("-"); return Array.from({ length: b - a + 1 }, (_, k) => l + "-" + String(+a + k).padStart(3, "0")) });
const PAT = {
  mat: { f: span("ma13-23-36 ma11-84-94"), t: span("ma4-95-114 ma7-76-93 ma3-122-133 ma5-56-63 ma6-56-65 ma8-72-79 ma9-50-59 ma10-70-77 ma2-53-58") },
  rea: { f: span("re11-26-75"), t: span("re8-234-238 re10-21-34 re5-51-58 re9-74-82 re3-97-102 re4-34-39 re7-48-53 re1-95-104 re11-23-25") }
};
const PATS = new Set(Object.values(PAT).flatMap(x => [...x.f, ...x.t]));

// धड्यानुसार वारंवारता
const F = {}, PAP = {}, NQ = {}, papers = new Set();
all.filter(q => isPY(q.m) && !q.m.c).forEach(q => {
  const k = pk(q.m); papers.add(k);
  F[q.l] = (F[q.l] || 0) + W(k); NQ[q.l] = (NQ[q.l] || 0) + 1; (PAP[q.l] = PAP[q.l] || new Set()).add(k)
});
const ORDER = [["his", 10], ["geo", 10], ["eco", 15], ["ca", 15], ["pol", 15], ["sci", 15], ["mat", 10], ["rea", 10]];
const lessonsOf = s => L.filter(l => l.s === s || (s === "geo" && l.s === "gk")).map(l => l.id);
const NP = 25;
const P = Array.from({ length: NP }, () => []);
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
// जुन्या प्रश्नाचीच पुनरावृत्ती: प्रश्नातील व उत्तरातील शब्द दोन्ही जवळजवळ सारखे
const stems = t => new Set(String(t).replace(/[^\p{L}\p{M}\p{N}\s]/gu, " ").split(/\s+/).filter(w => w.length > 1 && !/^(खालील|खालीलपैकी|पुढीलपैकी|विधाने|विचारात|घ्या|कोणते|कोणती|कोणता|कोणत्या|कोणी|विधान|बरोबर|आहे|आहेत|होते|होता|होती|योग्य|जोड्या|लावा|पर्याय|निवडा|ओळखा|मध्ये|झाली|झाला|केली|केला|केले|येथे|साली|म्हणून|म्हणतात|किंवा|आणि|हे|हा|ही|या|ते|तो|ती|व)$/.test(w)).map(w => w.length > 5 ? w.slice(0, 5) : w));
const ov = (a, b) => { let k = 0; a.forEach(w => { if (b.has(w)) k++ }); return k };
all.forEach(q => { const z = q.m.i && QB[q.l].find(x => x[4] && x[4].i === q.m.i); q.sw = stems(q.t); q.aw = stems(z ? z[1][z[2]] : ""); q.at = z ? String(z[1][z[2]]).trim() : "" });
const PYL = {}; all.filter(q => q.m.y).forEach(q => (PYL[q.s] = PYL[q.s] || []).push(q));
// वरील नियमात न सापडलेले, हाताने तपासून वगळलेले
const SKIP = new Set(("sc3-003 ge4-005 ge7-004 ec5-006 ec5-005 ec7-002 pl1-050 pl1-052 pl2-001 pl2-012 pl3-003 pl3-007 pl4-001 pl4-002 pl7-006 pl7-027 pl7-047 pl8-003 pl10-011 pl11-011 " +
  "hi1-007 hi2-002 hi2-016 hi7-006 hi9-026 ge1-026 ge2-055 ge3-020 ge3-021 ge4-002 ge5-014 ge6-002 ge9-003 ge10-005 ge10-029 gk1-067 gk1-099 sc4-002 sc6-018 sc8-001 sc8-002 sc8-124").split(" "));
const sameAsPY = q => SKIP.has(q.m.i) || (PYL[q.s] || []).some(b => { if (b.t === q.t) return true;
  const k = ov(q.sw, b.sw), c = k / Math.max(1, Math.min(q.sw.size, b.sw.size)), j = k / Math.max(1, q.sw.size + b.sw.size - k);
  const ans = q.at === b.at || (q.aw.size && ov(q.aw, b.aw) / Math.min(q.aw.size, b.aw.size || 1) >= 0.99);
  return j >= 0.75 && q.sw.size > 2 && !["mat", "rea"].includes(q.s) || ans && (j >= 0.5 || c >= 0.75 && k >= 2) });
// trend: [धडा, एकूण प्रश्न, किती पेपरमध्ये, अलीकडच्या 7 पेपरमधील प्रश्न, 7 पैकी किती पेपरमध्ये]; क्रम अलीकडच्या 7 नुसार
const REC7 = new Set(["2021", "2022", "2022-gb", "2023-bc", "2024", "2024-gb", "2026"]), N7 = {}, P7 = {};
all.filter(q => isPY(q.m) && !q.m.c && REC7.has(pk(q.m))).forEach(q => { N7[q.l] = (N7[q.l] || 0) + 1; (P7[q.l] = P7[q.l] || new Set()).add(pk(q.m)) });
const trend = {}; for (const [s] of ORDER) trend[s] = lessonsOf(s).filter(l => NQ[l]).map(l => [l, NQ[l], PAP[l].size, N7[l] || 0, P7[l] ? P7[l].size : 0]).sort((a, b) => b[3] - a[3] || b[1] - a[1]);
// ---- node tools/guess.js trend: फक्त कल-तक्ता नव्याने (पेपर बदलत नाहीत) ----
if (process.argv[2] === "trend") {
  const f = path.join(ROOT, "guess.js"), t = fs.readFileSync(f, "utf8");
  fs.writeFileSync(f, t.replace(/\ntrend:.*\n/, "\ntrend:" + JSON.stringify(trend) + ",\n").replace("किती पेपरमध्ये आला]. fmt", "किती पेपरमध्ये आला, 2021–2026 च्या 7 पेपरमधील प्रश्न, 7 पैकी किती पेपरमध्ये]. fmt"));
  console.log("trend", Object.values(trend).flat().length); process.exit(0);
}
// ---- node tools/guess.js tune: प्रकाशित पेपर नव्याने न बनवता फक्त अदलाबदल ----
// 2021–2026 च्या 7 पेपरमधील (गट-क/ब) धड्यांचे वजन व प्रश्नप्रकार यांच्या जवळ नेते. आधी सोडवलेल्या पेपरची कळ व बहुतेक प्रश्न तसेच राहतात.
if (process.argv[2] === "tune") {
  const OLD = ld("guess.js", "GP"), PP = OLD.P.map(p => p.slice()), REC = REC7;
  const usedId = new Set(PP.flat()), n7 = {}, dup = new Set(), fr = {}; let sw = 0;
  all.filter(q => isPY(q.m) && REC.has(pk(q.m)) && !dup.has(pk(q.m) + q.m.n) && dup.add(pk(q.m) + q.m.n)).forEach(q => { n7[q.l] = (n7[q.l] || 0) + 1; const s = secOf(q); (fr[s] = fr[s] || { n: 0, dir: 0, vid: 0, neg: 0, jod: 0 }).n++; fr[s][q.f]++ });
  for (const [s, c] of ORDER) {
    if (s === "ca" || s === "rea") continue; // चालू घडामोडी: नवे धडे; बुद्धिमत्ता: धडे एकमेकांत मिसळलेले
    const at = ORDER.slice(0, ORDER.findIndex(o => o[0] === s)).reduce((t, o) => t + o[1], 0), ls = lessonsOf(s), have = {}, tgt = {};
    const st = new Set(PP.flat().map(i => byId[i].t));
    const free = {}; ls.forEach(l => { have[l] = 0; free[l] = all.filter(q => q.l === l && q.m.i && !usedId.has(q.m.i) && !PATS.has(q.m.i) && !q.m.y && !q.m.c && !q.m.o && !q.m.u && !st.has(q.t) && !sameAsPY(q)) });
    PP.forEach(p => p.slice(at, at + c).forEach(i => have[byId[i].l]++));
    const tn = ls.reduce((t, l) => t + (n7[l] || 0), 0);
    ls.forEach(l => { const w = 0.8 * c * NP * (n7[l] || 0) / tn + 0.2 * have[l]; tgt[l] = Math.min(Math.max(Math.round(w), Math.min(have[l], Math.round(0.3 * NP))), have[l] + free[l].length) });
    const excess = () => ls.reduce((t, l) => t + Math.max(0, have[l] - tgt[l]), 0);
    const cnt = { dir: 0, vid: 0, neg: 0, jod: 0 }; PP.forEach(p => p.slice(at, at + c).forEach(i => cnt[byId[i].f]++));
    const want = f => fr[s][f] / fr[s].n * c * NP, ps = PP.map(() => 0);
    while (excess() > 0) {
      const l = ls.filter(l => have[l] < tgt[l]).sort((a, b) => (tgt[b] - have[b]) / tgt[b] - (tgt[a] - have[a]) / tgt[a])[0]; if (!l) break;
      const q = free[l].sort((a, b) => (cnt[a.f] - want(a.f)) - (cnt[b.f] - want(b.f)) || hsh(a.m.i) - hsh(b.m.i)).shift(); let best = null;
      PP.forEach((p, k) => { const sec = p.slice(at, at + c), inl = sec.filter(i => byId[i].l === l).length; const nr = near(q, p);
        sec.forEach(i => { const x = byId[i]; if (PATS.has(i) || have[x.l] <= tgt[x.l]) return; const ff = f => sec.filter(j => byId[j].f === f).length;
          const sc = inl * 12 + ps[k] * 6 + (nr ? 100 : 0) - (cnt[x.f] - want(x.f)) * 0.3 - ff(x.f) + ff(q.f) - (have[x.l] - tgt[x.l]) * 0.8 - sec.filter(j => byId[j].l === x.l).length * 5 + (x.a === q.a ? 0 : 1) + (hsh(i) % 100) / 100;
          if (!best || sc < best.sc) best = { sc, k, i, x } }) });
      if (!best) break; const { k, i, x } = best; PP[k][PP[k].indexOf(i)] = q.m.i; have[x.l]--; have[l]++; cnt[x.f]--; cnt[q.f]++; ps[k]++; sw++;
    }
    PP.forEach(p => p.splice(at, c, ...p.slice(at, at + c).sort((a, b) => ls.indexOf(byId[a].l) - ls.indexOf(byId[b].l) || hsh(a) - hsh(b))));
    console.log(s, JSON.stringify(cnt), "पेपरमागे बदल", Math.min(...ps) + "–" + Math.max(...ps), ls.map(l => l + ":" + have[l] + "/" + tgt[l]).join(" "));
  }
  if (new Set(PP.flat()).size !== NP * 100 || PP.some(p => p.length !== 100 || p.some(i => byId[i].m.y))) throw new Error("तपासणी");
  const f = path.join(ROOT, "guess.js"); let t = fs.readFileSync(f, "utf8");
  t = t.replace(/made:"[^"]*"/, `made:"${new Date().toISOString().slice(0, 10)}"`).replace(/\npf:.*\n/, "\npf:" + JSON.stringify(PP.map(p => ["dir", "vid", "neg", "jod"].map(f => p.filter(x => byId[x].f === f).length))) + ",\n").replace(/\nP:\[\n[\s\S]*$/, "\nP:[\n" + PP.map(p => JSON.stringify(p)).join(",\n") + "\n]};\n");
  fs.writeFileSync(f, t); console.log("बदललेले प्रश्न", sw, "| सारखे", PP.reduce((n, p) => n + p.filter((x, k) => near(byId[x], p.slice(0, k))).length, 0)); process.exit(0);
}
const seen = new Set(), AC = P.map(() => [0, 0, 0, 0]), dropped = {};
for (const [s, c] of ORDER) {
  const ls = lessonsOf(s), pool = {};
  ls.forEach(l => { const st = new Set(); pool[l] = all.filter(q => { if (q.l !== l || !q.m.i || PATS.has(q.m.i) || q.m.y || q.m.c || q.m.o || q.m.u || st.has(q.t)) return false; if (sameAsPY(q)) { dropped[s] = (dropped[s] || 0) + 1; return false } st.add(q.t); return true }) });
  // धड्याचे वजन: मागील पेपरमधील वारंवारता^0.7; चालू घडामोडींत (नवे धडे असल्याने) उपलब्ध प्रश्नांच्या प्रमाणात
  const wt = {}; ls.forEach(l => { wt[l] = s === "ca" ? pool[l].length : Math.pow(F[l] || 0, 0.7) });
  const avg = ls.reduce((t, l) => t + wt[l], 0) / ls.length; if (s !== "ca") ls.forEach(l => { if (wt[l] < avg * 0.3) wt[l] = avg * 0.3 });
  const tot = ls.reduce((t, l) => t + pool[l].length, 0), al = {}, cap = {}; ls.forEach(l => { cap[l] = pool[l].length; al[l] = 0 });
  console.log(s, "उपलब्ध", tot, "हवेत", c * NP, "जुन्यासारखे वगळले", dropped[s] || 0); if (tot < c * NP) { process.exitCode = 1; continue }
  for (let k = 0; k < c * NP; k++) { const l = ls.filter(l => al[l] < cap[l]).sort((a, b) => (al[a] + 0.5) / wt[a] - (al[b] + 0.5) / wt[b])[0]; al[l]++ }
  // धड्यातून कोणते प्रश्न घ्यायचे: आधी विधाने/जोड्या/चुकीचे कोणते, उरलेल्या जागी थेट (एकूण प्रमाण FR च्या जवळ)
  const quota = {}; ["vid", "neg", "jod"].forEach(f => quota[f] = Math.round(FR[s][f] * c * NP));
  const pick = {}; const cnt = { dir: 0, vid: 0, neg: 0, jod: 0 }; ls.forEach(l => pick[l] = []);
  for (const f of ["neg", "jod", "vid"]) { let go = true; while (go && cnt[f] < quota[f]) { go = false;
    for (const l of ls.slice().sort((a, b) => pick[a].length / al[a] - pick[b].length / al[b])) { if (pick[l].length >= al[l] || cnt[f] >= quota[f]) continue; const q = pool[l].filter(q => q.f === f && !pick[l].includes(q)).sort((a, b) => hsh(a.m.i) - hsh(b.m.i))[0]; if (q) { pick[l].push(q); cnt[f]++; go = true } } } }
  ls.forEach(l => { const r = pool[l].filter(q => !pick[l].includes(q)).sort((a, b) => (a.f === "dir" ? 0 : 1) - (b.f === "dir" ? 0 : 1) || hsh(a.m.i) - hsh(b.m.i)); while (pick[l].length < al[l]) { const q = r.shift(); pick[l].push(q); cnt[q.f]++ } });
  // पेपरांत वाटणी: प्रत्येक पेपरला c प्रश्न; धडे, प्रश्नप्रकार व उत्तर-क्रमांक समान पसरवणे; सारखे प्रश्न एका पेपरमध्ये नकोत
  const got = P.map(() => []), fc = P.map(() => ({})), lc = P.map(() => ({}));
  const items = ls.flatMap(l => pick[l]).sort((a, b) => ({ neg: 0, jod: 1, vid: 2, dir: 3 })[a.f] - ({ neg: 0, jod: 1, vid: 2, dir: 3 })[b.f] || al[a.l] - al[b.l] || (a.l < b.l ? -1 : a.l > b.l ? 1 : hsh(a.m.i) - hsh(b.m.i)));
  for (const q of items) {
    const sc = p => (fc[p][q.f] || 0) * 10 + (lc[p][q.l] || 0) * 4 + got[p].length * 1.5 + AC[p][q.a] * 0.5 + (near(q, P[p].concat(got[p])) ? 60 : 0) + (hsh(q.m.i + p) % 100) / 200;
    const p = P.map((_, k) => k).filter(k => got[k].length < c).sort((a, b) => sc(a) - sc(b))[0];
    got[p].push(q.m.i); seen.add(q.m.i); fc[p][q.f] = (fc[p][q.f] || 0) + 1; lc[p][q.l] = (lc[p][q.l] || 0) + 1; AC[p][q.a]++;
  }
  P.forEach((_, p) => { got[p].sort((a, b) => ls.indexOf(byId[a].l) - ls.indexOf(byId[b].l) || hsh(a) - hsh(b)); P[p].push(...got[p]) });
}
// 6. PAT प्रश्न क्रमाने वाटणे (एकाच प्रकारचे लागोपाठचे प्रश्न वेगवेगळ्या पेपरमध्ये जातात)
{ const len = i => { const z = QB[byId[i].l].find(x => x[4] && x[4].i === i); return z[0].length + z[1].join("").length };
  let at = 0; for (const [s, c] of ORDER) { if (PAT[s]) {
    const ls = lessonsOf(s), add = [...PAT[s].f, ...PAT[s].t], tot = {}; ls.forEach(l => tot[l] = 0);
    P.forEach(p => p.slice(at, at + c).forEach(i => tot[byId[i].l]++)); add.forEach(i => tot[byId[i].l]++);
    const w = {}; ls.forEach(l => w[l] = Math.pow(F[l] || 0, 0.7)); const av = ls.reduce((t, l) => t + w[l], 0) / ls.length; ls.forEach(l => w[l] = Math.max(w[l], av * 0.3));
    P.forEach((p, k) => {
      const nw = add.filter((_, j) => j % NP === k), sec = p.slice(at, at + c);
      nw.forEach(() => { const x = sec.slice().sort((a, b) => tot[byId[b].l] / w[byId[b].l] - tot[byId[a].l] / w[byId[a].l] || len(a) - len(b) || hsh(a) - hsh(b))[0]; sec.splice(sec.indexOf(x), 1); tot[byId[x].l]-- });
      sec.push(...nw); sec.sort((a, b) => ls.indexOf(byId[a].l) - ls.indexOf(byId[b].l) || hsh(a) - hsh(b)); p.splice(at, c, ...sec);
    }) } at += c } }
if (process.exitCode) { console.error("प्रश्न कमी; guess.js बदलले नाही"); process.exit(1) }
const today = new Date().toISOString().slice(0, 10);
const FP = Object.fromEntries(ORDER.map(([s]) => [s, ["dir", "vid", "neg", "jod"].map(f => Math.round(FR[s][f] * 100))]));
const out = `/* गट-क सराव: जानेवारी 2027 पूर्वपरीक्षेसाठी ${NP} अंदाज प्रश्नपत्रिका (आयोगाची नव्हे, फक्त सरावासाठी)
 * tools/guess.js ने ॲपमधील ${papers.size} मूळ पूर्वपरीक्षा प्रश्नपत्रिकांच्या विश्लेषणावरून बनवल्या (शेवटची भर ${today}).
 * P = प्रत्येक पेपरचे 100 प्रश्न-ID (questions.js / current-affairs.js मधील स्थिर ID), मूळ पेपरच्या विभाग-क्रमाने.
 * trend = विषयनिहाय [धडा, मागील पेपरमधील एकूण प्रश्न, किती पेपरमध्ये आला, 2021–2026 च्या 7 पेपरमधील प्रश्न, 7 पैकी किती पेपरमध्ये]. fmt = विषयनिहाय मागील पेपरमधील
 * [थेट, विधाने, 'चुकीचे कोणते', जोड्या] यांचे %. pf = पेपरनुसार तेच चार प्रकार. एकही प्रश्न आयोगाच्या जुन्या पेपरमधील नाही. */
const GP={made:"${today}",np:${papers.size},order:${JSON.stringify(ORDER)},
fmt:${JSON.stringify(FP)},
trend:${JSON.stringify(trend)},
pf:${JSON.stringify(P.map(p => ["dir", "vid", "neg", "jod"].map(f => p.filter(x => byId[x].f === f).length)))},
P:[
${P.map(p => JSON.stringify(p)).join(",\n")}
]};
`;
fs.writeFileSync(path.join(ROOT, "guess.js"), out);
console.log("papers analysed", papers.size, "| जुन्यासारखे वगळले", JSON.stringify(dropped));
P.forEach((p, i) => { const f = { dir: 0, vid: 0, neg: 0, jod: 0 }; p.forEach(x => f[byId[x].f]++); let nr = 0; p.forEach((x, k) => { if (near(byId[x], p.slice(0, k))) nr++ }); if (p.length !== 100 || p.some(x => byId[x].m.y)) throw new Error("पेपर " + (i + 1)); console.log("GP" + (i + 1), JSON.stringify(f), [0, 1, 2, 3].map(a => p.filter(x => byId[x].a === a).length).join("/"), "आकृत्या", p.filter(x => byId[x].m.im).length, "सारखे", nr) });
