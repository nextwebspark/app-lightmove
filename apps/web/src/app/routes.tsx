import { Suspense, type ReactNode } from "react";
import { Navigate, Outlet, Route, Routes, useLocation, useParams } from "react-router-dom";
import { ProjectLayout } from "../components/layout/ProjectLayout";
import { SettingsLanding, SettingsLayout } from "../components/layout/SettingsLayout";
import { WorkspaceLayout } from "../components/layout/WorkspaceLayout";
import { Logo, Spinner } from "../components/ui";
import { useAuth } from "../features/auth/AuthProvider";
import { homeFor } from "../features/auth/homeFor";
import { OpenAtStartPage } from "../features/startpage/components/OpenAtStartPage";
import { landingAfterSignIn, safeReturnTo } from "../features/auth/returnTo";
import { hasPendingSignupRestart } from "../features/auth/signupRestart";
import { AcceptInvitePage } from "../features/auth/pages/AcceptInvitePage";
import { ForgotPasswordPage } from "../features/auth/pages/ForgotPasswordPage";
import { LoginPage } from "../features/auth/pages/LoginPage";
import { OAuthCallbackPage } from "../features/auth/pages/OAuthCallbackPage";
import { PROVIDER_TERMS_PATH, SSO_SIGN_IN_PATH } from "../features/auth/authPaths";
import { ProviderTermsPage } from "../features/auth/pages/ProviderTermsPage";
import { ResetPasswordPage } from "../features/auth/pages/ResetPasswordPage";
import { TWO_FACTOR_SIGN_IN_PATH, TwoFactorChallengePage } from "../features/auth/pages/TwoFactorChallengePage";
import { SignupPage } from "../features/auth/pages/SignupPage";
import { SsoSignInPage } from "../features/auth/pages/SsoSignInPage";
import { SignupVerifyStepPage } from "../features/auth/pages/SignupVerifyStepPage";
import { VerifyEmailPage } from "../features/auth/pages/VerifyEmailPage";
import { WorkspaceStepPage } from "../features/auth/pages/WorkspaceStepPage";
import { isPureClient } from "../features/auth/roles";
import { CandidatesPage } from "../features/candidates/pages/CandidatesPage";
import { WorkspaceDashboardsPage } from "../features/dashboards/pages/WorkspaceDashboardsPage";
import { MyTasksPage } from "../features/tasks/pages/MyTasksPage";
import { ClientsPage } from "../features/clients/pages/ClientsPage";
import { MCP_GUIDE_PATH } from "../features/docs/lib/paths";
import { McpGuidePage } from "../features/docs/pages/McpGuidePage";
import { ExtensionConnectPage } from "../features/extension/pages/ExtensionConnectPage";
import CopilotWindowPage from "../features/outreach/pages/CopilotWindowPage";
import { OAuthConsentPage } from "../features/oauth/pages/OAuthConsentPage";
import { MAILBOX_CALLBACK_PATH } from "../features/outreach/lib/mailboxPopup";
import BookingPage from "../features/outreach/pages/BookingPage";
import PrivacyLinkPage from "../features/privacy/pages/PrivacyLinkPage";
import HostedPrivacyNoticePage from "../features/privacy/pages/HostedPrivacyNoticePage";
import { MailboxCallbackPage } from "../features/outreach/pages/MailboxCallbackPage";
import { OutreachPage } from "../features/outreach/pages/OutreachPage";
import { SequenceEditorPage } from "../features/outreach/pages/SequenceEditorPage";
import { SequencesPage } from "../features/outreach/pages/SequencesPage";
import PipelineRedirect from "../features/pipeline/pages/PipelineRedirect";
import { PositionPage } from "../features/position/pages/PositionPage";
import { ProjectsPage } from "../features/projects/pages/ProjectsPage";
import { HomePage } from "../features/home/pages/HomePage";
import { ReportsPage } from "../features/reports/pages/ReportsPage";
import { TeamAccessPage } from "../features/projects/pages/TeamAccessPage";
import { SettingsBillingPage } from "../features/billing/pages/SettingsBillingPage";
import { SettingsAiAppsPage } from "../features/settings/pages/SettingsAiAppsPage";
import { SettingsApiKeysPage } from "../features/settings/pages/SettingsApiKeysPage";
import { SettingsAvailabilityPage } from "../features/settings/pages/SettingsAvailabilityPage";
import { SettingsCandidateTagsPage } from "../features/settings/pages/SettingsCandidateTagsPage";
import { SettingsNotificationsPage } from "../features/settings/pages/SettingsNotificationsPage";
import { SettingsTaskPresetsPage } from "../features/settings/pages/SettingsTaskPresetsPage";
import { PipelineStagesPage } from "../features/settings/pages/PipelineStagesPage";
import { SettingsIntegrationsPage } from "../features/settings/pages/SettingsIntegrationsPage";
import { ReportTemplateReviewPage } from "../features/confidentialreports/pages/ReportTemplateReviewPage";
import { ReportTemplatesPage } from "../features/confidentialreports/pages/ReportTemplatesPage";
import { StandardBrandingPage } from "../features/confidentialreports/pages/StandardBrandingPage";
import { SettingsWebhooksPage } from "../features/webhooks/pages/SettingsWebhooksPage";
import { SettingsDataRetentionPage } from "../features/settings/pages/SettingsDataRetentionPage";
import { SettingsMeetingsPage } from "../features/settings/pages/SettingsMeetingsPage";
import { SettingsGeneralPage } from "../features/settings/pages/SettingsGeneralPage";
import { SettingsProfilePage } from "../features/settings/pages/SettingsProfilePage";
import { SettingsSignaturesPage } from "../features/signatures/pages/SettingsSignaturesPage";
import { SettingsEmailTemplatesPage } from "../features/emailtemplates/pages/SettingsEmailTemplatesPage";
import { SettingsSecurityPage } from "../features/settings/pages/SettingsSecurityPage";
import { SettingsWorkspacesPage } from "../features/settings/pages/SettingsWorkspacesPage";
import { TriageStagePage } from "../features/triage/pages/TriageStagePage";
import { StrategyPage } from "../features/strategy/pages/StrategyPage";
import { TemplateEditorPage } from "../features/templates/pages/TemplateEditorPage";
import { TEMPLATE_LIBRARY_PATH } from "../features/templates/lib/labels";
import { TemplateListPage } from "../features/templates/pages/TemplateListPage";
import { TeamPage } from "../features/workspace/pages/TeamPage";
import { LazyPlatformRoutes } from "../features/platform/LazyPlatformRoutes";
import { isPlatformStaff } from "../features/platform/platformSections";
import { NotFoundPage } from "./NotFoundPage";
import { PublicNotFoundPage } from "./PublicNotFoundPage";

