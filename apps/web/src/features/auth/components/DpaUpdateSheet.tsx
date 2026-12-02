import { useState } from "react";
import { useLocation, useNavigate } from "react-router-dom";
import { Button, ConsentCheckbox, FormError, Modal } from "../../../components/ui";
import { DPA_REQUIRED_MESSAGE, messageFor } from "../../../lib/errorCodes";
import type { DpaUpdate } from "../api/types";
import { useAuth } from "../AuthProvider";
import { OUTSIDE_THE_APP } from "./TermsUpdateSheet";

/**
 * Login.dc.html `screen=updated-dpa` (#1332, B18): a workspace that has not accepted the current Data Processing
 * Agreement asks its admins, and only them — the server sends `dpaUpdate` to a holder of `WORKSPACE_MANAGE` alone, so
 * members and client representatives keep working. No close; signing out is the only other way out. The terms sheet
 * comes first when both are owed.
 */
export function DpaUpdateSheet() {
  const { user } = useAuth();
  const { pathname } = useLocation();

  if (
    !user?.dpaUpdate ||
    user.termsUpdateRequired ||
    OUTSIDE_THE_APP.some((prefix) => pathname.startsWith(prefix))
  ) {
    return null;
  }
  return (
    <DpaUpdateDialog
      key={`${user.workspace?.id}:${user.dpaUpdate.version}`}
      update={user.dpaUpdate}
      firm={user.workspace?.name ?? "Your firm"}
    />
  );
}

function DpaUpdateDialog({ update, firm }: { update: DpaUpdate; firm: string }) {
  const { acceptDpa, signOut } = useAuth();
  const navigate = useNavigate();
  const [ticked, setTicked] = useState(false);
  const [tickError, setTickError] = useState<string | undefined>();
  const [formError, setFormError] = useState<string | null>(null);
  const [accepting, setAccepting] = useState(false);

  const handleAccept = async () => {
    if (!ticked) {
      setTickError(DPA_REQUIRED_MESSAGE);
      return;
    }
    setFormError(null);
    setAccepting(true);
    try {
      await acceptDpa(update.version);
    } catch (error) {
      setFormError(messageFor(error));
    } finally {
      setAccepting(false);
    }
  };

  const handleSignOut = async () => {
    await signOut();
    navigate("/login", { replace: true });
  };

  return (
    <Modal
      open
      onClose={() => {}}
      dismissible={false}
      title="Accept the Data Processing Agreement"
      footer={
        <div className="flex w-full flex-col gap-3">
          <Button type="button" loading={accepting} onClick={handleAccept} className="w-full">
            Accept and continue
          </Button>
          <button
            type="button"
            onClick={handleSignOut}
            className="text-center text-note font-medium text-u-text3 hover:text-u-text2"
          >
            Sign out
          </button>
          <p className="font-mono text-meta text-u-text3">Only admins are asked. Your colleagues keep working as usual.</p>
        </div>
      }
    >
      <FormError message={formError} />
      <p className="text-body text-u-text2">
        {firm} decides what happens to the candidate data it keeps here, and Uncava processes it on your behalf. As an
        admin, accept the Data Processing Agreement for your organization to keep using this workspace.
      </p>
      <a
        href={update.url}
        target="_blank"
        rel="noopener noreferrer"
        className="my-4 inline-flex text-note font-medium text-u-accent hover:underline"
      >
        Read the Data Processing Agreement
        <span className="sr-only"> (opens in a new tab)</span>
      </a>
      <ConsentCheckbox
        checked={ticked}
        onChange={(next) => {
          setTicked(next);
          setTickError(undefined);
        }}
        error={tickError}
        className="mb-0"
      >
        I accept the Data Processing Agreement on behalf of this organization.
      </ConsentCheckbox>
    </Modal>
  );
}
