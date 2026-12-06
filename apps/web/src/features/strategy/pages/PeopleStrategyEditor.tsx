import {
  keepPreviousData,
  useInfiniteQuery,
  useMutation,
  useQuery,
  useQueryClient,
  type InfiniteData,
} from "@tanstack/react-query";
import type { RowSelectionState } from "@tanstack/react-table";
import { useEffect, useRef, useState, type ReactNode } from "react";
import { Icon, ICONS } from "../../../components/layout/Icon";
import { FilterRailToggle } from "../../../components/ui/FilterRail";
import { TOOLBAR_COUNT, TOOLBAR_ROW, ToolbarSearch } from "../../../components/ui/Toolbar";
import { EmptyState, FullscreenButton, Spinner } from "../../../components/ui";
import { SegmentedControl } from "../../../components/ui/SegmentedControl";
import { SelectionAction, SelectionActionBar } from "../../../components/ui/SelectionActionBar";
import { useToast } from "../../../components/ui/Toast";
import { cn } from "../../../lib/cn";
import { messageFor } from "../../../lib/errorCodes";
import { LeaveGuard } from "../../../components/layout/LeaveGuard";
import { useAddressedPanel } from "../../../lib/useAddressedPanel";
import { useAutosave } from "../../../lib/useAutosave";
import { FULLSCREEN_PANEL, useFullscreen } from "../../../lib/useFullscreen";
import { hasRoomForRails } from "../../../lib/viewport";
import { useAuth } from "../../auth/AuthProvider";
import { isBillingRefusal } from "../../billing/lib/billingView";
import { CANDIDATES_KEY_PREFIX } from "../../candidates/api/candidatesApi";
import { TRIAGE_KEY_PREFIX } from "../../triage/api/triageApi";
import type { TriageCompanyStatus } from "../../triage/api/types";
import { PERSON_FILING_STAGES, stageByStatus } from "../../triage/lib/triageStages";
import * as peopleApi from "../api/peopleApi";
import * as strategyApi from "../api/strategyApi";
import type { PeopleFilter, PeopleSearchPage, PersonResult, SavedSearch, SearchVisibility } from "../api/types";
import { SaveSearchMenu } from "../components/SaveSearchMenu";
import {
  PeopleFilterSidebar,
  activePeopleAxisCount,
  isEmptyFilter,
} from "../components/people/PeopleFilterSidebar";
import { PersonPreviewDrawer } from "../components/people/PersonPreviewDrawer";
import { PersonCardGrid } from "../components/people/PersonCardGrid";
import { PersonResultsTable } from "../components/people/PersonResultsTable";
import { samePeopleFilter } from "../lib/peopleFilterIdentity";
import { usePeopleView, type PeopleView } from "../lib/usePeopleView";
import { strategyWording } from "../wording";

export const PERSON_PARAM = "person";

/** ContactOut states no page limit; forty pages is the server's own ceiling. */
const MAX_PAGE = 40;

const VIEW_OPTIONS = [
  { value: "table", label: "Table", icon: <Icon d={ICONS.table} size={13} /> },
  { value: "cards", label: "Cards", icon: <Icon d={ICONS.allProjects} size={13} /> },
] as const satisfies readonly { value: PeopleView; label: string; icon: ReactNode }[];

/** What the rail draws until the mandate's stored people filter lands. */
export const NO_PEOPLE_FILTER: PeopleFilter = {
  name: null,
  jobTitles: [],
  titleMatch: null,
  includeRelatedTitles: false,
  recentlyChangedJobs: false,
  excludedJobTitles: [],
  seniorities: [],
  jobFunctions: [],
  skills: [],
  yearsInCurrentRole: [],
  yearsOfExperience: [],
  locations: [],
  locationRadius: null,
  companies: [],
  domains: [],
  companyMatch: null,
  excludedCompanies: [],
  companySizes: [],
  industries: [],
  excludedIndustries: [],
  languages: [],
  education: [],
  keyword: null,
  contactTypes: [],
};

