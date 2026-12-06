---
name: react
description: apps/web conventions — real stack, tokens and type scale, responsive rules, visual system, copy rules and the frontend traps. Load before any frontend code.
---

# React

> **Stack note (apps/web):** This project is a **Vite 8 + React 19 SPA** (no Next.js, no React Server Components — ignore RSC / `use client` advice; every component runs on the client). Routing is **react-router-dom v7**, server data is **TanStack React Query v5**, tables are **TanStack Table**, forms are **react-hook-form + zod** (`@hookform/resolvers`), styling is **TailwindCSS v4** (CSS-first, no `tailwind.config`) over the design tokens in `apps/web/src/styles/tokens.css`. Tests are **vitest + jsdom + Testing Library**. There is **no Zustand, no shadcn/Radix, no wouter** — shared primitives are hand-rolled in `src/components/ui/`. The HTML mockups in `../uncava-design/` (separate repo) are the source of truth for all UI: read the relevant `*.dc.html` before building a screen, and change colours in tokens.css, never inline. There is one palette and its names are `u-*` (`bg-u-surface`, `text-u-text3`, `text-u-accent`, `bg-u-signal-tint`): the old `panel` / `amber` / `sky` names no longer exist and compile to nothing, so a mockup helmet's `var(--panel)` or `var(--amber)` is written `u-surface` / `u-accent` in the code.
> Type sizes come from the same file: the eight-step scale (`text-eyebrow` · `text-meta` · `text-note` ·
> `text-body` · `text-lead` · `text-subhead` · `text-title` · `text-figure`), each carrying its own
> leading. Reach for `text-[Npx]` only where a mockup asks for a size the scale has no step for — a size
> that is "nearly" one of these is that one, and a screen that invents 13.5px beside the app's 13px is
> how the Position brief drifted out of step with everything around it. A recurring mockup style
> (uppercase label, micro tag, step title, card heading, headline figure) is a `type-*` role utility in
> the same file — use it before composing size + weight + tracking by hand. A new step, tracking or
> leading token must also be registered in `lib/cn.ts`: unregistered, `twMerge` reads `text-note` as a
> colour and drops it the moment a real colour follows.

## Code conventions

- Compose conditional classes with `cn()` (`clsx` + `tailwind-merge`), never string concatenation.
- Components with `function`; handlers `handleX`, props receiving them `onX`; booleans `is`/`has`/`can`.
- Component files PascalCase, feature dirs lowercase; feature code under `src/features/<feature>/`,
  shared hand-rolled primitives in `src/components/ui/`.
- Page/route components are **default** exports; everything else **named**.

## State & Data

- **Server state → TanStack React Query.** Don't duplicate server data into component state — no
  mirroring query results into `useState`.
- **Session state → `AuthProvider`** (`src/features/auth/AuthProvider.tsx`): holds only the user; the
  access token lives inside `src/lib/apiClient.ts` in a module variable no component can reach (never
  localStorage, never context).
- **Local component state → `useState`/`useReducer`** only for state that doesn't leave the component.
- All requests go through `src/lib/apiClient.ts` against a relative `/api/v1` — don't re-add base URLs
  or auth headers at call sites; Vite proxies `/api` in dev.

## Checks

- The real typecheck is `npm run build` — `tsc --noEmit` checks nothing in apps/web
- User-friendly error handling: the API answers RFC 9457 problems; switch on `code`, never on `detail`
- Full keyboard navigation and ARIA attributes for accessibility (`Field` wraps a `<label>`,
  `FormError` uses `role="alert"`)

## Forms & Validation

- Build forms with **react-hook-form**; validate with **zod** via `@hookform/resolvers`
- Derive TypeScript types from zod schemas (`z.infer`), single source of truth

## TypeScript Integration

- No enums (`as const` maps / union literals); no `any` (`unknown` + narrowing)
- API payload types live per feature in `src/features/<feature>/api/types.ts`

