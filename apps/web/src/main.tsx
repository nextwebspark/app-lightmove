// First, so no schema is parsed before zod is told to skip its eval probe.
import "./lib/zodConfig";
import { MutationCache, QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import { BrowserRouter } from "react-router-dom";
import { AppRoutes } from "./app/routes";
import { ToastProvider } from "./components/ui";
import { AssistantProvider } from "./features/assistant/AssistantProvider";
import { AuthProvider } from "./features/auth/AuthProvider";
import { PlatformStepUp } from "./features/platform/components/PlatformStepUp";
import { PendingContactsBoundary } from "./features/outreach/calling/PendingContactsBoundary";
import { TermsUpdateSheet } from "./features/auth/components/TermsUpdateSheet";
import { BillingRefusalSheets } from "./features/billing/components/BillingRefusalSheets";
import { applyStoredTheme } from "./features/theme/useTheme";
import { DateTimeBoundary } from "./lib/datetime/DateTimeBoundary";
import { LanguageBoundary } from "./lib/language/LanguageBoundary";
import { restoreLanguage } from "./lib/language/languageStore";
import { redrawFaviconOnColorSchemeChange } from "./lib/favicon";
import { markOverviewsStale } from "./lib/overviewQueries";
import { WordingRefresh } from "./lib/wording/WordingRefresh";
import { restoreStoredWording } from "./lib/wording/wordingStore";
import "./styles/global.css";

// Before the first paint, so a dark-mode user is not flashed a white login screen on the way in.
applyStoredTheme();
redrawFaviconOnColorSchemeChange();
// Before the first paint too, so a screen opens on the reworded text this browser last saw, not the shipped one.
restoreStoredWording();

const queryClient: QueryClient = new QueryClient({
  mutationCache: new MutationCache({ onSuccess: () => markOverviewsStale(queryClient) }),
  defaultOptions: {
    queries: {
      // The apiClient already retries a 401 once, after refreshing. A second retry on top of that
      // would only replay genuine failures — a 403, a 409 — slowing the error down without changing it.
      retry: false,
      refetchOnWindowFocus: false,
      staleTime: 30_000,
    },
  },
});

// The first paint waits for this browser's language, so a German reader never sees the English flash by.
void restoreLanguage().finally(() =>
  createRoot(document.getElementById("root")!).render(
    <StrictMode>
      <QueryClientProvider client={queryClient}>
        <WordingRefresh />
        <BrowserRouter>
          {/* Inside the router, because AuthProvider's children navigate. */}
          <AuthProvider>
            <ToastProvider>
              {/* Inside the toasts, so a toast raised as the language changes outlives the redraw. */}
              <LanguageBoundary>
                {/* Above the routes, because the three layouts are siblings and anything below them is
                    reset by crossing from a project screen to a workspace one. */}
                <AssistantProvider>
                  <DateTimeBoundary>
                    <PendingContactsBoundary>
                      <AppRoutes />
                    </PendingContactsBoundary>
                  </DateTimeBoundary>
                </AssistantProvider>
                <BillingRefusalSheets />
                <PlatformStepUp />
                {/* Over every signed-in screen, the signup steps and the extension's pairing included, until changed
                    terms are accepted: beside the routes rather than in each guard, so no route is added without it. */}
                <TermsUpdateSheet />
                {/* DpaUpdateSheet is hidden for now: admins are not asked to re-accept the DPA after sign-in. Mount it
                    here, after the terms sheet, to bring the prompt back. */}
              </LanguageBoundary>
            </ToastProvider>
          </AuthProvider>
        </BrowserRouter>
      </QueryClientProvider>
    </StrictMode>,
  ),
);
