import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useMemo, useState } from "react";
import {
  Button,
  ChoiceCardGroup,
  DateInput,
  Field,
  FormError,
  Modal,
  Notice,
  Select,
  useToast,
  type ChoiceCardOption,
} from "../../../components/ui";
import { Icon, ICONS } from "../../../components/layout/Icon";
import { ApiRequestError } from "../../../lib/apiClient";
import { codeOf } from "../../../lib/errorCodes";
import { fieldErrorsFrom } from "../../../lib/formErrors";
import { formatDate } from "../../../lib/format";
import * as clientsApi from "../../clients/api/clientsApi";
import type { Client } from "../../clients/api/types";
import { BusinessUnitCombobox } from "../../clients/components/BusinessUnitCombobox";
import { ClientCombobox } from "../../clients/components/ClientCombobox";
import * as positionApi from "../../position/api/positionApi";
import { RoleTitleCombobox } from "../../position/components/RoleTitleCombobox";
import type { CompanySuggestion } from "../../strategy/api/types";
import { useWorkspaceMode, useWorkspaceVocabulary } from "../../workspace/lib/vocabulary";
import * as projectsApi from "../api/projectsApi";
import type { NewClientPayload, ProjectType } from "../api/types";
import { addDays, daysBetween, mappingTargetFits, todayIso } from "../lib/timeline";
import { positionsWording } from "../wording";

/** Mirrors `@Size(max = 160)` on CreateProjectRequest.positionTitle, so the cap is met at the field. */
const MAX_POSITION_TITLE_LENGTH = 160;

/** Mirrors `@Size(max = 160)` on CreateClientRequest.customName. */
const MAX_BUSINESS_UNIT_NAME_LENGTH = 160;

/** The inputs a rejected create can be attributed to. */
type ProjectField = "businessUnit" | "positionTitle" | "startDate" | "deliveryDate" | "mappingTargetDate";

const PROJECT_TYPE_OPTIONS: readonly ChoiceCardOption<ProjectType>[] = [
  {
    value: "MAPPING",
    title: "Mapping",
    body: "Deliver a mapped executive universe",
    icon: <Icon d={ICONS.globe} size={18} />,
  },
  {
    value: "SEARCH",
    title: "Search",
    body: "Full search through to placement",
    icon: <Icon d={ICONS.briefcase} size={18} />,
  },
];

const TIMELINE_HEADING =
  "mb-4 mt-5 border-t border-u-border pt-4 font-mono text-[10px] font-semibold uppercase tracking-[0.14em] text-u-text3";

/**
 * The New-position modal (`uncava-design/Workspace.dc.html`). Opened from a business unit's drawer,
 * `lockedClientId` — not state — is what gets submitted, so the position cannot land on another unit.
 */
