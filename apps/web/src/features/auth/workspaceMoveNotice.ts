import type { User, WorkspaceSummary } from "./api/types";
import { signInWording } from "./wording";

/**
 * Why a tab restarted after a refresh moved its session. It has to outlive the reload that follows,
 * so it waits in sessionStorage and is shown once by whichever screen renders the topbar next.
 */
const NOTICE_KEY = "lm.workspace.moved";

export function describeWorkspaceMove(left: WorkspaceSummary | null, moved: User): string {
  if (!moved.workspace) {
    return left?.name != null
      ? signInWording.text("workspaceMoveNotice.youNoLongerHaveAccess", { name: left.name })
      : signInWording.text("workspaceMoveNotice.youNoLongerHaveAccessToThatWorkspace");
  }
  const stillMember = moved.workspaces.some((workspace) => workspace.id === left?.id);
  if (!left || stillMember) {
    return signInWording.text("workspaceMoveNotice.youreNowIn", { name: moved.workspace.name });
  }
  return signInWording.text("workspaceMoveNotice.youNoLongerHaveAccessTo", {
    leftWorkspace: left.name,
    currentWorkspace: moved.workspace.name,
  });
}

export function rememberWorkspaceMove(message: string): void {
  try {
    sessionStorage.setItem(NOTICE_KEY, message);
  } catch {
    // A private window may refuse storage; the move itself still happens, just unexplained.
  }
}

export function takeWorkspaceMove(): string | null {
  try {
    const message = sessionStorage.getItem(NOTICE_KEY);
    sessionStorage.removeItem(NOTICE_KEY);
    return message;
  } catch {
    return null;
  }
}
