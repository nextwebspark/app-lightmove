import { useRef } from "react";
import { useNavigate } from "react-router-dom";
import { Modal } from "../../../components/ui";
import { useAuth } from "../../auth/AuthProvider";
import type { CreateWorkspaceRequest, User } from "../../auth/api/types";
import * as workspaceApi from "../api/workspaceApi";
import { OrganisationForm } from "./OrganisationForm";
import { workspaceWording } from "../wording";

/**
 * A further workspace, founded from inside the app: creates it, switches the session into it and opens it. The
 * switch remounts every screen, so nothing may follow it inside the dialog; a failure keeps it open.
 */
export function NewWorkspaceModal({ onClose }: { onClose: () => void }) {
  const { switchWorkspace, reload } = useAuth();
  const navigate = useNavigate();
  // Once created, Continue only retries the switch: creating again would found a second workspace.
  const created = useRef<User | null>(null);

  const createOnce = async (payload: CreateWorkspaceRequest) =>
    (created.current ??= await workspaceApi.createWorkspace(payload));

  return (
    <Modal open onClose={onClose} title="New workspace">
      <OrganisationForm
        editing={null}
        subtitle={workspaceWording.text("newWorkspaceModal.aSeparateWorkspaceWithIts")}
        submit={createOnce}
        onDone={async (answer) => {
          if (!answer.workspace) {
            throw new Error("The server created no workspace");
          }
          try {
            await switchWorkspace(answer.workspace.id);
          } catch (error) {
            await reload();
            throw error;
          }
          navigate("/", { replace: true });
        }}
      />
    </Modal>
  );
}