/**
 * Routing follows the user's server-derived state (exists, verified, has a workspace), not a step counter, so a
 * signup abandoned mid-way resumes where it left off.
 */
export function AppRoutes() {
  return (
    <Routes>
      <Route path="/login" element={<AnonymousOnly><LoginPage /></AnonymousOnly>} />
      <Route path={SSO_SIGN_IN_PATH} element={<AnonymousOnly><SsoSignInPage /></AnonymousOnly>} />
      <Route path={TWO_FACTOR_SIGN_IN_PATH} element={<AnonymousOnly><TwoFactorChallengePage /></AnonymousOnly>} />
      <Route path="/signup" element={<AnonymousOnly><SignupPage /></AnonymousOnly>} />
      {/* A first provider sign-in's terms step: no account yet, only the cookie the callback set. */}
      <Route path={PROVIDER_TERMS_PATH} element={<AnonymousOnly><ProviderTermsPage /></AnonymousOnly>} />
      <Route path="/forgot-password" element={<AnonymousOnly><ForgotPasswordPage /></AnonymousOnly>} />

      {/* Public: the link is clicked from an email, in a browser that may have no session at all. */}
      <Route path="/auth/verify" element={<VerifyEmailPage />} />
      {/* Public like /auth/verify, and deliberately not AnonymousOnly: a signed-in user following the
          link simply replaces their session with the fresh one the reset returns. */}
      <Route path="/auth/reset-password" element={<ResetPasswordPage />} />
      <Route path="/auth/callback" element={<OAuthCallbackPage />} />
      {/* Public like /auth/callback: it runs inside the mailbox connect popup, which holds no session. */}
      <Route path={MAILBOX_CALLBACK_PATH} element={<MailboxCallbackPage />} />
      {/* Public and unguarded: an executive opens their consultant's booking link from an email. */}
      <Route path="/book/:slug" element={<BookingPage />} />
      <Route path="/privacy/:token" element={<PrivacyLinkPage />} />
      {/* Public: a firm's standard privacy notice, linked from every email it sends. */}
      <Route path="/privacy-notice/:key" element={<HostedPrivacyNoticePage />} />
      {/* Where an AI app's authorize request lands. Unguarded: it shows the authorization server's error to anyone,
          and sends a signed-out visitor to sign in with the request as the return-to. */}
      <Route path="/oauth/consent" element={<OAuthConsentPage />} />
      {/* Public: the guide to connecting an AI app, read before or without a session. */}
      <Route path={MCP_GUIDE_PATH} element={<McpGuidePage />} />

      {/* Public, and unguarded on purpose: the invitee may have no account, an unverified one, or be
          signed in as somebody else entirely. The page reads its own state and says which. Guarding it
          with RequireAuth would bounce a first-time invitee to a login screen for an account they have
          not got, which is where the invitation used to die. */}
      <Route path="/auth/accept-invite" element={<AcceptInvitePage />} />

      {/* Signed up, waiting on the emailed link. The gate: everything below needs a verified address,
          and the API refuses /onboarding/** without one, so a bypass here would only earn a 403. */}
      <Route path="/signup/verify-email" element={<RequireAuth><SignupVerifyStepPage /></RequireAuth>} />

      {/* Verified, but not yet in a workspace. Not RequireWorkspace: the workspace is what this step
          creates, so guarding on it would bounce the user out of their own signup. */}
      <Route path="/signup/workspace" element={<RequireVerified><WorkspaceStepPage /></RequireVerified>} />
      {/* The retired invite step: an open tab or bookmark lands in the app, where Team invites. */}
      <Route path="/signup/invite" element={<RequireVerified><Navigate to="/" replace /></RequireVerified>} />

      {/* Where the browser extension is paired. RequireWorkspace, not RequireAuth: the extension's
          only job is to write into a mandate, so pairing an account that has no workspace would mint a
          credential that can do nothing. It sits outside WorkspaceLayout because it is a handover
          screen the user closes, not a place in the app. */}
      <Route
        path="/extension/connect"
        element={<RequireWorkspace><ExtensionConnectPage /></RequireWorkspace>}
      />

      {/* A call's copilot in a popup of its own, for a browser with no floating windows: no app chrome, staff only. */}
      <Route
        path="/copilot/:projectId/:candidateId/:recordingId"
        element={<RequireWorkspace><RequireStaff><CopilotWindowPage /></RequireStaff></RequireWorkspace>}
      />

      {/* The app shell. Sidebar views are routes so every screen is deep-linkable. */}
      <Route element={<RequireWorkspace><WorkspaceLayout /></RequireWorkspace>}>
        {/* Home and the Positions list are everyone's, portal guests included: the server answers each
            person only the positions they may see. The registry and the roster are staff surfaces. */}
        <Route path="/" element={<OpenAtStartPage><HomePage /></OpenAtStartPage>} />
        <Route path="/positions" element={<ProjectsPage />} />
        <Route path="/all" element={<PositionsRedirect />} />
        <Route element={<RequireStaff><Outlet /></RequireStaff>}>
          <Route path="/candidates" element={<CandidatesPage />} />
          <Route path="/dashboards" element={<WorkspaceDashboardsPage />} />
          <Route path="/tasks" element={<MyTasksPage />} />
          <Route path="/clients" element={<ClientsPage />} />
          <Route path="/team" element={<TeamPage />} />
        </Route>
      </Route>

      {/* The project workspace shell (Project.dc.html). Position is the mandate's landing tab; the
          other tabs are placeholders until their screens are built. */}
      <Route element={<RequireWorkspace><ProjectLayout /></RequireWorkspace>}>
        <Route path="/projects/:projectId" element={<PositionPage />} />
        <Route path="/projects/:projectId/strategy" element={<StrategyPage />} />
        {/* The Companies section: one route pattern, three stages, each its own URL so a shortlist
            can be sent to a colleague. An unknown stage redirects rather than rendering an empty grid
            for something that does not exist. */}
        <Route path="/projects/:projectId/companies/:stage" element={<TriageStagePage />} />
        <Route
          path="/projects/:projectId/companies"
          element={<Navigate to="universe" replace />}
        />
        {/* The section used to be one screen at /triage. Redirected rather than dropped: the path is
            in existing deep links and in the copy on Strategy. */}
        <Route
          path="/projects/:projectId/triage"
          element={<Navigate to="../companies/universe" replace relative="path" />}
        />
        <Route
          path="/projects/:projectId/candidates"
          element={<Navigate to="../companies/universe" replace relative="path" />}
        />
        <Route path="/projects/:projectId/pipeline" element={<PipelineRedirect />} />
        <Route path="/projects/:projectId/outreach" element={<RequireStaff><OutreachPage /></RequireStaff>} />
        <Route path="/projects/:projectId/outreach/sequences" element={<RequireStaff><SequencesPage /></RequireStaff>} />
        <Route
          path="/projects/:projectId/outreach/sequences/:sequenceId"
          element={
            <RequireStaff>
              <SequenceEditorPage />
            </RequireStaff>
          }
        />
        <Route path="/projects/:projectId/reports" element={<ReportsPage />} />
        <Route path="/projects/:projectId/team" element={<TeamAccessPage />} />
      </Route>

      {/* The settings shell is shared; the gate is not. Account is the caller's own account, so every
          member reaches it — a portal guest has a name and a timezone like anyone else. The workspace
          sections stay admin-gated, in the client for UX only; every settings endpoint re-checks in
          the service. */}
      <Route element={<RequireWorkspace><SettingsLayout /></RequireWorkspace>}>
        <Route path="/settings" element={<SettingsLanding />} />
        <Route path="/settings/profile" element={<SettingsProfilePage />} />
        <Route path="/settings/signature" element={<RequireStaff><SettingsSignaturesPage /></RequireStaff>} />
        <Route path="/settings/email-templates" element={<RequireStaff><SettingsEmailTemplatesPage /></RequireStaff>} />
        <Route path="/settings/notifications" element={<RequireStaff><SettingsNotificationsPage /></RequireStaff>} />
        <Route path="/settings/availability" element={<RequireStaff><SettingsAvailabilityPage /></RequireStaff>} />
        <Route path="/settings/security" element={<SettingsSecurityPage />} />
        <Route path="/settings/workspaces" element={<SettingsWorkspacesPage />} />
        <Route path="/settings/api-keys" element={<RequireStaff><SettingsApiKeysPage /></RequireStaff>} />
        <Route path="/settings/ai-apps" element={<RequireStaff><SettingsAiAppsPage /></RequireStaff>} />
        <Route path="/settings/members" element={<Navigate to="/team" replace />} />
        <Route path="/settings/billing" element={<RequireStaff><SettingsBillingPage /></RequireStaff>} />
        <Route path="/settings/pipeline-stages" element={<RequireStaff><PipelineStagesPage /></RequireStaff>} />
        <Route element={<RequireAdmin><Outlet /></RequireAdmin>}>
          <Route path="/settings/general" element={<SettingsGeneralPage />} />
          <Route path="/settings/meetings" element={<SettingsMeetingsPage />} />
          <Route path="/settings/candidate-tags" element={<SettingsCandidateTagsPage />} />
          <Route path="/settings/task-presets" element={<SettingsTaskPresetsPage />} />
          <Route path="/settings/integrations" element={<SettingsIntegrationsPage />} />
          <Route path="/settings/webhooks" element={<SettingsWebhooksPage />} />
          <Route path="/settings/data" element={<SettingsDataRetentionPage />} />
          <Route path="/settings/report-templates" element={<ReportTemplatesPage />} />
          <Route path="/settings/report-templates/standard" element={<StandardBrandingPage />} />
          <Route path="/settings/report-templates/:templateId" element={<ReportTemplateReviewPage />} />
          <Route path="/settings/templates" element={<TemplateListPage scope="workspace" />} />
          <Route path="/settings/templates/new" element={<TemplateEditorPage scope="workspace" />} />
          <Route path="/settings/templates/:code" element={<TemplateEditorPage scope="workspace" />} />
        </Route>
      </Route>

      {/* The template library moved to the platform console; its old addresses are in bookmarks. */}
      <Route path="/settings/template-library" element={<Navigate to={TEMPLATE_LIBRARY_PATH} replace />} />
      <Route path="/settings/template-library/:code" element={<TemplateLibraryRedirect />} />

      {/* The platform console: Uncava staff's, above every workspace. Its own shell, and its own chunk, which
          only a holder of a platform action ever requests. */}
      <Route
        path="/platform/*"
        element={
          <RequireWorkspace>
            <RequirePlatformStaff>
              <Suspense fallback={<Booting />}>
                <LazyPlatformRoutes />
              </Suspense>
            </RequirePlatformStaff>
          </RequireWorkspace>
        }
      />

      {/* Anything else. Rendered rather than redirected, for the reason NotFoundPage carries. */}
      <Route path="*" element={<UnknownAddress />} />
    </Routes>
  );
}

