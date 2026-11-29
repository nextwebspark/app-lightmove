/** The dot on a ⋯ whose menu holds something waiting on you. */
export function WaitingDot() {
  return (
    <span
      aria-hidden="true"
      className="pointer-events-none absolute right-1 top-1 size-[7px] rounded-full bg-u-signal ring-2 ring-u-surface"
    />
  );
}