/**
 * Strategy's People mode: filter rail and results. The filter autosaves; Search is a press because unfetched pages are
 * bought from ContactOut (top 25, Load more the next). Pages come from the shared cache when anyone asked the same.
 */
export function PeopleStrategyEditor({
  projectId,
  toggle,
}: {
  projectId: string;
  /** The Companies | People control, drawn by whichever mode is on screen. */
  toggle: ReactNode;
}) {
  const queryClient = useQueryClient();
  const toast = useToast();
  const { user } = useAuth();

  const strategy = useQuery({
    queryKey: strategyApi.STRATEGY_KEY(projectId),
    queryFn: () => strategyApi.getStrategy(projectId),
  });
  const facets = useQuery({
    queryKey: peopleApi.PEOPLE_FACETS_KEY,
    queryFn: peopleApi.getPeopleFacets,
    staleTime: Infinity,
  });

  const [filter, setFilter] = useState<PeopleFilter>(() => strategy.data?.peopleFilter ?? NO_PEOPLE_FILTER);
  const [showFilters, setShowFilters] = useState(hasRoomForRails);
  const [run, setRun] = useState(0);
  const [rowSelection, setRowSelection] = useState<RowSelectionState>({});
  const preview = useAddressedPanel(PERSON_PARAM);
  const [isFullscreen, toggleFullscreen] = useFullscreen();
  const [view, setView] = usePeopleView();

  // Adopted the once, for StrategyEditor's reason: a later response would stomp chips clicked since.
  const hasAdoptedStoredFilter = useRef(strategy.data !== undefined);
  useEffect(() => {
    if (hasAdoptedStoredFilter.current || !strategy.data) return;
    hasAdoptedStoredFilter.current = true;
    setFilter(strategy.data.peopleFilter);
  }, [strategy.data]);

  const filterWrite = useMutation({
    mutationKey: strategyApi.STRATEGY_WRITE_KEY(projectId),
    mutationFn: async (payload: PeopleFilter) => {
      queryClient.setQueryData(strategyApi.STRATEGY_KEY(projectId), await peopleApi.putPeopleFilter(projectId, payload));
      await queryClient.invalidateQueries({ queryKey: peopleApi.PEOPLE_COUNT_KEY(projectId) });
    },
  });
  const autosave = useAutosave<PeopleFilter>((payload) => filterWrite.mutateAsync(payload), {
    onError: (error) => toast.error(messageFor(error)),
  });

  const applyFilter = (next: PeopleFilter) => {
    setFilter(next);
    autosave.schedule(next);
  };

  const count = useQuery({
    queryKey: peopleApi.PEOPLE_COUNT_KEY(projectId),
    queryFn: ({ signal }) => peopleApi.getPeopleCount(projectId, signal),
    placeholderData: keepPreviousData,
  });

  // Seeds run 0 rather than mirroring into state: the grid, Load more and the held marks then read one
  // result set whether it was just bought or read back.
  const restored = useQuery({
    queryKey: peopleApi.PEOPLE_RESULTS_KEY(projectId),
    queryFn: async () => {
      const { pages } = await peopleApi.getPeopleResults(projectId);
      const key = peopleApi.PEOPLE_SEARCH_KEY(projectId, 0);
      if (pages.length === 0) {
        // A set read back on an earlier visit is for a filter that has changed since.
        await queryClient.resetQueries({ queryKey: key, exact: true });
      } else {
        queryClient.setQueryData<InfiniteData<PeopleSearchPage, number>>(key, {
          pages,
          pageParams: pages.map((page) => page.page),
        });
      }
      return pages.length;
    },
    enabled: run === 0,
    staleTime: 0,
    gcTime: 0,
  });

  const results = useInfiniteQuery({
    queryKey: peopleApi.PEOPLE_SEARCH_KEY(projectId, run),
    queryFn: ({ pageParam }) => peopleApi.searchPeople(projectId, pageParam),
    initialPageParam: 1,
    getNextPageParam: (last, pages) => {
      const loaded = pages.reduce((sum, page) => sum + page.people.length, 0);
      return loaded < last.total && last.people.length > 0 && last.page < MAX_PAGE ? last.page + 1 : undefined;
    },
    enabled: run > 0,
    gcTime: Infinity,
    // A retry or a refetch on focus is a second bill for a page not yet cached; neither happens here.
    retry: false,
    staleTime: Infinity,
    refetchOnWindowFocus: false,
  });

  useEffect(() => {
    if (results.error && !isBillingRefusal(results.error)) toast.error(messageFor(results.error));
  }, [results.error, toast]);

  const people = results.data?.pages.flatMap((page) => page.people) ?? [];
  const total = results.data?.pages[0]?.total ?? 0;

  const previewed =
    preview.value === null ? null : (people.find((person) => person.linkedinSlug === preview.value) ?? null);
  const resultsSettled =
    run === 0 ? !restored.isPending && !restored.isFetching : !results.isPending && !results.isFetching;
  const isPreviewedGone = preview.value !== null && previewed === null && resultsSettled;
  useEffect(() => {
    if (isPreviewedGone) preview.close();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [isPreviewedGone]);

  const handleSearch = async () => {
    // The server searches the stored filter, so the last chip click must reach it first — and a
    // search is billed, so one over a filter the server never took is not run at all.
    try {
      await autosave.flush();
    } catch (error) {
      toast.error(messageFor(error));
      return;
    }
    setRowSelection({});
    setRun((current) => current + 1);
  };

  const searching = results.isFetching && !results.isFetchingNextPage;
  /** The rail's Search button and Enter in the name box ask the same of the filter before anything is bought. */
  const canSearch = !isEmptyFilter(filter) && !searching && count.data?.offered !== false;

  const addPeople = useMutation({
    mutationFn: ({ slugs, status }: { slugs: string[]; status: TriageCompanyStatus }) =>
      peopleApi.addPeople(projectId, slugs, status),
    onSuccess: (result, { status }) => {
      const filedAs = new Map(result.filed.map((filed) => [filed.linkedinSlug.toLowerCase(), filed.candidateId]));
      const stamp = (person: PersonResult): PersonResult => {
        const candidateId = filedAs.get(person.linkedinSlug.toLowerCase());
        return candidateId ? { ...person, held: true, candidateId } : person;
      };
      // Marked held in place rather than refetched: a refetch re-asks every page, free but not idle.
      queryClient.setQueryData<InfiniteData<PeopleSearchPage>>(peopleApi.PEOPLE_SEARCH_KEY(projectId, run), (data) =>
        data && {
          ...data,
          pages: data.pages.map((page) => ({
            ...page,
            people: page.people.map(stamp),
          })),
        },
      );
      void queryClient.invalidateQueries({ queryKey: CANDIDATES_KEY_PREFIX(projectId) });
      void queryClient.invalidateQueries({ queryKey: TRIAGE_KEY_PREFIX(projectId) });
      setRowSelection({});
      // Mirrors the Companies bar: an employer the mandate already holds keeps its stage, and saying
      // so is the difference between "moved" and "joined it where it was".
      toast(
        (result.added === 1
          ? strategyWording.text("peopleStrategyEditor.personAddedToToast", {
            added: result.added,
            label: stageByStatus(status).label,
          })
          : strategyWording.text("peopleStrategyEditor.peopleAddedToToast", {
            added: result.added,
            label: stageByStatus(status).label,
          })) +
          (result.elsewhere > 0 ? strategyWording.text("peopleStrategyEditor.atACompanyAlreadyAtToast", {
            elsewhere: result.elsewhere,
          }) : "") +
          (result.skipped > 0 ? strategyWording.text("peopleStrategyEditor.alreadyInThisMandateToast", {
            skipped: result.skipped,
          }) : "") +
          (result.unavailable > 0 ? strategyWording.text("peopleStrategyEditor.needAFreshSearchToast", {
            unavailable: result.unavailable,
          }) : ""),
      );
    },
    onError: (error) => toast.error(messageFor(error)),
  });

  const saveSearch = useMutation({
    mutationFn: async ({ name, visibility }: { name: string; visibility: SearchVisibility }) => {
      await autosave.flush();
      return strategyApi.saveSearch(projectId, name, visibility, "PEOPLE");
    },
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: strategyApi.STRATEGY_KEY(projectId) });
      toast(strategyWording.text("peopleStrategyEditor.searchSavedToast"));
    },
    onError: (error) => toast.error(messageFor(error)),
  });
  const editSearch = useMutation({
    mutationFn: ({ searchId, ...patch }: { searchId: string; name?: string; visibility?: SearchVisibility }) =>
      strategyApi.patchSearch(projectId, searchId, patch),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: strategyApi.STRATEGY_KEY(projectId) }),
    onError: (error) => toast.error(messageFor(error)),
  });
  const overwriteSearch = useMutation({
    mutationFn: async (searchId: string) => {
      await autosave.flush();
      return strategyApi.overwriteSearch(projectId, searchId);
    },
    onSuccess: (search) => {
      void queryClient.invalidateQueries({ queryKey: strategyApi.STRATEGY_KEY(projectId) });
      toast(strategyWording.text("peopleStrategyEditor.updatedToast", { name: search.name }));
    },
    onError: (error) => toast.error(messageFor(error)),
  });
  const deleteSearch = useMutation({
    mutationFn: (searchId: string) => strategyApi.deleteSearch(projectId, searchId),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: strategyApi.STRATEGY_KEY(projectId) });
      toast(strategyWording.text("peopleStrategyEditor.searchDeletedToast"));
    },
    onError: (error) => toast.error(messageFor(error)),
  });

  if (strategy.isError) {
    return <div className="p-10 text-center text-note text-u-text3">
      {strategyWording.text("peopleStrategyEditor.thisMandatesSearchCouldNot")}
    </div>;
  }

  const renderResults = (shown: PersonResult[], loading: boolean) =>
    view === "cards" ? (
      <PersonCardGrid
        people={shown}
        loading={loading}
        total={total}
        rowSelection={rowSelection}
        onRowSelectionChange={setRowSelection}
        onOpen={(person) => preview.open(person.linkedinSlug)}
      />
    ) : (
      <PersonResultsTable
        people={shown}
        loading={loading}
        rowSelection={rowSelection}
        onRowSelectionChange={setRowSelection}
        onOpen={(person) => preview.open(person.linkedinSlug)}
      />
    );

  const peopleSearches = (strategy.data?.searches ?? []).filter((search) => search.kind === "PEOPLE");
  const selectedSlugs = Object.keys(rowSelection);

  return (
    <div className={cn("flex min-h-0 flex-1 flex-col", isFullscreen && FULLSCREEN_PANEL)}>
      <LeaveGuard hasUnsavedChanges={autosave.hasUnsavedChanges} flush={autosave.flush} />
      <div className={TOOLBAR_ROW}>
        {toggle}
        <ToolbarSearch
          value={filter.name ?? ""}
          onChange={(name) => applyFilter({ ...filter, name: name || null })}
          label="Search people by name"
          placeholder="Search people by name..."
          maxLength={120}
          onEnter={() => {
            if (canSearch) void handleSearch();
          }}
        />
        <SaveSearchMenu
          searches={peopleSearches}
          isActive={(search: SavedSearch) => search.peopleFilter !== null && samePeopleFilter(filter, search.peopleFilter)}
          viewerId={user?.id ?? null}
          onSave={(name, visibility) => saveSearch.mutate({ name, visibility })}
          onLoad={(search) => search.peopleFilter && applyFilter(search.peopleFilter)}
          onRename={(searchId, name) => editSearch.mutate({ searchId, name })}
          onSetVisibility={(searchId, visibility) => editSearch.mutate({ searchId, visibility })}
          onOverwrite={(searchId) => overwriteSearch.mutate(searchId)}
          onDelete={(searchId) => deleteSearch.mutate(searchId)}
          saving={saveSearch.isPending}
        />
        <FilterRailToggle
          open={showFilters}
          onToggle={() => setShowFilters((shown) => !shown)}
          variant="toolbar"
          badge={
            strategy.isPending ? (
              <span className="h-[15px] w-[15px] animate-pulse rounded-u-control bg-u-raised" />
            ) : (
              <span className={TOOLBAR_COUNT}>{activePeopleAxisCount(filter)}</span>
            )
          }
        />
        <SegmentedControl
          label="View"
          options={VIEW_OPTIONS}
          value={view}
          onChange={setView}
          className="hidden md:ms-auto md:inline-flex"
        />
      </div>

      <div className="flex min-h-0 flex-1">
        {showFilters && (
          <PeopleFilterSidebar
            facets={facets.data}
            facetsError={facets.isError}
            filter={filter}
            count={count.data}
            countPending={count.isFetching || autosave.status === "saving"}
            onChange={applyFilter}
            onSearch={() => void handleSearch()}
            searching={searching}
            onClose={() => setShowFilters(false)}
          />
        )}

        <div className="flex min-w-0 flex-1 flex-col gap-3 p-2">
          <div className="flex min-h-0 flex-1 flex-col">
            {(run === 0 && restored.isFetching) || (results.isFetching && !results.data) ? (
              renderResults([], true)
            ) : !results.data ? (
              <EmptyState
                icon={<Icon d={ICONS.members} size={22} />}
                title="Search ContactOut for people"
                body={
                  isEmptyFilter(filter)
                    ? strategyWording.text("peopleStrategyEditor.searchANameAboveOr")
                    : strategyWording.text("peopleStrategyEditor.pressSearchToBringIn")
                }
              />
            ) : people.length === 0 ? (
              <EmptyState
                icon={<Icon d={ICONS.search} size={22} />}
                title="Nobody matched"
                body={strategyWording.text("peopleStrategyEditor.loosenTheFilterAndSearch")}
              />
            ) : (
              renderResults(people, results.isFetchingNextPage)
            )}
            {selectedSlugs.length > 0 && (
              <SelectionActionBar
                count={selectedSlugs.length}
                noun="person"
                plural="people"
                onClear={() => setRowSelection({})}
              >
                {PERSON_FILING_STAGES.map((stage) => (
                  <SelectionAction
                    key={stage.status}
                    icon={stage.icon}
                    label={stage.label}
                    tone={stage.status === "declined" ? "danger" : "neutral"}
                    disabled={addPeople.isPending}
                    onClick={() => addPeople.mutate({ slugs: selectedSlugs, status: stage.status })}
                  />
                ))}
              </SelectionActionBar>
            )}
          </div>
          <div className="flex items-center justify-between gap-3 px-1">
            <span className="text-meta text-u-text3">
              {results.data ? `Showing ${people.length.toLocaleString()} of ${total.toLocaleString()}` : ""}
            </span>
            <div className="flex items-center gap-3">
              {results.hasNextPage && (
                <button
                  type="button"
                  onClick={() => void results.fetchNextPage()}
                  disabled={results.isFetchingNextPage}
                  className="inline-flex items-center gap-1.5 rounded-[6px] border border-u-border-strong px-3 py-1.5 text-note font-medium text-u-text2 transition hover:text-u-text disabled:opacity-40"
                >
                  {results.isFetchingNextPage && <Spinner />}
                  Load 25 more
                </button>
              )}
              <FullscreenButton active={isFullscreen} onToggle={toggleFullscreen} />
            </div>
          </div>
        </div>
      </div>
      <PersonPreviewDrawer
        projectId={projectId}
        person={previewed}
        onClose={preview.close}
        onAdd={(person, status) => addPeople.mutate({ slugs: [person.linkedinSlug], status })}
        adding={addPeople.isPending}
      />
    </div>
  );
}
