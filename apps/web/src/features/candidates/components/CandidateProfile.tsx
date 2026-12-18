import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useOutletContext } from "react-router-dom";
import { useCallback, useEffect, useRef, useState, type ReactNode } from "react";
import { Icon, ICONS } from "../../../components/layout/Icon";
import { Button, useToast } from "../../../components/ui";
import { ActionMenu, MenuItem, MenuSeparator } from "../../../components/ui/ActionMenu";
import { ConfirmDialog } from "../../../components/ui/ConfirmDialog";
import { DrawerFooter } from "../../../components/ui/Drawer";
import { CollapsibleSection } from "../../../components/ui/CollapsibleSection";
import { DetailGrid, DetailPill, DetailTile } from "../../../components/ui/DetailList";
import { tabPanelProps } from "../../../components/ui/tabPanelProps";
import { cn } from "../../../lib/cn";
import { messageFor } from "../../../lib/errorCodes";
import { formatInstantDate } from "../../../lib/format";
import { toBrowsableUrl } from "../../../lib/url";
import { useContactLookupConfig } from "../../contactlookup/lib/useContactLookupConfig";
import { ContactDetailsDialog } from "../../contactlookup/components/ContactDetailsDialog";
import { ContactsReadDialog } from "../../contactlookup/components/ContactsReadDialog";
import { ContactChannels } from "../../contactlookup/components/ContactPanel";
import { isReachable } from "../../contactlookup/lib/phoneReach";
import {
  CopyPhoneButton,
  PhoneNumberLink,
  WhatsAppLink,
  type PhoneReach,
} from "../../contactlookup/components/PhoneActions";
import { CONVERSATION_KEY, getConversation } from "../../outreach/api/conversationApi";
import type { ProjectOutletContext } from "../../../components/layout/ProjectLayout";
import type { CustomColumn, CustomFieldValues } from "../../customcolumns/api/types";
import { CustomFieldsFieldset } from "../../customcolumns/components/CustomFieldsFieldset";
import { CandidateOutreachButtons } from "../../outreach/components/CandidateOutreachButtons";
import { EmailComposerDialog } from "../../outreach/components/EmailComposerDialog";
import { EnrolDialog } from "../../outreach/components/EnrolDialog";
import { useMailbox } from "../../outreach/lib/useMailbox";
import { OutreachSection } from "../../outreach/components/OutreachSection";
import { LogContactRow } from "../../outreach/components/LogContactRow";
import { CopilotTab } from "../../outreach/components/copilot/CopilotTab";
import { MeetingsSection } from "../../outreach/components/MeetingsSection";
import { DrawerOutreachTimeline } from "../../outreach/components/DrawerOutreachTimeline";
import { NoteComposerModal } from "../../outreach/components/NoteComposerModal";
import { PositionConsentButton } from "./consent/PositionConsentControls";
import * as runApi from "../../outreach/api/runApi";
import { liveCopilotOf, useNotetaker } from "../../outreach/lib/useNotetaker";
import { NextActionModal, type NextActionTarget } from "../../tasks/components/NextActionModal";
import { NextActionBar, NextActionSquare } from "../../tasks/components/NextActionBar";
import type { TaskNote } from "../../tasks/api/types";
import * as candidatesApi from "../api/candidatesApi";
import * as personCrmApi from "../api/personCrmApi";
import * as poolApi from "../api/poolApi";
import type { DocumentScope } from "../api/documentsApi";
import type {
  Candidate,
  CandidatePhone,
  PersonBackground,
  PersonDocument,
  PersonDocumentVersion,
  PersonNoteKind,
  SaveCandidatePayload,
} from "../api/types";
import { backgroundChoicesOf, replayOf, type ProfileFormSection } from "../lib/candidateForm";
import type { ActivityExecutive } from "../lib/activityPresentation";
import { candidateGenderLabel, LOCAL_NATIONAL_UNSET, localNationalLabel } from "../lib/candidateVocabulary";
import { useCountries } from "../../../lib/countries";
import { isOutOfProcess, statusStyle } from "../lib/pipelineStatus";
import { usePipelineCatalog } from "../../workspace/lib/usePipelineCatalog";
import { ExitReasonPill } from "./ExitReasonPill";
import { careerSummary } from "../lib/careerTimeline";
import { compensationFoldSummary, scrollToFold } from "../lib/profileFolds";
import { useBackgroundSuggestion } from "../lib/useBackgroundSuggestion";
import { useScorecardEditor, type ScorecardEditor } from "../lib/useScorecardEditor";
import type { LiveTally } from "../lib/scorecardScoring";
import { PANEL_LOOK } from "./assessment/assessmentVocabulary";
import { useChangeCandidateStatus } from "../lib/useChangeCandidateStatus";
import { usePersonDocuments } from "../lib/usePersonDocuments";
import { isContactNote } from "../lib/noteKinds";
import { useProfileSections, type ProfileSection } from "../lib/useProfileSections";
import {
  POSITION_CLIENT_TABS,
  POSITION_STAFF_TABS,
  rememberDrawerTab,
  rememberedDrawerTab,
  type DrawerSection,
  type DrawerTab,
} from "../lib/drawerTabs";
import { CandidateAvatar } from "./CandidateAvatar";
import { DrawerTabBar } from "./DrawerTabBar";
import { AssessmentTab } from "./assessment/AssessmentTab";
import { DocumentsPanel } from "./documents/DocumentsPanel";
import { StatusPicker } from "./StatusPicker";
import {
  BackgroundFields,
  BackgroundStaffNote,
  CareerFields,
  CompensationFields,
  IdentityFields,
  LinkedInUrlField,
  MoveExpectationsFields,
  SummaryFields,
} from "./CandidateFieldGroups";
import { CareerTimeline } from "./CareerTimeline";
import { ClampedText, EducationList, PersonHeaderLayout, PillRow } from "./ProfileParts";
import { ResearchedProfileSections } from "./ResearchedProfileSections";
import { CompensationSummary } from "./CompensationSummary";
import { DocumentPreviewSheet, type PreviewTarget } from "./documents/DocumentPreviewSheet";
import {
  DoNotContactStrip,
  ProcessingRestrictedStrip,
  NotesSection,
  type NoteFocus,
} from "./PersonSections";
import { ActivityTimeline } from "./activity/ActivityTimeline";
import { PersonTagsSection } from "./PersonTagsSection";
import { AddPersonToPositionDialog } from "./pool/AddToPositionDialog";
import {
  cornerButtonCount,
  RecordCornerControls,
  useRecordStepKeys,
  type RecordStepper,
} from "./RecordCornerControls";
import { RecordActionRow } from "./RecordActionRow";
import { RecordDetailsRail } from "./RecordDetailsRail";
import { RecordPageLayout } from "./RecordPageLayout";
import { ProfileSectionForm, SectionEditButton, SectionEditor } from "./ProfileSectionForm";
import { AiActionButton } from "./AiActionButton";
import { AiInferredBadge } from "./AiInferredBadge";
import { focusNoteComposer } from "../../notes/lib/focusNoteComposer";
import { candidatesWording } from "../wording";

/** What a pencil opens: one of the form's sections, or the mandate's own columns. */
type EditableSection = Exclude<ProfileFormSection, "note"> | "columns";

