// Renders question/answer HTML (e.g. from Anki decks) safely, like HtmlText.kt on Android.

import * as db from './db.js';
import { MEDIA_PREFIX } from './store.js';

const ALLOWED = new Set([
  'b', 'strong', 'i', 'em', 'u', 's', 'sub', 'sup', 'br', 'p', 'div', 'span', 'font', 'img',
  'ul', 'ol', 'li', 'table', 'thead', 'tbody', 'tr', 'td', 'th', 'hr', 'pre', 'code',
  'blockquote', 'h1', 'h2', 'h3', 'h4', 'h5', 'h6', 'small', 'big',
]);
const DROP = new Set(['script', 'style', 'iframe', 'object', 'embed', 'link', 'meta', 'svg', 'math', 'form', 'audio', 'video', 'template']);
const ATTRS = new Set(['style', 'color', 'colspan', 'rowspan', 'alt', 'width', 'height']);

export function escapeHtml(text) {
  return String(text)
    .replaceAll('&', '&amp;').replaceAll('<', '&lt;').replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;').replaceAll("'", '&#39;');
}

function cleanNode(node, keepClasses) {
  for (const child of [...node.childNodes]) {
    if (child.nodeType === Node.COMMENT_NODE) { child.remove(); continue; }
    if (child.nodeType !== Node.ELEMENT_NODE) continue;
    const tag = child.tagName.toLowerCase();
    if (DROP.has(tag)) { child.remove(); continue; }
    cleanNode(child, keepClasses);
    if (!ALLOWED.has(tag)) { child.replaceWith(...child.childNodes); continue; }
    for (const attr of [...child.attributes]) {
      const name = attr.name.toLowerCase();
      if (tag === 'img' && name === 'src') continue;
      if (keepClasses && name === 'class') continue;
      if (!ATTRS.has(name) || (name === 'style' && /url\s*\(|expression|@import/i.test(attr.value))) {
        child.removeAttribute(attr.name);
      }
    }
    if (tag === 'img') {
      const src = child.getAttribute('src') || '';
      child.removeAttribute('src');
      if (src.startsWith(MEDIA_PREFIX)) child.setAttribute('data-media', src.slice(MEDIA_PREFIX.length));
      else if (/^(https:|data:image\/(png|jpe?g|gif|webp);)/i.test(src) || /^img\/[\w.-]+$/.test(src)) child.setAttribute('src', src);
      child.setAttribute('loading', 'lazy');
    }
  }
}

/**
 * Sanitized HTML for a question or answer; plain text keeps its line breaks. `keepClasses` keeps
 * class attributes, for cards shown in a shadow root with their deck's CSS.
 */
export function richHtml(content, { keepClasses = false } = {}) {
  if (!content.includes('<')) return `<span class="plain">${escapeHtml(content)}</span>`;
  const doc = new DOMParser().parseFromString(`<body>${content}</body>`, 'text/html');
  cleanNode(doc.body, keepClasses);
  return doc.body.innerHTML;
}

const mediaUrls = new Map();

/** Fills in imported images (stored in IndexedDB) under `root`. */
export async function hydrateMedia(root) {
  for (const img of root.querySelectorAll('img[data-media]')) {
    const name = img.getAttribute('data-media');
    let url = mediaUrls.get(name);
    if (!url) {
      const record = await db.get('media', name);
      if (!record) continue;
      url = URL.createObjectURL(record.blob);
      mediaUrls.set(name, url);
    }
    img.src = url;
  }
}

export function forgetMedia() {
  for (const url of mediaUrls.values()) URL.revokeObjectURL(url);
  mediaUrls.clear();
}
