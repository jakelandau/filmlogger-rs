// The log list: every viewing, filterable and sortable, with edit/delete
// actions. Format labels come from the stored `format_summary`.
import { el } from "../dom";
import { getState, go } from "../app";
import { applyFilter, defaultFilter, type LogFilter } from "../filters";
import { icon } from "../icons";
import {
  logTag,
  renderLogContext,
  renderLogFormatBlock,
  renderLogSignals,
} from "../log-card";
import type { WatchLog } from "../types";

const IMAGE_BASE = "https://image.tmdb.org/t/p/w92";

let filter: LogFilter = { ...defaultFilter };
let filtersExpanded = false;

export function renderLogs(content: HTMLElement): void {
  const logs = getState().logs;
  if (logs.length === 0) {
    content.append(
      el(
        "p",
        { class: "empty" },
        "No films logged yet ",
        el("button", { class: "link", onclick: () => go("add") }, "Add your first film")
      )
    );
    return;
  }

  content.append(renderFilterBar());

  const visible = applyFilter(logs, filter);
  if (visible.length === 0) {
    content.append(el("p", { class: "empty" }, "No viewings match these filters."));
    return;
  }

  const list = el("ul", { class: "log-list" });
  for (const log of visible) list.append(renderRow(log));
  content.append(list);
}

function renderAgain(): void {
  const content = document.querySelector<HTMLElement>(".content");
  if (content) {
    content.replaceChildren();
    renderLogs(content);
  }
}

function renderFilterBar(): HTMLElement {
  const years = [...new Set(getState().logs.map((log) => new Date(log.watched_at).getUTCFullYear()))]
    .sort((a, b) => b - a);

  const text = el("input", {
    class: "search",
    type: "text",
    placeholder: "Search logs",
    value: filter.text,
    oninput: (e: Event) => {
      filter = { ...filter, text: (e.currentTarget as HTMLInputElement).value };
      renderAgain();
    },
  });

  const filterButton = el(
    "button",
    {
      class:
        "icon-button" +
        (filtersExpanded || filter.venue !== "all" || filter.rating !== "all" ? " active" : ""),
      title: "Filters",
      "aria-label": "Filters",
      onclick: () => {
        filtersExpanded = !filtersExpanded;
        renderAgain();
      },
    },
    icon("filter")
  );

  const year = el(
    "select",
    {
      onchange: (e: Event) => {
        const value = (e.currentTarget as HTMLSelectElement).value;
        filter = { ...filter, year: value === "all" ? "all" : Number(value) };
        renderAgain();
      },
    },
    el("option", { value: "all" }, "All years"),
    ...years.map((y) => el("option", { value: String(y) }, String(y)))
  );
  year.value = String(filter.year);

  const sort = el(
    "select",
    {
      onchange: (e: Event) => {
        filter = {
          ...filter,
          sort: (e.currentTarget as HTMLSelectElement).value as LogFilter["sort"],
        };
        renderAgain();
      },
    },
    el("option", { value: "recent" }, "Most recent"),
    el("option", { value: "oldest" }, "Oldest first"),
    el("option", { value: "title" }, "Title"),
    el("option", { value: "rating" }, "Rating")
  );
  sort.value = filter.sort;

  const venueChips = el("div", { class: "chips filter-chips" });
  for (const [value, label] of [
    ["all", "All venues"],
    ["theatre", "Theatre"],
    ["home", "Home"],
  ] as const) {
    venueChips.append(
      el(
        "button",
        {
          class: filter.venue === value ? "chip active" : "chip",
          onclick: () => {
            filter = { ...filter, venue: value };
            renderAgain();
          },
        },
        label
      )
    );
  }

  const ratingChips = el("div", { class: "chips filter-chips" });
  for (const [value, label] of [
    ["all", "Any rating"],
    ["up", "👍 Up"],
    ["down", "👎 Down"],
  ] as const) {
    ratingChips.append(
      el(
        "button",
        {
          class: filter.rating === value ? "chip active" : "chip",
          onclick: () => {
            filter = { ...filter, rating: value };
            renderAgain();
          },
        },
        label
      )
    );
  }

  const bar = el(
    "div",
    { class: "filter-bar logs-filter" },
    el("div", { class: "filter-top" }, text, filterButton),
    filtersExpanded ? el("div", { class: "filter-group" }, venueChips, ratingChips) : "",
    el(
      "div",
      { class: "filter-row" },
      el("div", { class: "filter-field" }, el("label", {}, "Year"), year),
      el("div", { class: "filter-field" }, el("label", {}, "Sort"), sort)
    )
  );
  return bar;
}

function renderRow(log: WatchLog): HTMLElement {
  const board = getState().settings.selected_board;
  const poster = log.poster_path
    ? el("img", { class: "poster", src: IMAGE_BASE + log.poster_path, alt: "" })
    : el("div", { class: "poster placeholder" });

  return el(
    "li",
    { class: "log-row" },
    poster,
    el(
      "div",
      { class: "log-main" },
      el(
        "div",
        { class: "log-title" },
        el(
          "span",
          {},
          log.title,
          log.release_year != null ? el("span", { class: "dim" }, ` (${log.release_year})`) : ""
        ),
        log.rewatch ? logTag("Rewatch") : ""
      ),
      renderLogContext(log),
      renderLogFormatBlock(log),
      el(
        "div",
        { class: "log-footer" },
        renderLogSignals(log, board),
        el("button", { class: "btn log-edit", onclick: () => go("edit", log.id) }, "Edit")
      )
    )
  );
}