export function NewProjectModal({
  open,
  onClose,
  clients,
  lockedClientId,
}: {
  open: boolean;
  onClose: () => void;
  clients: Client[];
  /** Locks the business unit to this one — set when opening from that unit's drawer. */
  lockedClientId?: string;
}) {
  const queryClient = useQueryClient();
  const toast = useToast();
  const vocabulary = useWorkspaceVocabulary();
  const isAgency = useWorkspaceMode() === "AGENCY";

  const [businessUnitName, setBusinessUnitName] = useState("");
  const [pickedCompany, setPickedCompany] = useState<CompanySuggestion | null>(null);
  const [positionTitle, setPositionTitle] = useState("");
  const [projectType, setProjectType] = useState<ProjectType>("MAPPING");
  const [startDate, setStartDate] = useState(todayIso);
  const [deliveryDate, setDeliveryDate] = useState("");
  const [mappingTargetDate, setMappingTargetDate] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Partial<Record<ProjectField, string>>>({});

  const { data: templates = [] } = useQuery({
    queryKey: positionApi.POSITION_TEMPLATES_KEY,
    queryFn: ({ signal }) => positionApi.listTemplates(signal),
    staleTime: 5 * 60 * 1000,
  });

  // Derived from the prop on every render, never seeded into state: a mount-time seed goes stale the
  // moment this modal is rendered always-mounted with `open` toggled, and would then aim the mandate
  // at whichever client's drawer was opened before. One `locked` value decides both what is rendered
  // and what is submitted — two tests of the same prop are how the shown client and the sent one drift
  // apart, which is the bug this lock exists to close.
  const locked = lockedClientId ? clients.find((client) => client.id === lockedClientId) : undefined;
  const clientsByName = useMemo(
    () => new Map(clients.map((client) => [client.name.toLowerCase(), client])),
    [clients],
  );
  const unitName = businessUnitName.trim();
  const knownUnit = clientsByName.get(unitName.toLowerCase());
  const creatingClient = !lockedClientId && !!unitName && !knownUnit;
  // Only while the field still reads the company's name: typing over a pick makes it a typed name again.
  const companyToFile = creatingClient && pickedCompany?.companyName === unitName ? pickedCompany : null;

  const isMapping = projectType === "MAPPING";
  const windowDays = startDate && deliveryDate ? daysBetween(startDate, deliveryDate) : null;
  const dateOrderError =
    windowDays !== null && windowDays <= 0
      ? isMapping
        ? positionsWording.text("newProjectModal.mapDeliveryDateMustBe")
        : positionsWording.text("newProjectModal.shortlistDeliveryDateMustBe")
      : undefined;

  const create = useMutation({
    mutationFn: async () => {
      const position = {
        positionTitle: positionTitle.trim(),
        projectType,
        startDate: startDate || undefined,
        deliveryDate: deliveryDate || undefined,
        mappingTargetDate: !isMapping && mappingTargetDate ? mappingTargetDate : undefined,
      };
      const heldClientId = lockedClientId || knownUnit?.id;
      if (heldClientId) return projectsApi.createProject({ clientId: heldClientId, ...position });

      const newClient: NewClientPayload = companyToFile
        ? { company: { apolloAccountId: companyToFile.apolloAccountId }, sector: companyToFile.industry ?? undefined }
        : { customName: unitName };
      try {
        // One write, so a position the server refuses takes the new unit with it. Two requests once left the unit
        // behind whenever the position was refused after it.
        return await projectsApi.createProject({ newClient, ...position });
      } catch (refusal) {
        if (codeOf(refusal) !== "CLIENT_ALREADY_EXISTS") throw refusal;
        // The user meant that unit: one renamed since it was picked from the database, or one a colleague made
        // after this modal's list was read.
        const holderId = await holderIdOf(refusal, unitName);
        if (!holderId) throw refusal;
        return projectsApi.createProject({ clientId: holderId, ...position });
      }
    },
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: projectsApi.PROJECTS_KEY });
      void queryClient.invalidateQueries({ queryKey: clientsApi.CLIENTS_KEY });
      toast(positionsWording.text("newProjectModal.positionCreatedYoureItsLeadToast"));
      onClose();
    },
    onError: (mutationError) => {
      // A refusal can mean a colleague holds the name now; a fresh list files the next try under them.
      if (creatingClient) void queryClient.invalidateQueries({ queryKey: clientsApi.CLIENTS_KEY });
      const { fields, formMessage } = fieldErrorsFrom(mutationError, {
        clientId: "businessUnit",
        "newClient.customName": "businessUnit",
        positionTitle: "positionTitle",
        startDate: "startDate",
        deliveryDate: "deliveryDate",
        mappingTargetDate: "mappingTargetDate",
      });
      setFieldErrors(fields);
      setError(formMessage);
    },
  });

  const clearFieldError = (field: ProjectField) =>
    setFieldErrors((current) => (current[field] ? { ...current, [field]: undefined } : current));

  const handleBusinessUnitChange = (name: string) => {
    setBusinessUnitName(name);
    setPickedCompany(null);
    clearFieldError("businessUnit");
  };

  const handlePositionTitleChange = (title: string) => {
    setPositionTitle(title);
    clearFieldError("positionTitle");
  };

  // A mapping project carries no separate mapping target, so leaving Search drops it.
  const handleProjectTypeChange = (type: ProjectType) => {
    setProjectType(type);
    setMappingTargetDate("");
    clearFieldError("mappingTargetDate");
  };
  const handleStartDateChange = (isoDate: string) => {
    setStartDate(isoDate);
    clearFieldError("startDate");
    clearFieldError("deliveryDate");
    clearFieldError("mappingTargetDate");
  };
  const handleDeliveryDateChange = (isoDate: string) => {
    setDeliveryDate(isoDate);
    clearFieldError("deliveryDate");
    clearFieldError("mappingTargetDate");
  };
  const handleMappingTargetChange = (isoDate: string) => {
    setMappingTargetDate(isoDate);
    clearFieldError("mappingTargetDate");
  };

  const submit = () => {
    setError(null);
    const title = positionTitle.trim();
    const refused: Partial<Record<ProjectField, string>> = {};
    if (!lockedClientId && !unitName) {
      refused.businessUnit = positionsWording.text("newProjectModal.chooseAOrNameA", {
        unitLower: vocabulary.unitLower,
      });
    } else if (creatingClient && unitName.length > MAX_BUSINESS_UNIT_NAME_LENGTH) {
      refused.businessUnit = positionsWording.text("newProjectModal.thatNameIsTooLong", {
        maxBusinessUnitNameLength: MAX_BUSINESS_UNIT_NAME_LENGTH,
      });
    }
    if (!title) {
      refused.positionTitle = positionsWording.text("newProjectModal.enterThePositionTitle");
    } else if (title.length > MAX_POSITION_TITLE_LENGTH) {
      refused.positionTitle = positionsWording.text("newProjectModal.thatTitleIsTooLong", {
        maxPositionTitleLength: MAX_POSITION_TITLE_LENGTH,
      });
    }
    if (
      !isMapping &&
      mappingTargetDate &&
      startDate &&
      deliveryDate &&
      !mappingTargetFits(startDate, deliveryDate, mappingTargetDate)
    ) {
      refused.mappingTargetDate = positionsWording.text("newProjectModal.theMappingTargetMustFall");
    }
    setFieldErrors(refused);
    if (Object.keys(refused).length > 0 || dateOrderError) return;
    create.mutate();
  };

  const unitHint = (() => {
    if (locked) return positionsWording.text("newProjectModal.thisPositionBelongsTo", { name: locked.name });
    if (companyToFile)
      return positionsWording.text("newProjectModal.aNewFromTheCompany", { unitLower: vocabulary.unitLower });
    if (creatingClient) return positionsWording.text("newProjectModal.aNewItIsCreated", {
      unitLower: vocabulary.unitLower,
    });
    return undefined;
  })();

  const unitControl = (() => {
    if (lockedClientId) {
      // Disabled rather than replaced by plain text: the user still sees which unit the position
      // is for, and the label keeps a control to name.
      return (
        <Select value={lockedClientId} disabled className="cursor-not-allowed opacity-60">
          <option value={lockedClientId}>{locked?.name ?? `Selected ${vocabulary.unitLower}`}</option>
        </Select>
      );
    }
    if (isAgency) {
      return (
        <ClientCombobox
          value={businessUnitName}
          clients={clients}
          invalid={!!fieldErrors.businessUnit}
          onChange={handleBusinessUnitChange}
          onPickCompany={(company) => {
            handleBusinessUnitChange(company.companyName);
            setPickedCompany(company);
          }}
        />
      );
    }
    return (
      <BusinessUnitCombobox
        value={businessUnitName}
        clients={clients}
        invalid={!!fieldErrors.businessUnit}
        onChange={handleBusinessUnitChange}
      />
    );
  })();

  const showSummary = windowDays !== null && windowDays > 0;

  return (
    // The template list opens over the type cards below the Position field, inside the scrolling body.
    <Modal
      open={open}
      onClose={onClose}
      title="New position"
      onSubmit={submit}
      footer={
        <>
          <Button type="button" variant="secondary" onClick={onClose}>
            Cancel
          </Button>
          <Button type="submit" loading={create.isPending}>
            Create position
          </Button>
        </>
      }
    >
      <FormError message={error} />

      {/* The hint carries the name because a disabled <select> is skipped in a screen reader's forms
          mode — Field renders the hint inside the wrapping <label>, so it reaches the accessible name
          even when the control itself never gets focus. */}
      <Field label={vocabulary.unit} hint={unitHint} error={fieldErrors.businessUnit}>
        {unitControl}
      </Field>

      {/* Picking a template only fills the title: creation seeds the brief from the title on the
          server, through the same keyword match a typed one gets, so no id travels with the form. */}
      <Field label="Position" error={fieldErrors.positionTitle}>
        <RoleTitleCombobox
          value={positionTitle}
          templates={templates}
          busy={false}
          invalid={!!fieldErrors.positionTitle}
          onChange={handlePositionTitleChange}
          onPick={(template) => handlePositionTitleChange(template.title)}
        />
      </Field>

      <div className="mb-4">
        <span className="mb-1.5 block font-mono text-[10px] font-semibold uppercase tracking-[0.12em] text-u-text3">
          Project type
        </span>
        <ChoiceCardGroup
          label="Project type"
          options={PROJECT_TYPE_OPTIONS}
          value={projectType}
          onChange={handleProjectTypeChange}
          className="sm:grid-cols-2"
        />
      </div>

      <div className={TIMELINE_HEADING}>Timeline</div>

      <Field
        label="Project start date"
        hint={positionsWording.text("newProjectModal.defaultsToTodayEditIf")}
        error={fieldErrors.startDate}
      >
        <DateInput value={startDate} onChange={handleStartDateChange} />
      </Field>

      {!isMapping && (
        <Field
          label="Mapping target date"
          hint={positionsWording.text("newProjectModal.whenShouldTheUniverseBe")}
          error={fieldErrors.mappingTargetDate}
        >
          <DateInput
            value={mappingTargetDate}
            min={startDate ? addDays(startDate, 1) : undefined}
            max={deliveryDate || undefined}
            onChange={handleMappingTargetChange}
          />
        </Field>
      )}

      <Field
        label={isMapping ? "Map delivery date" : "Shortlist delivery date"}
        hint={
          isMapping
            ? positionsWording.text("newProjectModal.whenDoesTheExpectThe", { unitLower: vocabulary.unitLower })
            : positionsWording.text("newProjectModal.whenDoesTheExpectTheShortlist", {
              unitLower: vocabulary.unitLower,
            })
        }
        error={dateOrderError ?? fieldErrors.deliveryDate}
      >
        <DateInput value={deliveryDate} min={startDate} onChange={handleDeliveryDateChange} />
      </Field>

      {showSummary && isMapping && (
        <Notice title="Target">
          <div className="text-[13.5px] font-semibold text-u-text">
            Map delivery: {formatDate(deliveryDate)} · Starting {formatDate(startDate)}
          </div>
          <div className="mt-0.5 font-mono text-meta text-u-text2">{windowDays} days from start</div>
        </Notice>
      )}


    </Modal>
  );
}

/**
 * The record a `CLIENT_ALREADY_EXISTS` names; failing that — two creates racing on the name answer without one — the
 * live record of that name, re-read rather than taken from the prop the refusal just proved stale.
 */
async function holderIdOf(refusal: unknown, unitName: string): Promise<string | undefined> {
  if (refusal instanceof ApiRequestError && refusal.problem.clientId) return refusal.problem.clientId;
  const fresh = await clientsApi.clients();
  return fresh.find((client) => !client.archivedAt && client.name.toLowerCase() === unitName.toLowerCase())?.id;
}
