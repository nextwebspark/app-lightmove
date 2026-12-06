import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { Button, Field, FormError, Input, useToast } from "../../../components/ui";
import { ApiRequestError } from "../../../lib/apiClient";
import { cn } from "../../../lib/cn";
import { formatInstantDate } from "../../../lib/datetime";
import { messageFor } from "../../../lib/errorCodes";
import * as candidatePrivacyApi from "../../candidates/api/candidatePrivacyApi";
import { settingsWording } from "../wording";

const HTTPS_LINK = /^https:\/\/\S+\.\S+/i;
const VERSION_MAX = 32;

/**
 * Candidate privacy's Notice versions (#1474, `SettingsDataRetention.dc.html`): the current version of the firm's
 * notice, the rest behind History, how many people were last told under an older one, and Publish a new version. Every
 * telling and every consent answer records the version in force, so a version name is never reused.
 */
export function NoticeVersionsBlock({ defaultUrl }: { defaultUrl: string }) {
  const queryClient = useQueryClient();
  const toast = useToast();
  const [publishing, setPublishing] = useState(false);
  const [showingHistory, setShowingHistory] = useState(false);
  const [version, setVersion] = useState("");
  const [noticeUrl, setNoticeUrl] = useState(defaultUrl);
  const [error, setError] = useState<string | null>(null);
  const versions = useQuery({
    queryKey: candidatePrivacyApi.NOTICE_VERSIONS_KEY,
    queryFn: ({ signal }) => candidatePrivacyApi.getNoticeVersions(signal),
  });
  const publish = useMutation({
    mutationFn: () => candidatePrivacyApi.publishNoticeVersion(version.trim(), noticeUrl.trim()),
    onSuccess: (next) => {
      queryClient.setQueryData(candidatePrivacyApi.NOTICE_VERSIONS_KEY, next);
      void queryClient.invalidateQueries({ queryKey: candidatePrivacyApi.CANDIDATE_PRIVACY_KEY, exact: true });
      setPublishing(false);
      setVersion("");
      toast.success(settingsWording.text("noticeVersionsBlock.noticePublishedRecordedInTheToast", {
        version: next.versions[0]?.version ?? "",
      }));
    },
    onError: (failure) =>
      setError(
        failure instanceof ApiRequestError && failure.fieldErrors.version
          ? failure.fieldErrors.version
          : messageFor(failure),
      ),
  });

  const invalid = !version.trim() || version.trim().length > VERSION_MAX || !HTTPS_LINK.test(noticeUrl.trim());
  const list = versions.data?.versions ?? [];
  const current = list.find((entry) => entry.current) ?? null;
  const older = versions.data?.toldUnderOlder ?? 0;

  return (
    <div className="mb-4" role="group" aria-label="Notice versions">
      <div className="flex flex-wrap items-center gap-2">
        <span className="text-note font-medium text-u-text2">Notice version</span>
        {versions.isError ? (
          <span className="text-note text-u-text3">{messageFor(versions.error)}</span>
        ) : current ? (
          <>
            <VersionTag version={current.version} current />
            <span className="font-mono text-meta text-u-text3">Current · published {formatInstantDate(current.publishedAt)}</span>
            {list.length > 1 && (
              <button
                type="button"
                aria-expanded={showingHistory}
                onClick={() => setShowingHistory((shown) => !shown)}
                className="text-meta font-medium text-u-accent hover:underline"
              >
                {showingHistory ? "Hide history" : `History (${list.length})`}
              </button>
            )}
          </>
        ) : versions.isSuccess ? (
          <span className="font-mono text-meta text-u-text3">None published yet</span>
        ) : null}
        {!publishing && (
          <Button variant="secondary" size="sm" className="ms-auto" onClick={() => setPublishing(true)}>
            Publish a new version
          </Button>
        )}
      </div>
      {showingHistory && (
        <ul className="mt-2 divide-y divide-u-border rounded-u-chip border border-u-border bg-u-surface px-3">
          {list.map((entry) => (
            <li key={entry.version} className="flex flex-wrap items-center gap-2 py-2">
              <VersionTag version={entry.version} current={entry.current} />
              <span className="min-w-0 flex-1 font-mono text-meta text-u-text3">
                {entry.current ? "Current" : "Replaced"} · published {formatInstantDate(entry.publishedAt)}
                {entry.publishedByName ? ` by ${entry.publishedByName}` : ""}
              </span>
            </li>
          ))}
        </ul>
      )}
      {older > 0 && (
        <p className="mt-1.5 font-mono text-meta text-u-text3">
          {older === 1
            ? settingsWording.text("noticeVersionsBlock.onePersonWasToldUnderAnOlder")
            : settingsWording.text("noticeVersionsBlock.peopleWereToldUnderAnOlder", { older })}
        </p>
      )}
      {publishing && (
        <div className="mt-2 rounded-u-chip border border-u-border bg-u-surface p-3">
          <FormError message={error} />
          <div className="grid gap-x-3 md:grid-cols-2">
            <Field label="Version">
              <Input
                value={version}
                maxLength={VERSION_MAX}
                placeholder="2026-12"
                onChange={(event) => {
                  setVersion(event.target.value);
                  setError(null);
                }}
              />
            </Field>
            <Field label="Link to this version">
              <Input
                type="url"
                value={noticeUrl}
                maxLength={2048}
                placeholder="https://yourfirm.com/privacy"
                onChange={(event) => setNoticeUrl(event.target.value)}
              />
            </Field>
          </div>
          <p className="mb-3 font-mono text-meta text-u-text3">
            {settingsWording.text("noticeVersionsBlock.aNameCantBeReused")}
          </p>
          <div className="flex justify-end gap-2">
            <Button variant="secondary" size="sm" onClick={() => setPublishing(false)}>
              Cancel
            </Button>
            <Button size="sm" loading={publish.isPending} disabled={invalid} onClick={() => publish.mutate()}>
              Publish version
            </Button>
          </div>
        </div>
      )}
    </div>
  );
}

function VersionTag({ version, current }: { version: string; current: boolean }) {
  return (
    <span
      className={cn(
        "type-tag rounded px-1.5 py-0.5",
        current ? "bg-u-direct-tint text-u-direct" : "bg-u-border text-u-text3",
      )}
    >
      {version}
    </span>
  );
}
