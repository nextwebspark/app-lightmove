import { useQuery } from "@tanstack/react-query";
import { PageHeader } from "../../../components/layout/PageHeader";
import { CardsSkeleton } from "../../../components/ui";
import { messageFor } from "../../../lib/errorCodes";
import { useAuth } from "../../auth/AuthProvider";
import { useDataProtection } from "../../candidates/lib/useDataProtection";
import * as workspaceApi from "../../workspace/api/workspaceApi";
import * as dataRetentionApi from "../api/dataRetentionApi";
import * as candidatePrivacyApi from "../../candidates/api/candidatePrivacyApi";
import { AiOnPeopleCard } from "../components/AiOnPeopleCard";
import { CandidatePrivacyCard } from "../components/CandidatePrivacyCard";
import { CandidateRetentionCard } from "../components/CandidateRetentionCard";
import { ContactLookupCard } from "../components/ContactLookupCard";
import { NeverContactedCard } from "../components/NeverContactedCard";
import { PrivacyRequestsCard } from "../components/PrivacyRequestsCard";
import { SubprocessorChangesCard } from "../components/SubprocessorChangesCard";
import { WorkspaceExportCard } from "../components/WorkspaceExportCard";
import { settingsWording } from "../wording";

/**
 * Settings → Data & retention (`SettingsDataRetention.dc.html`), an admin's: what the AI may do with the workspace's
 * people, and — where the deployment offers the people controls — what candidates are told, how long they are kept
 * (with who is due and the suppression list behind it), and an export of the whole workspace. Every card's
 * explanation is on uncava.com/docs, behind its Learn more. Sub-processor changes are the contract's, so they are
 * drawn whatever the deployment offers.
 */
export function SettingsDataRetentionPage() {
  const dataProtection = useDataProtection();
  const workspace = useQuery({ queryKey: workspaceApi.WORKSPACE_KEY, queryFn: workspaceApi.workspace });
  if (dataProtection.isPending) return <CardsSkeleton />;

  return (
    <>
      <PageHeader
        title="Data & retention"
        subtitle={
          dataProtection.offered
            ? settingsWording.text("settingsDataRetentionPage.privacyRetentionAndWhatThe")
            : settingsWording.text("settingsDataRetentionPage.whatTheAiMayDo")
        }
      />
      <div className="flex flex-col gap-4">
        {workspace.isError ? (
          <p className="text-note text-u-text3">{messageFor(workspace.error)}</p>
        ) : workspace.isPending ? (
          <CardsSkeleton />
        ) : (
          <AiOnPeopleCard controls={workspace.data.aiControls} />
        )}
        <ContactLookupCard />
        {dataProtection.offered ? <DataRetentionSettings /> : <SubprocessorChangesCard />}
      </div>
    </>
  );
}

function DataRetentionSettings() {
  const { user } = useAuth();
  const retention = useQuery({
    queryKey: dataRetentionApi.CANDIDATE_RETENTION_KEY,
    queryFn: ({ signal }) => dataRetentionApi.getCandidateRetention(signal),
  });
  const privacy = useQuery({
    queryKey: candidatePrivacyApi.CANDIDATE_PRIVACY_KEY,
    queryFn: ({ signal }) => candidatePrivacyApi.getCandidatePrivacy(signal),
  });

  return (
    <>
      {privacy.isError ? (
        <p className="text-note text-u-text3">{messageFor(privacy.error)}</p>
      ) : privacy.isPending ? (
        <CardsSkeleton />
      ) : (
        <CandidatePrivacyCard saved={privacy.data} />
      )}
      <PrivacyRequestsCard />
      {retention.isError ? (
        <p className="text-note text-u-text3">{messageFor(retention.error)}</p>
      ) : retention.isPending ? (
        <CardsSkeleton />
      ) : (
        <>
          <CandidateRetentionCard key={String(retention.data.months)} saved={retention.data} />
          <NeverContactedCard saved={retention.data} />
        </>
      )}
      <SubprocessorChangesCard />
      <WorkspaceExportCard workspaceName={user?.workspace?.name ?? "this workspace"} />
    </>
  );
}
