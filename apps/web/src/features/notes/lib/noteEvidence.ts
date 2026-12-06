import { Node, type JSONContent } from "@tiptap/core";
import type { Node as ProseMirrorNode } from "@tiptap/pm/model";
import { ICONS } from "../../../components/layout/Icon";
import { requestBlob } from "../../../lib/apiClient";

const UUID = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";
const CONTENT_PATH = `/api/v1/candidates/${UUID}/documents/(${UUID})/versions/${UUID}/content`;
const PICTURE_QUERY = "?preview=true";
const FILE_SRC = new RegExp(`^${CONTENT_PATH}$`, "i");
const PICTURE_SRC = new RegExp(`^${CONTENT_PATH}\\?preview=true$`, "i");
const ANY_SRC = new RegExp(CONTENT_PATH, "gi");
const API_PREFIX = "/api/v1";

/**
 * Where one of a person's documents is served: the content route of the workspace's door, the only address a note
 * keeps for its evidence. Never the public email-image route: evidence is staff-only.
 */
export function evidenceContentPathOf(personId: string, documentId: string, versionId: string): string {
  return `${API_PREFIX}/candidates/${personId}/documents/${documentId}/versions/${versionId}/content`;
}

export function evidencePictureSrcOf(contentPath: string): string {
  return `${contentPath}${PICTURE_QUERY}`;
}

export function isEvidenceFileSrc(src: unknown): src is string {
  return typeof src === "string" && FILE_SRC.test(src);
}

export function isEvidencePictureSrc(src: unknown): src is string {
  return typeof src === "string" && PICTURE_SRC.test(src);
}

/** The person's documents a note's Markdown names, each once, in the order they appear. */
export function evidenceDocumentIdsOf(markdown: string): string[] {
  return [...new Set([...markdown.matchAll(ANY_SRC)].map((match) => match[1].toLowerCase()))];
}

export function holdsEvidence(markdown: string): boolean {
  return evidenceDocumentIdsOf(markdown).length > 0;
}

/**
 * The bytes, fetched with the session's bearer: an `<img src>` or a link cannot send it, since the access token lives
 * in memory only. Every fetch is a download the server audits.
 */
export function loadEvidence(src: string, signal?: AbortSignal): Promise<Blob> {
  if (!isEvidencePictureSrc(src) && !isEvidenceFileSrc(src)) return Promise.reject(new Error("Not a document"));
  return requestBlob(src.slice(API_PREFIX.length), { signal });
}

/** A file's name inside `[…]`: brackets and backslashes escaped, line breaks dropped. */
function labelOf(name: unknown): string {
  return String(name ?? "")
    .replace(/[\r\n]+/g, " ")
    .replace(/[\\[\]]/g, (character) => `\\${character}`);
}

/** A picture's alt text: Marked reads a backslash in it back doubled, so brackets and backslashes are dropped. */
function altOf(name: unknown): string {
  return String(name ?? "")
    .replace(/[\r\n]+/g, " ")
    .replace(/[\\[\]]/g, "");
}

export const EVIDENCE_PICTURE_CLASS =
  "me-2 mb-1.5 inline-block max-h-48 max-w-full rounded-u-chip border border-u-border align-middle";
export const EVIDENCE_FILE_CLASS =
  "me-1.5 mb-1 inline-flex max-w-full items-center gap-1 rounded-u-chip border border-u-border bg-u-raised px-2 py-0.5 align-middle text-meta text-u-text2";

export interface EvidencePictureOptions {
  /** Files uploaded in this editor, by `src`: drawn from the file in hand rather than downloaded back. */
  previews?: ReadonlyMap<string, Blob>;
}

/**
 * A picture proving a consent answer, inline, kept as `![name](…/content?preview=true)`. Only the person's own document
 * route is read; any other picture is dropped, and nothing typed turns into one.
 */
