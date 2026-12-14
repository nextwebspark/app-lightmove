import { Extension, type Editor } from "@tiptap/core";
import type { MentionNodeAttrs } from "@tiptap/extension-mention";
import { Placeholder } from "@tiptap/extensions";
import { Selection } from "@tiptap/pm/state";
import { EditorContent, useEditor, useEditorState } from "@tiptap/react";
import type { SuggestionKeyDownProps, SuggestionProps } from "@tiptap/suggestion";
import { useEffect, useMemo, useRef, useState, type FormEvent, type MouseEvent } from "react";
import { Button, Modal } from "../../../components/ui";
import { cn } from "../../../lib/cn";
import { isPressOnEmptySpace } from "../../../lib/focusFieldWithin";
import { MentionChip } from "../../tasks/components/NoteBody";
import { mentionKey, type Mention } from "../../tasks/lib/mentions";
import { evidenceCountOf, evidenceDocumentIdsIn, evidencePictureSrcOf, holdsEvidence } from "../lib/noteEvidence";
import { isSafeHref, mentionOf, noteDocOf, noteExtensions, serializeNoteDoc, TEAM_MENTION_ID } from "../lib/noteMarkdown";
import { NOTE_PROSE } from "../lib/noteProse";
import type { NoteEditorProps, NoteEvidenceFile } from "./NoteEditor";
import { MentionPickerList, mentionOptionsFor, type MentionPickerOption } from "./MentionPickerList";
import { NoteToolbar } from "./NoteToolbar";
import { notesWording } from "../wording";

interface Picker {
  options: MentionPickerOption[];
  active: number;
  pick: (attrs: MentionNodeAttrs) => void;
  /** Where the `@` being typed is on screen, when the editor can say. */
  caret: (() => DOMRect | null) | null;
}

/**
 * A note typed with formatting (bold, lists, a checklist, links, @mentions) and kept as Markdown. The same composer —
 * the editor with its `header` and `footer` — opens in a larger view on Expand, moved rather than copied, so the
 * words, the undo history, the kind, who reads it and the save all go with it. A save that empties it closes the view.
 */
