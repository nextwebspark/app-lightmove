import {
  useCallback,
  useEffect,
  useRef,
  useState,
  type FormEvent,
  type MouseEvent,
  type ReactNode,
  type RefObject,
} from "react";
import { createPortal } from "react-dom";
import { cn } from "../../lib/cn";
import { useEscapeKey } from "../../lib/useEscapeKey";
import { useFocusTrap } from "../../lib/useFocusTrap";
import { PanelCloseButton } from "./PanelCloseButton";

/**
 * The mockups' centered dialog: dim overlay, 440px card, Escape and overlay-click to close.
 *
 * The title and the `footer` stay put and only the body scrolls, so on a short screen the actions
 * are never scrolled out of reach. A hairline appears under the title or above the footer only while
 * content is hidden past it — the cue that there is more, and no line at all when everything fits.
 */
export function Modal({
  open,
  onClose,
  title,
  children,
  footer,
  subtitle,
  headerAside,
  closeButton = false,
  dismissible = true,
  initialFocusRef,
  onSubmit,
  fills = false,
  className,
}: {
  open: boolean;
  onClose: () => void;
  title: string;
  children: ReactNode;
  /** The dialog's actions, pinned beneath the scrolling body. */
  footer?: ReactNode;
  /** A line under the title that stays put while the body scrolls. */
  subtitle?: ReactNode;
  /** Drawn beside the title, such as a step indicator. */
  headerAside?: ReactNode;
  /** Draws an X in the header's corner. */
  closeButton?: boolean;
  /** False keeps the overlay and Escape from closing it, for a dialog that must be acknowledged by its own button. */
  dismissible?: boolean;
  /** Where focus lands on open; by default the first field, else the first control. */
  initialFocusRef?: RefObject<HTMLElement | null>;
  /**
   * Makes the dialog a form, so Enter in a field submits it: the footer's `type="submit"` button is
   * inside it, which a form wrapped round the children alone could not reach.
   */
  onSubmit?: () => void;
  /**
   * Its one child fills the body and scrolls what it chooses, such as a composer's words alone; the body scrolls only
   * when the window is too short for the child's own minimum.
   */
  fills?: boolean;
  className?: string;
}) {
  // Through the shared stack rather than its own listener: a modal opened over a drawer or the
  // assistant panel must take Escape from it, not fire alongside it. A modal that may not be dismissed
  // still holds its layer: released, Escape closed the drawer beneath and took a one-time key or the
  // erasure letter with it.
  useEscapeKey(open, () => {
    if (dismissible) onClose();
  });
  const { bodyRef, hiddenAbove, hiddenBelow, measure } = useScrollEdges(open);
  const panelRef = useRef<HTMLElement>(null);
  useFocusTrap(panelRef, open, { initialFocusRef });

  if (!open) return null;

  const Panel = onSubmit ? "form" : "div";

  // Portalled: the drawer's fade-up keeps a transform, which pinned this "full-screen" overlay inside
  // the drawer panel whenever a modal was opened from an executive's drawer.
  return createPortal(
    <div
      className="fixed inset-0 z-[100] grid place-items-center bg-u-scrim"
      onClick={(event) => {
        event.stopPropagation();
        if (dismissible) onClose();
      }}
    >
      <Panel
        ref={panelRef as RefObject<HTMLDivElement & HTMLFormElement>}
        role="dialog"
        aria-modal="true"
        aria-label={title}
        tabIndex={-1}
        onClick={(event: MouseEvent) => event.stopPropagation()}
        {...(onSubmit && {
          noValidate: true,
          onSubmit: (event: FormEvent) => {
            event.preventDefault();
            onSubmit();
          },
        })}
        className={cn(
          "flex max-h-[90dvh] w-full max-w-[94vw] flex-col rounded-xl border border-u-border-strong bg-u-surface text-u-text shadow-u-e3",
          "animate-fade-up outline-none md:w-[440px]",
          className,
        )}
      >
        <div
          className={cn(
            "relative z-10 flex-none border-b px-5 pb-1 pt-5 text-base font-semibold transition-[border-color,box-shadow] md:px-[22px] md:pt-[22px]",
            hiddenAbove ? "border-u-border shadow-[0_16px_20px_-14px_var(--color-u-scrim)]" : "border-transparent",
            closeButton && "pe-12 md:pe-12",
          )}
        >
          {headerAside ? (
            <div className="flex flex-wrap items-center gap-x-5 gap-y-2">
              <span>{title}</span>
              {headerAside}
            </div>
          ) : (
            title
          )}
          {subtitle && <div className="mt-0.5 font-mono text-[12px] font-normal text-u-text3">{subtitle}</div>}
          {closeButton && <PanelCloseButton onClose={onClose} />}
        </div>
        <div
          ref={bodyRef}
          onScroll={measure}
          // pt-3 rather than the header's margin: callers pull a subtitle up under the title with -mt-2
          // or -mt-3, and a negative margin past a scroll box's padding is clipped.
          // The thumb is drawn rather than overlaid: an overlay scrollbar (macOS, headless Chromium) stays
          // hidden until the user scrolls, which is exactly when they needed telling there was more.
          // The stable gutter (global.css's 10px bar) is taken out of the end padding, or the content would sit 10px
          // further from the right edge than from the left, and past the header's and footer's edge.
          className={cn(
            "min-h-0 flex-1 pt-3",
            fills
              ? "flex flex-col overflow-y-auto px-5 md:px-[22px]"
              : "overflow-y-auto ps-5 pe-2.5 [scrollbar-gutter:stable] md:ps-[22px] md:pe-3",
            !footer && "pb-5 md:pb-[22px]",
          )}
        >
          {children}
        </div>
        {footer && (
          <div
            className={cn(
              "relative z-10 flex flex-none justify-end gap-2 border-t px-5 py-4 transition-[border-color,box-shadow] md:px-[22px]",
              hiddenBelow ? "border-u-border shadow-[0_-16px_20px_-14px_var(--color-u-scrim)]" : "border-transparent",
            )}
          >
            {footer}
          </div>
        )}
      </Panel>
    </div>,
    document.body,
  );
}

/** Whether the body has content scrolled out of view above and below, kept current as it grows. */
function useScrollEdges(open: boolean) {
  const bodyRef = useRef<HTMLDivElement>(null);
  const [hiddenAbove, setHiddenAbove] = useState(false);
  const [hiddenBelow, setHiddenBelow] = useState(false);

  const measure = useCallback(() => {
    const body = bodyRef.current;
    if (!body) return;
    setHiddenAbove(body.scrollTop > 0);
    // A pixel of slack: fractional layout sizes leave a sub-pixel gap at the true bottom.
    setHiddenBelow(body.scrollTop + body.clientHeight < body.scrollHeight - 1);
  }, []);

  // The body changes height without scrolling — a field appears, the window is resized — so its size
  // and its content's size are watched too. Absent in jsdom, where there is no layout to watch.
  useEffect(() => {
    const body = bodyRef.current;
    if (!open || !body) return;
    measure();
    if (typeof ResizeObserver === "undefined") return;
    const observer = new ResizeObserver(measure);
    observer.observe(body);
    for (const child of Array.from(body.children)) observer.observe(child);
    const mutations = new MutationObserver(() => {
      for (const child of Array.from(body.children)) observer.observe(child);
      measure();
    });
    mutations.observe(body, { childList: true, subtree: true });
    return () => {
      observer.disconnect();
      mutations.disconnect();
    };
  }, [open, measure]);

  return { bodyRef, hiddenAbove, hiddenBelow, measure };
}
