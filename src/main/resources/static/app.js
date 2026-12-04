"use strict";

// All data comes from the same-origin REST API. No demo records or local persistence.
const API = "/api/requests";
const $ = (id) => document.getElementById(id);
const labels = {
  OPEN: "Open", IN_PROGRESS: "In progress", FULFILLED: "Fulfilled", CANCELLED: "Cancelled",
  LOW: "Low", MEDIUM: "Medium", HIGH: "High", CRITICAL: "Critical",
};
const state = { page: 0, size: 10, status: "", totalPages: 0, loading: false, listVersion: 0,
  summaryVersion: 0, detailVersion: 0, request: null, saving: false, creating: false,
  incidentId: "", incidents: new Map(), incidentsVersion: 0, creatingIncident: false };
const dateFormat = new Intl.DateTimeFormat(undefined, { month: "short", day: "numeric", year: "numeric" });
const detailDateFormat = new Intl.DateTimeFormat(undefined, { dateStyle: "medium", timeStyle: "short" });
let toastTimer;

class ApiError extends Error {
  constructor(message, status, errors = {}) {
    super(message);
    this.status = status;
    this.errors = errors;
  }
}

async function api(path = "", options = {}, resource = API) {
  const controller = new AbortController();
  const timeout = setTimeout(() => controller.abort(), 15000);
  try {
    const response = await fetch(resource + path, {
      ...options,
      headers: { Accept: "application/json", ...(options.body ? { "Content-Type": "application/json" } : {}) },
      signal: controller.signal,
    });
    const body = await response.json().catch(() => null);
    if (!response.ok) {
      throw new ApiError(body?.detail || "The request could not be completed. Please try again.",
        response.status, body?.errors);
    }
    if (body === null) throw new ApiError("The server returned an unexpected response. Please refresh.", response.status);
    return body;
  } catch (error) {
    if (error instanceof ApiError) throw error;
    throw new ApiError(error.name === "AbortError"
      ? "The request timed out. Please try again."
      : "Could not connect. Check your connection and try again.", 0);
  } finally {
    clearTimeout(timeout);
  }
}

function badge(element, value) {
  element.textContent = labels[value] || "Unknown";
  element.className = "badge " + (labels[value] ? value.toLowerCase().replaceAll("_", "-") : "unknown");
}

function formatDate(value, full = false) {
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? "Unknown" : (full ? detailDateFormat : dateFormat).format(date);
}

function notice(id, message = "") {
  $(id).textContent = message;
  $(id).hidden = !message;
}

function toast(message) {
  if ($("detail-dialog").open) {
    notice("detail-feedback", message);
    return;
  }
  clearTimeout(toastTimer);
  $("toast-message").textContent = message;
  $("toast").hidden = false;
  toastTimer = setTimeout(() => { $("toast").hidden = true; }, 6000);
}

function selectStatus(status) {
  state.status = status;
  state.page = 0;
  $("status-filter").value = status;
  document.querySelectorAll(".summary-card").forEach((card) => {
    card.setAttribute("aria-pressed", String(card.dataset.status === status));
  });
  loadRequests();
}

function pagination() {
  $("previous").disabled = state.loading || state.page === 0;
  $("next").disabled = state.loading || state.page + 1 >= state.totalPages;
  $("refresh").disabled = state.loading;
}

async function loadRequests() {
  const version = ++state.listVersion;
  state.loading = true;
  $("board-content").setAttribute("aria-busy", "true");
  ["empty-state", "error-state", "table-container"].forEach((id) => { $(id).hidden = true; });
  $("loading-state").hidden = false;
  $("results-description").textContent = "Getting the latest requests…";
  $("page-range").textContent = "Loading…";
  pagination();
  const query = new URLSearchParams({ page: state.page, size: state.size });
  if (state.status) query.set("status", state.status);
  if (state.incidentId) query.set("incidentId", state.incidentId);
  try {
    const page = await api("?" + query);
    if (version !== state.listVersion) return;
    if (state.page > 0 && state.page >= page.totalPages) {
      state.page = Math.max(0, page.totalPages - 1);
      return loadRequests();
    }
    state.totalPages = page.totalPages;
    renderRequests(page);
  } catch (error) {
    if (version !== state.listVersion) return;
    $("error-state").hidden = false;
    notice("list-error", error.message);
    $("results-description").textContent = "Unable to refresh requests";
    $("page-range").textContent = "No results available";
    state.totalPages = 0;
  } finally {
    if (version === state.listVersion) {
      state.loading = false;
      $("loading-state").hidden = true;
      $("board-content").setAttribute("aria-busy", "false");
      pagination();
    }
  }
}

