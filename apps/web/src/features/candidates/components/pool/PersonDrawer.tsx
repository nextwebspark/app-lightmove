import { useMutation, useQuery } from "@tanstack/react-query";
import { useCallback, useState } from "react";
import { Icon, ICONS } from "../../../../components/layout/Icon";
import { Drawer, DrawerFooter } from "../../../../components/ui/Drawer";
import { PanelCloseButton } from "../../../../components/ui/PanelCloseButton";
import { Button, DrawerSkeleton, Select, useToast } from "../../../../components/ui";
import { tabPanelProps } from "../../../../components/ui/tabPanelProps";
import { cn } from "../../../../lib/cn";
import { messageFor } from "../../../../lib/errorCodes";
import * as poolApi from "../../api/poolApi";
import type { CandidatePrivacySettings } from "../../api/candidatePrivacyApi";
import type { DocumentScope } from "../../api/documentsApi";
import type { PersonDocument, PersonDocumentVersion, PersonPosition, PersonRecord } from "../../api/types";
import { isContactNote } from "../../lib/noteKinds";
import { useDataProtection } from "../../lib/useDataProtection";
import { usePersonDocuments } from "../../lib/usePersonDocuments";
import { usePersonRecordUpdate } from "../../lib/usePersonRecordUpdate";
import { usePoolLookups } from "../../lib/usePoolLookups";
import { DocumentPreviewSheet, type PreviewTarget } from "../documents/DocumentPreviewSheet";
import { PositionsSection, type SetNextActionOn } from "../PersonPositions";
import { PersonTagsSection } from "../PersonTagsSection";
import { DrawerTabBar } from "../DrawerTabBar";
import { WORKSPACE_TABS, type DrawerTab } from "../../lib/drawerTabs";
import { NextActionModal, type NextActionTarget } from "../../../tasks/components/NextActionModal";
import { PersonHeaderLayout } from "../ProfileParts";
import { PersonAvatar } from "./PersonAvatar";
import { PersonNotesTab } from "./PersonNotesTab";
import { DocumentsPanel } from "../documents/DocumentsPanel";
import { PersonProfileTab } from "./PersonProfileTab";
import { ActivityTimeline } from "../activity/ActivityTimeline";
import { ContactsReadDialog } from "../../../contactlookup/components/ContactsReadDialog";
import { useProfileSections, type ProfileSection } from "../../lib/useProfileSections";
import { scrollToFold } from "../../lib/profileFolds";
import { AddToPositionDialog } from "./AddToPositionDialog";
import { focusNoteComposer } from "../../../notes/lib/focusNoteComposer";
import { formatInstantDate, formatInstantDateTime } from "../../../../lib/datetime";
import { firstNameOf } from "../../../tasks/lib/team";
import { ActionMenu, MenuItem, MenuSeparator } from "../../../../components/ui/ActionMenu";
import { useIsWorkspaceAdmin } from "../../../auth/useIsWorkspaceAdmin";
import { ErasePersonDialog } from "./ErasePersonDialog";
import { RecordObjectionDialog } from "./RecordObjectionDialog";
import { RestrictProcessingDialog } from "./RestrictProcessingDialog";
import { SubjectAccessExportDialog } from "./SubjectAccessExportDialog";
import { useConsentTracking } from "../../lib/useConsentTracking";
import { lacksConsentForNewPosition } from "../../lib/consentStanding";
import {
  CONSENT_LABELS,
  CONSENT_SHORT_LABELS,
  consentChipLabelOf,
  consentChipTitleOf,
  consentStateOf,
  consentTermsOf,
  emailCopyBlockOf,
} from "../../lib/consentChoice";
import { ConsentChip } from "../consent/ConsentChip";
import { ConsentPopup } from "../consent/ConsentPopup";
import { AskConsentByEmailDialog, askConsentPersonOf } from "../consent/AskConsentByEmailDialog";
import type { NoteFocus } from "../PersonSections";
import { MarkNotifiedDialog } from "./MarkNotifiedDialog";
import { SendPrivacyNoticeDialog } from "./SendPrivacyNoticeDialog";

const TAB_ID_PREFIX = "person-drawer";

const DEFAULT_REASON = "Marked from the candidate drawer.";

/**
 * A workspace person on the Candidates page, laid out as a position's executive drawer is — the same
 * header, the same tabs in the same order — less what only a position holds (status, assessment,
 * outreach). The team's own facts sit in the header: owner, do not contact and tags. A next action
 * belongs to one position, so it is on that position's card under Positions. Staff-only, like the
 * page it opens from.
 */
