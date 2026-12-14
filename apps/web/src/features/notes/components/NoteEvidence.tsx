import { useQuery } from "@tanstack/react-query";
import { useEffect, useState, type KeyboardEvent } from "react";
import { Icon, ICONS } from "../../../components/layout/Icon";
import { useToast } from "../../../components/ui";
import { cn } from "../../../lib/cn";
import { messageFor } from "../../../lib/errorCodes";
import { saveBlob } from "../../../lib/saveBlob";
import { EVIDENCE_FILE_CLASS, EVIDENCE_PICTURE_CLASS, isEvidencePictureSrc, loadEvidence } from "../lib/noteEvidence";

/** One version of one document never changes, so a picture is read once while it is on screen. */
const NOTE_EVIDENCE_KEY = (src: string) => ["note-evidence", src] as const;

/**
 * A note's evidence picture, fetched with the session's bearer and drawn from an object URL, revoked when it leaves
 * the screen or changes.
 */
export function EvidencePicture({ src, alt }: { src: string; alt: string }) {
  const content = useQuery({
    queryKey: NOTE_EVIDENCE_KEY(src),
    queryFn: ({ signal }) => loadEvidence(src, signal),
    enabled: isEvidencePictureSrc(src),
    staleTime: Infinity,
    retry: false,
  });
  const blob = content.data ?? null;
  const [url, setUrl] = useState<string | null>(null);
  useEffect(() => {
    if (!blob) {
      setUrl(null);
      return;
    }
    const next = URL.createObjectURL(blob);
    setUrl(next);
    return () => URL.revokeObjectURL(next);
  }, [blob]);

  if (!isEvidencePictureSrc(src)) return null;
  if (content.isError) {
    return (
      <span title={alt || undefined} className={cn(EVIDENCE_FILE_CLASS, "text-u-text3")}>
        Picture unavailable
      </span>
    );
  }
  if (!url) {
    return <span aria-busy="true" className="me-2 mb-1.5 inline-block h-24 w-32 rounded-u-chip bg-u-raised align-middle" />;
  }
  return <img src={url} alt={alt} className={EVIDENCE_PICTURE_CLASS} />;
}

/**
 * A note's evidence file as a chip that downloads it through the session. A span acting as a button, not a button: a
 * note's preview can sit inside a card that is itself one.
 */
export function EvidenceFileChip({ href, name }: { href: string; name: string }) {
  const toast = useToast();
  const [busy, setBusy] = useState(false);
  const download = async () => {
    if (busy) return;
    setBusy(true);
    try {
      saveBlob(await loadEvidence(href), name || "Evidence");
    } catch (error) {
      toast.error(messageFor(error));
    } finally {
      setBusy(false);
    }
  };
  const handleKeyDown = (event: KeyboardEvent<HTMLSpanElement>) => {
    if (event.key !== "Enter" && event.key !== " ") return;
    event.preventDefault();
    void download();
  };
  return (
    <span
      role="button"
      tabIndex={0}
      aria-disabled={busy || undefined}
      title={`Download ${name}`}
      onClick={() => void download()}
      onKeyDown={handleKeyDown}
      className={cn(EVIDENCE_FILE_CLASS, "cursor-pointer hover:border-u-border-strong hover:text-u-text")}
    >
      <Icon d={ICONS.paperclip} size={12} />
      <span className="truncate">{name}</span>
    </span>
  );
}
