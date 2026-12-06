import { zodResolver } from "@hookform/resolvers/zod";
import { useMutation } from "@tanstack/react-query";
import { useEffect, useRef, useState, type ReactNode } from "react";
import { FormProvider, useForm } from "react-hook-form";
import { Icon, ICONS } from "../../../components/layout/Icon";
import { Button, FormError, useToast } from "../../../components/ui";
import { PanelCloseButton } from "../../../components/ui/PanelCloseButton";
import { ApiRequestError } from "../../../lib/apiClient";
import { codeOf, messageFor } from "../../../lib/errorCodes";
import { profileSlugOf } from "../../../lib/linkedinUrls";
import { useSubmitShortcut } from "../../../lib/useSubmitShortcut";
import type { CustomColumn, CustomFieldValues } from "../../customcolumns/api/types";
import { CustomFieldsFieldset } from "../../customcolumns/components/CustomFieldsFieldset";
import { useWorkspaceCurrency } from "../../workspace/lib/useWorkspaceCurrency";
import { usePipelineCatalog } from "../../workspace/lib/usePipelineCatalog";
import * as candidatesApi from "../api/candidatesApi";
import type { Candidate, SaveCandidatePayload } from "../api/types";
import {
  backgroundChoicesOf,
  candidateSchema,
  hasBackgroundChoice,
  refineCompensation,
  EMPTY_FORM,
  payloadOf,
  type CandidateForm,
  type ParsedCandidateForm,
} from "../lib/candidateForm";
import { startingStatusKey } from "../lib/pipelineStatus";
import { useExitReasonPrompt } from "../lib/useExitReasonPrompt";
import {
  BackgroundFields,
  BackgroundStaffNote,
  CareerFields,
  CompensationFields,
  ContactEntriesFields,
  IdentityFields,
  NoteFields,
  StatusField,
  SummaryFields,
} from "./CandidateFieldGroups";
import { PossibleDuplicateDialog } from "./PossibleDuplicateDialog";
import { ProfileLookupStep } from "./ProfileLookupStep";
import { candidatesWording } from "../wording";

/** An add the server paused on: the payload as sent, and the people of that name at that employer. */
interface PausedAdd {
  payload: SaveCandidatePayload;
  personIds: string[];
}

/** The company a new executive is being added at, if the panel was opened from a company's row. */
export interface CandidateCompanyContext {
  triageCompanyId: string;
  companyName: string;
}

/**
 * A new executive, as one form with every section open, led by a LinkedIn lookup that fills it. Opened from a
 * company's row the employer is that company, read-only (the server ignores a typed one); from the toolbar it is free
 * text, and lands in the universe when it is the employer the lookup found. Mounted fresh on each open.
 */