## Testing

- **vitest** + jsdom + Testing Library; tests co-located next to the unit (`OAuthButtons.test.tsx`)
- Test behavior via React Testing Library queries (roles/text), not implementation details
- Run: `npx vitest` (from `apps/web`)
- **An async component test that asserts on the initial render proves nothing.** Before the query
  settles the list is default-empty, so "renders nothing when no data" passes even when the
  resolved-empty path is broken. Await the query reaching `success` (or a positive `findByRole`)
  before asserting *absence*.

## Responsive layout

The app is one codebase for phone, tablet and desktop. Two breakpoints carry almost all of it, and
they are Tailwind v4's defaults — there is no custom `--breakpoint-*` and there should not be one.

- **`lg` (1024px) is the shell threshold.** The nav rail costs ~268px with its gutters, which a 390px
  viewport does not have. Below `lg` there is no rail: `AppShell` draws the phone's bottom bar
  (`components/layout/mobile/`), whose More opens the same screens in a panel from the right; at `lg`
  and up it is the static rail. Strategy's filter rail is still an off-canvas drawer below `lg`.
- **`md` (768px) is the content threshold.** Two-column grids collapse to one, toolbars stop needing
  to wrap, and the list screens swap their card stack for a table.

Write classes **mobile-first**: the unprefixed class is the phone and `md:`/`lg:` restore the desktop
value. Reach for a Tailwind variant, not JavaScript — there is no `useMediaQuery` here and adding one
would duplicate the thresholds somewhere that can drift. There are two exceptions, both in
`lib/viewport.ts`, both non-reactive one-shot reads at mount:

- `hasRoomForRails()` (`lg`): the *initial* open state of a disclosure, which CSS cannot express.
- `isBelowTableWidth()` (`md`): a component that draws a **different structure** on a phone, where
  drawing both and hiding one would double a long list — `PipelineList` and My tasks' rows (cards or the
  table), Book a call's week (one day or seven), and whether a `DataGrid` gets `renderCard` at all. Read
  it into state once (`useState(isBelowTableWidth)`); a rotation or a resize keeps the layout the screen
  opened with until it remounts, which is accepted because a phone does not become a desktop.

A `DataGrid` given `renderCard` still keeps its own CSS swap (`hidden md:flex` grid, `md:hidden` cards),
so on a phone it carries the hidden grid as well as the cards. Anything that is only *restyled* between
widths stays a Tailwind variant.

Every `DataGrid` header click opens its column menu (filter, sort, move, freeze, hide) — there is no
click-to-sort mode. A grid's column filters are one `columnFilters` record handed to both the grid (each
column's menu edits its own) and a `GridFilterButton` in the toolbar beside the search, which is the only
place filters in force are listed and cleared — never a "Clear all" in a column header. A list held whole
in memory builds that record with `useLocalGridFilters`; a server-paged one owns the state and sends it.

Wide data grids scroll horizontally inside their own `overflow-x` box with a `sticky start-0` first
column, per `CompanyResultsTable`. Lists people *scan* (mandates, clients) render as cards below `md`
instead — scanning sideways is not scanning.

Verify with `node e2e/spa/responsive.mjs` against a bare `npm run dev -w apps/web`: it stubs
`/api/v1`, so it needs no backend, and it sweeps every route at 390/768/1440 asserting nothing pushes
the document sideways.

### Responsive traps

- **`twMerge` resolves conflicts per breakpoint, and a caller's unprefixed class only beats the
  unprefixed one.** `cn("w-full md:w-[440px]", "w-[480px]")` yields `md:w-[440px] w-[480px]` — 480px on
  a phone and 440px on a desktop, the exact inverse of the intent. When a primitive goes mobile-first,
  every caller's width override must gain the same prefix.
- **A blank page has no horizontal overflow.** Any layout check must prove the screen rendered before
  it believes the measurement, or a crashed route reads as a pass.