export const NoteEvidencePictureNode = Node.create<EvidencePictureOptions>({
  name: "evidencePicture",
  inline: true,
  group: "inline",
  atom: true,
  draggable: true,
  selectable: true,
  markdownTokenName: "image",
  addOptions: () => ({ previews: undefined }),
  addAttributes: () => ({ src: { default: null }, alt: { default: "" } }),
  parseHTML: () => [
    {
      tag: "img[src]",
      getAttrs: (element) => {
        const src = element.getAttribute("src");
        return isEvidencePictureSrc(src) ? { src, alt: element.getAttribute("alt") ?? "" } : false;
      },
    },
  ],
  renderHTML: ({ HTMLAttributes }) => [
    "img",
    { src: HTMLAttributes.src, alt: HTMLAttributes.alt ?? "", class: EVIDENCE_PICTURE_CLASS },
  ],
  parseMarkdown: (token, helpers) =>
    isEvidencePictureSrc(token.href)
      ? helpers.createNode("evidencePicture", { src: token.href, alt: token.text ?? "" })
      : [],
  renderMarkdown: (node: JSONContent) => `![${altOf(node.attrs?.alt)}](${node.attrs?.src ?? ""})`,
  addNodeView() {
    const previews = this.options.previews;
    return ({ node }) => {
      const picture = document.createElement("img");
      picture.alt = String(node.attrs.alt ?? "");
      picture.className = EVIDENCE_PICTURE_CLASS;
      const src = node.attrs.src as unknown;
      const loading = new AbortController();
      let objectUrl: string | null = null;
      const show = (blob: Blob) => {
        if (loading.signal.aborted) return;
        objectUrl = URL.createObjectURL(blob);
        picture.src = objectUrl;
      };
      const local = typeof src === "string" ? previews?.get(src) : undefined;
      if (local) show(local);
      else if (isEvidencePictureSrc(src)) loadEvidence(src, loading.signal).then(show, () => undefined);
      return {
        dom: picture,
        destroy: () => {
          loading.abort();
          if (objectUrl) URL.revokeObjectURL(objectUrl);
        },
      };
    };
  },
});

const FILE_TOKEN = new RegExp(`^\\[((?:\\\\.|[^\\\\\\]\\n])+)\\]\\((${CONTENT_PATH})\\)`, "i");
const SVG = "http://www.w3.org/2000/svg";

/**
 * A file proving a consent answer, drawn as a chip and kept as the Markdown link `[name](…/content)`. A link to
 * anywhere else is the ordinary link mark's.
 */
export const NoteEvidenceFileNode = Node.create({
  name: "evidenceFile",
  inline: true,
  group: "inline",
  atom: true,
  selectable: true,
  addAttributes: () => ({ href: { default: null }, name: { default: "" } }),
  parseHTML: () => [
    {
      tag: "span[data-evidence-file]",
      getAttrs: (element) => {
        const href = element.getAttribute("data-href");
        return isEvidenceFileSrc(href) ? { href, name: element.textContent ?? "" } : false;
      },
    },
  ],
  renderHTML: ({ node }) => [
    "span",
    { "data-evidence-file": "", "data-href": node.attrs.href, class: EVIDENCE_FILE_CLASS },
    [
      `${SVG} svg`,
      {
        viewBox: "0 0 24 24",
        width: "12",
        height: "12",
        fill: "none",
        stroke: "currentColor",
        "stroke-width": "2",
        "stroke-linecap": "round",
        "stroke-linejoin": "round",
        "aria-hidden": "true",
      },
      [`${SVG} path`, { d: ICONS.paperclip }],
    ],
    ["span", { class: "truncate" }, String(node.attrs.name ?? "")],
  ],
  markdownTokenizer: {
    name: "evidenceFile",
    level: "inline",
    start: (src: string) => src.indexOf("["),
    tokenize(src: string) {
      const match = FILE_TOKEN.exec(src);
      if (!match) return undefined;
      return { type: "evidenceFile", raw: match[0], name: match[1].replace(/\\(.)/g, "$1"), href: match[2] };
    },
  },
  parseMarkdown: (token, helpers) => helpers.createNode("evidenceFile", { href: token.href, name: token.name ?? "" }),
  renderMarkdown: (node: JSONContent) => `[${labelOf(node.attrs?.name)}](${node.attrs?.href ?? ""})`,
});

/** The person's documents a document holds as evidence, each once, in the order they appear. */
export function evidenceDocumentIdsIn(doc: ProseMirrorNode): string[] {
  const sources: string[] = [];
  doc.descendants((node) => {
    if (node.type.name === "evidencePicture") sources.push(String(node.attrs.src ?? ""));
    if (node.type.name === "evidenceFile") sources.push(String(node.attrs.href ?? ""));
  });
  return evidenceDocumentIdsOf(sources.join(" "));
}

/** How many pictures and files of evidence a document holds. */
export function evidenceCountOf(doc: ProseMirrorNode): number {
  let count = 0;
  doc.descendants((node) => {
    if (node.type.name === "evidencePicture" || node.type.name === "evidenceFile") count += 1;
  });
  return count;
}
