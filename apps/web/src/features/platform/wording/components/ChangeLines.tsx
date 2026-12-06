/** One text's change, from and to, as Compare versions draws a line diff. */
export function ChangeLines({
  where,
  textKey,
  from,
  to,
  meta,
  warning,
}: {
  where: string;
  textKey: string;
  from: string;
  to: string;
  meta?: string;
  warning?: string;
}) {
  return (
    <div className="mb-2.5 rounded-lg border border-u-border bg-u-sunken p-3">
      <div className="text-body font-medium text-u-text2">
        {where} <span className="font-u-num text-xs text-u-text3">{textKey}</span>
      </div>
      <div className="mt-2 rounded-md bg-u-offlimits-tint px-2.5 py-1.5 text-body text-u-text">
        <span className="font-u-num text-u-offlimits" aria-hidden="true">
          −{" "}
        </span>
        <span className="sr-only">Was: </span>
        {from}
      </div>
      <div className="mt-1 rounded-md bg-u-direct-tint px-2.5 py-1.5 text-body text-u-text">
        <span className="font-u-num text-u-direct" aria-hidden="true">
          +{" "}
        </span>
        <span className="sr-only">Now: </span>
        {to}
      </div>
      {meta && <div className="mt-1.5 text-xs text-u-text3">{meta}</div>}
      {warning && <div className="mt-1.5 text-xs text-u-offlimits">{warning}</div>}
    </div>
  );
}