export default function RichNoteEditor({
  value,
  format,
  onChange,
  teammates,
  ariaLabel,
  placeholder,
  onSubmit,
  submitLabel = "Save",
  canSubmit = true,
  expandTitle = "Note",
  variant = "note",
  roomy = false,
  autoFocus = false,
  header,
  footer,
  fillsDialog = false,
  onExpandChange,
  startsExpanded = false,
  editorRef,
  pictures,
  evidence,
  extraExtensions,
}: NoteEditorProps) {
  const [picker, setPicker] = useState<Picker | null>(null);
  const [uploadingCount, setUploadingCount] = useState(0);
  const pictureInput = useRef<HTMLInputElement>(null);
  const fileInput = useRef<HTMLInputElement>(null);
  const uploadingRef = useRef(0);
  const editorInstance = useRef<Editor | null>(null);
  const picturesRef = useRef(pictures);
  const evidenceRef = useRef(evidence);
  const evidencePreviews = useRef(new Map<string, Blob>());
  const reportedEvidence = useRef("");
  // The schema is fixed when the editor is built: a stored picture must be read with the node that keeps it. A note
  // already holding evidence keeps it through an edit, even where nothing new may be attached.
  const schema = useMemo(
    () => ({
      pictures: pictures !== undefined,
      evidence: pictures === undefined && (evidence !== undefined || (format === "markdown" && holdsEvidence(value))),
    }),
    [], // eslint-disable-line react-hooks/exhaustive-deps
  );
  const [expanded, setExpanded] = useState(startsExpanded);
  const [linkOpen, setLinkOpen] = useState(false);
  const pickerRef = useRef<Picker | null>(null);
  const surfaceRef = useRef<HTMLDivElement>(null);
  const teammatesRef = useRef(teammates);
  const onChangeRef = useRef(onChange);
  const onSubmitRef = useRef(onSubmit);
  const canSubmitRef = useRef(canSubmit);
  const lastEmitted = useRef(value);
  const wasFocused = useRef(false);
  useEffect(() => {
    teammatesRef.current = teammates;
    picturesRef.current = pictures;
    evidenceRef.current = evidence;
    onChangeRef.current = onChange;
    onSubmitRef.current = onSubmit;
    canSubmitRef.current = canSubmit;
  });

  const toggleExpanded = () => {
    setExpanded(!expanded);
    onExpandChange?.(!expanded);
  };

  const showPicker = (next: Picker | null) => {
    pickerRef.current = next;
    setPicker(next);
  };

  const extensions = useMemo(
    () => [
      ...noteExtensions(
        {
          suggestion: {
            char: "@",
            allow: () => teammatesRef.current !== null,
            items: ({ query }) => mentionOptionsFor(teammatesRef.current ?? [], query),
            render: () => ({
              onStart: (props: SuggestionProps<MentionPickerOption, MentionNodeAttrs>) =>
                showPicker({ options: props.items, active: 0, pick: props.command, caret: props.clientRect ?? null }),
              onUpdate: (props: SuggestionProps<MentionPickerOption, MentionNodeAttrs>) =>
                showPicker({ options: props.items, active: 0, pick: props.command, caret: props.clientRect ?? null }),
              onKeyDown: ({ event }: SuggestionKeyDownProps) => handlePickerKey(event),
              onExit: () => showPicker(null),
            }),
          },
        },
        { ...schema, evidencePreviews: evidencePreviews.current },
      ),
      ...(extraExtensions ?? []),
      Placeholder.configure({ placeholder: placeholder ?? "" }),
      Extension.create({
        name: "noteShortcuts",
        addKeyboardShortcuts: () => ({
          "Mod-Enter": () => {
            if (onSubmitRef.current && canSubmitRef.current) {
              // Filling a dialog, the size is the dialog's: it closes on a save, and stays as it was on a refusal.
              if (!fillsDialog) setExpanded(false);
              onSubmitRef.current();
            }
            return true;
          },
          "Mod-k": () => {
            setLinkOpen(true);
            return true;
          },
        }),
      }),
    ],
    // The editor is built once; what changes later is read through the refs above.
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [],
  );

  const editor = useEditor({
    extensions,
    content: noteDocOf(value, format, schema),
    autofocus: autoFocus ? "end" : false,
    editorProps: {
      // Word, Outlook and web pages put words beside a picture on the clipboard: the picture goes up, and the words
      // are still pasted (an <img> among them that is not ours is dropped by the picture node).
      handlePaste: (_view, event) => takeFiles(event.clipboardData?.files) && !hasWords(event.clipboardData),
      handleDrop: (_view, event) => takeFiles((event as DragEvent).dataTransfer?.files),
      attributes: {
        role: "textbox",
        "aria-multiline": "true",
        "aria-label": ariaLabel,
        class: surfaceClassOf(variant, roomy, expanded, fillsDialog),
      },
    },
    onUpdate: ({ editor: changed }) => {
      const body = serializeNoteDoc(changed.getJSON(), schema);
      lastEmitted.current = body;
      onChangeRef.current(body);
      reportEvidence(changed);
    },
    onFocus: () => {
      wasFocused.current = true;
    },
  });

  useEffect(() => {
    editorInstance.current = editor;
  }, [editor]);

  useEffect(() => {
    if (!editorRef) return;
    const at = () => editor?.chain().focus(wasFocused.current ? undefined : "end");
    editorRef.current = editor
      ? {
          insertText: (text) => at()?.insertContent({ type: "text", text }).run(),
          insertDoc: (doc) => at()?.insertContent(doc.content ?? []).run(),
          editor,
        }
      : null;
    return () => {
      editorRef.current = null;
    };
  }, [editor, editorRef]);

  useEffect(() => {
    if (!editor || value === lastEmitted.current) return;
    lastEmitted.current = value;
    editor.commands.setContent(noteDocOf(value, format, schema), { emitUpdate: false });
    if (value === "" && !fillsDialog) setExpanded(false);
  }, [editor, value, format, fillsDialog, schema]);

  useEffect(() => {
    editor?.setOptions({
      editorProps: {
        attributes: {
          role: "textbox",
          "aria-multiline": "true",
          "aria-label": ariaLabel,
          class: surfaceClassOf(variant, roomy, expanded, fillsDialog),
        },
      },
    });
  }, [editor, ariaLabel, variant, roomy, expanded, fillsDialog]);

  const mentioned = useEditorState({
    editor,
    selector: ({ editor: current }) => (current ? mentionsOf(current) : []),
    equalityFn: (a, b) => (a ?? []).map(mentionKey).join() === (b ?? []).map(mentionKey).join(),
  });

  /**
   * Pasted or dropped files that are pictures go up and in; anything else is left to the editor. Where the note is
   * evidence, any other file goes up too, as an attachment.
   */
  function takeFiles(files: FileList | null | undefined): boolean {
    const all = Array.from(files ?? []);
    if (evidenceRef.current && all.length > 0) {
      void insertEvidence(all, "either");
      return true;
    }
    const chosen = all.filter((file) => PICTURE_TYPES.includes(file.type));
    if (!picturesRef.current || chosen.length === 0) return false;
    void insertPictures(chosen);
    return true;
  }

  function startUpload() {
    uploadingRef.current += 1;
    setUploadingCount(uploadingRef.current);
  }

  function endUpload() {
    uploadingRef.current -= 1;
    setUploadingCount(uploadingRef.current);
  }

  /**
   * Each file is filed once, as it arrives: the note keeps its address, so saving again never files it a second time.
   * A picture goes in at the caret; any other file joins the row of files under the words.
   */
  async function insertEvidence(files: File[], as: "picture" | "file" | "either") {
    const offered = evidenceRef.current;
    const target = editorInstance.current;
    if (!offered || !target) return;
    for (const file of files) {
      if (evidenceCountOf(target.state.doc) + uploadingRef.current >= offered.max) {
        offered.onLimit();
        return;
      }
      startUpload();
      try {
        const filed = await offered.upload(file);
        const asPicture = as === "picture" || (as === "either" && PICTURE_TYPES.includes(file.type));
        if (asPicture) {
          const src = evidencePictureSrcOf(filed.src);
          evidencePreviews.current.set(src, file);
          target.chain().focus().insertContent({ type: "evidencePicture", attrs: { src, alt: filed.name } }).run();
        } else {
          appendEvidenceFile(target, filed);
        }
      } catch (error) {
        offered.onError(error);
      } finally {
        endUpload();
      }
    }
  }

  function reportEvidence(changed: Editor) {
    const report = evidenceRef.current?.onDocumentsChange;
    if (!report) return;
    const documentIds = evidenceDocumentIdsIn(changed.state.doc);
    if (documentIds.join() === reportedEvidence.current) return;
    reportedEvidence.current = documentIds.join();
    report(documentIds);
  }

  // Read through a ref: the paste and drop handlers were built with the editor, before it existed.
  async function insertPictures(files: File[]) {
    const offered = picturesRef.current;
    const target = editorInstance.current;
    if (!offered || !target) return;
    for (const file of files) {
      if (picturesIn(target) + uploadingRef.current >= offered.max) {
        offered.onLimit();
        return;
      }
      startUpload();
      try {
        const { src } = await offered.upload(file);
        target.chain().focus().insertContent({ type: "image", attrs: { src, alt: "" } }).run();
      } catch (error) {
        offered.onError(error);
      } finally {
        endUpload();
      }
    }
  }

  function handlePickerKey(event: KeyboardEvent): boolean {
    const open = pickerRef.current;
    if (!open) return false;
    if (event.key === "Escape") {
      // The picker is the topmost thing Escape may close: the Expand dialog behind it must stay open.
      event.stopPropagation();
      showPicker(null);
      return true;
    }
    if (open.options.length === 0) return false;
    if (event.key === "ArrowDown" || event.key === "ArrowUp") {
      const step = event.key === "ArrowDown" ? 1 : -1;
      showPicker({ ...open, active: (open.active + step + open.options.length) % open.options.length });
      return true;
    }
    if (event.key === "Enter" || event.key === "Tab") {
      pickMention(open.options[Math.min(open.active, open.options.length - 1)].mention);
      return true;
    }
    return false;
  }

  function pickMention(mention: Mention) {
    pickerRef.current?.pick(
      mention.kind === "team" ? { id: TEAM_MENTION_ID, label: "team" } : { id: mention.userId, label: mention.name },
    );
    showPicker(null);
  }

  const startMention = () => {
    if (!editor) return;
    const before = editor.state.doc.textBetween(Math.max(0, editor.state.selection.from - 1), editor.state.selection.from);
    editor.chain().focus().insertContent(before === "" || /\s/.test(before) ? "@" : " @").run();
  };

  const removeMention = (mention: Mention) => {
    if (!editor) return;
    const key = mentionKey(mention);
    const ranges: Array<{ from: number; to: number }> = [];
    editor.state.doc.descendants((node, pos) => {
      if (node.type.name === "mention" && mentionKey(mentionOf(node.attrs.id, node.attrs.label)) === key) {
        ranges.push({ from: pos, to: pos + node.nodeSize });
      }
    });
    const transaction = editor.state.tr;
    ranges.reverse().forEach((range) => transaction.delete(range.from, range.to));
    editor.view.dispatch(transaction);
  };

  const avatarOf = (mention: Mention) =>
    mention.kind === "user"
      ? (teammates?.find((teammate) => teammate.userId === mention.userId)?.avatarUrl ?? null)
      : null;

  // The box is taller than the words in it: a press on its empty part, its padding or the toolbar's gap landed outside
  // the editor and left the caret nowhere — the composer read as locked. The link row's form keeps its own presses.
  const focusEditorAtEnd = (event: MouseEvent<HTMLDivElement>) => {
    if (!editor || !isPressOnEmptySpace(event, "form")) return;
    event.preventDefault();
    // Focused now rather than through `focus()`, which waits a frame: a key pressed straight after was lost.
    editor.view.dispatch(editor.state.tr.setSelection(Selection.atEnd(editor.state.doc)));
    editor.view.focus();
  };

  // The larger view, and a composer that is a whole dialog, write in a field of their own under a toolbar band.
  const isFramed = expanded || roomy || fillsDialog;
  const surface = (
    <div
      ref={surfaceRef}
      onMouseDown={focusEditorAtEnd}
      className={cn(
        "relative",
        fillsDialog && "flex min-h-0 flex-1 flex-col",
        isFramed &&
          "rounded-lg border border-u-border bg-u-surface shadow-u-e1 transition hover:border-u-border-strong focus-within:border-u-accent focus-within:shadow-none",
      )}
    >
      <div className={cn("flex-none", isFramed && "rounded-t-lg border-b border-u-border px-1.5 py-1")}>
        <NoteToolbar
          editor={editor}
          mentionsOffered={teammates !== null}
          pickerOpen={picker !== null}
          onMention={startMention}
          onLink={() => setLinkOpen((open) => !open)}
          expanded={expanded}
          onExpand={toggleExpanded}
          onPicture={pictures || evidence ? () => pictureInput.current?.click() : undefined}
          onAttachFile={evidence ? () => fileInput.current?.click() : undefined}
        />
        {(pictures || evidence) && (
          <input
            ref={pictureInput}
            type="file"
            accept={PICTURE_TYPES.join(",")}
            multiple
            hidden
            aria-label="Picture to insert"
            onChange={(event) => {
              const files = Array.from(event.target.files ?? []);
              event.target.value = "";
              void (evidence ? insertEvidence(files, "picture") : insertPictures(files));
            }}
          />
        )}
        {evidence && (
          <input
            ref={fileInput}
            type="file"
            accept={evidence.accept}
            multiple
            hidden
            aria-label="File to attach"
            onChange={(event) => {
              const files = Array.from(event.target.files ?? []);
              event.target.value = "";
              void insertEvidence(files, "file");
            }}
          />
        )}
        {uploadingCount > 0 && (
          <p aria-live="polite" className="mt-1 text-meta text-u-text3">
            {evidence
              ? `Uploading ${uploadingCount === 1 ? "file" : `${uploadingCount} files`}…`
              : `Uploading ${uploadingCount === 1 ? "picture" : `${uploadingCount} pictures`}…`}
          </p>
        )}
        {linkOpen && editor && <LinkRow editor={editor} onClose={() => setLinkOpen(false)} />}
      </div>
      <EditorContent
        editor={editor}
        className={cn(
          isFramed ? "cursor-text px-4 py-3" : "mt-1.5",
          // No floor of its own: a minimum here outgrew a box squeezed to its parent's floor, and spilled past it.
          fillsDialog && "min-h-0 flex-1 overflow-y-auto",
        )}
      />
      {teammates !== null && picker && (
        <MentionPickerList
          anchor={() => picker.caret?.() ?? surfaceRef.current?.getBoundingClientRect() ?? null}
          options={picker.options}
          active={picker.active}
          teammates={teammates}
          onActive={(index) => showPicker({ ...picker, active: index })}
          onPick={pickMention}
        />
      )}
      {mentioned && mentioned.length > 0 && (
        <div
          className={cn(
            "mt-2 flex flex-none flex-wrap items-center gap-1.5 border-t border-u-border pt-2",
            isFramed && "mx-4 mb-3",
          )}
        >
          <span className="text-meta text-u-text3">Notifies</span>
          {mentioned.map((mention) => (
            <MentionChip
              key={mentionKey(mention)}
              mention={mention}
              avatarUrl={avatarOf(mention)}
              onRemove={() => removeMention(mention)}
            />
          ))}
        </div>
      )}
    </div>
  );

  const composer = (
    <>
      {header}
      <div className={cn(header !== undefined && "mt-2")}>{surface}</div>
    </>
  );

  // Filling a dialog, `NoteEditor` lays out what sits above and below the words; only the words scroll.
  if (fillsDialog) return surface;
  if (!expanded) {
    return (
      <>
        {composer}
        {footer && <div className="mt-2">{footer}</div>}
      </>
    );
  }
  return (
    <>
      <p className="rounded-u-control border border-dashed border-u-border px-3 py-2 text-note text-u-text3">
        {notesWording.text("richNoteEditor.editingInTheLargerView")}
      </p>
      <Modal
        open
        onClose={() => setExpanded(false)}
        title={expandTitle}
        className="md:w-[880px]"
        footer={
          footer ? (
            <div className="w-full">{footer}</div>
          ) : onSubmit ? (
            <Button
              type="button"
              size="md"
              disabled={!canSubmit}
              onClick={() => {
                setExpanded(false);
                onSubmit();
              }}
            >
              {submitLabel}
            </Button>
          ) : undefined
        }
      >
        {composer}
      </Modal>
    </>
  );
}