const TAB_ID_PREFIX = "executive-drawer";

/**
 * One executive, read first and edited a section at a time; each save is still a full replace, so a section can only
 * overwrite its own fields. Status stays live beside the name. Tabs follow `Position.dc.html` (a client seat: Profile
 * alone); every panel stays mounted so a half-typed note survives. Keyed on the candidate id; the tab is the viewer's.
 */
export function CandidateProfile({
  projectId,
  candidate,
  customColumns,
  canWrite,
  briefCurrency,
  onClose,
  onSaved,
  onRemove,
  onOpenCompany,
  focusNoteId = null,
  focusSection = null,
  focusTab = null,
  stepper,
  clientVisibility,
}: {
  projectId: string;
  candidate: Candidate;
  customColumns: readonly CustomColumn[];
  /** False for a client representative, who reads a mandate's people and changes nothing about them. */
  canWrite: boolean;
  /** The brief's currency, which the Compensation editor follows until somebody overrides it. */
  briefCurrency?: string | null;
  onClose: () => void;
  /** Every write's answer — the caller keeps showing what the server now holds. */
  onSaved: (saved: Candidate) => void;
  /** Absent for a reader who may not write. */
  onRemove?: (candidate: Candidate) => void;
  /** Opens the drawer of the company they are mapped at, where the page draws one; absent leaves the name plain. */
  onOpenCompany?: () => void;
  /** A note to open on — a bell row's: the Records tab, scrolled to it. */
  focusNoteId?: string | null;
  /** A part of the Outreach tab to open on — a bell row's reply, bounce or booked call: unfolded, scrolled to. */
  focusSection?: DrawerSection | null;
  focusTab?: DrawerTab | null;
  /** Previous, Next and the frame switch, where the record was opened from a list. */
  stepper?: RecordStepper;
  /** The full page's Client visible switch, drawn by a host that may write the pipeline. */
  clientVisibility?: (candidate: Candidate, onSaved: (saved: Candidate) => void) => ReactNode;
}) {
  const sections = useProfileSections();
  const outlet = useOutletContext<ProjectOutletContext | undefined>();
  // A writer's Contact section reads it: Last call under Phone, phone or none, and the caution before a press. The
  // Outreach tab's timeline reads the same conversation, so it costs nothing more.
  const conversation = useQuery({
    queryKey: CONVERSATION_KEY(projectId, candidate.id),
    queryFn: ({ signal }) => getConversation(projectId, candidate.id, signal),
    enabled: canWrite,
  });
  const lookup = useContactLookupConfig();
  const body = useRef<HTMLDivElement>(null);
  const [editing, setEditing] = useState<EditableSection | null>(null);
  const offeredTabs = canWrite ? POSITION_STAFF_TABS : POSITION_CLIENT_TABS;
  const [tab, setTab] = useState<DrawerTab>(() =>
    canWrite && focusNoteId
      ? "notes"
      : canWrite && isOutreachPart(focusSection)
        ? "outreach"
        : focusTab && offeredTabs.includes(focusTab)
          ? focusTab
          : rememberedDrawerTab("position", offeredTabs),
  );
  const [noteFocus, setNoteFocus] = useState<NoteFocus | null>(() =>
    canWrite && focusNoteId ? { noteId: focusNoteId, at: Date.now() } : null,
  );
  // A link to a note while this drawer is already open changes only the prop: bring that note forward too.
  const [linkedNoteId, setLinkedNoteId] = useState(focusNoteId);
  if (focusNoteId !== linkedNoteId) {
    setLinkedNoteId(focusNoteId);
    if (canWrite && focusNoteId) {
      setTab("notes");
      setNoteFocus({ noteId: focusNoteId, at: (noteFocus?.at ?? 0) + 1 });
    }
  }
  const [sectionFocus, setSectionFocus] = useState<SectionFocus | null>(() =>
    canWrite && isOutreachPart(focusSection) ? { section: focusSection, at: Date.now() } : null,
  );
  const contactWindowFor = (section: DrawerSection | null) =>
    section === "contact" ? (canWrite ? "details" : "read") : null;
  const [contactWindow, setContactWindow] = useState<"details" | "read" | "email" | null>(() =>
    contactWindowFor(focusSection),
  );
  const [linkedSection, setLinkedSection] = useState(focusSection);
  if (focusSection !== linkedSection) {
    setLinkedSection(focusSection);
    if (focusSection === "contact") setContactWindow(contactWindowFor(focusSection));
    else if (canWrite && isOutreachPart(focusSection)) {
      setTab("outreach");
      setSectionFocus({ section: focusSection, at: (sectionFocus?.at ?? 0) + 1 });
    }
  }
  const { setAll: unfoldSections } = sections;
  useEffect(() => {
    if (!sectionFocus) return;
    if (sectionFocus.section !== "meetings") unfoldSections(true, [sectionFocus.section]);
    return scrollToOutreachSection(sectionFocus.section);
  }, [sectionFocus, unfoldSections]);
  const showNote = (noteId: string) => {
    setTab("notes");
    setNoteFocus({ noteId, at: Date.now() });
  };
  // A call, LinkedIn or meeting note is Outreach's: a link to one lands there, the note brought into view.
  const [outreachNoteFocus, setOutreachNoteFocus] = useState<NoteFocus | null>(null);
  const showContactNote = useCallback((focus: NoteFocus) => {
    setTab("outreach");
    setNoteFocus(null);
    setOutreachNoteFocus(focus);
  }, []);
  const [log, setLog] = useState<{ kind: PersonNoteKind; meetingId: string | null } | null>(null);
  const [enrolling, setEnrolling] = useState(false);
  const [addingToPosition, setAddingToPosition] = useState(false);
  const candidateOutreach = useQuery({
    queryKey: runApi.CANDIDATE_OUTREACH_KEY(projectId, candidate.id),
    queryFn: ({ signal }) => runApi.getCandidateOutreach(projectId, candidate.id, signal),
    enabled: canWrite,
  });
  const liveRun = candidateOutreach.data?.run;
  const sequenceHeldBy =
    liveRun && (liveRun.status === "ACTIVE" || liveRun.status === "SCHEDULED")
      ? `Already in ${liveRun.sequenceName ?? "a sequence"}`
      : null;
  // The Copilot tab is offered while a call's live copilot runs, and kept while it is open after the copilot stops, so
  // nobody is moved off what they were reading; it is never opened for them.
  const notetaker = useNotetaker(projectId, candidate.id, canWrite);
  const liveCopilotId = liveCopilotOf(notetaker.data?.recordings ?? [])?.id ?? null;
  const [heldCopilotId, setHeldCopilotId] = useState<string | null>(null);
  const copilotId = tab === "copilot" ? (heldCopilotId ?? liveCopilotId) : liveCopilotId;
  const drawerTabs: readonly DrawerTab[] = canWrite && copilotId ? ["copilot", ...offeredTabs] : offeredTabs;
  // Once opened, the copilot stays mounted on the other tabs, so its window keeps reading while another tab is open.
  const [copilotOpenedFor, setCopilotOpenedFor] = useState<string | null>(null);
  if (tab === "copilot" && copilotId && copilotOpenedFor !== copilotId) setCopilotOpenedFor(copilotId);
  /** Leaving the Notes tab lets the note go, so coming back to it scrolls nowhere. */
  const chooseTab = (next: DrawerTab) => {
    setTab(next);
    rememberDrawerTab("position", next);
    setHeldCopilotId(next === "copilot" ? liveCopilotId : null);
    if (next !== "notes") setNoteFocus(null);
    if (next !== "outreach") {
      setSectionFocus(null);
      setOutreachNoteFocus(null);
    }
    if (body.current) body.current.scrollTop = 0;
  };
  const showCopilot = (recordingId: string) => {
    chooseTab("copilot");
    setHeldCopilotId(recordingId);
  };
  /** The footer's Book a call: the Outreach tab, scrolled to its calls and its Book a call. */
  const startCall = () => {
    chooseTab("outreach");
    setSectionFocus({ section: "meetings", at: Date.now() });
  };
  /** The footer's Add note: the Notes tab, its composer ready to type in. */
  const startNote = () => {
    chooseTab("notes");
    focusNoteComposer(`${TAB_ID_PREFIX}-panel-notes`);
  };
  const personRecord = useQuery({
    queryKey: poolApi.PERSON_RECORD_KEY(candidate.personId),
    queryFn: ({ signal }) => poolApi.getPerson(candidate.personId, signal),
    enabled: canWrite,
  });
  // Offered once the person record is read: that read is the Candidates page's permission, and names their positions.
  const addToPosition = personRecord.data ? () => setAddingToPosition(true) : undefined;
  const mailbox = useMailbox(canWrite);
  const doNotContact = Boolean(personRecord.data?.doNotContact);
  const emailWritable = canWrite && mailbox.data?.offered === true && !doNotContact;
  // Read once the tab is first opened, then kept: most profiles are read without being scored.
  const [assessmentOpened, setAssessmentOpened] = useState(tab === "assessment");
  if (tab === "assessment" && !assessmentOpened) setAssessmentOpened(true);
  const scorecard = useScorecardEditor(projectId, candidate.id, canWrite && assessmentOpened);
  const notes = useQuery({
    queryKey: personCrmApi.PERSON_NOTES_KEY(projectId, candidate.id),
    queryFn: ({ signal }) => personCrmApi.getPersonNotes(projectId, candidate.id, signal),
    enabled: canWrite,
  });

  const replace = (patch: Partial<SaveCandidatePayload>) =>
    candidatesApi.updateCandidate(projectId, candidate.id, { ...replayOf(candidate), ...patch });

  // The team's background record: staff-only, on its own route, never on the row a client seat reads (#1468).
  const queryClient = useQueryClient();
  const background = useQuery({
    queryKey: candidatesApi.BACKGROUND_KEY(projectId, candidate.id),
    queryFn: ({ signal }) => candidatesApi.getBackground(projectId, candidate.id, signal),
    enabled: canWrite,
  });
  const { countries } = useCountries();
  const nationalityName = (code: string | null) =>
    code === null ? null : (countries.find((country) => country.code === code)?.name ?? code);
  const backgroundKey = candidatesApi.BACKGROUND_KEY(projectId, candidate.id);
  const saveBackground = async (parsed: Parameters<typeof backgroundChoicesOf>[0]) => {
    const held = queryClient.getQueryData<PersonBackground>(backgroundKey) ?? background.data;
    if (!held) return;
    const chosen = backgroundChoicesOf(parsed);
    if (
      chosen.localNational === held.localNational &&
      chosen.nationality === held.nationality &&
      chosen.gender === held.gender
    ) {
      return;
    }
    const saved = await candidatesApi.saveBackground(projectId, candidate.id, { ...chosen, version: held.version });
    // Held at once, not on the profile save's success: a retry after that save fails must compare against and send
    // the version this write moved on to, or it answers PERSON_BACKGROUND_STALE every time.
    queryClient.setQueryData(backgroundKey, saved);
  };
  const finishBackground = (saved: Candidate) => {
    void queryClient.invalidateQueries({ queryKey: backgroundKey });
    finish(saved);
  };

  const finish = (saved: Candidate) => {
    setEditing(null);
    onSaved(saved);
  };

  const changeStatus = useChangeCandidateStatus(projectId, onSaved);
  const { catalog } = usePipelineCatalog();
  const exitReasons = useQuery({
    queryKey: candidatesApi.EXIT_REASONS_OF_KEY(projectId),
    queryFn: ({ signal }) => candidatesApi.exitReasonsOf(projectId, signal),
    enabled: canWrite && isOutOfProcess(candidate.status, catalog),
  });
  const documentScope: DocumentScope = { kind: "position", projectId, candidateId: candidate.id };
  const documents = usePersonDocuments(documentScope, canWrite);
  const [preview, setPreview] = useState<PreviewTarget | null>(null);
  const [nextAction, setNextAction] = useState<NextActionTarget | null>(null);
  const [nextActionDone, setNextActionDone] = useState(false);
  const settleNextActionPrompt = useCallback(() => setNextActionDone(false), []);
  const openNextAction = (taskId: string | null, note: TaskNote | null = null) => {
    setNextActionDone(false);
    setNextAction({
      projectId,
      candidateId: candidate.id,
      personId: candidate.personId,
      executiveName: candidate.fullName,
      taskId,
      note,
    });
  };
  const openPreview = (document: PersonDocument, version: PersonDocumentVersion) =>
    setPreview({ documentId: document.id, versionId: version.id });
  const closePreview = useCallback(() => setPreview(null), []);
  const suggestion = useBackgroundSuggestion(projectId, candidate, canWrite, onSaved);
  const toast = useToast();
  const saveInternational = useMutation({
    mutationFn: (phone: CandidatePhone) => candidatesApi.savePhoneInternational(projectId, candidate.id, phone.number),
    onSuccess: (saved) => {
      toast(candidatesWording.text("candidateProfile.numberSavedWithItsCountryToast"));
      onSaved(saved);
    },
    onError: (error) => toast.error(messageFor(error)),
  });
  const phoneReach: PhoneReach = {
    personName: candidate.fullName,
    locationCountry: candidate.locationCountry,
    mayReachOut: canWrite,
    doNotContact,
    onSaveInternational: saveInternational.isPending ? undefined : (phone) => saveInternational.mutate(phone),
    onAddCountryCode: canWrite ? () => setContactWindow("details") : undefined,
    target: canWrite
      ? {
          projectId,
          candidateId: candidate.id,
          personName: candidate.fullName,
          positionTitle: outlet?.project.positionTitle ?? null,
          approach: conversation.data?.composer.recentApproach ?? null,
        }
      : undefined,
  };
  const primaryPhone = candidate.contacts.phones[0];

  const startEditing = (section: EditableSection) => {
    setEditing(section);
    if (section !== "identity") return;
    chooseTab("profile");
    if (body.current) body.current.scrollTop = 0;
  };

  /** An Activity line's way back: its tab, and on Profile the fold that holds the thing, unfolded and in view. */
  const openTab = (next: DrawerTab, fold?: ProfileSection) => {
    chooseTab(next);
    if (!fold) return;
    sections.setAll(true, [fold]);
    scrollToFold(fold);
  };

  const pencil = (section: EditableSection, label: string, isBusy = false) =>
    canWrite && editing !== section ? (
      <SectionEditButton
        label={label}
        disabled={editing !== null || isBusy}
        onClick={() => startEditing(section)}
      />
    ) : undefined;

  const missingFacts: { label: string; section: EditableSection }[] = [];
  if (canWrite && !candidate.summary) missingFacts.push({ label: "Summary", section: "summary" });
  if (canWrite && candidate.career.length === 0) missingFacts.push({ label: "Experience", section: "experience" });
  if (canWrite && candidate.languages.length === 0) missingFacts.push({ label: "Languages", section: "background" });

  // The Background form seeds its values once, so one opened while the AI writes would save over the answer — and
  // before the background read lands it would seed Not recorded over what is held.
  const backgroundPencil = pencil("background", "background", suggestion.isSuggesting || !background.data);
  const backgroundActions =
    suggestion.isOffered && editing !== "background" ? (
      <span className="flex items-center gap-2">
        <AiActionButton
          label="Suggest with AI"
          isBusy={suggestion.isSuggesting}
          disabled={editing !== null}
          onClick={suggestion.suggest}
        />
        {backgroundPencil}
      </span>
    ) : (
      backgroundPencil
    );

  const researchFold = (id: ProfileSection) => ({ id, open: sections.isOpen(id), onToggle: () => sections.toggle(id) });
  const foldProps = (id: ProfileSection & EditableSection) => ({
    id,
    open: editing === id || sections.isOpen(id),
    onToggle: () => sections.toggle(id),
  });

  const { compensation } = candidate;
  const capturedFrom = toBrowsableUrl(candidate.sourceUrl);
  const visibleColumns = customColumns.filter((column) => !column.hidden);
  const firstName = candidate.fullName.trim().split(/\s+/)[0];
  const executiveFace: ActivityExecutive = {
    fullName: candidate.fullName,
    face: (size, className) => (
      <CandidateAvatar projectId={projectId} candidate={candidate} size={size} className={className} />
    ),
  };
  useRecordStepKeys(
    stepper,
    editing !== null || contactWindow !== null || log !== null || preview !== null || nextAction !== null,
  );
  const panelProps = (value: DrawerTab) => ({ ...tabPanelProps(TAB_ID_PREFIX, value), hidden: tab !== value });
  // On the full page the rail and the copies it replaces are both mounted, one hidden by an `xl:` class: the `react`
  // skill keeps width out of JavaScript. Costs accepted: a second NextActionBar (its prompt timer is idempotent), and
  // local state such as an open tag picker resets when the window crosses 1280px.
  const onPage = stepper?.frame === "page";
  const takenByRail = onPage ? "xl:hidden" : undefined;
  const stepHeld = editing !== null ? candidatesWording.text("candidateProfile.saveOrCancelYourEdit") : undefined;
  const nextActionBar = (className: string, emptyAsLink = false) => (
    <NextActionBar
      emptyAsLink={emptyAsLink}
      projectId={projectId}
      candidateId={candidate.id}
      firstName={firstName}
      justCompleted={nextActionDone}
      onCompleted={() => setNextActionDone(true)}
      onPromptSettled={settleNextActionPrompt}
      onOpen={openNextAction}
      onShowNote={showNote}
      className={className}
    />
  );

  const statusControls = (pickerClassName: string, withConsent = false) => (
    <>
      {canWrite ? (
        <StatusPicker
          value={candidate.status}
          currentLabel={candidate.statusLabel}
          aria-label="Status"
          size="sm"
          disabled={changeStatus.isPending}
          onChange={(status) =>
            changeStatus.mutate({ candidateId: candidate.id, name: candidate.fullName, status, previous: candidate.status })
          }
          className={pickerClassName}
        />
      ) : (
        <DetailPill
          label={statusStyle(candidate.status, candidate).label}
          className={statusStyle(candidate.status, candidate).className}
        />
      )}
      {canWrite && withConsent && (
        <PositionConsentButton projectId={projectId} personId={candidate.personId} />
      )}
      {canWrite && isOutOfProcess(candidate.status, catalog) && (
        <ExitReasonPill
          projectId={projectId}
          candidateId={candidate.id}
          name={candidate.fullName}
          statusKey={candidate.status}
          given={exitReasons.data?.find((given) => given.candidateId === candidate.id) ?? null}
          className="min-w-0"
        />
      )}
    </>
  );
  const recordActions = (layout: "row" | "rail", className?: string) => (
    <RecordActionRow
      layout={layout}
      className={className}
      emailHeldBy={
        doNotContact
          ? candidatesWording.text("candidateProfile.doNotContactIsSet")
          : candidate.contacts.emails.length === 0
            ? candidatesWording.text("candidateProfile.noEmailAddressYet")
            : undefined
      }
      onWriteEmail={mailbox.data?.offered === true ? () => setContactWindow("email") : undefined}
      onAddNote={startNote}
      onLog={(kind) => setLog({ kind, meetingId: null })}
      onBookCall={startCall}
      onAddToSequence={mailbox.data?.offered === true ? () => setEnrolling(true) : undefined}
      sequenceHeldBy={sequenceHeldBy}
      onSetNextAction={() => openNextAction(null)}
      onAddToPosition={addToPosition}
      onRemove={onRemove && (() => onRemove(candidate))}
    />
  );

  const recordHeader = (
    <div className="relative flex-none border-b border-u-border px-5 pt-4">
      <RecordCornerControls stepper={stepper} held={stepHeld} onClose={onClose} />
      <PersonHeaderLayout
        cornerButtons={cornerButtonCount(stepper)}
        contactsClassName={takenByRail}
        avatar={
          <CandidateAvatar
            projectId={projectId}
            candidate={candidate}
            className={cn("rounded-[10px] border border-u-border-strong text-sm", onPage ? "size-14" : "size-[44px]")}
          />
        }
        fullName={candidate.fullName}
        linkedinUrl={candidate.linkedinUrl}
        nameAction={pencil("identity", "details")}
        title={candidate.title}
        processLine={statusControls("min-w-[140px] max-w-[60%]", true)}
        processLineClassName={takenByRail}
        contacts={candidate.contacts}
        onEditContacts={canWrite ? () => setContactWindow("details") : undefined}
        onShowContacts={() => setContactWindow("read")}
        onWriteEmail={emailWritable ? () => setContactWindow("email") : undefined}
        emailNote={doNotContact ? "Do not contact" : undefined}
        phoneActions={
          canWrite && primaryPhone ? (
            <>
              <PhoneNumberLink phone={primaryPhone} reach={phoneReach} className="transition hover:text-u-accent" />
              <WhatsAppLink phone={primaryPhone} reach={phoneReach} size={12} />
              {isReachable(phoneReach) && <CopyPhoneButton phone={primaryPhone} reach={phoneReach} size={11} />}
            </>
          ) : undefined
        }
        employer={{ name: candidate.companyName, logoUrl: candidate.companyLogoUrl, onOpen: onOpenCompany }}
        location={[candidate.locationCity, candidate.locationCountry].filter(Boolean).join(" · ")}
      >
        {personRecord.data && <PersonTagsSection person={personRecord.data} className={cn("mt-3", takenByRail)} />}
        {onPage && canWrite && recordActions("row", takenByRail)}
        {canWrite && <DoNotContactStrip personId={candidate.personId} />}
        {canWrite && <ProcessingRestrictedStrip personId={candidate.personId} />}
      </PersonHeaderLayout>
      {contactWindow === "details" && (
        <ContactDetailsDialog
          projectId={projectId}
          candidate={candidate}
          lookupOffered={lookup.offered}
          lookupOffReason={lookup.offReason}
          onSaved={onSaved}
          onClose={() => setContactWindow(null)}
        />
      )}
      {contactWindow === "read" && (
        <ContactsReadDialog
          fullName={candidate.fullName}
          contacts={candidate.contacts}
          reach={canWrite ? phoneReach : undefined}
          onClose={() => setContactWindow(null)}
        />
      )}
      {contactWindow === "email" && (
        <EmailComposerDialog
          projectId={projectId}
          candidateId={candidate.id}
          fullName={candidate.fullName}
          onClose={() => setContactWindow(null)}
        />
      )}
      {enrolling && (
        <EnrolDialog
          projectId={projectId}
          scope={{ candidateIds: [candidate.id] }}
          source={`From ${candidate.fullName}'s profile`}
          onClose={() => setEnrolling(false)}
        />
      )}
      {addingToPosition && personRecord.data && (
        <AddPersonToPositionDialog person={personRecord.data} onClose={() => setAddingToPosition(false)} />
      )}
      {drawerTabs.length > 1 ? (
        <DrawerTabBar
          idPrefix={TAB_ID_PREFIX}
          tabs={drawerTabs}
          value={tab}
          onChange={chooseTab}
          counts={{
            notes: notes.data?.filter((note) => !isContactNote(note.kind)).length,
            documents: documents.documents.data?.length || undefined,
          }}
        />
      ) : (
        <div className="h-3.5" />
      )}
    </div>
  );

  const recordBody = (
    <div
      ref={body}
      onDragEnter={(event) => {
        if (canWrite && tab !== "documents" && event.dataTransfer.types.includes("Files")) chooseTab("documents");
      }}
      className="@container relative min-h-0 flex-1 overflow-y-auto px-5"
    >
      <div {...panelProps("profile")}>
        {editing === "identity" ? (
          <section className="border-b border-u-border py-4">
            <SectionHeading>Details</SectionHeading>
            <SectionEditor
              section="identity"
              candidate={candidate}
              save={replace}
              doneMessage={candidatesWording.text("candidateProfile.detailsSavedToast")}
              onDone={finish}
              onCancel={() => setEditing(null)}
            >
              {(form) => (
                <>
                  <IdentityFields
                    register={form.register}
                    errors={form.formState.errors}
                    control={form.control}
                    employerLocked={candidate.triageCompanyId !== null}
                    aiInferred={new Set(candidate.aiInferredFields)}
                  />
                  <LinkedInUrlField
                    register={form.register}
                    error={form.formState.errors.linkedinUrl?.message}
                  />
                </>
              )}
            </SectionEditor>
          </section>
        ) : (
          missingFacts.length > 0 && (
            <div role="group" aria-label="Add to the profile" className="flex flex-wrap gap-1.5 pt-3">
              {missingFacts.map((fact) => (
                <button
                  key={fact.label}
                  type="button"
                  disabled={editing !== null}
                  onClick={() => {
                    startEditing(fact.section);
                    scrollToFold(fact.section);
                  }}
                  className="flex items-center gap-1 rounded-full border border-dashed border-u-border-strong px-2.5 py-1 text-note text-u-text2 transition hover:border-u-text3 hover:text-u-text disabled:cursor-not-allowed disabled:opacity-50"
                >
                  <Icon d={ICONS.plus} size={12} />
                  {fact.label}
                </button>
              ))}
            </div>
          )
        )}

        {/* Two columns only while the first has something in it: an empty profile left a blank half-screen. */}
        <div className="grid @[62rem]:items-start @[62rem]:gap-x-8 @[62rem]:has-[>div:first-child:not(:empty)]:grid-cols-2">
          <div className="min-w-0">
            {(candidate.summary || editing === "summary") && (
              <CollapsibleSection
                {...foldProps("summary")}
                title="Summary"
                summary={firstLine(candidate.summary)}
                action={pencil("summary", "summary")}
              >
                {editing === "summary" ? (
                  <SectionEditor
                    section="summary"
                    candidate={candidate}
                    save={replace}
                    doneMessage={candidatesWording.text("candidateProfile.summarySavedToast")}
                    onDone={finish}
                    onCancel={() => setEditing(null)}
                  >
                    {(form) => (
                      <SummaryFields register={form.register} errors={form.formState.errors} />
                    )}
                  </SectionEditor>
                ) : (
                  <ClampedText
                    text={candidate.summary ?? ""}
                    className="max-w-[75ch] text-[13px]/[1.6] text-u-text2"
                  />
                )}
              </CollapsibleSection>
            )}

            {(candidate.career.length > 0 || editing === "experience") && (
              <CollapsibleSection
                {...foldProps("experience")}
                title="Experience"
                count={candidate.career.length > 0 ? candidate.career.length : undefined}
                summary={careerSummary(candidate.career)}
                action={pencil("experience", "experience")}
              >
                {editing === "experience" ? (
                  <SectionEditor
                    section="experience"
                    candidate={candidate}
                    save={replace}
                    doneMessage={candidatesWording.text("candidateProfile.experienceSavedToast")}
                    onDone={finish}
                    onCancel={() => setEditing(null)}
                  >
                    {(form) => (
                      <CareerFields
                        control={form.control}
                        register={form.register}
                        errors={form.formState.errors}
                      />
                    )}
                  </SectionEditor>
                ) : (
                  <CareerTimeline career={candidate.career} />
                )}
              </CollapsibleSection>
            )}

            {candidate.education.length > 0 && (
              <CollapsibleSection
                id="education"
                open={sections.isOpen("education")}
                onToggle={() => sections.toggle("education")}
                title="Education"
                count={candidate.education.length}
                summary={candidate.education[0].school ?? candidate.education[0].degree}
              >
                <EducationList education={candidate.education} />
              </CollapsibleSection>
            )}

            <ResearchedProfileSections details={personRecord.data?.research} fold={researchFold} />
          </div>
          <div className="min-w-0">
            <CollapsibleSection
              {...foldProps("background")}
              title="Background"
              summary={joinFacts([
                canWrite ? nationalityName(background.data?.nationality ?? null) : null,
                candidate.yearsExperience ? `${candidate.yearsExperience} yrs` : null,
                candidate.languages.length > 0 ? countOf(candidate.languages.length, "language") : null,
              ])}
              action={backgroundActions}
            >
              {editing === "background" ? (
                <SectionEditor
                  section="background"
                  candidate={candidate}
                  save={replace}
                  seed={{
                    localNational: background.data?.localNational ?? "",
                    nationality: background.data?.nationality ?? "",
                    gender: background.data?.gender ?? "",
                  }}
                  alsoSave={saveBackground}
                  doneMessage={candidatesWording.text("candidateProfile.backgroundSavedToast")}
                  onDone={finishBackground}
                  onCancel={() => setEditing(null)}
                >
                  {(form) => (
                    <>
                      <BackgroundFields
                        register={form.register}
                        errors={form.formState.errors}
                        aiInferred={new Set(candidate.aiInferredFields)}
                      />
                      <BackgroundStaffNote className="mb-2" />
                    </>
                  )}
                </SectionEditor>
              ) : (
                <>
                  <DetailGrid wide>
                    <DetailTile
                      label="Seniority"
                      value={candidate.seniority}
                      badge={candidate.aiInferredFields.includes("seniority") ? <AiInferredBadge /> : undefined}
                    />
                    {canWrite && !background.isError && (
                      <>
                        <DetailTile
                          label="Local national"
                          value={localNationalLabel(background.data?.localNational ?? null)}
                          emptyLabel={LOCAL_NATIONAL_UNSET}
                        />
                        <DetailTile
                          label="Nationality"
                          value={nationalityName(background.data?.nationality ?? null)}
                          emptyLabel="Not recorded"
                        />
                        <DetailTile
                          label="Gender"
                          value={candidateGenderLabel(background.data?.gender ?? null)}
                          emptyLabel="Not recorded"
                        />
                      </>
                    )}
                    <DetailTile
                      label="Experience"
                      value={candidate.yearsExperience ? `${candidate.yearsExperience} years` : null}
                      badge={
                        candidate.aiInferredFields.includes("yearsExperience") ? <AiInferredBadge /> : undefined
                      }
                    />
                  </DetailGrid>
                  {canWrite && background.isError && (
                    // A refused read is not an empty record: Not confirmed and Not recorded would state as fact
                    // what nobody could read, beside a pencil that cannot open.
                    <div
                      role="alert"
                      className="mt-3 flex flex-col items-start gap-2 rounded-xl border border-u-border bg-u-bg p-4 text-note text-u-text2"
                    >
                      <span>
                        {candidatesWording.text("candidateProfile.couldntLoadTheBackground")} {messageFor(background.error)}
                      </span>
                      <button
                        type="button"
                        onClick={() => void background.refetch()}
                        className="font-medium text-u-accent hover:underline"
                      >
                        Try again
                      </button>
                    </div>
                  )}
                  {candidate.languages.length > 0 && <PillRow label="Languages" values={candidate.languages} />}
                  {candidate.skills.length > 0 && <PillRow label="Skills" values={candidate.skills} />}
                  {canWrite && <BackgroundStaffNote className="mt-3" />}
                </>
              )}
            </CollapsibleSection>

            {canWrite && (
              <CollapsibleSection
                {...foldProps("compensation")}
                title="Compensation"
                summary={compensationFoldSummary(compensation)}
                action={pencil("compensation", "compensation")}
              >
                {editing === "compensation" ? (
                  <SectionEditor
                    section="compensation"
                    candidate={candidate}
                    save={replace}
                    doneMessage={candidatesWording.text("candidateProfile.compensationUpdatedToast")}
                    onDone={finish}
                    onCancel={() => setEditing(null)}
                    footer="plain"
                  >
                    {(form) => (
                      <>
                        <CompensationFields
                          register={form.register}
                          errors={form.formState.errors}
                          control={form.control}
                          watch={form.watch}
                          setValue={form.setValue}
                          briefCurrency={briefCurrency}
                          storedCurrency={compensation.currency}
                          storedNoticePeriod={compensation.noticePeriod}
                        />
                        <MoveExpectationsFields
                          register={form.register}
                          errors={form.formState.errors}
                          watch={form.watch}
                          setValue={form.setValue}
                        />
                      </>
                    )}
                  </SectionEditor>
                ) : (
                  <CompensationSummary compensation={compensation} />
                )}
              </CollapsibleSection>
            )}

            {visibleColumns.length > 0 && (
              <CollapsibleSection
                {...foldProps("columns")}
                title="Your columns"
                count={visibleColumns.length}
                summary={joinFacts(
                  visibleColumns.map((column) => customValueOf(column, candidate.customFields)),
                )}
                action={pencil("columns", "your columns")}
              >
                {editing === "columns" ? (
                  <ColumnsEditor
                    columns={visibleColumns}
                    candidate={candidate}
                    save={replace}
                    onDone={finish}
                    onCancel={() => setEditing(null)}
                  />
                ) : (
                  <DetailGrid>
                    {visibleColumns.map((column) => (
                      <DetailTile
                        key={column.id}
                        label={column.label}
                        value={customValueOf(column, candidate.customFields)}
                      />
                    ))}
                  </DetailGrid>
                )}
              </CollapsibleSection>
            )}
          </div>
        </div>

        <p className={cn("py-4 font-mono text-[11px] text-u-text3", takenByRail)}>
          Added {formatInstantDate(candidate.addedAt)}
          {candidate.enrichedAt && ` · Researched ${formatInstantDate(candidate.enrichedAt)}`}
          {capturedFrom && (
            <>
              {" · "}
              <a
                href={capturedFrom}
                target="_blank"
                rel="noreferrer noopener"
                className="hover:text-u-text hover:underline"
              >
                Captured from {new URL(capturedFrom).hostname}
              </a>
            </>
          )}
        </p>
      </div>

      <div {...panelProps("outreach")}>
        {canWrite && (
          <>
            <MeetingsSection
              projectId={projectId}
              candidateId={candidate.id}
              personId={candidate.personId}
              fullName={candidate.fullName}
              candidateStatus={candidate.status}
              emails={candidate.contacts.emails}
              onShowCopilot={showCopilot}
              onLogMeeting={(meeting) => setLog({ kind: "meeting", meetingId: meeting.id })}
              actions={(bookCall) => (
                <>
                  <CandidateOutreachButtons
                    projectId={projectId}
                    candidateId={candidate.id}
                    fullName={candidate.fullName}
                    sequenceHeldBy={sequenceHeldBy}
                    between={
                      bookCall && (
                        <Button variant="secondary" size="xs" onClick={bookCall}>
                          <Icon d={ICONS.calendar} size={13} />
                          Book a meeting
                        </Button>
                      )
                    }
                    below={<LogContactRow onLog={(kind) => setLog({ kind, meetingId: null })} />}
                  />
                  <OutreachSection
                    projectId={projectId}
                    candidateId={candidate.id}
                    firstName={firstName}
                    candidateStatus={candidate.status}
                    open={sections.isOpen("outreach")}
                    onToggle={() => sections.toggle("outreach")}
                    isSettingStatus={changeStatus.isPending}
                    onSetStatus={(status) =>
                      changeStatus.mutate({ candidateId: candidate.id, name: candidate.fullName, status, previous: candidate.status })
                    }
                  />
                </>
              )}
              renderPast={(past) => (
                <DrawerOutreachTimeline
                  projectId={projectId}
                  candidateId={candidate.id}
                  firstName={firstName}
                  executive={executiveFace}
                  past={past}
                  focus={outreachNoteFocus}
                />
              )}
            />
            <section aria-label="Contact" className={cn("border-t border-u-border py-4", takenByRail)}>
              <div className="mb-1 flex items-center gap-2">
                <h3 className="type-micro-label text-u-text3">Contact</h3>
                <button
                  type="button"
                  aria-label="Edit contact details"
                  onClick={() => setContactWindow("details")}
                  className="ms-auto grid size-7 place-items-center rounded-u-control border border-u-border-strong text-u-text2 hover:text-u-text"
                >
                  <Icon d={ICONS.pencil} size={13} />
                </button>
              </div>
              <ContactChannels
                contacts={candidate.contacts}
                reach={phoneReach}
                lastCall={conversation.data?.keyDates.lastCall}
              />
            </section>
            <NoteComposerModal
              projectId={projectId}
              candidateId={candidate.id}
              fullName={candidate.fullName}
              kind={log?.kind ?? null}
              presetMeetingId={log?.meetingId ?? null}
              onClose={() => setLog(null)}
              onSaved={() => setLog(null)}
            />
          </>
        )}
      </div>

      {canWrite && copilotId && copilotOpenedFor === copilotId && (
        <div {...panelProps("copilot")} className="h-full">
          <CopilotTab
            projectId={projectId}
            candidateId={candidate.id}
            recordingId={copilotId}
            firstName={firstName}
            onShow={() => showCopilot(copilotId)}
          />
        </div>
      )}
      {canWrite && (
        <>
          <div {...panelProps("notes")}>
            <NotesSection
              projectId={projectId}
              candidateId={candidate.id}
              focus={noteFocus}
              onShowContactNote={showContactNote}
              onSetNextAction={(note) => openNextAction(null, note)}
            />
          </div>
          <div {...panelProps("documents")} className="h-full py-4">
            <DocumentsPanel
              scope={documentScope}
              documents={documents}
              personName={firstName}
              onPreview={openPreview}
            />
          </div>
          <div {...panelProps("assessment")}>
            {assessmentOpened && (
              <AssessmentTab
                projectId={projectId}
                editor={scorecard}
                report={{
                  candidateId: candidate.id,
                  candidateName: candidate.fullName,
                  positionTitle: outlet?.project.positionTitle ?? "this position",
                  compensation: candidate.compensation,
                  onOpenDocuments: () => chooseTab("documents"),
                }}
              />
            )}
          </div>
          <div {...panelProps("activity")} className="pb-4">
            <ActivityTimeline
              scope={{ kind: "position", projectId, candidateId: candidate.id }}
              executive={executiveFace}
              documents={documents.documents.data}
              destinations={{
                onShowNote: showNote,
                onOpenTab: openTab,
                onShowContacts: () => setContactWindow(canWrite ? "details" : "read"),
                onOpenMeetings: startCall,
                onOpenTask: (taskId) => openNextAction(taskId),
                onPreviewDocument: openPreview,
              }}
            />
          </div>
        </>
      )}
    </div>
  );

  // On the full page the rail holds the next action: the footer is the Assessment tab's buttons alone there, and a
  // client's Close has nowhere to go back to.
  const recordFooter =
    onPage && !canWrite ? null : (
      <DrawerFooter className={onPage && tab !== "assessment" ? "xl:hidden" : undefined}>
        {canWrite &&
          (tab === "assessment" ? (
            <NextActionSquare
              projectId={projectId}
              candidateId={candidate.id}
              firstName={firstName}
              onCompleted={() => setNextActionDone(true)}
              onOpen={openNextAction}
              onShowNote={showNote}
              className={takenByRail}
            />
          ) : (
            nextActionBar("min-w-0 flex-1")
          ))}
        {canWrite && tab === "assessment" && <ScorecardFooterActions scorecard={scorecard} />}
        {canWrite && !onPage && (
          <MoreActionsMenu
            onAddNote={startNote}
            onSetNextAction={() => openNextAction(null)}
            onBookCall={startCall}
            onAddToPosition={addToPosition}
            onRemove={onRemove && (() => onRemove(candidate))}
          />
        )}
        {!canWrite && (
          <Button type="button" variant="secondary" className="ms-auto" onClick={onClose}>
            Close
          </Button>
        )}
      </DrawerFooter>
    );

  return (
    <>
      {changeStatus.dialog}
      {onPage && stepper ? (
        <RecordPageLayout
          header={recordHeader}
          body={recordBody}
          footer={recordFooter}
          rail={
            <RecordDetailsRail
              projectId={projectId}
              candidate={candidate}
              canWrite={canWrite}
              person={personRecord.data}
              status={statusControls("w-full")}
              actions={canWrite ? recordActions("rail") : undefined}
              nextAction={canWrite ? nextActionBar("w-full", true) : undefined}
              clientVisibility={canWrite ? clientVisibility?.(candidate, onSaved) : undefined}
              reach={canWrite ? phoneReach : undefined}
              lastCall={conversation.data?.keyDates.lastCall}
              onEditContacts={canWrite ? () => setContactWindow("details") : undefined}
              onAddToPosition={addToPosition}
            />
          }
        />
      ) : (
        <>
          {recordHeader}
          {recordBody}
          {recordFooter}
        </>
      )}

      {canWrite && (
        <NextActionModal
          target={nextAction}
          onClose={() => setNextAction(null)}
          onCompleted={() => setNextActionDone(true)}
        />
      )}

      {canWrite && (
        <DocumentPreviewSheet
          scope={documentScope}
          documents={documents}
          target={preview}
          onTargetChange={setPreview}
          onClose={closePreview}
        />
      )}
    </>
  );
}