function renderRequests(page) {
  $("request-rows").replaceChildren();
  const total = page.totalElements;
  $("results-description").textContent = `${total} ${total === 1 ? "request" : "requests"} · Most recent first`;
  if (!page.content.length) {
    $("empty-title").textContent = state.status ? "No requests with this status"
      : state.incidentId ? "This incident is ready for requests" : "A place for every need";
    $("empty-description").textContent = state.status
      ? "Try another status, or add a new request to record a need."
      : state.incidentId ? "Create a request to record a need for this response."
      : "Add your first request to start coordinating support.";
    $("empty-state").hidden = false;
    $("page-range").textContent = "No requests to show";
    return;
  }
  for (const request of page.content) {
    const row = $("request-row").content.cloneNode(true);
    row.querySelector(".request-title").textContent = request.description;
    row.querySelector(".request-code").textContent = "RQ-" + request.id.slice(0, 8).toUpperCase();
    const incident = row.querySelector(".request-incident");
    incident.dataset.incidentId = request.incidentId || "";
    incident.textContent = request.incidentId ? "Incident: " + incidentName(request.incidentId) : "No incident";
    row.querySelector("[data-location]").textContent = request.location;
    badge(row.querySelector("[data-urgency]"), request.urgency);
    badge(row.querySelector("[data-status]"), request.status);
    const time = row.querySelector("[data-created]");
    time.textContent = formatDate(request.createdAt);
    time.dateTime = request.createdAt;
    time.title = formatDate(request.createdAt, true);
    row.querySelectorAll("[data-view]").forEach((button) => {
      button.addEventListener("click", () => openDetails(request.id));
    });
    $("request-rows").append(row);
  }
  $("table-container").hidden = false;
  const start = page.page * page.size + 1;
  $("page-range").textContent = `Showing ${start}–${start + page.content.length - 1} of ${total}`;
}

async function loadSummary() {
  const version = ++state.summaryVersion;
  $("summary").setAttribute("aria-busy", "true");
  const queries = [["all", ""], ["open", "OPEN"], ["progress", "IN_PROGRESS"], ["fulfilled", "FULFILLED"]];
  const results = await Promise.allSettled(queries.map(async ([key, status]) => {
    const query = new URLSearchParams({ size: 1 });
    if (status) query.set("status", status);
    if (state.incidentId) query.set("incidentId", state.incidentId);
    const page = await api("?" + query);
    return [key, page.totalElements];
  }));
  if (version !== state.summaryVersion) return;
  results.forEach((result, index) => {
    $("count-" + queries[index][0]).textContent = result.status === "fulfilled" ? result.value[1].toLocaleString() : "—";
  });
  $("summary-error").hidden = results.every((result) => result.status === "fulfilled");
  $("summary").setAttribute("aria-busy", "false");
}

function refresh() {
  return Promise.all([loadIncidents(), loadRequests(), loadSummary()]);
}

function incidentName(id) {
  return state.incidents.get(id)?.title || "Incident " + id.slice(0, 8).toUpperCase();
}

function renderIncidentContext() {
  $("incident-filter").value = state.incidentId;
  $("incident-context").hidden = !state.incidentId;
  $("summary").setAttribute("aria-label", state.incidentId ? "Request totals for selected incident" : "Request totals");
  if (state.incidentId) {
    const incident = state.incidents.get(state.incidentId);
    $("incident-context-title").textContent = incidentName(state.incidentId);
    $("incident-context-location").textContent = incident
      ? incident.location + " · Created " + formatDate(incident.createdAt) : "Incident details unavailable";
  }
}

