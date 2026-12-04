import { useQuery } from "@tanstack/react-query";
import { useEffect, useState } from "react";
import { getPrintLogo, PRINT_LOGO_KEY } from "../api/reportSettingsApi";

/**
 * The print logo as an object URL the page can draw: it is fetched with the bearer token, which an `<img src>` never
 * sends. Null while there is none or it is loading; the URL is minted and let go in an effect, so StrictMode's second run
 * never draws a revoked one.
 */
export function usePrintLogoUrl(version: string | null): string | null {
  const logo = useQuery({
    queryKey: [...PRINT_LOGO_KEY, version],
    queryFn: ({ signal }) => getPrintLogo(signal),
    enabled: version !== null,
    staleTime: Infinity,
  });
  const blob = logo.data ?? null;
  const [url, setUrl] = useState<string | null>(null);
  useEffect(() => {
    if (!blob) {
      setUrl(null);
      return;
    }
    const minted = URL.createObjectURL(blob);
    setUrl(minted);
    return () => URL.revokeObjectURL(minted);
  }, [blob]);
  return version === null ? null : url;
}