/**
 * The Assessment tab's own foot, one primary action at a time: Review the AI drafts while any wait (#1469), then Submit
 * assessment, asked once over the totals; once submitted and unchanged, who reviewed it and when, and no button.
 */
function ScorecardFooterActions({ scorecard }: { scorecard: ScorecardEditor }) {
  const [isConfirming, setConfirming] = useState(false);
  const saved = scorecard.saved.data;
  const pending = scorecard.pendingDrafts.length;
  if (!saved) return null;
  if (scorecard.isSubmitted) {
    return (
      <span className="ms-auto flex min-w-0 items-center gap-1.5 text-note text-u-text2">
        <Icon d={ICONS.check} size={13} className="flex-none text-u-direct" />
        <span className="truncate">
          <span className="font-semibold text-u-direct">Reviewed</span> · {saved.reviewedByName ?? "Someone"} ·{" "}
          {formatInstantDate(saved.reviewedAt)}
        </span>
      </span>
    );
  }
  const primaryPlace = cn(!scorecard.isDirty && "ms-auto");
  return (
    <>
      {scorecard.isDirty && (
        <>
          <Button type="button" variant="ghost" className="ms-auto" disabled={scorecard.isBusy} onClick={scorecard.discard}>
            Discard
          </Button>
          <Button
            type="button"
            variant="secondary"
            disabled={scorecard.isBusy}
            loading={scorecard.isSaving && !scorecard.savingReviewed}
            onClick={() => scorecard.save(false)}
          >
            Save draft
          </Button>
        </>
      )}
      {pending > 0 ? (
        <Button type="button" className={primaryPlace} disabled={scorecard.isBusy} onClick={scorecard.openReview}>
          <Icon d={ICONS.sparkle} size={13} />
          Review {pending} AI {pending === 1 ? "draft" : "drafts"}
        </Button>
      ) : (
        <Button type="button" className={primaryPlace} disabled={scorecard.isBusy} onClick={() => setConfirming(true)}>
          Submit assessment
        </Button>
      )}
      <ConfirmDialog
        open={isConfirming}
        title="Submit assessment"
        confirmLabel="Submit assessment"
        tone="primary"
        pending={scorecard.savingReviewed}
        onConfirm={() => scorecard.save(true, () => setConfirming(false))}
        onClose={() => setConfirming(false)}
      >
        <SubmitSummary tally={scorecard.tally} />
        <p>{candidatesWording.text("candidateProfile.yourTeamSeesItAs")}</p>
      </ConfirmDialog>
    </>
  );
}