function surfaceClassOf(
  variant: NoteEditorProps["variant"],
  roomy: boolean,
  expanded: boolean,
  fillsDialog: boolean,
): string {
  if (fillsDialog) return cn(NOTE_PROSE, "min-h-full outline-none");
  return cn(
    NOTE_PROSE,
    "outline-none",
    expanded ? "min-h-[50vh]" : roomy ? "min-h-40" : variant === "note" ? "min-h-14" : "min-h-20",
    // Inline, a long note scrolls inside its editor rather than stretching the drawer; Expand is the room to grow.
    !expanded && "max-h-[45vh] overflow-y-auto",
  );
}

/** What the server keeps; anything else would be refused after the upload, with a vaguer word. */
const PICTURE_TYPES = ["image/png", "image/jpeg"];

function hasWords(clipboard: DataTransfer | null): boolean {
  return !!clipboard && (clipboard.types.includes("text/html") || clipboard.types.includes("text/plain"));
}

/** A file goes under the words: into the row of files ending the note, or a new row there, the caret left alone. */
function appendEvidenceFile(editor: Editor, filed: NoteEvidenceFile) {
  const file = { type: "evidenceFile", attrs: { href: filed.src, name: filed.name } };
  const { doc } = editor.state;
  const last = doc.lastChild;
  let filesOnly = last?.type.name === "paragraph" && last.childCount > 0;
  last?.forEach((child) => {
    if (child.type.name !== "evidenceFile") filesOnly = false;
  });
  if (filesOnly) {
    editor.chain().insertContentAt(doc.content.size - 1, file, { updateSelection: false }).run();
  } else {
    editor
      .chain()
      .insertContentAt(doc.content.size, { type: "paragraph", content: [file] }, { updateSelection: false })
      .run();
  }
}

