// The log-card grammar shared by the Logs tab and a film page's History: one
// tier each for when/where, how it was presented, and the user's signals.
import { el } from "./dom";
import { formatLogDate } from "./time";
import { formatFamilyBadge } from "./format-family";
import { formatFlagsRow } from "./format-flags";
import { certificationBadge } from "./cert-badge";
import type { WatchLog } from "./types";

/** The venue in words, with no icon: the card labels it directly. */
export function venueLabel(venue: WatchLog["venue"]): string {
  return venue === "theatre" ? "Theatre" : "Home";
}

/** A small pill for a short state or category label. */
export function logTag(text: string): HTMLElement {
  return el("span", { class: "log-tag" }, text);
}

/** When the viewing happened, in its own zone, and where. */
export function renderLogContext(log: WatchLog): HTMLElement {
  return el(
    "div",
    { class: "log-context" },
    el("span", { class: "log-when" }, formatLogDate(log.watched_at, log.timezone)),
    logTag(venueLabel(log.venue))
  );
}

/** The stored presentation: family badge, summary, and flags. */
export function renderLogFormatBlock(log: WatchLog): HTMLElement {
  const family = formatFamilyBadge(log.format);
  const summary = log.format_summary;
  const text = summary !== "" ? summary : log.format == null ? "Format not recorded" : null;
  return el(
    "div",
    { class: "log-format-block" },
    el(
      "div",
      { class: "log-format" },
      family,
      text != null ? el("span", { class: "log-format-summary" }, text) : ""
    ),
    formatFlagsRow(log.format)
  );
}

/** The reaction with a word, so the emoji is never the only signal. */
export function renderLogRating(log: WatchLog): HTMLElement | null {
  if (log.rating == null) return null;
  const up = log.rating === "up";
  return el(
    "span",
    { class: up ? "log-rating up" : "log-rating down" },
    el("span", { class: "rating-emoji", "aria-hidden": "true" }, up ? "👍" : "👎"),
    up ? "Liked" : "Disliked"
  );
}

/** The certification (or its not-rated placeholder) and the reaction. */
export function renderLogSignals(log: WatchLog, board: string): HTMLElement {
  const cert = log.certifications?.[board.toUpperCase()] ?? null;
  return el(
    "div",
    { class: "log-signals" },
    certificationBadge(board, cert, true),
    renderLogRating(log)
  );
}