function SubmitSummary({ tally }: { tally: LiveTally | null }) {
  if (!tally) return null;
  const unscored = tally.criteriaCount - tally.scoredCount;
  return (
    <div className="flex flex-wrap items-baseline gap-x-4 gap-y-1 rounded-u-control bg-u-raised px-3 py-2.5">
      <span>
        <span className="text-lead font-semibold text-u-text">{tally.overall}</span>
        <span className="text-note text-u-text3"> / 100 overall</span>
      </span>
      {tally.panels
        .filter((panel) => panel.criteria.length > 0)
        .map((panel) => (
          <span key={panel.panel} className={cn("text-note", PANEL_LOOK[panel.panel].text)}>
            {PANEL_LOOK[panel.panel].label} {panel.points}/{panel.share}
          </span>
        ))}
      <span className="w-full text-meta text-u-text3">
        {tally.scoredCount} of {tally.criteriaCount} criteria scored
        {unscored > 0 && ` — ${unscored === 1 ? "the unscored one earns" : "an unscored one earns"} nothing`}
      </span>
    </div>
  );
}

/** The footer's ⋯: every drawer action but the next action itself, Remove last and apart. */
function MoreActionsMenu({
  onAddNote,
  onSetNextAction,
  onBookCall,
  onAddToPosition,
  onRemove,
}: {
  onAddNote: () => void;
  onSetNextAction: () => void;
  onBookCall: () => void;
  onAddToPosition?: () => void;
  onRemove?: () => void;
}) {
  const closingThen = (close: () => void, act: () => void) => () => {
    close();
    act();
  };
  return (
    <ActionMenu label="More actions" triggerClassName="size-10 rounded-u-card border-u-border bg-u-surface text-u-text2">
      {(close) => (
        <>
          <MenuItem icon={ICONS.noteBubble} onSelect={closingThen(close, onAddNote)}>
            Add note
          </MenuItem>
          <MenuItem icon={ICONS.checklist} onSelect={closingThen(close, onSetNextAction)}>
            Set next action
          </MenuItem>
          <MenuItem icon={ICONS.phoneCall} onSelect={closingThen(close, onBookCall)}>
            Book a meeting
          </MenuItem>
          {onAddToPosition && (
            <MenuItem icon={ICONS.position} onSelect={closingThen(close, onAddToPosition)}>
              Add to position
            </MenuItem>
          )}
          {onRemove && (
            <>
              <MenuSeparator />
              <MenuItem icon={ICONS.trash} tone="danger" onSelect={closingThen(close, onRemove)}>
                Remove from mandate
              </MenuItem>
            </>
          )}
        </>
      )}
    </ActionMenu>
  );
}