- **Both card and table markup are in the DOM** where a list uses the CSS swap (`DataGrid`'s
  `renderCard` on a phone, the projects and clients lists). jsdom applies no CSS, so a test asserting on
  a row matches twice — use `findAllByText`.
- **`src/test/setup.ts` reports a desktop width** to `matchMedia`, so every `isBelowTableWidth()` reads
  false in a test and the phone structure is never drawn. A test of the phone path overrides
  `window.matchMedia` before rendering and restores it after (`WeekTimeGrid.test.tsx`'s phone block) —
  and because the read is once at mount, overriding it after the render changes nothing.

## Visual system

`Button` takes a `size` (`md` for a form or dialog, `sm` for a page header, `xs` for a row action) — never
`!px-…`/`!text-…` overrides. A read that is still in flight draws `LinesSkeleton`, `CardsSkeleton` or
`DrawerSkeleton` (nothing for the first 200 ms, then the shape of what is coming), never a "Loading…" line;
a load-more button keeps its label and shows a `Spinner`. `src/lib/styleRatchet.test.ts` fails when a file
outside `components/ui` gains an arbitrary `text-[Npx]`, an arbitrary `rounded-[Npx]` or an `!important`
override; when a file loses some, `UPDATE_STYLE_BASELINE=1 npx vitest run src/lib/styleRatchet.test.ts`
lowers its baseline.

## Copy

Copy no mockup draws — a toast, an error, a banner, an empty state — uses `docs/glossary.md`'s words:
Position, the workspace's own unit and contact words from `useWorkspaceVocabulary`, never a vendor name,
"this deployment" or "triage". `src/lib/copyGuard.test.ts` fails on the last three.

A sentence a screen shows (a toast, an error, an empty state, a description, help, a dialog's body, a banner) goes in
the feature's `wording.ts` through `defineWording` and is drawn with `useWording`, so Platform → Wording can reword it
(`docs/platform-wording.md`); then `npm run wording:catalogue`. `src/lib/wordingRatchet.test.ts` fails when a screen
gains long hard-coded English. Buttons, labels, placeholders and titles stay in the component.

## Traps this codebase has already fallen into

- **A refused read is not an empty list.** `useQuery` with `data: rows = []` renders the *empty state*
  on a 403, so `/clients` told a portal guest the firm had "0 clients" and offered a New client button
  that could never work. Branch on `isError` before `rows.length === 0` on every list that can be
  refused — the count is the tell, because it states as fact a number the caller was not allowed to read.
- **A route the nav hides is still reachable by URL.** The sidebar filtered pure clients out of
  `/clients` and `/team` and nothing else did, so typing the path served the firm's internal screens.
  Guard the *route*; the nav is presentation.
- **A drawer or record opened with `replace: true` sends Back off the page.** Opening is a step, adjusting is in
  place: hold a panel in the address with `useAddressedPanel` and a list's page with `useAddressedGridPaging`, never
  a raw `setSearchParams` (`docs/architecture/features.md`, Back navigation). A list's reset-to-page-1 effect also runs
  on mount, and `clampTo` given an empty first read clamps to page 1 — the hook guards the first, the caller the second.
- **`mapbox-gl` is imported by `features/talentmap/components/TalentMapGlobe.tsx` and nowhere
  else**, and that component is loaded with `React.lazy` so the grid never downloads a map library.
  It breaks at import under jsdom (worker blobs, no WebGL), so a test never reaches it: page and
  view tests `vi.mock` the globe component with a stub that draws each pin as a button. Everything
  the globe draws is computed in pure `lib/` modules with their own tests.
- **The access token never touches `localStorage`.** It lives in JS memory inside `apiClient`; one
  compromised npm dependency would otherwise walk away with a long-lived credential to a product
  holding executive-candidate PII. `Avatar` falling back to initials on image error is designed
  behavior, not a bug.
