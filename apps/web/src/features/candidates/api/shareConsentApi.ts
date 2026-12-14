import { requestBlob } from "../../../lib/apiClient";
import { saveBlob } from "../../../lib/saveBlob";

/** The consent register as a CSV, saved straight to disk: the workspace's, or one position's answers and their proof. */
export async function saveConsentRegister(projectId?: string): Promise<void> {
  const blob = await requestBlob(
    projectId ? `/projects/${projectId}/export/consent-register` : "/candidates/export/consent-register",
  );
  saveBlob(blob, "uncava-consent-register.csv");
}