/** The mandate's own columns, edited as a section: the values ride on the same replace, sent alone. */
function ColumnsEditor({
  columns,
  candidate,
  save,
  onDone,
  onCancel,
}: {
  columns: readonly CustomColumn[];
  candidate: Candidate;
  save: (patch: Partial<SaveCandidatePayload>) => Promise<Candidate>;
  onDone: (saved: Candidate) => void;
  onCancel: () => void;
}) {
  const toast = useToast();
  const [values, setValues] = useState<CustomFieldValues>(candidate.customFields ?? {});
  const [error, setError] = useState<string | null>(null);

  const saving = useMutation({
    mutationFn: () => save({ customFields: values }),
    onSuccess: (saved) => {
      toast(candidatesWording.text("candidateProfile.columnsSavedToast"));
      onDone(saved);
    },
    onError: (failure) => setError(messageFor(failure)),
  });

  return (
    <ProfileSectionForm
      onSubmit={(event) => {
        event.preventDefault();
        setError(null);
        saving.mutate();
      }}
      onCancel={onCancel}
      saving={saving.isPending}
      error={error}
    >
      <CustomFieldsFieldset columns={columns} values={values} onChange={setValues} heading={false} />
    </ProfileSectionForm>
  );
}

function SectionHeading({ children }: { children: ReactNode }) {
  return (
    <h3 className="mb-3 font-mono text-[10.5px] font-semibold uppercase tracking-[0.1em] text-u-text3">
      {children}
    </h3>
  );
}