/** The initial session restore is in flight. Routing now would flash the login page at a signed-in user. */
function Booting() {
  return (
    <div className="flex min-h-screen flex-col items-center justify-center gap-4">
      <Logo />
      <span role="status" aria-label="Loading" className="text-u-text3">
        <Spinner />
      </span>
    </div>
  );
}

function AnonymousOnly({ children }: { children: ReactNode }) {
  const { user, loading } = useAuth();
  const location = useLocation();

  if (loading) return <Booting />;
  if (user) {
    // Signing in sets the user before the sign-in's own navigation lands, so this guard renders first and must agree.
    const returnTo = safeReturnTo((location.state as { from?: unknown } | null)?.from);
    return <Navigate to={landingAfterSignIn(user, returnTo)} replace />;
  }

  return <>{children}</>;
}

export { homeFor };

/** All positions became Positions: an old link or bookmark lands on the list, its stage and search kept. */
function PositionsRedirect() {
  const { search } = useLocation();
  return <Navigate to={`/positions${search}`} replace />;
}

function UnknownAddress() {
  const { user, loading } = useAuth();

  if (loading) return <Booting />;
  if (!user) return <PublicNotFoundPage />;

  return <RequireWorkspace><NotFoundPage /></RequireWorkspace>;
}

function RequireAuth({ children }: { children: ReactNode }) {
  const { user, loading } = useAuth();

  if (loading) return <Booting />;

  if (!user && hasPendingSignupRestart()) return <Navigate to="/signup" replace />;
  if (!user) {
    // Remember where they were headed, so signing in returns them to it rather than dumping them on
    // the home page.
    return <ToLogin />;
  }

  return <>{children}</>;
}

