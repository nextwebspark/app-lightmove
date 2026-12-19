import { useQuery } from "@tanstack/react-query";
import { useMemo } from "react";
import { useAuth } from "../../auth/AuthProvider";
import { isPureClient } from "../../auth/roles";
import * as projectsApi from "../../projects/api/projectsApi";
import type { Project } from "../../projects/api/types";
import { canExecuteProjectWork } from "../../projects/lib/access";
import { livePositions } from "../../projects/lib/filtering";
import * as workspaceApi from "../../workspace/api/workspaceApi";
import * as poolApi from "../api/poolApi";

/**
 * What the Candidates page names things by: the tag catalog, the colleagues who may own someone, and the
 * positions people can be in. Each rides the cache the rest of the app reads it from.
 *
 * <p>`positions` is every live one, for filtering by; `workablePositions` is {@link useWorkablePositions}.
 */
export function usePoolLookups() {
  const tags = useQuery({ queryKey: poolApi.TAGS_KEY, queryFn: ({ signal }) => poolApi.tagCatalog(signal) });
  const members = useQuery({ queryKey: workspaceApi.MEMBERS_KEY, queryFn: workspaceApi.members });
  const projects = useQuery({ queryKey: projectsApi.PROJECTS_KEY, queryFn: projectsApi.projects });
  const workablePositions = useWorkablePositions();

  return useMemo(() => {
    const catalog = tags.data ?? [];
    const staff = (members.data ?? []).filter((member) => !isPureClient(member.roles));
    const positions = livePositions(projects.data ?? []);
    return {
      tags: catalog,
      offeredTags: catalog.filter((tag) => !tag.retired),
      tagsById: new Map(catalog.map((tag) => [tag.id, tag])),
      staff,
      membersByUserId: new Map((members.data ?? []).map((member) => [member.userId, member])),
      positions,
      workablePositions,
    };
  }, [tags.data, members.data, projects.data, workablePositions]);
}

/**
 * The live positions the viewer may add someone to, since adding is the position's own `WORK_EXECUTE`. An archived
 * position is never one. UX only: the server re-reads the seat on every add.
 */
export function useWorkablePositions(): Project[] {
  const { user } = useAuth();
  const projects = useQuery({ queryKey: projectsApi.PROJECTS_KEY, queryFn: projectsApi.projects });
  const userId = user?.id;
  const roles = user?.workspace?.roles;
  return useMemo(
    () => livePositions(projects.data ?? []).filter((project) => canExecuteProjectWork(project, userId, roles)),
    [projects.data, userId, roles],
  );
}
