import type { AnyExtension, Editor, JSONContent } from "@tiptap/core";
import { lazy, Suspense, type MutableRefObject, type ReactNode } from "react";
import { cn } from "../../../lib/cn";
import type { TeammateOption } from "../../tasks/lib/team";
import type { NoteFormat } from "../lib/noteFormat";

const RichNoteEditor = lazy(() => import("./RichNoteEditor"));

/**
 * An editor that takes pictures — a Custom signature's — uploads each one chosen, pasted or dropped, and keeps the
 * address the server answers. Off everywhere else: a note or an email keeps no picture.
 */
export interface NotePictures {
  upload: (file: File) => Promise<{ src: string }>;
  /** The most it keeps; one more is refused through `onLimit`. */
  max: number;
  onLimit: () => void;
  onError: (error: unknown) => void;
}

/** One of a person's documents a note's evidence was filed as, and where its content is served. */
export interface NoteEvidenceFile {
  documentId: string;
  /** The person's document content route (`evidenceContentPathOf`); a picture asks it for a preview. */
  src: string;
  name: string;
  size: number;
  contentType: string;
}

/**
 * An editor whose note proves a consent answer: pictures pasted, dropped or inserted, and files attached, each filed
 * among the person's documents as consent evidence and kept by its private address. Off everywhere else.
 */
export interface NoteEvidence {
  upload: (file: File) => Promise<NoteEvidenceFile>;
  /** The most it keeps, pictures and files together; one more is refused through `onLimit`. */
  max: number;
  onLimit: () => void;
  onError: (error: unknown) => void;
  /** The file picker's filter for Attach file; the server reads the bytes and decides. */
  accept?: string;
  /** The documents the note holds, each time they change. */
  onDocumentsChange?: (documentIds: string[]) => void;
}

/** What a control outside the editor may do to it. */
export interface NoteEditorHandle {
  /** Puts text at the cursor as typed, or at the end where the editor was never focused. */
  insertText: (text: string) => void;
  /** Puts a document's blocks (`parseNoteMarkdown`, `plainNoteDoc`) at the cursor, the same way. */
  insertDoc: (doc: JSONContent) => void;
  /** The editor itself, for a surface that works on its words in ways of its own, such as filling a variable in. */
  editor: Editor;
}

export interface NoteEditorProps {
  /** The stored body; the editor writes Markdown back through `onChange`. */
  value: string;
  /** How `value` was stored: a plain note opens as its own lines, nothing in it read as markup. */
  format: NoteFormat;
  onChange: (body: string) => void;
  /** The position's team for @mentions; null where a note mentions nobody (one about no position). */
  teammates: readonly TeammateOption[] | null;
  ariaLabel: string;
  placeholder?: string;
  /** ⌘/Ctrl+Enter, and the larger view's own button. */
  onSubmit?: () => void;
  submitLabel?: string;
  canSubmit?: boolean;
  /** The larger view's title. */
  expandTitle?: string;
  variant?: "note" | "field";
  /** Room for a call's worth of words before it scrolls, where the composer is the whole dialog. */
  roomy?: boolean;
  autoFocus?: boolean;
  /** Above the editor wherever it is — the kind of note — so the larger view is the same composer, only larger. */
  header?: ReactNode;
  /** Under the editor wherever it is — who reads it, and the composer's own save — in the larger view its footer. */
  footer?: ReactNode;
  /**
   * The composer is a dialog already: it fills it — the header and footer pinned, only the words scrolling — and
   * Expand grows that dialog through `onExpandChange` rather than opening a second, larger one over it.
   */
  fillsDialog?: boolean;
  onExpandChange?: (expanded: boolean) => void;
  /** Filling a dialog that opens already expanded, so Expand's control reads as Collapse from the start. */
  startsExpanded?: boolean;
  /** Set while the editor is loaded, for a bar outside it — the Insert variables — that types into it. */
  editorRef?: MutableRefObject<NoteEditorHandle | null>;
  /** Fixed for the editor's life: it decides the schema the stored Markdown is read with. */
  pictures?: NotePictures;
  /** Fixed for the editor's life, as `pictures` is, and never beside it. */
  evidence?: NoteEvidence;
  /** Behaviour a surface adds to the editor, such as the composer's variable chips. Fixed for the editor's life. */
  extraExtensions?: AnyExtension[];
}

/** The note editor, loaded on first use so a page that never writes a note never downloads it. */
export function NoteEditor(props: NoteEditorProps) {
  if (props.fillsDialog) {
    // Header and footer stay outside the lazy boundary: a Subject typed while the editor loads keeps its focus.
    return (
      <div className="flex min-h-fit flex-1 flex-col">
        {props.header !== undefined && <div className="flex-none">{props.header}</div>}
        {/* A floor, not min-h-0: on a short window the box was squeezed below its toolbar and the words spilled out
            over the signature under it. Below the floor the dialog's body scrolls instead. Size containment: long
            words grew the box past the dialog's fixed height and the whole dialog scrolled, its actions out of reach. */}
        <div className={cn("flex min-h-44 flex-1 flex-col [contain:size]", props.header !== undefined && "mt-3")}>
          <Suspense fallback={<div aria-busy="true" className="min-h-32 flex-1" />}>
            <RichNoteEditor {...props} header={undefined} footer={undefined} />
          </Suspense>
        </div>
        {/* `contents`: the footer's own children are this column's, so one of them can stick to the dialog's foot. */}
        {props.footer && (
          <>
            <div aria-hidden className="h-3 flex-none" />
            <div className="contents">{props.footer}</div>
          </>
        )}
      </div>
    );
  }
  return (
    <Suspense
      fallback={
        <>
          {props.header}
          <div aria-busy="true" className={props.roomy ? "min-h-48" : props.variant === "field" ? "min-h-28" : "min-h-20"} />
          {props.footer && <div className="mt-2">{props.footer}</div>}
        </>
      }
    >
      <RichNoteEditor {...props} />
    </Suspense>
  );
}