function renderIncidentOptions() {
  for (const [id, label] of [["incident-filter", "All incidents"], ["request-incident", "No incident"]]) {
    const select = $(id);
    const selected = id === "incident-filter" ? state.incidentId : select.value;
    select.replaceChildren(new Option(label, ""));
    for (const incident of state.incidents.values()) {
      select.add(new Option(incident.title + " · " + incident.location, incident.id));
    }
    if (selected && !state.incidents.has(selected)) select.add(new Option(incidentName(selected), selected));
    select.value = selected;
  }
  renderIncidentContext();
  document.querySelectorAll(".request-incident").forEach((element) => {
    const id = element.dataset.incidentId;
    element.textContent = id ? "Incident: " + incidentName(id) : "No incident";
  });
  if (state.request) $("detail-incident").textContent = state.request.incidentId ? incidentName(state.request.incidentId) : "No incident";
}

async function loadIncidents() {
  const version = ++state.incidentsVersion;
  try {
    // The API is paginated; collect every page so older incidents remain selectable.
    const first = await api("?size=100", {}, "/api/incidents");
    const incidents = new Map(first.content.map((incident) => [incident.id, incident]));
    for (let page = 1; page < first.totalPages; page++) {
      const result = await api("?size=100&page=" + page, {}, "/api/incidents");
      result.content.forEach((incident) => incidents.set(incident.id, incident));
    }
    if (version !== state.incidentsVersion) return;
    state.incidents = incidents;
    renderIncidentOptions();
    notice("incidents-error");
  } catch (error) {
    if (version === state.incidentsVersion) notice("incidents-error", "Incidents could not be refreshed. " + error.message);
  }
}

function selectIncident(id) {
  state.incidentId = id;
  state.page = 0;
  renderIncidentContext();
  loadRequests();
  loadSummary();
}

function openIncident() {
  if (state.creatingIncident) return;
  notice("incident-error");
  for (const field of ["title", "location"]) {
    $("incident-" + field).removeAttribute("aria-invalid");
    notice("incident-" + field + "-error");
  }
  $("incident-dialog").showModal();
  $("incident-title").focus();
}

async function createIncident(event) {
  event.preventDefault();
  if (state.creatingIncident) return;
  notice("incident-error");
  const input = { title: $("incident-title").value.trim(), location: $("incident-location").value.trim() };
  let invalid;
  for (const field of ["title", "location"]) {
    $("incident-" + field).removeAttribute("aria-invalid");
    notice("incident-" + field + "-error");
    if (!input[field]) {
      $("incident-" + field).setAttribute("aria-invalid", "true");
      notice("incident-" + field + "-error", "Enter an incident " + field + ".");
      invalid ||= $("incident-" + field);
    }
  }
  if (invalid) { invalid.focus(); return; }
  state.creatingIncident = true;
  $("incident-submit").textContent = "Creating…";
  $("incident-form").setAttribute("aria-busy", "true");
  $("incident-dialog").querySelectorAll("button").forEach((button) => { button.disabled = true; });
  try {
    const incident = await api("", { method: "POST", body: JSON.stringify(input) }, "/api/incidents");
    // Invalidate older list responses before adding the incident we just created.
    state.incidentsVersion++;
    state.incidents = new Map([[incident.id, incident], ...state.incidents]);
    renderIncidentOptions();
    $("incident-dialog").close();
    $("incident-form").reset();
    selectIncident(incident.id);
    toast("Incident created. Add requests to coordinate support.");
  } catch (error) {
    notice("incident-error", error.message);
    for (const [field, message] of Object.entries(error.errors || {})) {
      if (["title", "location"].includes(field)) {
        $("incident-" + field).setAttribute("aria-invalid", "true");
        notice("incident-" + field + "-error", message);
      }
    }
  } finally {
    state.creatingIncident = false;
    $("incident-submit").textContent = "Create incident";
    $("incident-form").setAttribute("aria-busy", "false");
    $("incident-dialog").querySelectorAll("button").forEach((button) => { button.disabled = false; });
  }
}

function clearFieldErrors() {
  for (const name of ["description", "location", "urgency"]) {
    $(name).removeAttribute("aria-invalid");
    notice(name + "-error");
  }
  notice("create-error");
}

function openCreate() {
  if (state.creating) return;
  clearFieldErrors();
  $("request-incident").value = state.incidentId;
  $("create-dialog").showModal();
  $("description").focus();
}