export function AddCandidateForm({
  projectId,
  company,
  customColumns,
  defaultCurrency,
  onClose,
  onSaved,
  onMarkNoExecutiveFound,
}: {
  projectId: string;
  company: CandidateCompanyContext | null;
  /** This mandate's own person columns, filled in the same save as the fields above them. */
  customColumns: readonly CustomColumn[];
  /** The brief's currency, which a package is quoted in until somebody says otherwise. */
  defaultCurrency?: string | null;
  onClose: () => void;
  /** The created profile — the panel moves on to reading it. */
  onSaved: (saved: Candidate) => void;
  /** The research's other outcome — flags the company and closes this panel. Only offered when the
   *  panel was opened from a company's row, where there is a company to flag. */
  onMarkNoExecutiveFound?: () => void;
}) {
  const toast = useToast();
  const { currency: workspaceCurrency } = useWorkspaceCurrency();
  const [submitError, setSubmitError] = useState<string | null>(null);
  // Outside react-hook-form: its schema is a fixed shape and these keys are the project's, decided at
  // runtime. They still travel in the same submit, so a save is one request and one audit event.
  const [customFields, setCustomFields] = useState<CustomFieldValues>({});
  const [lookedUpUrl, setLookedUpUrl] = useState<string | null>(null);

  const form = useForm<CandidateForm, unknown, ParsedCandidateForm>({
    resolver: zodResolver(candidateSchema.superRefine(refineCompensation)),
    defaultValues: {
      ...EMPTY_FORM,
      employerName: company?.companyName ?? "",
      currency: defaultCurrency ?? workspaceCurrency,
    },
  });
  const { register, formState } = form;

  // The seeded starting status may be retired; start where the server would file someone given none.
  const { catalog, isLoaded } = usePipelineCatalog();
  const startingKey = isLoaded ? startingStatusKey(catalog) : null;
  // Only a value nobody picked is replaced: the form's own default, or the starting status set here before.
  const autoStatus = useRef(EMPTY_FORM.status);
  useEffect(() => {
    if (!startingKey || form.getValues("status") !== autoStatus.current) return;
    autoStatus.current = startingKey;
    form.setValue("status", startingKey);
  }, [form, startingKey]);

  const formEl = useRef<HTMLFormElement>(null);
  const handleSubmitShortcut = useSubmitShortcut(() => formEl.current?.requestSubmit());

  const [pausedAdd, setPausedAdd] = useState<PausedAdd | null>(null);
  const exitPrompt = useExitReasonPrompt();
  // From the press until the reason is answered or cancelled: the reasons' read is a wait, and a second press in it
  // would file the person twice.
  const [isAskingWhy, setIsAskingWhy] = useState(false);

  const save = useMutation({
    mutationFn: async (payload: SaveCandidatePayload) => {
      const saved = await candidatesApi.createCandidate(projectId, payload);
      // Background has its own staff-only door (#1468), so it follows the add. Over someone the workspace already
      // knew it only fills what nobody recorded, as the add itself does with the rest of the profile.
      const choices = form.getValues();
      if (hasBackgroundChoice(choices)) {
        try {
          const held = await candidatesApi.getBackground(projectId, saved.id);
          const chosen = backgroundChoicesOf(choices);
          await candidatesApi.saveBackground(projectId, saved.id, {
            localNational: held.localNational ?? chosen.localNational,
            nationality: held.nationality ?? chosen.nationality,
            gender: held.gender ?? chosen.gender,
            version: held.version,
          });
        } catch {
          toast.error(candidatesWording.text("addCandidateForm.wasAddedButTheirBackgroundToast", {
            fullName: saved.fullName,
          }));
        }
      }
      return saved;
    },
    onSuccess: (saved, payload) => {
      setPausedAdd(null);
      if (payload.existingPersonId) {
        toast(candidatesWording.text("addCandidateForm.addedToThisPositionTheirToast", { fullName: saved.fullName }));
      } else if (payload.addAsNewPerson) {
        toast(candidatesWording.text("addCandidateForm.addedAsANewPersonToast", { fullName: saved.fullName }));
      } else {
        toast(candidatesWording.text("addCandidateForm.addedToast", { fullName: saved.fullName }));
      }
      onSaved(saved);
    },
    onError: (error, payload) => {
      const code = codeOf(error);
      const namesakes = error instanceof ApiRequestError ? (error.problem.personIds ?? []) : [];
      if (code === "CANDIDATE_POSSIBLE_DUPLICATE" && namesakes.length > 0) {
        setPausedAdd({ payload, personIds: namesakes });
        return;
      }
      setPausedAdd(null);
      if (code === "CANDIDATE_ALREADY_MAPPED") {
        form.setError("fullName", { message: messageFor(error) });
        return;
      }
      setSubmitError(messageFor(error));
    },
  });

  return (
    <>
      <div className="relative flex-none border-b border-u-border px-5 py-4">
        <PanelCloseButton onClose={onClose} />
        <h2 className="font-sans text-base font-semibold">Add executive</h2>
        <p className="mt-1 pe-8 font-mono text-[11.5px] text-u-text3">
          {company
            ? candidatesWording.text("addCandidateForm.atCompany", { companyName: company.companyName })
            : candidatesWording.text("addCandidateForm.pasteTheirLinkedinProfileTo")}
        </p>
      </div>

      <FormProvider {...form}>
      <form
        ref={formEl}
        onSubmit={form.handleSubmit((parsed) => {
          if (isAskingWhy || save.isPending) return;
          setSubmitError(null);
          // Only the profile research answered for: an address changed since is a different person.
          const lookedUpProfile =
            lookedUpUrl !== null && profileSlugOf(parsed.linkedinUrl) === profileSlugOf(lookedUpUrl);
          const payload: SaveCandidatePayload = {
            ...payloadOf(parsed, company?.triageCompanyId ?? null),
            customFields,
            ...(lookedUpProfile ? { lookedUpProfile } : {}),
          };
          setIsAskingWhy(true);
          // Added straight out of process is a move like any other: the same dialog asks why before anyone is filed.
          void exitPrompt.ask(
            { name: parsed.fullName.trim(), statusKey: payload.status ?? "" },
            (status, reason) => {
              setIsAskingWhy(false);
              if (status) form.setValue("status", status);
              save.mutate({
                ...payload,
                status: status || undefined,
                ...(reason ? { exitReasonId: reason.reasonId, exitNote: reason.note } : {}),
              });
            },
            () => setIsAskingWhy(false),
          );
        })}
        onKeyDown={handleSubmitShortcut}
        noValidate
        className="flex min-h-0 flex-1 flex-col"
      >
        <div className="min-h-0 flex-1 overflow-y-auto px-5 pt-4">
          <FormError message={submitError} />

          <ProfileLookupStep
            projectId={projectId}
            form={form}
            employerLocked={company !== null}
            onOpenExisting={onSaved}
            onFound={setLookedUpUrl}
          />

          <Section title="Identity">
            <IdentityFields
              register={register}
              errors={formState.errors}
              control={form.control}
              employerLocked={company !== null}
              statusField={<StatusField control={form.control} errors={formState.errors} />}
            />
          </Section>

          <Section title="Contact">
            <div className="mb-4 space-y-4">
              <div>
                <span className="mb-1.5 block font-mono text-[10px] font-semibold uppercase tracking-[0.12em] text-u-text3">
                  Email
                </span>
                <ContactEntriesFields channel="email" />
              </div>
              <div>
                <span className="mb-1.5 block font-mono text-[10px] font-semibold uppercase tracking-[0.12em] text-u-text3">
                  Phone
                </span>
                <ContactEntriesFields channel="phone" />
              </div>
            </div>
          </Section>

          <Section title="Background">
            <BackgroundStaffNote className="-mt-1 mb-3" />
            <BackgroundFields register={register} errors={formState.errors} />
            <SummaryFields register={register} errors={formState.errors} />
          </Section>

          <Section title="Experience">
            <CareerFields control={form.control} register={register} errors={formState.errors} />
          </Section>

          <Section title="Compensation">
            <CompensationFields
              register={register}
              errors={formState.errors}
              control={form.control}
              watch={form.watch}
              setValue={form.setValue}
              briefCurrency={defaultCurrency}
            />
          </Section>

          <Section title="Note">
            <NoteFields register={register} errors={formState.errors} />
          </Section>

          <CustomFieldsFieldset
            columns={customColumns}
            values={customFields}
            onChange={setCustomFields}
          />
        </div>

        <div className="flex flex-none justify-end gap-2 border-t border-u-border px-5 py-3">
          {company && onMarkNoExecutiveFound && (
            <Button
              type="button"
              variant="secondary"
              className="me-auto"
              title={`Mark ${company.companyName} as researched — nobody suitable found`}
              onClick={onMarkNoExecutiveFound}
              disabled={save.isPending}
            >
              <Icon d={ICONS.userX} size={14} />
              No executive found
            </Button>
          )}
          <Button type="button" variant="secondary" onClick={onClose} disabled={save.isPending}>
            Cancel
          </Button>
          <Button type="submit" variant="primary" loading={save.isPending || isAskingWhy}>
            Add executive
          </Button>
        </div>
      </form>
      </FormProvider>

      {exitPrompt.dialog}
      {pausedAdd && (
        <PossibleDuplicateDialog
          fullName={pausedAdd.payload.fullName}
          employerName={company?.companyName ?? pausedAdd.payload.employerName ?? ""}
          personIds={pausedAdd.personIds}
          isSaving={save.isPending}
          onUseExisting={(personId) => save.mutate({ ...pausedAdd.payload, existingPersonId: personId })}
          onAddAsNew={() => save.mutate({ ...pausedAdd.payload, addAsNewPerson: true })}
          onClose={() => setPausedAdd(null)}
        />
      )}
    </>
  );
}

function Section({ title, children }: { title: string; children: ReactNode }) {
  return (
    <section className="mb-2 border-b border-u-border pb-2 last:border-b-0">
      <h3 className="mb-3 font-mono text-[10.5px] font-semibold uppercase tracking-[0.1em] text-u-text3">
        {title}
      </h3>
      {children}
    </section>
  );
}
