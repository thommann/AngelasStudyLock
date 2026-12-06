// Anki .apkg import in the browser, like AnkiImporter.kt: unzip (JSZip), read the collection
// database (sql.js), then hand each note to the shared AnkiNotes parser.

import { AnkiNotes, CardDocument } from './kotlin.js';
import { MEDIA_PREFIX } from './store.js';

const loaded = new Map();
function loadScript(src) {
  if (!loaded.has(src)) {
    loaded.set(src, new Promise((resolve, reject) => {
      const s = document.createElement('script');
      s.src = src;
      s.onload = resolve;
      s.onerror = () => reject(new Error(`Could not load ${src}`));
      document.head.appendChild(s);
    }));
  }
  return loaded.get(src);
}

const MIME = { png: 'image/png', jpg: 'image/jpeg', jpeg: 'image/jpeg', gif: 'image/gif', webp: 'image/webp', svg: 'image/svg+xml' };

function rows(db, sql) {
  const res = db.exec(sql);
  return res.length ? res[0].values : [];
}

/** Parses an .apkg file into { questionsByDeck: Map<deck, {question, answer, sourceId, css}[]>, media, total }. */
export async function parseApkg(file) {
  await Promise.all([loadScript('vendor/jszip.min.js'), loadScript('vendor/sql-wasm.js')]);
  const zip = await window.JSZip.loadAsync(file);

  const names = AnkiNotes.databaseFileNames.filter((n) => zip.file(n));
  let dbName = names[0] || Object.keys(zip.files).find((n) => /\.anki21?$/.test(n));
  if (!dbName) throw new Error('No Anki database found in .apkg file');
  if (dbName === 'collection.anki21b') {
    throw new Error('This deck uses the newest Anki format. In Anki, export it again with "Support older Anki versions" checked.');
  }

  // Media: the "media" file maps numbered zip entries to their original file names
  const media = [];
  const mediaIndex = zip.file('media');
  if (mediaIndex) {
    let mapping = {};
    try { mapping = JSON.parse(await mediaIndex.async('string')); } catch (_) { mapping = {}; }
    for (const [key, name] of Object.entries(mapping)) {
      const entry = zip.file(key);
      const type = MIME[name.split('.').pop().toLowerCase()];
      if (!entry || !type) continue; // images only; sounds are stripped from cards
      media.push({ name, blob: new Blob([await entry.async('uint8array')], { type }) });
    }
  }

  const SQL = await window.initSqlJs({ locateFile: (f) => `vendor/${f}` });
  const db = new SQL.Database(await zip.file(dbName).async('uint8array'));
  try {
    const col = rows(db, 'SELECT models, decks FROM col LIMIT 1');
    if (!col.length) throw new Error('Empty Anki collection');
    const models = JSON.parse(col[0][0]);
    const decks = JSON.parse(col[0][1]);

    const deckNames = new Map(Object.entries(decks).map(([id, d]) => [id, d.name || AnkiNotes.DEFAULT_DECK_NAME]));
    const noteDeck = new Map();
    try {
      for (const [nid, did] of rows(db, 'SELECT nid, did FROM cards')) {
        if (!noteDeck.has(String(nid))) noteDeck.set(String(nid), deckNames.get(String(did)) || AnkiNotes.DEFAULT_DECK_NAME);
      }
    } catch (_) { /* no cards table: use the fallback deck */ }
    const fallbackDeck = AnkiNotes.fallbackDeckName([...deckNames.values()]);

    const questionsByDeck = new Map();
    let total = 0;
    for (const [id, guid, mid, flds] of rows(db, 'SELECT id, guid, mid, flds FROM notes')) {
      const model = models[String(mid)];
      if (!model) continue;
      const fields = AnkiNotes.splitFields(flds, MEDIA_PREFIX);
      const tmpls = model.tmpls || [];
      const parsed = AnkiNotes.parseNoteWithTemplates(
        fields, (model.flds || []).map((f) => f.name),
        tmpls.map((t) => t.qfmt || ''), tmpls.map((t) => t.afmt || ''), model.type === 1);
      if (!parsed.length) continue;
      const deck = noteDeck.get(String(id)) || fallbackDeck;
      if (!questionsByDeck.has(deck)) questionsByDeck.set(deck, []);
      const css = CardDocument.sanitizeCss(model.css || '');
      questionsByDeck.get(deck).push(...parsed.map((qa) => ({
        question: qa.question, answer: qa.answer, sourceId: AnkiNotes.sourceId(String(guid), qa.ord), css,
      })));
      total += parsed.length;
    }
    return { questionsByDeck, media, total };
  } finally {
    db.close();
  }
}