/** A stored column value as the tile shows it: a boolean column's "true" reads as Yes. */
function customValueOf(column: CustomColumn, values: CustomFieldValues): string | null {
  const value = values[column.fieldKey];
  if (!value) return null;
  if (column.dataType === "boolean") return value === "true" ? "Yes" : value === "false" ? "No" : value;
  return value;
}

/** The first line of a paragraph, cut to fit a folded header. */
function firstLine(text: string | null, max = 100): string | null {
  if (!text) return null;
  const line = text.split("\n", 1)[0].trim();
  if (!line) return null;
  return line.length > max ? `${line.slice(0, max - 1).trimEnd()}…` : line;
}

function joinFacts(facts: readonly (string | null | undefined)[]): string | null {
  const present = facts.filter((fact): fact is string => Boolean(fact));
  return present.length > 0 ? present.join(" · ") : null;
}

function countOf(count: number, noun: string): string {
  return `${count} ${count === 1 ? noun : `${noun}s`}`;
}

type OutreachPart = Exclude<DrawerSection, "contact">;

function isOutreachPart(section: DrawerSection | null): section is OutreachPart {
  return section === "outreach" || section === "meetings";
}

interface SectionFocus {
  section: OutreachPart;
  /** Bumped by every new link, so the same section asked for twice scrolls twice. */
  at: number;
}

const SECTION_FIND_ATTEMPTS = 20;
const SECTION_FIND_INTERVAL_MS = 100;

/**
 * Scrolls the Outreach tab to a section once it is drawn. Outreach and Meetings draw only after their own reads land,
 * so it looks again for a couple of seconds; an Outreach with no run draws nothing, and the tab stays at its top.
 */
function scrollToOutreachSection(section: OutreachPart): () => void {
  let attempts = 0;
  let timer: number | undefined;
  const find = () => {
    const panel = document.getElementById(`${TAB_ID_PREFIX}-panel-outreach`);
    const target =
      section === "meetings"
        ? (panel?.querySelector('[data-outreach-part="meetings"]') ??
          panel?.querySelector('section[aria-label="Calls and contact"]'))
        : panel?.querySelector(`#${section}-section-body`)?.closest("section");
    if (target) target.scrollIntoView({ block: "start", behavior: "smooth" });
    else if (++attempts < SECTION_FIND_ATTEMPTS) timer = window.setTimeout(find, SECTION_FIND_INTERVAL_MS);
  };
  timer = window.setTimeout(find, 0);
  return () => window.clearTimeout(timer);
}
