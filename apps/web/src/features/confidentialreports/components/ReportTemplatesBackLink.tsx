import { Link } from "react-router-dom";
import { REPORT_TEMPLATES_PATH } from "../lib/reportTemplates";

export function ReportTemplatesBackLink() {
  return (
    <Link
      to={REPORT_TEMPLATES_PATH}
      className="mb-2 inline-flex items-center gap-1.5 text-note font-medium text-u-text3 hover:text-u-text"
    >
      ← Confidential report templates
    </Link>
  );
}