/** The login page, carrying the page left behind unless the person ended the session themselves. */
function ToLogin() {
  const { endedOnPurpose } = useAuth();
  const location = useLocation();
  return <Navigate to="/login" replace state={endedOnPurpose ? undefined : { from: location.pathname + location.search }} />;
}

/** Signup past the gate. An unverified user is sent back to the step they skipped. */
function RequireVerified({ children }: { children: ReactNode }) {
  const { user, loading } = useAuth();

  if (loading) return <Booting />;
  if (!user) return <Navigate to="/login" replace />;
  if (!user.emailVerified) return <Navigate to="/signup/verify-email" replace />;

  return <>{children}</>;
}

/**
 * The app proper. Requires an account *and* a workspace.
 *
 * A user with neither is mid-signup; one holding an invitation has an account and no workspace, and
 * belongs on the join confirmation rather than being bounced into a wizard that isn't theirs.
 */
function RequireWorkspace({ children }: { children: ReactNode }) {
  const { user, loading } = useAuth();

  if (loading) return <Booting />;
  // Carries the destination the way RequireAuth does. /extension/connect is the reason: pairing is a
  // one-gesture flow, and dropping it here dead-ends the consultant on the projects list with the
  // extension still unpaired.
  if (!user) return <ToLogin />;
  if (!user.workspace) return <Navigate to={homeFor(user)} replace />;

  return <>{children}</>;
}

