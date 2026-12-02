const sampleEvents = [
  { eventId: "demo-north-001", towerId: "tower-north-01", occurredAt: "2026-12-01T10:00:00Z", eventType: "CONNECTION_SUCCESS", latencyMs: 42 },
  { eventId: "demo-north-002", towerId: "tower-north-01", occurredAt: "2026-12-01T10:02:00Z", eventType: "CONNECTION_FAILURE" },
  { eventId: "demo-north-003", towerId: "tower-north-01", occurredAt: "2026-12-01T10:03:00Z", eventType: "LATENCY_SAMPLE", latencyMs: 125 },
  { eventId: "demo-north-004", towerId: "tower-north-01", occurredAt: "2026-12-01T10:04:00Z", eventType: "DATA_USAGE", bytesTransferred: 4096 }
];

const $ = (id) => document.getElementById(id);
let toastTimer;

function setConnectionState(state) {
  const pill = $("connection-pill");
  const headerOrb = $("header-orb");
  const sidebarOrb = $("sidebar-orb");
  headerOrb.className = "status-orb " + state;
  sidebarOrb.className = "status-orb " + state;
  pill.classList.toggle("offline", state === "offline");
  $("header-status").textContent = state === "online" ? "API connected" : state === "offline" ? "API offline" : "Connecting";
  $("sidebar-status").textContent = state === "online" ? "Service is healthy" : state === "offline" ? "Service unavailable" : "Checking service…";
}

function showToast(message, isError) {
  const toast = $("toast");
  toast.textContent = message;
  toast.classList.toggle("error", Boolean(isError));
  toast.classList.add("visible");
  window.clearTimeout(toastTimer);
  toastTimer = window.setTimeout(() => toast.classList.remove("visible"), 3600);
}

async function requestJson(url, options) {
  const response = await fetch(url, options);
  if (!response.ok) {
    let message = "Request failed (" + response.status + ").";
    try {
      const body = await response.json();
      if (body.message) message = body.message;
    } catch (_) {
      // Keep the safe status message if the response is not JSON.
    }
    throw new Error(message);
  }
  if (response.status === 204) return null;
  return response.json();
}

function selectedWindow() {
  const end = new Date();
  const days = { "24h": 1, "7d": 7, "30d": 30 }[$("range-select").value] || 7;
  const start = new Date(end.getTime() - days * 24 * 60 * 60 * 1000);
  return { from: start.toISOString(), to: end.toISOString() };
}

function formatNumber(value) {
  return new Intl.NumberFormat(undefined, { maximumFractionDigits: 0 }).format(value || 0);
}

function formatLatency(value) {
  return value === null || value === undefined ? "—" : new Intl.NumberFormat(undefined, { maximumFractionDigits: 1 }).format(value);
}

function formatBytes(value) {
  const bytes = Number(value || 0);
  if (bytes < 1000) return formatNumber(bytes) + " B";
  const units = ["KB", "MB", "GB", "TB"];
  let amount = bytes;
  let unit = -1;
  while (amount >= 1000 && unit < units.length - 1) {
    amount /= 1000;
    unit += 1;
  }
  return new Intl.NumberFormat(undefined, { maximumFractionDigits: amount < 10 ? 1 : 0 }).format(amount) + " " + units[unit];
}

function formatTime(value) {
  return new Intl.DateTimeFormat(undefined, {
    day: "numeric",
    month: "short",
    hour: "numeric",
    minute: "2-digit"
  }).format(new Date(value));
}

function updateHealth(metrics) {
  const attempts = metrics.connectionSuccesses + metrics.connectionFailures;
  const rate = attempts === 0 ? null : metrics.connectionSuccesses / attempts * 100;
  const health = $("health-label");
  const value = rate === null ? "—" : new Intl.NumberFormat(undefined, { maximumFractionDigits: 1 }).format(rate);

  $("success-rate").innerHTML = rate === null ? "—<small>%</small>" : value + "<small>%</small>";
  $("success-detail").textContent = attempts === 0
    ? "No connection attempts in this window"
    : formatNumber(metrics.connectionSuccesses) + " of " + formatNumber(attempts) + " attempts";
  $("reliability-value").textContent = rate === null ? "—" : value;
  $("reliability-successes").textContent = formatNumber(metrics.connectionSuccesses) + " connected";
  $("reliability-failures").textContent = formatNumber(metrics.connectionFailures) + " failed";
  $("reliability-bar").style.width = rate === null ? "0%" : Math.max(0, Math.min(100, rate)) + "%";

  health.classList.toggle("healthy", rate !== null && rate >= 95);
  health.classList.toggle("attention", rate !== null && rate < 95);
  health.innerHTML = rate === null
    ? '<span class="status-orb"></span> Awaiting data'
    : rate >= 95
      ? '<span class="status-orb"></span> Healthy'
      : '<span class="status-orb"></span> Needs attention';

  $("reliability-note").textContent = rate === null
    ? "Load sample data to see a network health summary."
    : rate >= 95
      ? "Connection success is holding steady in this time window."
      : "Review failed connections in the recent event feed.";
}