function closeCreate() {
  if (!state.creating) $("create-dialog").close();
}

async function createRequest(event) {
  event.preventDefault();
  if (state.creating) return;
  clearFieldErrors();
  const input = { description: $("description").value.trim(), location: $("location").value.trim(),
    urgency: $("urgency").value, incidentId: $("request-incident").value || null };
  let invalidField;
  for (const name of ["description", "location"]) {
    if (!input[name]) {
      notice(name + "-error", "Enter a " + (name === "description" ? "description of the need." : "location."));
      $(name).setAttribute("aria-invalid", "true");
      invalidField ||= $(name);
    }
  }
  if (invalidField) { invalidField.focus(); return; }
  state.creating = true;
  $("create-submit").disabled = true;
  $("create-submit").textContent = "Creating…";
  $("create-form").setAttribute("aria-busy", "true");
  document.querySelectorAll("[data-close-create]").forEach((button) => { button.disabled = true; });
  try {
    await api("", { method: "POST", body: JSON.stringify(input) });
    $("create-dialog").close();
    $("create-form").reset();
    $("description-count").textContent = "0 / 2,000";
    state.status = "";
    state.incidentId = input.incidentId || "";
    renderIncidentContext();
    state.page = 0;
    $("status-filter").value = "";
    document.querySelectorAll(".summary-card").forEach((card) => {
      card.setAttribute("aria-pressed", String(card.dataset.status === ""));
    });
    toast("Request created. A new need is ready for support.");
    refresh();
  } catch (error) {
    notice("create-error", error.message);
    for (const [name, message] of Object.entries(error.errors || {})) {
      if (["description", "location", "urgency"].includes(name)) {
        $(name).setAttribute("aria-invalid", "true");
        notice(name + "-error", message);
      }
    }
    const first = $("create-form").querySelector('[aria-invalid="true"]');
    if (first) first.focus();
  } finally {
    state.creating = false;
    $("create-submit").disabled = false;
    $("create-submit").textContent = "Create request";
    $("create-form").setAttribute("aria-busy", "false");
    document.querySelectorAll("[data-close-create]").forEach((button) => { button.disabled = false; });
  }
}

async function openDetails(id) {
  const version = ++state.detailVersion;
  state.request = null;
  notice("detail-error");
  notice("detail-feedback");
  $("detail-content").hidden = true;
  $("detail-footer").hidden = true;
  $("detail-loading").hidden = false;
  $("detail-body").setAttribute("aria-busy", "true");
  $("detail-dialog").showModal();
  try {
    const request = await api("/" + encodeURIComponent(id));
    if (version !== state.detailVersion || !$("detail-dialog").open) return;
    state.request = request;
    renderDetails();
  } catch (error) {
    if (version === state.detailVersion) notice("detail-error", error.message);
  } finally {
    if (version === state.detailVersion) {
      $("detail-loading").hidden = true;
      $("detail-body").setAttribute("aria-busy", "false");
    }
  }
}

function actionButton(label, className, handler) {
  const button = document.createElement("button");
  button.type = "button";
  button.className = "button " + className;
  button.textContent = label;
  button.addEventListener("click", handler);
  return button;
}

function renderDetails() {
  const request = state.request;
  badge($("detail-urgency"), request.urgency);
  badge($("detail-status"), request.status);
  $("detail-description").textContent = request.description;
  $("detail-location").textContent = request.location;
  $("detail-incident").textContent = request.incidentId ? incidentName(request.incidentId) : "No incident";
  $("detail-created").textContent = formatDate(request.createdAt, true);
  $("detail-updated").textContent = formatDate(request.updatedAt, true);
  $("detail-id").textContent = request.id;
  $("detail-content").hidden = false;
  $("detail-footer").hidden = false;
  $("cancel-confirmation").hidden = true;
  const actions = $("detail-actions");
  actions.hidden = false;
  actions.replaceChildren();
  if (["OPEN", "IN_PROGRESS"].includes(request.status)) {
    actions.append(actionButton("Cancel request", "button-secondary cancel-button", () => {
      actions.hidden = true;
      $("cancel-confirmation").hidden = false;
      $("keep-request").focus();
    }));
    const next = request.status === "OPEN" ? "IN_PROGRESS" : "FULFILLED";
    actions.append(actionButton(request.status === "OPEN" ? "Start request" : "Mark fulfilled",
      "button-primary", () => updateStatus(next)));
  } else {
    const message = document.createElement("p");
    message.textContent = `${labels[request.status] || "Closed"} requests are closed.`;
    actions.append(message, actionButton("Close", "button-secondary", closeDetails));
  }
}