function picturesIn(editor: Editor): number {
  let count = 0;
  editor.state.doc.descendants((node) => {
    if (node.type.name === "image") count += 1;
  });
  return count;
}

function mentionsOf(editor: Editor): Mention[] {
  const found = new Map<string, Mention>();
  editor.state.doc.descendants((node) => {
    if (node.type.name !== "mention") return;
    const mention = mentionOf(node.attrs.id, node.attrs.label);
    if (!found.has(mentionKey(mention))) found.set(mentionKey(mention), mention);
  });
  return [...found.values()];
}

/** The link under the selection, set or taken off; only http, https and mailto are kept. */
function LinkRow({ editor, onClose }: { editor: Editor; onClose: () => void }) {
  const current = editor.getAttributes("link").href as string | undefined;
  const [href, setHref] = useState(current ?? "");
  const input = useRef<HTMLInputElement>(null);
  useEffect(() => input.current?.focus(), []);
  const withScheme = /^[a-z][a-z0-9+.-]*:/i.test(href.trim()) ? href.trim() : `https://${href.trim()}`;
  const valid = href.trim() !== "" && isSafeHref(withScheme);

  const handleSubmit = (event: FormEvent) => {
    event.preventDefault();
    // React bubbles a submit through the tree and through portals: a form around the editor must not save with it.
    event.stopPropagation();
    if (!valid) return;
    editor.chain().focus().extendMarkRange("link").setLink({ href: withScheme }).run();
    onClose();
  };

  return (
    <form onSubmit={handleSubmit} className="mt-1.5 flex items-center gap-2">
      <input
        ref={input}
        value={href}
        onChange={(event) => setHref(event.target.value)}
        onKeyDown={(event) => {
          if (event.key === "Escape") {
            event.stopPropagation();
            onClose();
            editor.commands.focus();
          }
        }}
        aria-label="Link address"
        placeholder="https://"
        className="min-w-0 flex-1 rounded-u-control border border-u-border bg-u-surface px-2 py-1 text-note text-u-text outline-none focus:border-u-accent"
      />
      <Button type="submit" size="xs" disabled={!valid}>
        Apply
      </Button>
      {current && (
        <Button
          type="button"
          size="xs"
          variant="secondary"
          onClick={() => {
            editor.chain().focus().extendMarkRange("link").unsetLink().run();
            onClose();
          }}
        >
          Remove link
        </Button>
      )}
    </form>
  );
}
