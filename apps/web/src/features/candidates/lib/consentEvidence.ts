import { ApiRequestError } from "../../../lib/apiClient";
import type { NoteEvidenceFile } from "../../notes/components/NoteEditor";
import { evidenceContentPathOf } from "../../notes/lib/noteEvidence";
import * as documentsApi from "../api/documentsApi";
import type { PersonDocument, PersonDocumentVersion } from "../api/types";

/** As many as the server takes with one answer (`documentIds`, V280). */
export const MAX_CONSENT_EVIDENCE = 10;

/**
 * Files each picture or file a consent answer's note takes among the person's documents, as consent evidence and
 * never as the next version of another. The same bytes sent again are refused as a duplicate: where they are consent
 * evidence already, filed here or with an earlier answer, that document comes back rather than failing.
 */
export function consentEvidenceUploader(personId: string): (file: File) => Promise<NoteEvidenceFile> {
  const filed = new Map<string, NoteEvidenceFile>();
  const scope = { kind: "person", personId } as const;
  return async (file) => {
    try {
      const { document } = await documentsApi.uploadDocument(scope, file, {
        category: "consent_evidence",
        asNewDocument: true,
      });
      const evidence = evidenceOf(personId, document, document.versions[0]);
      filed.set(document.id, evidence);
      return evidence;
    } catch (error) {
      const duplicate =
        error instanceof ApiRequestError && error.code === "PERSON_DOCUMENT_DUPLICATE" ? error.problem.duplicateOf : null;
      if (!duplicate) throw error;
      const again = filed.get(duplicate.documentId) ?? (await alreadyFiled(personId, duplicate));
      if (!again) throw error;
      filed.set(duplicate.documentId, again);
      return again;
    }
  };
}

/** One of the person's consent evidence documents the duplicate names; another kind of document cannot prove an answer. */
async function alreadyFiled(
  personId: string,
  duplicate: { documentId: string; versionNo?: number | null },
): Promise<NoteEvidenceFile | null> {
  const documents = await documentsApi.listDocuments({ kind: "person", personId });
  const document = documents.find((each) => each.id === duplicate.documentId && each.category === "consent_evidence");
  const version =
    document?.versions.find((each) => each.versionNo === duplicate.versionNo) ?? document?.versions[0] ?? null;
  return document && version ? evidenceOf(personId, document, version) : null;
}

function evidenceOf(personId: string, document: PersonDocument, version: PersonDocumentVersion): NoteEvidenceFile {
  return {
    documentId: document.id,
    src: evidenceContentPathOf(personId, document.id, version.id),
    name: version.fileName,
    size: version.sizeBytes,
    contentType: version.contentType,
  };
}