/**
 * Keeps portal guests out of the internal screens — UX only; the server re-reads roles on every call. The
 * predicate is "holds CLIENT and <b>no</b> staff role": CLIENT alongside MEMBER is staff.
 */
function RequireStaff({ children }: { children: ReactNode }) {
  const { user, loading } = useAuth();

  if (loading) return <Booting />;
  if (!user) return <Navigate to="/login" replace />;
  if (isPureClient(user.workspace?.roles ?? [])) return <Navigate to="/" replace />;

  return <>{children}</>;
}

/** Hides admin screens from non-admins. UX only — the server re-reads the roles on every call. */
function RequireAdmin({ children }: { children: ReactNode }) {
  const { user, loading } = useAuth();

  if (loading) return <Booting />;
  if (!user) return <Navigate to="/login" replace />;
  if (!user.workspace?.roles.includes("ADMIN")) return <Navigate to="/" replace />;

  return <>{children}</>;
}

/** Sends everyone but Uncava staff home before the console's chunk is asked for. Mounted inside `RequireWorkspace`. */
function RequirePlatformStaff({ children }: { children: ReactNode }) {
  const { user } = useAuth();

  if (!isPlatformStaff(user)) return <Navigate to="/" replace />;

  return <>{children}</>;
}

/** `/settings/template-library/new` or `/:code`, as bookmarked before the library moved. */
function TemplateLibraryRedirect() {
  const { code = "" } = useParams();
  return <Navigate to={`${TEMPLATE_LIBRARY_PATH}/${encodeURIComponent(code)}`} replace />;
}
