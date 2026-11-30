import { PromptPill } from "../../prompts/components/PromptPill";
import type { Migration } from "../api/types";
import { stageOf } from "../lib/migrationLabels";

/** Where a migration is, as the list and its page both draw it. */
export function StagePill({ migration }: { migration: Migration }) {
  const stage = stageOf(migration);
  return <PromptPill tone={stage.tone}>{stage.label}</PromptPill>;
}