export function PersonDrawer({
  personId,
  tab,
  onTabChange,
  onClose,
}: {
  personId: string | null;
  tab: DrawerTab;
  onTabChange: (tab: DrawerTab) => void;
  onClose: () => void;
}) {
  const record = useQuery({
    queryKey: poolApi.PERSON_RECORD_KEY(personId ?? ""),
    queryFn: ({ signal }) => poolApi.getPerson(personId ?? "", signal),
    enabled: personId !== null,
  });

  return (
    <Drawer open={personId !== null} onClose={onClose} label={record.data?.fullName ?? "Candidate"} wide>
      <div className="flex h-full flex-col">
        {record.isError ? (
          <div className="relative p-5">
            <PanelCloseButton onClose={onClose} />
            <p className="mt-6 text-[13px] text-u-text3">{messageFor(record.error)}</p>
          </div>
        ) : !record.data ? (
          <div className="relative">
            <PanelCloseButton onClose={onClose} />
            <DrawerSkeleton />
          </div>
        ) : (
          <PersonDrawerBody person={record.data} tab={tab} onTabChange={onTabChange} onClose={onClose} />
        )}
      </div>
    </Drawer>
  );
}

function PersonDrawerBody({
  person,
  tab,
  onTabChange,
  onClose,
}: {
  person: PersonRecord;
  tab: DrawerTab;
  onTabChange: (tab: DrawerTab) => void;
  onClose: () => void;
}) {
  const toast = useToast();
  const lookups = usePoolLookups();
  const notes = useQuery({
    queryKey: poolApi.POOL_NOTES_KEY(person.personId),
    queryFn: ({ signal }) => poolApi.getPoolNotes(person.personId, signal),
  });
  const documentScope: DocumentScope = { kind: "person", personId: person.personId };
  const documents = usePersonDocuments(documentScope);
  const [preview, setPreview] = useState<PreviewTarget | null>(null);
  const openPreview = (document: PersonDocument, version: PersonDocumentVersion) =>
    setPreview({ documentId: document.id, versionId: version.id });
  const closePreview = useCallback(() => setPreview(null), []);
  const changed = usePersonRecordUpdate();
  const sections = useProfileSections();
  const [showingContacts, setShowingContacts] = useState(false);
  /** An Activity line's way back: its tab, and on Profile the fold that holds the thing, unfolded and in view. */
  const openTab = (next: DrawerTab, fold?: ProfileSection) => {
    onTabChange(next);
    if (!fold) return;
    sections.setAll(true, [fold]);
    scrollToFold(fold);
  };
  const [adding, setAdding] = useState(false);
  const [erasing, setErasing] = useState(false);
  const [exportingData, setExportingData] = useState(false);
  const [restricting, setRestricting] = useState(false);
  const [recordingObjection, setRecordingObjection] = useState(false);
  const [noticing, setNoticing] = useState(false);
  const [markingNotified, setMarkingNotified] = useState(false);
  const [consentScope, setConsentScope] = useState<{ projectId: string | null } | null>(null);
  const [askingConsent, setAskingConsent] = useState<{ projectId: string | null } | null>(null);
  const [noteFocus, setNoteFocus] = useState<NoteFocus | null>(null);
  const tracking = useConsentTracking();
  const isAdmin = useIsWorkspaceAdmin();
  const { offered: dataProtection } = useDataProtection();
  const [nextAction, setNextAction] = useState<NextActionTarget | null>(null);
  const setNextActionOn: SetNextActionOn = (position, taskId) =>
    setNextAction({
      projectId: position.projectId,
      candidateId: position.candidateId,
      personId: person.personId,
      executiveName: person.fullName,
      taskId,
    });
  const startNote = () => {
    onTabChange("notes");
    focusNoteComposer(`${TAB_ID_PREFIX}-panel-notes`);
  };
  const showNote = (noteId: string) => {
    setConsentScope(null);
    onTabChange("notes");
    setNoteFocus({ noteId, at: Date.now() });
  };
  const titleOfPosition = (projectId: string) =>
    person.positions.find((position) => position.projectId === projectId)?.positionTitle ?? null;
  const consent = consentStateOf(person.privacy);
  const consentLabel = consentChipLabelOf(consent);
  const consentOfPosition = (position: PersonPosition) => {
    const state = consentStateOf(person.privacy, position.projectId);
    const label = CONSENT_LABELS[state.kind];
    const title = position.positionTitle ?? "this position";
    return (
      <ConsentChip
        kind={state.kind}
        label={CONSENT_SHORT_LABELS[state.kind]}
        title={[label, consentTermsOf(state)].filter(Boolean).join(" · ")}
        ariaLabel={`Consent on ${title}: ${label}. Change or see the proof`}
        onOpen={position.workable ? () => setConsentScope({ projectId: position.projectId }) : undefined}
      />
    );
  };

  const owning = useMutation({
    mutationFn: (ownerUserId: string | null) => poolApi.setOwner(person.personId, ownerUserId),
    onSuccess: changed,
    onError: (error) => toast.error(messageFor(error)),
  });
  const marking = useMutation({
    mutationFn: (doNotContact: boolean) =>
      poolApi.setDoNotContact(person.personId, doNotContact, doNotContact ? DEFAULT_REASON : undefined),
    onSuccess: changed,
    onError: (error) => toast.error(messageFor(error)),
  });

  const refreshing = useMutation({
    mutationFn: () => poolApi.refreshResearch(person.personId),
    onSuccess: () => toast.success("Refreshing their research — the profile updates in a minute or two"),
    onError: (error) => toast.error(messageFor(error)),
  });

  const lifting = useMutation({
    mutationFn: () => poolApi.setProcessingRestriction(person.personId, false),
    onSuccess: (record) => {
      changed(record);
      toast.success("Restriction lifted");
    },
    onError: (error) => toast.error(messageFor(error)),
  });

  const doNotContact = person.doNotContact;
  const optedOutAt = doNotContact ? person.privacy?.optedOutAt : null;
  const restriction = person.processingRestriction;
  const offersRestriction = dataProtection && (!restriction || restriction.mayLift);
  const offersErasure = dataProtection && isAdmin;
  const offersExport = dataProtection && isAdmin;
  const offersRefresh = Boolean(person.linkedinUrl) && !restriction;
  const hasMenu = dataProtection || offersRefresh;

  return (
    <>
      <header className="relative flex-none border-b border-u-border px-5 pt-4">
        <PanelCloseButton onClose={onClose} />
        {hasMenu && (
          <div className="absolute end-12 top-3.5">
            <ActionMenu label={`More for ${person.fullName}`} width={256}>
              {(close) => (
                <>
                  {offersRefresh && (
                    <MenuItem
                      icon={ICONS.sparkle}
                      onSelect={() => {
                        close();
                        refreshing.mutate();
                      }}
                    >
                      Refresh research
                    </MenuItem>
                  )}
                  {offersRefresh && dataProtection && <MenuSeparator />}
                  {dataProtection && (
                    <>
                      <MenuItem
                        icon={ICONS.mail}
                        onSelect={() => {
                          close();
                          setNoticing(true);
                        }}
                      >
                        Send privacy notice…
                      </MenuItem>
                      <MenuItem
                        icon={ICONS.check}
                        onSelect={() => {
                          close();
                          setMarkingNotified(true);
                        }}
                      >
                        Mark as notified…
                      </MenuItem>
                      {(offersRestriction || offersExport || offersErasure) && <MenuSeparator />}
                      {!offersRestriction ? null : restriction ? (
                        <MenuItem
                          icon={ICONS.unlock}
                          onSelect={() => {
                            close();
                            lifting.mutate();
                          }}
                        >
                          Lift restriction
                        </MenuItem>
                      ) : (
                        <MenuItem
                          icon={ICONS.lock}
                          onSelect={() => {
                            close();
                            setRestricting(true);
                          }}
                        >
                          Restrict processing…
                        </MenuItem>
                      )}
                      {offersExport && (
                        <MenuItem
                          icon={ICONS.download}
                          onSelect={() => {
                            close();
                            setExportingData(true);
                          }}
                        >
                          Export personal data…
                        </MenuItem>
                      )}
                      {offersErasure && (
                        <MenuItem
                          icon={ICONS.trash}
                          tone="danger"
                          onSelect={() => {
                            close();
                            setErasing(true);
                          }}
                        >
                          Delete person permanently…
                        </MenuItem>
                      )}
                    </>
                  )}
                </>
              )}
            </ActionMenu>
          </div>
        )}
        <PersonHeaderLayout
          avatar={<PersonAvatar person={person} size="xl" className="size-11 rounded-u-card border border-u-border-strong text-sm" />}
          fullName={person.fullName}
          linkedinUrl={person.linkedinUrl}
          title={person.title}
          contacts={person.contacts}
          onShowContacts={() => setShowingContacts(true)}
          employer={{ name: person.companyName, logoUrl: person.companyLogoUrl }}
          location={[person.locationCity, person.locationCountry].filter(Boolean).join(" · ")}
          cornerButtons={hasMenu ? 2 : 1}
        >
          <div className="mt-2 flex flex-wrap items-center gap-2">
            <label className="flex items-center gap-1.5">
              <span className="type-label text-u-text3">Owner</span>
              <Select
                aria-label="Owner"
                value={person.ownerUserId ?? ""}
                disabled={owning.isPending}
                onChange={(event) => owning.mutate(event.target.value || null)}
                className="h-7 w-auto py-0 text-[12.5px]"
              >
                <option value="">Nobody</option>
                {lookups.staff.map((member) => (
                  <option key={member.userId} value={member.userId}>
                    {member.fullName}
                  </option>
                ))}
              </Select>
            </label>
            {tracking.on && (
              <ConsentChip
                kind={consent.kind}
                label={consentLabel}
                title={`${consentChipTitleOf(consent, consentLabel, titleOfPosition)} · Click to change or see the proof`}
                onOpen={() => setConsentScope({ projectId: null })}
              />
            )}
            <button
              type="button"
              aria-pressed={doNotContact !== null}
              disabled={marking.isPending}
              onClick={() =>
                dataProtection && doNotContact === null ? setRecordingObjection(true) : marking.mutate(doNotContact === null)
              }
              title={doNotContactTitleOf(doNotContact !== null, dataProtection)}
              className={cn(
                "flex h-7 items-center gap-1.5 rounded-full border px-2.5 font-mono text-[11px] font-semibold",
                doNotContact
                  ? "border-transparent bg-u-offlimits-tint text-u-offlimits"
                  : "border-u-border-strong text-u-text3 hover:text-u-text2",
              )}
            >
              <Icon d={ICONS.ban} size={12} />
              Do not contact
            </button>
            {restriction && (
              <span
                title="No AI, research, outreach or new positions until the restriction is lifted"
                className="flex h-7 items-center gap-1.5 rounded-full bg-u-signal-tint px-2.5 font-mono text-meta font-semibold text-u-signal"
              >
                <Icon d={ICONS.lock} size={12} />
                Processing restricted
              </span>
            )}
          </div>
          <PersonTagsSection person={person} className="mt-2.5" />
          {optedOutAt && (
            <div role="note" className="mt-3 rounded-u-card border border-u-offlimits/30 bg-u-offlimits-tint px-3 py-2 text-note text-u-text2">
              <b className="font-semibold text-u-offlimits">Opted out by email.</b> {firstNameOf(person.fullName)} used
              the link to stop emails on {formatInstantDate(optedOutAt)}. Every sequence stopped, do not contact is set,
              and they&apos;re on the suppression list.
            </div>
          )}
          {doNotContact && !optedOutAt && (
            <div role="note" className="mt-3 rounded-u-card border border-u-offlimits/30 bg-u-offlimits-tint px-3 py-2 text-[12.5px] text-u-text2">
              <b className="font-semibold text-u-offlimits">Do not contact.</b>
              {doNotContact.reason && ` ${doNotContact.reason}`}
              <span className="mt-0.5 block font-mono text-[11px] text-u-text3">
                Set by {doNotContact.setByName ?? "someone"}
                {doNotContact.setAt && ` · ${formatInstantDateTime(doNotContact.setAt)}`}
              </span>
            </div>
          )}
          {restriction && (
            <div
              role="note"
              aria-label="Processing restricted"
              className="mt-3 flex items-start gap-2.5 rounded-u-card border border-u-signal/35 bg-u-signal-tint px-3 py-2"
            >
              <Icon d={ICONS.lock} size={14} className="mt-0.5 flex-none text-u-signal" />
              <div className="min-w-0 flex-1">
                <div className="text-body font-semibold text-u-signal">Processing restricted</div>
                <div className="mt-0.5 text-note text-u-text2">{restriction.reason}</div>
                <div className="mt-0.5 font-mono text-meta text-u-text3">
                  Restricted by {restriction.restrictedByName ?? "someone"} ·{" "}
                  {formatInstantDateTime(restriction.restrictedAt) ?? "—"}
                </div>
                {!restriction.mayLift && (
                  <div className="mt-0.5 text-note text-u-text3">
                    Only {restriction.restrictedByName ?? "whoever restricted them"} or an admin can lift it.
                  </div>
                )}
              </div>
              {restriction.mayLift && (
                <Button
                  variant="secondary"
                  size="xs"
                  disabled={lifting.isPending}
                  onClick={() => lifting.mutate()}
                  className="flex-none"
                >
                  Lift restriction
                </Button>
              )}
            </div>
          )}
        </PersonHeaderLayout>

        {showingContacts && (
          <ContactsReadDialog
            fullName={person.fullName}
            contacts={person.contacts}
            note={doNotContact ? "Do not contact is set — lookups are off for this person." : null}
            onClose={() => setShowingContacts(false)}
          />
        )}
        <DrawerTabBar
          idPrefix={TAB_ID_PREFIX}
          tabs={WORKSPACE_TABS}
          value={tab}
          onChange={onTabChange}
          counts={{
            notes: notes.data?.filter((note) => !isContactNote(note.kind)).length,
            documents: documents.documents.data?.length || undefined,
            positions: person.positions.length,
          }}
        />
      </header>

      <div
        key={tab}
        onDragEnter={(event) => {
          if (tab !== "documents" && event.dataTransfer.types.includes("Files")) onTabChange("documents");
        }}
        className="min-h-0 flex-1 overflow-y-auto px-5"
        {...tabPanelProps(TAB_ID_PREFIX, tab)}
      >
        {tab === "profile" && (
          <div className="py-4">
            <PersonProfileTab person={person} sections={sections} />
          </div>
        )}
        {tab === "documents" && (
          <div className="h-full py-4">
            <DocumentsPanel
              scope={documentScope}
              documents={documents}
              personName={person.fullName.split(" ")[0]}
              onPreview={openPreview}
              noConsent={
                tracking.on && consent.kind === "none" ? { onRecord: () => setConsentScope({ projectId: null }) } : undefined
              }
            />
          </div>
        )}
        {tab === "notes" && (
          <div className="py-4">
            <PersonNotesTab person={person} notes={notes} focus={noteFocus} />
          </div>
        )}
        {tab === "activity" && (
          <div className="pb-4">
            <ActivityTimeline
              scope={{ kind: "person", personId: person.personId }}
              executive={{
                fullName: person.fullName,
                face: (size, className) => <PersonAvatar person={person} size={size} className={className} />,
              }}
              documents={documents.documents.data}
              destinations={{
                onShowNote: showNote,
                onOpenTab: openTab,
                onShowContacts: () => setShowingContacts(true),
                onOpenMeetings: () => onTabChange("positions"),
                onOpenTask: () => onTabChange("positions"),
                onPreviewDocument: openPreview,
              }}
            />
          </div>
        )}
        {tab === "positions" && (
          <PositionsSection
            title="Positions"
            personName={person.fullName}
            positions={person.positions}
            onSetNextAction={setNextActionOn}
            consentOf={tracking.on ? consentOfPosition : undefined}
            action={
              <button
                type="button"
                onClick={() => setAdding(true)}
                className="flex items-center gap-1 text-note font-semibold text-u-accent hover:underline"
              >
                <Icon d={ICONS.plus} size={11} />
                Add to position
              </button>
            }
            empty={
              <p className="text-note text-u-text3">
                Not in any position right now. Everything on file stays for the next search.
              </p>
            }
          />
        )}
      </div>

      <DrawerFooter>
        <Button variant="secondary" className="ms-auto" onClick={startNote}>
          <Icon d={ICONS.plus} size={14} />
          Add note
        </Button>
        <Button variant="secondary" onClick={onClose}>
          Close
        </Button>
      </DrawerFooter>

      <NextActionModal target={nextAction} onClose={() => setNextAction(null)} />

      <DocumentPreviewSheet
        scope={documentScope}
        documents={documents}
        target={preview}
        onTargetChange={setPreview}
        onClose={closePreview}
      />

      {recordingObjection && (
        <RecordObjectionDialog
          person={person}
          onClose={() => setRecordingObjection(false)}
          onRecorded={(record) => {
            changed(record);
            setRecordingObjection(false);
          }}
        />
      )}
      {restricting && (
        <RestrictProcessingDialog
          person={person}
          onClose={() => setRestricting(false)}
          onRestricted={(record) => {
            changed(record);
            setRestricting(false);
          }}
        />
      )}
      {noticing && (
        <SendPrivacyNoticeDialog
          target={{ kind: "person", person }}
          onClose={() => setNoticing(false)}
          onSent={(record) => record && changed(record)}
        />
      )}
      {consentScope && tracking.on && tracking.firm && (
        <PersonConsentPopup
          person={person}
          projectId={consentScope.projectId}
          firm={tracking.firm}
          onAskByEmail={
            tracking.canAsk
              ? () => {
                  setAskingConsent({ projectId: consentScope.projectId });
                  setConsentScope(null);
                }
              : undefined
          }
          onClose={() => setConsentScope(null)}
        />
      )}
      {askingConsent && tracking.canAsk && tracking.firm && (
        <AskConsentByEmailDialog
          target={{ kind: "person", person: askConsentPersonOf(person), projectId: askingConsent.projectId }}
          firm={tracking.firm}
          onClose={() => setAskingConsent(null)}
          onSent={(record) => record && changed(record)}
        />
      )}
      {markingNotified && (
        <MarkNotifiedDialog
          person={person}
          onClose={() => setMarkingNotified(false)}
          onMarked={(record) => {
            changed(record);
            setMarkingNotified(false);
          }}
        />
      )}
      {exportingData && (
        <SubjectAccessExportDialog
          personId={person.personId}
          fullName={person.fullName}
          onClose={() => setExportingData(false)}
        />
      )}
      {erasing && (
        <ErasePersonDialog
          personId={person.personId}
          fullName={person.fullName}
          onClose={() => setErasing(false)}
          onErased={onClose}
        />
      )}

      {adding && (
        <AddToPositionDialog
          open
          onClose={() => setAdding(false)}
          personIds={[person.personId]}
          targetName={person.fullName}
          alreadyInByPosition={new Map(person.positions.map((position) => [position.projectId, 1]))}
          positions={lookups.workablePositions}
          withoutConsentFor={
            tracking.on && lacksConsentForNewPosition(person.privacy.standing?.tone)
              ? (projectId) => (person.positions.some((each) => each.projectId === projectId) ? 0 : 1)
              : undefined
          }
        />
      )}
    </>
  );
}

