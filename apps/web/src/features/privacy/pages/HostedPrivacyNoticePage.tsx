import { useQuery } from "@tanstack/react-query";
import { useParams } from "react-router-dom";
import { Skeleton } from "../../../components/ui";
import { formatDate } from "../../../lib/datetime";
import { useAuth } from "../../auth/AuthProvider";
import * as privacyPageApi from "../api/privacyPageApi";
import { isMovedNotice, type HostedPrivacyNotice } from "../api/privacyPageApi";
import { hostedNoticeSections, noticeIntroOf, type NoticeSection } from "../lib/hostedNoticeCopy";
import { initialsOf, UNCAVA_NOTICE_LABEL } from "../lib/privacyPageCopy";

/**
 * Uncava's standard privacy notice in a firm's name (`/privacy-notice/:key`, `PrivacyNotice.dc.html`, V285). Public:
 * every email the firm sends links it, so it names no person. A firm that has since linked its own notice is pointed
 * to, so an old email's footer still lands somewhere true.
 */
export default function HostedPrivacyNoticePage() {
  const { key = "" } = useParams();
  // Asked once the boot-time session check has settled, as PrivacyLinkPage does: ending a missing session clears the
  // query cache and would strand a read already in flight.
  const { loading: checkingSession } = useAuth();
  const notice = useQuery({
    queryKey: privacyPageApi.HOSTED_NOTICE_KEY(key),
    queryFn: ({ signal }) => privacyPageApi.getHostedNotice(key, signal),
    retry: false,
    enabled: !checkingSession,
  });
  const firm = notice.data?.firmName ?? null;
  const isNotice = !!notice.data && !isMovedNotice(notice.data);
  return (
    <div className="min-h-screen bg-u-bg px-4 pb-8 pt-10 text-u-text">
      <div className="mx-auto w-full max-w-[680px]">
        {firm && (
          <div className="mb-4 flex items-center gap-3">
            <span className="grid size-10 flex-none place-items-center rounded-u-card border border-u-border bg-u-raised text-note font-bold text-u-text">
              {initialsOf(firm)}
            </span>
            <div className="min-w-0">
              <div className="text-body font-semibold">{firm}</div>
              <div className="font-mono text-meta text-u-text3">Privacy notice</div>
            </div>
          </div>
        )}
        <div className="rounded-u-modal border border-u-border-strong bg-u-surface p-7 shadow-u-e3 md:p-8">
          {notice.isPending ? (
            <Skeleton className="h-[480px] w-full" />
          ) : notice.isError ? (
            <Missing />
          ) : isMovedNotice(notice.data) ? (
            <Moved firm={notice.data.firmName} url={notice.data.replacedBy} />
          ) : (
            <Notice notice={notice.data} />
          )}
        </div>
        {isNotice && firm && (
          <p className="mx-1 mt-4 font-mono text-meta text-u-text3">
            {firm} provides this notice through Uncava, the recruitment software it uses.
            {notice.data?.uncavaNoticeUrl && (
              <>
                {" "}
                <a href={notice.data.uncavaNoticeUrl} target="_blank" rel="noreferrer" className="text-u-accent">
                  {UNCAVA_NOTICE_LABEL}
                </a>
                .
              </>
            )}
          </p>
        )}
      </div>
    </div>
  );
}

function Notice({ notice }: { notice: HostedPrivacyNotice }) {
  return (
    <article>
      <h1 className="m-0 text-title font-semibold">Privacy notice for candidates</h1>
      <p className="mt-2.5 text-body text-u-text2">{noticeIntroOf(notice)}</p>
      {hostedNoticeSections(notice).map((section) => (
        <Section key={section.id} section={section} contact={notice.privacyContactEmail} />
      ))}
      <div className="mt-7 border-t border-u-border pt-3 font-mono text-meta text-u-text3">
        Version {notice.edition} · Last updated {formatDate(notice.updatedOn, { dateFormat: "DD_MMM_YYYY" })}
      </div>
    </article>
  );
}

function Section({ section, contact }: { section: NoticeSection; contact: string | null }) {
  return (
    <section aria-labelledby={`notice-${section.id}`} className="mt-6">
      <h2 id={`notice-${section.id}`} className="m-0 text-body font-semibold text-u-text">
        {section.heading}
      </h2>
      {section.paragraphs.map((paragraph) => (
        <p key={paragraph} className="mt-2 text-body text-u-text2">
          <WithContact text={paragraph} contact={contact} />
        </p>
      ))}
      {section.bullets && (
        <ul className="mt-2 list-disc ps-5 text-body text-u-text2">
          {section.bullets.map((bullet) => (
            <li key={bullet} className="mt-1">
              {bullet}
            </li>
          ))}
        </ul>
      )}
      {section.after?.map((paragraph) => (
        <p key={paragraph} className="mt-2 text-body text-u-text2">
          <WithContact text={paragraph} contact={contact} />
        </p>
      ))}
    </section>
  );
}

/** The firm's privacy address, wherever the copy names it, as a link to write to. */
function WithContact({ text, contact }: { text: string; contact: string | null }) {
  if (!contact || !text.includes(contact)) return <>{text}</>;
  const [before, ...rest] = text.split(contact);
  return (
    <>
      {before}
      <a href={`mailto:${contact}`} className="text-u-accent">
        {contact}
      </a>
      {rest.join(contact)}
    </>
  );
}

function Moved({ firm, url }: { firm: string; url: string }) {
  return (
    <div>
      <h1 className="m-0 text-title font-semibold">This notice has moved</h1>
      <p className="mt-2 text-body text-u-text2">{firm} now publishes its privacy notice on its own website.</p>
      <a
        href={url}
        target="_blank"
        rel="noreferrer"
        className="mt-4 inline-block rounded-u-chip bg-u-accent-solid px-3.5 py-2 text-note font-semibold text-white hover:bg-u-accent-solid-hover"
      >
        Read {firm}&apos;s privacy notice
      </a>
    </div>
  );
}

function Missing() {
  return (
    <div role="alert">
      <h1 className="m-0 text-title font-semibold">This notice isn&apos;t available</h1>
      <p className="mt-2 text-body text-u-text2">
        The link may be wrong, or the notice may have moved. Reply to the email that sent you here and the firm will
        help.
      </p>
    </div>
  );
}
