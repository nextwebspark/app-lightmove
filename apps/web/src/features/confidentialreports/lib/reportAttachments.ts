import { countOf } from "../../../lib/format";
import type { PersonDocument, PersonDocumentCategory } from "../../candidates/api/types";
import { confidentialReportsWording } from "../wording";

/** The server's own cap on what one report's PDF carries. */
export const MOST_ATTACHMENTS = 10;

/** Another report, and the proof a consent was given, never follow a report to the client. */
export const NEVER_ATTACHED: ReadonlySet<PersonDocumentCategory> = new Set(["confidential_report", "consent_evidence"]);

const AS_FILED: ReadonlySet<string> = new Set(["application/pdf", "image/png", "image/jpeg"]);

/**
 * A document the report's PDF can carry: never another report or a consent's proof, and only a PDF, an image, or a file the converter lays
 * out here. The server holds the draft to the same rule.
 */
export function isAttachable(document: PersonDocument): boolean {
  const latest = document.versions[0];
  if (NEVER_ATTACHED.has(document.category) || !latest) return false;
  return AS_FILED.has(latest.contentType) || latest.pdfConvertible;
}

/** The ticked documents in the order they follow the report, then the rest in the Documents panel's order. */
export function attachmentRowsOf(
  documents: readonly PersonDocument[],
  ticked: readonly string[],
): { document: PersonDocument; ticked: boolean }[] {
  const attachable = documents.filter(isAttachable);
  const byId = new Map(attachable.map((document) => [document.id, document]));
  const first = ticked.flatMap((id) => {
    const document = byId.get(id);
    return document ? [{ document, ticked: true }] : [];
  });
  const rest = attachable
    .filter((document) => !ticked.includes(document.id))
    .map((document) => ({ document, ticked: false }));
  return [...first, ...rest];
}

/** `ids` with the one at `from` moved to `to`; a move past either end changes nothing. */
export function moved(ids: readonly string[], from: number, to: number): string[] {
  if (from === to || to < 0 || to >= ids.length) return [...ids];
  const next = [...ids];
  const [id] = next.splice(from, 1);
  next.splice(to, 0, id);
  return next;
}

/** How a file goes in: its own pages, laid out by the converter, or an image on a page of its own. */
export function howAttachedOf(document: PersonDocument): string {
  const latest = document.versions[0];
  const version = `v${latest.versionNo}`;
  if (latest.contentType === "application/pdf") {
    return confidentialReportsWording.text("reportAttachments.itsOwnPages", {
      version,
    });
  }
  if (latest.contentType.startsWith("image/")) {
    return confidentialReportsWording.text("reportAttachments.theImageOnItsOwn", {
      version,
    });
  }
  return confidentialReportsWording.text("reportAttachments.itsOwnLayoutConverted", { version });
}

export function attachLineOf(count: number): string {
  return count > 0
    ? confidentialReportsWording.text("reportAttachments.addedAfterTheReportIn", { count: countOf(count, "document") })
    : confidentialReportsWording.text("reportAttachments.nothingAttachedThePdfIs");
}
