// The age-rating symbol on its shared light panel. Used by the log rows and
// the film page so both show the same size and fallback behaviour.
import { el } from "./dom";
import { certificationIcon } from "./cert-icons";

// Authored placeholder, not board artwork: a dashed "NR" mark shown when the
// selected board has no certification, so a blank spot never reads as a bug.
const NOT_RATED_ICON = "/cert-icons/not_rated.svg";

/**
 * The board symbol, its text fallback when no symbol is bundled, or the
 * "not rated" placeholder when the board has no certification at all, each
 * followed by the board's region code. `compact` shrinks it for the log-card
 * signal row; one label covers the symbol and the code.
 */
export function certificationBadge(
  region: string,
  cert: string | null,
  compact = false
): HTMLElement {
  const notRated = cert == null;
  const rating = notRated ? "Not rated" : `Rated ${cert}`;
  const badge = el("span", {
    class: `cert-badge${compact ? " compact" : ""}${notRated ? " not-rated" : ""}`,
  });
  const icon = notRated ? NOT_RATED_ICON : certificationIcon(region, cert);
  if (icon == null) {
    badge.append(cert == null ? "Not rated" : cert);
  } else {
    badge.append(
      el("img", {
        class: "cert-icon",
        src: icon,
        alt: "",
        onerror: (e: Event) => {
          const img = e.currentTarget as HTMLImageElement;
          img.remove();
          badge.append(cert == null ? "Not rated" : cert);
        },
      })
    );
  }
  return el(
    "span",
    {
      class: `certification${compact ? " compact" : ""}`,
      role: "img",
      "aria-label": `${rating} (${region})`,
    },
    badge,
    el("span", { class: "cert-region" }, region)
  );
}