function closeDetails() {
  if (!state.saving) $("detail-dialog").close();
}

async function updateStatus(status) {
  if (state.saving || !state.request) return;
  state.saving = true;
  notice("detail-error");
  notice("detail-feedback");
  const id = state.request.id;
  $("detail-body").setAttribute("aria-busy", "true");
  $("detail-dialog").querySelectorAll("button").forEach((button) => { button.disabled = true; });
  try {
    state.request = await api("/" + encodeURIComponent(id) + "/status", {
      method: "PATCH", body: JSON.stringify({ status }),
    });
    renderDetails();
    toast("Request updated to " + labels[status].toLowerCase() + ".");
    refresh();
  } catch (error) {
    notice("detail-error", error.message);
    if (error.status === 409) {
      try {
        state.request = await api("/" + encodeURIComponent(id));
        renderDetails();
      } catch { /* Preserve the conflict message if refreshing also fails. */ }
      refresh();
    }
  } finally {
    state.saving = false;
    $("detail-body").setAttribute("aria-busy", "false");
    $("detail-dialog").querySelectorAll("button").forEach((button) => { button.disabled = false; });
  }
}

$("today").textContent = new Intl.DateTimeFormat(undefined, { weekday: "short", month: "short", day: "numeric" }).format(new Date());
$("today").dateTime = new Date().toISOString();
document.querySelectorAll("[data-new-request]").forEach((button) => button.addEventListener("click", openCreate));
document.querySelectorAll("[data-close-create]").forEach((button) => button.addEventListener("click", closeCreate));
document.querySelectorAll(".summary-card").forEach((card) => card.addEventListener("click", () => selectStatus(card.dataset.status)));
$("status-filter").addEventListener("change", (event) => selectStatus(event.target.value));
$("incident-filter").addEventListener("change", (event) => selectIncident(event.target.value));
$("clear-incident").addEventListener("click", () => selectIncident(""));
$("new-incident").addEventListener("click", openIncident);
document.querySelectorAll("[data-close-incident]").forEach((button) => button.addEventListener("click", () => {
  if (!state.creatingIncident) $("incident-dialog").close();
}));
$("incident-form").addEventListener("submit", createIncident);
$("incident-dialog").addEventListener("cancel", (event) => { if (state.creatingIncident) event.preventDefault(); });
$("refresh").addEventListener("click", refresh);
$("retry").addEventListener("click", refresh);
$("previous").addEventListener("click", () => { state.page--; loadRequests(); });
$("next").addEventListener("click", () => { state.page++; loadRequests(); });
$("page-size").addEventListener("change", (event) => { state.size = Number(event.target.value); state.page = 0; loadRequests(); });
$("description").addEventListener("input", () => { $("description-count").textContent = `${$("description").value.length.toLocaleString()} / 2,000`; });
$("create-form").addEventListener("submit", createRequest);
$("create-dialog").addEventListener("cancel", (event) => { if (state.creating) event.preventDefault(); });
$("detail-dialog").addEventListener("cancel", (event) => { if (state.saving) event.preventDefault(); });
$("detail-dialog").addEventListener("close", () => { state.detailVersion++; });
$("close-details").addEventListener("click", closeDetails);
$("keep-request").addEventListener("click", () => {
  $("cancel-confirmation").hidden = true;
  $("detail-actions").hidden = false;
  $("detail-actions").querySelector(".cancel-button")?.focus();
});
$("confirm-cancel").addEventListener("click", () => updateStatus("CANCELLED"));
$("dismiss-toast").addEventListener("click", () => { $("toast").hidden = true; });
$("copy-id").addEventListener("click", async () => {
  if (!state.request) return;
  try {
    await navigator.clipboard.writeText(state.request.id);
    toast("Request ID copied.");
  } catch {
    toast("Select and copy the request ID above.");
  }
});
refresh();
