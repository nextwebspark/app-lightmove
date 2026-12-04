import { Input, TextArea } from "../../../components/ui";
import { cn } from "../../../lib/cn";

/** One value of the review panel as written: a line, or a paragraph for the evaluation's parts and the entries. */
export function ReportValueInput({
  id,
  long,
  maxLength,
  value,
  missing,
  placeholder,
  autoFocus = false,
  onChange,
}: {
  id: string;
  long: boolean;
  maxLength: number;
  value: string;
  missing: boolean;
  placeholder?: string;
  autoFocus?: boolean;
  onChange: (value: string) => void;
}) {
  const shared = cn("font-sans text-body", missing ? "border-u-signal/55" : "border-u-border");
  return long ? (
    <TextArea
      id={id}
      rows={4}
      maxLength={maxLength}
      value={value}
      placeholder={placeholder}
      autoFocus={autoFocus}
      onChange={(event) => onChange(event.target.value)}
      className={cn(shared, "min-h-21")}
    />
  ) : (
    <Input
      id={id}
      maxLength={maxLength}
      value={value}
      placeholder={placeholder}
      autoFocus={autoFocus}
      onChange={(event) => onChange(event.target.value)}
      className={shared}
    />
  );
}
