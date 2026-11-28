import { useQuery } from "@tanstack/react-query";
import { useEffect, useMemo } from "react";
import { getPrintLogo, PRINT_LOGO_KEY } from "../api/reportSettingsApi";

/**
 * The print logo as an object URL the page can draw: it is fetched with the bearer token, which an `<img src>` never
 * sends. Null while there is none or it is loading; the URL is let go when the logo changes or the page closes.
 */
export function usePrintLogoUrl(version: string | null): string | null {
  const logo = useQuery({
    queryKey: [...PRINT_LOGO_KEY, version],
    queryFn: ({ signal }) => getPrintLogo(signal),
    enabled: version !== null,
    staleTime: Infinity,
  });
  const url = useMemo(() => (logo.data ? URL.createObjectURL(logo.data) : null), [logo.data]);
  useEffect(
    () => () => {
      if (url) URL.revokeObjectURL(url);
    },
    [url],
  );
  return version === null ? null : url;
}
