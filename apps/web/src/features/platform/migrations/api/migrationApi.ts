import { request } from "../../../../lib/apiClient";
import type { BundleUpload, CreateMigration, MappingChoice, Migration, MigrationFirm, MigrationMapping } from "./types";

/** Platform → Migrations: a firm's data brought in from another system, and its export's upload and check. */
export const MIGRATIONS_KEY = ["platform-migrations"] as const;
export const MIGRATION_KEY = (migrationId: string) => ["platform-migrations", migrationId] as const;
export const MIGRATION_FIRMS_KEY = ["platform-migrations", "firms"] as const;
export const MIGRATION_MAPPING_KEY = (migrationId: string) => ["platform-migrations", migrationId, "mapping"] as const;

const base = (migrationId: string) => `/platform/migrations/${encodeURIComponent(migrationId)}`;

export function listMigrations(signal?: AbortSignal): Promise<Migration[]> {
  return request<Migration[]>("/platform/migrations", { signal });
}

export function getMigration(migrationId: string, signal?: AbortSignal): Promise<Migration> {
  return request<Migration>(base(migrationId), { signal });
}

export function listFirms(signal?: AbortSignal): Promise<MigrationFirm[]> {
  return request<MigrationFirm[]>("/platform/migrations/firms", { signal });
}

export function createMigration(migration: CreateMigration): Promise<Migration> {
  return request<Migration>("/platform/migrations", { method: "POST", body: migration });
}

/** Asks a fresh two-factor code first: the file holds the firm's people. Throws away the last upload. */
export function startUpload(migrationId: string, fileName: string, sizeBytes: number): Promise<BundleUpload> {
  return request<BundleUpload>(`${base(migrationId)}/uploads`, { method: "POST", body: { fileName, sizeBytes } });
}

export function sendPart(migrationId: string, uploadId: string, part: number, bytes: Blob): Promise<void> {
  return request<void>(`${base(migrationId)}/uploads/${encodeURIComponent(uploadId)}/parts/${part}`, {
    method: "PUT",
    body: bytes,
  });
}

export function finishUpload(migrationId: string, uploadId: string): Promise<void> {
  return request<void>(`${base(migrationId)}/uploads/${encodeURIComponent(uploadId)}/finish`, { method: "POST" });
}

export function getMapping(migrationId: string, signal?: AbortSignal): Promise<MigrationMapping> {
  return request<MigrationMapping>(`${base(migrationId)}/mapping`, { signal });
}

/** Saves one choice and answers the whole mapping again, with its counts. */
export function decideMapping(migrationId: string, choice: MappingChoice): Promise<MigrationMapping> {
  return request<MigrationMapping>(`${base(migrationId)}/mapping`, { method: "PUT", body: choice });
}