function updateComposition(metrics) {
  const total = Number(metrics.eventCount || 0);
  const successes = Number(metrics.connectionSuccesses || 0);
  const failures = Number(metrics.connectionFailures || 0);
  const other = Math.max(0, total - successes - failures);
  const successStop = total ? successes / total * 100 : 0;
  const failureStop = total ? (successes + failures) / total * 100 : 0;
  const donut = $("event-donut");

  donut.style.background = total
    ? "conic-gradient(#5aaa82 0 " + successStop + "%, #e1817c " + successStop + "% " + failureStop + "%, #8fa7d2 " + failureStop + "% 100%)"
    : "conic-gradient(#d9e9df 0 100%)";
  donut.setAttribute("aria-label", total
    ? formatNumber(successes) + " connected, " + formatNumber(failures) + " failed, " + formatNumber(other) + " other events"
    : "No events recorded");
  $("donut-total").textContent = formatNumber(total);
  $("connected-count").textContent = formatNumber(successes);
  $("failed-count").textContent = formatNumber(failures);
  $("other-count").textContent = formatNumber(other);
}

function eventTypeLabel(type) {
  const labels = {
    CONNECTION_SUCCESS: ["Connected", "success"],
    CONNECTION_FAILURE: ["Connection failed", "failure"],
    LATENCY_SAMPLE: ["Latency sample", "latency"],
    DATA_USAGE: ["Data usage", "usage"]
  };
  return labels[type] || ["Network event", "latency"];
}

function renderRecentEvents(events) {
  const rows = $("event-rows");
  rows.replaceChildren();
  $("event-feed-count").textContent = events.length
    ? "Showing " + events.length + " most recent event" + (events.length === 1 ? "" : "s")
    : "No events in this time window";

  if (!events.length) {
    const row = document.createElement("tr");
    const cell = document.createElement("td");
    cell.colSpan = 4;
    cell.className = "empty-cell";
    cell.textContent = "No events for this node yet. Load the sample data to explore the dashboard.";
    row.append(cell);
    rows.append(row);
    return;
  }

  events.forEach((event) => {
    const row = document.createElement("tr");
    const eventCell = document.createElement("td");
    const id = document.createElement("span");
    id.className = "event-id";
    id.textContent = event.eventId;
    const node = document.createElement("span");
    node.className = "event-node";
    node.textContent = event.towerId;
    eventCell.append(id, node);

    const typeCell = document.createElement("td");
    const tag = document.createElement("span");
    const type = eventTypeLabel(event.eventType);
    tag.className = "event-type " + type[1];
    tag.textContent = type[0];
    typeCell.append(tag);

    const timeCell = document.createElement("td");
    timeCell.textContent = formatTime(event.occurredAt);
    const detailCell = document.createElement("td");
    detailCell.className = "event-detail";
    detailCell.textContent = event.latencyMs !== null && event.latencyMs !== undefined
      ? formatLatency(event.latencyMs) + " ms"
      : event.bytesTransferred !== null && event.bytesTransferred !== undefined
        ? formatBytes(event.bytesTransferred)
        : "—";
    row.append(eventCell, typeCell, timeCell, detailCell);
    rows.append(row);
  });
}

async function refreshDashboard() {
  const towerId = $("tower-input").value.trim();
  if (!towerId) {
    showToast("Enter a network node ID to continue.", true);
    $("tower-input").focus();
    return;
  }

  const window = selectedWindow();
  const query = new URLSearchParams({ from: window.from, to: window.to });
  const eventsQuery = new URLSearchParams({ limit: "8", towerId: towerId });
  $("apply-button").disabled = true;
  $("api-warning").hidden = true;

  try {
    const results = await Promise.all([
      requestJson("/api/v1/metrics/towers/" + encodeURIComponent(towerId) + "?" + query.toString()),
      requestJson("/api/v1/events?" + eventsQuery.toString())
    ]);
    const metrics = results[0];
    setConnectionState("online");
    $("event-count").textContent = formatNumber(metrics.eventCount);
    $("average-latency").innerHTML = formatLatency(metrics.averageLatencyMs) + "<small>ms</small>";
    $("bytes-transferred").textContent = formatBytes(metrics.totalBytesTransferred);
    updateHealth(metrics);
    updateComposition(metrics);
    renderRecentEvents(results[1]);
  } catch (error) {
    setConnectionState("offline");
    $("api-warning").hidden = false;
    showToast(error.message || "Could not load dashboard data.", true);
  } finally {
    $("apply-button").disabled = false;
  }
}

async function checkHealth() {
  try {
    await requestJson("/actuator/health");
    setConnectionState("online");
    $("api-warning").hidden = true;
  } catch (_) {
    setConnectionState("offline");
    $("api-warning").hidden = false;
  }
}

async function loadSampleData() {
  const button = $("seed-button");
  button.disabled = true;
  const label = button.querySelector("span");
  const originalLabel = label.textContent;
  label.textContent = "Adding sample events…";

  try {
    const result = await requestJson("/api/v1/events", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ events: sampleEvents })
    });
    showToast(result.inserted + " new sample events added; " + result.duplicates + " duplicates ignored.");
    await refreshDashboard();
  } catch (error) {
    showToast(error.message || "Could not add sample events.", true);
  } finally {
    label.textContent = originalLabel;
    button.disabled = false;
  }
}

$("apply-button").addEventListener("click", refreshDashboard);
$("refresh-button").addEventListener("click", refreshDashboard);
$("warning-refresh").addEventListener("click", async () => {
  await checkHealth();
  if (!$("api-warning").hidden) return;
  await refreshDashboard();
});
$("seed-button").addEventListener("click", loadSampleData);
$("tower-input").addEventListener("keydown", (event) => {
  if (event.key === "Enter") refreshDashboard();
});

checkHealth().then(refreshDashboard);
