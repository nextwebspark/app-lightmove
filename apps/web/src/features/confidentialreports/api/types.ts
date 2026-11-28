/** A print logo as kept for reports: the name it was uploaded under and its size in pixels. */
export interface ReportPrintLogo {
  fileName: string;
  contentType: string;
  widthPx: number;
  heightPx: number;
  /** Narrower than prints sharp across the cover (600 px). */
  belowPrintWidth: boolean;
}

/** Standard's branding (`GET /report-settings`). */
export interface ReportSettings {
  /** `#RRGGBB`. */
  accentColour: string;
  defaultAccentColour: string;
  showCreditLine: boolean;
  /** Null: reports use the workspace logo, or the firm's name where there is none. */
  printLogo: ReportPrintLogo | null;
  /** Whether the workspace has a logo of its own (General) for reports to fall back on. */
  workspaceLogo: boolean;
  /** Whether a preview can be a PDF here; otherwise it downloads as Word. */
  pdfPreview: boolean;
  /** Null until an admin first saves. */
  updatedAt: string | null;
}

export interface ReportBrandingChange {
  accentColour: string;
  showCreditLine: boolean;
}

export type ReportPreviewFormat = "pdf" | "docx";