/** The consent popup over the drawer's person: about them across every position, or about one position's role. */
function PersonConsentPopup({
  person,
  projectId,
  firm,
  onAskByEmail,
  onClose,
}: {
  person: PersonRecord;
  projectId: string | null;
  firm: CandidatePrivacySettings;
  onAskByEmail?: () => void;
  onClose: () => void;
}) {
  const position = projectId ? person.positions.find((each) => each.projectId === projectId) : undefined;
  const workable = person.positions.filter((each) => each.workable);
  return (
    <ConsentPopup
      person={{ personId: person.personId, fullName: person.fullName }}
      position={
        position
          ? {
              projectId: position.projectId,
              title: position.positionTitle ?? "Untitled position",
              context: position.statusLabel ?? null,
            }
          : null
      }
      roles={workable.map((each) => ({
        projectId: each.projectId,
        title: each.positionTitle ?? "Untitled position",
        detail: each.positionArchived ? "Closed" : (each.statusLabel ?? null),
        closed: each.positionArchived === true,
      }))}
      positionCount={person.positions.length}
      state={consentStateOf(person.privacy, position ? position.projectId : null)}
      roleTitleOf={(id) => person.positions.find((each) => each.projectId === id)?.positionTitle ?? null}
      terms={{
        keepOnFileMonths: firm.keepOnFileMonths,
        renewalDaysBefore: firm.renewalDaysBefore,
        noticeVersion: firm.noticeVersion,
      }}
      replySources={(position ? [position] : workable)
        .filter((each) => each.workable)
        .map((each) => ({ projectId: each.projectId, candidateId: each.candidateId }))}
      copyBlockedBy={emailCopyBlockOf(person, firm.readyForNotices)}
      onAskByEmail={onAskByEmail}
      onClose={onClose}
    />
  );
}

function doNotContactTitleOf(isMarked: boolean, dataProtection: boolean): string {
  if (!isMarked) {
    return dataProtection
      ? "Mark do not contact — they asked us to stop. Works like the stop link in our emails"
      : "Mark do not contact — shown on every position and turns off contact lookups";
  }
  return dataProtection
    ? "Clear do not contact. If they objected, an admin lifts that from the suppression list in Settings → Data & retention first"
    : "Clear do not contact";
}
