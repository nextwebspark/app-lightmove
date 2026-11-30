import { codeOf } from "../../../../lib/errorCodes";
import * as migrationApi from "../api/migrationApi";

/** Each part is sent once more on a failure before the upload gives up: a dropped connection is not a bad file. */
const ATTEMPTS_PER_PART = 2;

/**
 * Sends a firm's export as the server asks: the name and size first (which asks for a fresh code), then each part as
 * raw bytes, then the finish, which queues the check. Never more than one part is read into a request at a time.
 */
export async function uploadBundle(
  migrationId: string,
  file: File,
  onProgress: (sent: number, of: number) => void,
): Promise<void> {
  const upload = await migrationApi.startUpload(migrationId, file.name, file.size);
  onProgress(0, upload.parts);
  for (let part = 0; part < upload.parts; part++) {
    const bytes = file.slice(part * upload.partSizeBytes, Math.min(file.size, (part + 1) * upload.partSizeBytes));
    await sendOnceMore(() => migrationApi.sendPart(migrationId, upload.uploadId, part, bytes));
    onProgress(part + 1, upload.parts);
  }
  await migrationApi.finishUpload(migrationId, upload.uploadId);
}

async function sendOnceMore(send: () => Promise<void>): Promise<void> {
  for (let attempt = 1; ; attempt++) {
    try {
      await send();
      return;
    } catch (failure) {
      // A refusal of the upload itself says the same the second time.
      if (attempt >= ATTEMPTS_PER_PART || codeOf(failure)?.startsWith("MIGRATION_")) throw failure;
    }
  }
}
