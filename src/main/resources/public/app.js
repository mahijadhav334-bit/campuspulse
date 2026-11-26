const collections = ["students", "faculty", "courses", "resources", "events", "bookings"];
const localDate = (date = new Date()) => {
  const year = date.getFullYear();
  const month = String(date.getMonth() + 1).padStart(2, "0");
  const day = String(date.getDate()).padStart(2, "0");
  return `${year}-${month}-${day}`;
};
const seed = () => {
  const today = new Date();
  const date = (offset) => {
    const d = new Date(today);
    d.setDate(d.getDate() + offset);
    return localDate(d);
  };
  return {
    students: [
      { id: "s-101", name: "Aarav Mehta", email: "aarav.mehta@campus.edu", department: "Computing", program: "Computer Science", year: 3, status: "Active" },
      { id: "s-102", name: "Maya Iyer", email: "maya.iyer@campus.edu", department: "Design", program: "Interaction Design", year: 2, status: "Active" },
      { id: "s-103", name: "Noah Thomas", email: "noah.thomas@campus.edu", department: "Computing", program: "Data Science", year: 4, status: "Active" },
      { id: "s-104", name: "Zara Khan", email: "zara.khan@campus.edu", department: "Engineering", program: "Robotics", year: 2, status: "Active" }
    ],
    faculty: [
      { id: "f-201", name: "Dr. Leena Rao", email: "leena.rao@campus.edu", department: "Computing", role: "Associate Professor", office: "North 214" },
      { id: "f-202", name: "Prof. Eli Park", email: "eli.park@campus.edu", department: "Design", role: "Studio Lead", office: "Arts 108" },
      { id: "f-203", name: "Dr. Amara Okafor", email: "amara.okafor@campus.edu", department: "Engineering", role: "Professor", office: "Lab 03" },
      { id: "f-204", name: "Prof. Lucas Chen", email: "lucas.chen@campus.edu", department: "Sciences", role: "Lecturer", office: "South 312" }
    ],
    courses: [
      { id: "c-401", name: "Object-Oriented Programming", code: "CS 2303", instructor: "Dr. Leena Rao", enrolled: 38, capacity: 48 },
      { id: "c-402", name: "Human-Centred Design", code: "DS 2102", instructor: "Prof. Eli Park", enrolled: 26, capacity: 32 },
      { id: "c-403", name: "Data Structures", code: "CS 2201", instructor: "Dr. Leena Rao", enrolled: 42, capacity: 48 },
      { id: "c-404", name: "Robotics Studio", code: "EN 3204", instructor: "Dr. Amara Okafor", enrolled: 19, capacity: 24 },
      { id: "c-405", name: "Creative Computing", code: "CS 2406", instructor: "Prof. Lucas Chen", enrolled: 31, capacity: 40 }
    ],
    resources: [
      { id: "r-301", name: "The Quiet Corner", type: "Study lounge", location: "Library · Level 3", capacity: 12, quietRating: 96, status: "Available", note: "Low-noise nook with window desks." },
      { id: "r-302", name: "Orbit Studio", type: "Design lab", location: "Arts · Level 2", capacity: 18, quietRating: 68, status: "Available", note: "Project tables, big screens, bright ideas." },
      { id: "r-303", name: "Makers' Bay", type: "Workshop", location: "Innovation Hub · Ground", capacity: 24, quietRating: 58, status: "Available", note: "Prototyping benches and tool wall." },
      { id: "r-304", name: "Fern & Foundry", type: "Study lounge", location: "Commons · Garden side", capacity: 20, quietRating: 91, status: "Available", note: "A green, sunlit place to reset." },
      { id: "r-305", name: "Signal Room", type: "Media booth", location: "Media Centre · Level 1", capacity: 6, quietRating: 82, status: "Available", note: "Sound-treated recording suite." },
      { id: "r-306", name: "Skyline 204", type: "Classroom", location: "North Block · Level 2", capacity: 40, quietRating: 74, status: "Available", note: "Flexible seminar room with a view." }
    ],
    events: [
      { id: "e-501", name: "Designing for the in-between", category: "Studio talk", date: date(1), time: "16:00", location: "Orbit Studio", note: "An open conversation on the spaces between disciplines.", attendees: 68 },
      { id: "e-502", name: "Midweek makers' table", category: "Community", date: date(2), time: "12:30", location: "Makers' Bay", note: "Bring a half-finished idea. Leave with new collaborators.", attendees: 32 },
      { id: "e-503", name: "The small systems showcase", category: "Exhibition", date: date(4), time: "14:00", location: "The Commons", note: "Student-built tools for better everyday campus life.", attendees: 124 },
      { id: "e-504", name: "After-hours listening room", category: "Wellbeing", date: date(6), time: "18:30", location: "Fern & Foundry", note: "A low-key, no-agenda reset with a live ambient set.", attendees: 41 }
    ],
    bookings: [
      { id: "b-601", resourceId: "r-302", name: "Orbit Studio working session", organizer: "Maya Iyer", date: date(1), startTime: "11:00", endTime: "12:00", purpose: "Project collaboration", status: "Confirmed" },
      { id: "b-602", resourceId: "r-305", name: "Podcast recording", organizer: "Noah Thomas", date: date(1), startTime: "14:00", endTime: "15:30", purpose: "Course project", status: "Confirmed" }
    ]
  };
};

const state = {
  data: seed(),
  activeView: "overview",
  search: "",
  peopleTab: "students",
  spaceFilter: "All",
  live: false
};
const root = document.getElementById("viewRoot");
const modalHost = document.getElementById("modalHost");
const banner = document.getElementById("modeBanner");

const esc = (value) => String(value ?? "").replace(/[&<>"']/g, (char) => ({
  "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"
})[char]);
const iconFor = (type) => ({
  "Study lounge": "◒", "Design lab": "⌘", Workshop: "⚒", "Media booth": "◉", Classroom: "▦"
})[type] || "◈";
const dateLabel = (value, options = { weekday: "short", month: "short", day: "numeric" }) => {
  if (!value) return "Date to be confirmed";
  const date = new Date(`${value}T12:00:00`);
  return Number.isNaN(date.valueOf()) ? value : date.toLocaleDateString(undefined, options);
};
const initials = (name) => String(name || "?").split(/\s+/).slice(-2).map((part) => part[0] || "").join("").toUpperCase();
const filtered = (items) => items.filter((item) => {
  const haystack = Object.values(item).join(" ").toLowerCase();
  return haystack.includes(state.search.toLowerCase());
});
const findResource = (id) => state.data.resources.find((resource) => resource.id === id);

function showMode(live) {
  state.live = live;
  const status = document.getElementById("systemStatus");
  const localPreview = location.protocol === "file:";
  document.getElementById("systemStatusText").textContent = live ? "Live campus" : localPreview ? "Preview mode" : "Connection issue";
  status.classList.toggle("preview", !live);
  banner.hidden = live;
  banner.textContent = localPreview
    ? "Preview mode — this browser is using local sample data. Start the Java server to connect to the shared campus database."
    : "The campus service is unavailable. Changes are not being saved; reconnect and refresh to continue.";
}

function saveLocal() {
  try {
    localStorage.setItem("campuspulse-data", JSON.stringify(state.data));
  } catch (error) {
    console.error("Could not save CampusPulse preview data.", error);
    toast("Browser storage is unavailable; changes may not persist after closing this tab.", true);
  }
}

async function loadData() {
  if (location.protocol === "file:") {
    try {
      const saved = localStorage.getItem("campuspulse-data");
      if (saved) state.data = { ...seed(), ...JSON.parse(saved) };
    } catch (storageError) {
      console.error("Could not load saved CampusPulse preview data.", storageError);
      toast("Saved preview data could not be read. Fresh sample data has been loaded.", true);
    }
    showMode(false);
    render();
    return;
  }

  try {
    const sessionResponse = await fetch("/api/auth/session");
    if (sessionResponse.status === 401) {
      location.replace("/login.html");
      return;
    }
    if (!sessionResponse.ok) {
      throw new Error("Could not verify the administrator session.");
    }
    const session = await sessionResponse.json();
    document.getElementById("adminName").textContent = session.username;
    document.getElementById("adminAvatar").textContent = initials(session.username);

    const results = await Promise.all(collections.map(async (collection) => {
      const response = await fetch(`/api/${collection}`);
      if (response.status === 401) {
        location.replace("/login.html");
        throw new Error("Your administrator session has expired. Sign in again to continue.");
      }
      if (!response.ok) throw new Error(`Could not load ${collection}.`);
      const records = await response.json();
      if (!Array.isArray(records)) throw new Error(`The ${collection} endpoint returned invalid data.`);
      return [collection, records];
    }));
    results.forEach(([collection, items]) => { state.data[collection] = items; });
    showMode(true);
  } catch (error) {
    console.error("CampusPulse could not load authenticated campus data.", error);
    showMode(false);
    root.innerHTML = `<div class="empty-state">Campus data couldn't load. Check the server connection, then refresh this page.</div>`;
    toast(error.message || "The campus service is unavailable.", true);
    return;
  }
  render();
}

async function request(collection, method, id, payload) {
  if (location.protocol !== "file:") {
    const url = `/api/${collection}${id ? `/${encodeURIComponent(id)}` : ""}`;
    let response;
    try {
      response = await fetch(url, {
        method,
        headers: payload ? { "Content-Type": "application/json" } : {},
        body: payload ? JSON.stringify(payload) : undefined
      });
    } catch (error) {
      showMode(false);
      throw new Error("The Java server connection was lost. This change was not saved; reconnect the server and try again.");
    }
    if (response.status === 401) {
      location.replace("/login.html");
      throw new Error("Your administrator session has expired. Sign in again to continue.");
    }
    let result;
    try {
      result = await response.json();
    } catch (error) {
      throw new Error("The campus server returned an invalid response. This change was not saved.");
    }
    if (!response.ok) throw new Error(result.error || "That change could not be saved.");
    if (method === "POST") {
      state.data[collection].push(result);
    } else if (method === "PUT" || method === "PATCH") {
      const index = state.data[collection].findIndex((item) => item.id === id);
      if (index >= 0) state.data[collection][index] = result;
    } else if (method === "DELETE") {
      state.data[collection] = state.data[collection].filter((item) => item.id !== id);
    }
    return result;
  }

  if (method === "POST") {
    const record = { ...payload, id: payload.id || `local-${Date.now()}-${Math.random().toString(16).slice(2, 7)}` };
    state.data[collection].push(record);
    saveLocal();
    return record;
  }
  if (method === "PUT" || method === "PATCH") {
    const index = state.data[collection].findIndex((item) => item.id === id);
    if (index < 0) throw new Error("That campus record could not be found.");
    state.data[collection][index] = { ...state.data[collection][index], ...payload, id };
    saveLocal();
    return state.data[collection][index];
  }
  if (method === "DELETE") {
    if (collection === "resources" && state.data.bookings.some((booking) => booking.resourceId === id
      && booking.date >= localDate() && booking.status !== "Cancelled")) {
      throw new Error("Cancel upcoming reservations before removing this space.");
    }
    const currentLength = state.data[collection].length;
    state.data[collection] = state.data[collection].filter((item) => item.id !== id);
    if (state.data[collection].length === currentLength) throw new Error("That campus record could not be found.");
    saveLocal();
    return { ok: true };
  }
  throw new Error("This action is not available.");
}

function toast(message, error = false) {
  const item = document.createElement("div");
  item.className = `toast${error ? " error" : ""}`;
  item.textContent = message;
  document.getElementById("toastHost").append(item);
  window.setTimeout(() => item.remove(), 3600);
}

function setView(view) {
  state.activeView = view;
  document.querySelectorAll(".nav-link").forEach((link) => link.classList.toggle("active", link.dataset.view === view));
  const active = document.querySelector(`.nav-link[data-view="${view}"]`);
  document.getElementById("crumbLabel").textContent = active ? active.textContent.trim().replace(/\s+SMART$/, "") : "Overview";
  render();
}

function heading(kicker, title, description, actions = "") {
  return `<div class="page-heading"><div><div class="eyebrow">${esc(kicker)}</div><h1>${esc(title)}</h1><p>${esc(description)}</p></div><div class="view-toolbar">${actions}</div></div>`;
}

function button(label, action, kind = "button-primary", extra = "") {
  return `<button class="button ${kind}" data-action="${esc(action)}" ${extra}>${label}</button>`;
}

function statCard(label, value, symbol, tone) {
  return `<div class="stat-card"><div><span class="stat-label">${esc(label)}</span><strong class="stat-value">${esc(value)}</strong></div><span class="stat-icon ${tone}">${symbol}</span></div>`;
}

function eventMarkup(event) {
  const date = new Date(`${event.date}T12:00:00`);
  const day = Number.isNaN(date.valueOf()) ? "--" : date.toLocaleDateString(undefined, { day: "2-digit" });
  const month = Number.isNaN(date.valueOf()) ? "TBD" : date.toLocaleDateString(undefined, { month: "short" });
  return `<div class="event-row"><div class="event-date"><strong>${day}</strong><small>${month}</small></div><div class="event-info"><strong>${esc(event.name)}</strong><small>${esc(event.time || "Time TBD")} · ${esc(event.location)}</small></div><span class="event-tag">${esc(event.category || "Campus")}</span></div>`;
}

function resourceDemand(resource, date = localDate(), start, end) {
  const now = new Date();
  const future = new Date(now.getTime() + 60 * 60 * 1000);
  start ||= `${String(now.getHours()).padStart(2, "0")}:${String(now.getMinutes()).padStart(2, "0")}`;
  end ||= future.getDate() === now.getDate()
    ? `${String(future.getHours()).padStart(2, "0")}:${String(future.getMinutes()).padStart(2, "0")}`
    : "23:59";
  const booked = state.data.bookings.filter((booking) => booking.resourceId === resource.id
    && booking.date === date && booking.status !== "Cancelled"
    && booking.startTime < end && booking.endTime > start).length;
  const score = resource.status === "Closed"
    ? 0
    : Math.max(12, Math.min(99, Number(resource.quietRating || 50) - booked * 24));
  return { booked, score, label: booked ? "Booking in the next hour" : "Open for the next hour" };
}

function resourceCard(resource, index) {
  const demand = resourceDemand(resource);
  const arts = ["sage", "clay", "blue", "lilac", "gold", "rose"];
  return `<article class="resource-card">
    <div class="resource-art art-${arts[index % arts.length]}"><span class="resource-type">${esc(resource.type)}</span><span class="resource-symbol">${iconFor(resource.type)}</span></div>
    <div class="resource-body"><div class="resource-title-line"><h3>${esc(resource.name)}</h3><span class="availability">${esc(resource.status || "Available")}</span></div>
      <p>${esc(resource.note || resource.location)}</p>
      <div class="resource-meta"><span>${esc(resource.location)} · ${esc(resource.capacity)} seats</span><span class="quiet-badge">${demand.score}% calm</span></div>
      <div class="resource-footer"><button class="table-action" data-action="edit" data-collection="resources" data-id="${esc(resource.id)}">Edit</button>
        ${button("Reserve a spot", "book-resource", "button-primary button-small", `data-id="${esc(resource.id)}"${resource.status === "Closed" ? " disabled" : ""}`)}
        <button class="table-action" data-action="delete" data-collection="resources" data-id="${esc(resource.id)}" aria-label="Delete ${esc(resource.name)}">×</button></div>
    </div>
  </article>`;
}

function bookingRows() {
  const bookings = [...state.data.bookings].sort((a, b) => `${a.date}${a.startTime}`.localeCompare(`${b.date}${b.startTime}`)).slice(0, 5);
  if (!bookings.length) return `<div class="empty-state">No reservations yet. Your next good work session starts here.</div>`;
  return `<div class="booking-list">${bookings.map((booking) => `<div class="booking-line">
    <span class="booking-time">${esc(booking.startTime)}–${esc(booking.endTime)}</span>
    <span class="booking-name">${esc(booking.name)}<small>${esc(findResource(booking.resourceId)?.name || "Space removed")} · ${esc(dateLabel(booking.date))}</small></span>
    <button class="table-action" data-action="delete" data-collection="bookings" data-id="${esc(booking.id)}" aria-label="Cancel reservation">×</button>
  </div>`).join("")}</div>`;
}

function renderOverview() {
  const resources = state.data.resources;
  const events = [...state.data.events].sort((a, b) => a.date.localeCompare(b.date)).slice(0, 3);
  const openCount = resources.filter((resource) => resourceDemand(resource).booked === 0).length;
  const calmest = [...resources].sort((a, b) => resourceDemand(b).score - resourceDemand(a).score)[0];
  const todayKey = localDate();
  const weekEnd = new Date();
  weekEnd.setDate(weekEnd.getDate() + 7);
  const eventsThisWeek = state.data.events.filter((event) => event.date >= todayKey && event.date <= localDate(weekEnd)).length;
  const todaysBookings = state.data.bookings.filter((booking) => booking.date === todayKey).length;
  const today = new Date().toLocaleDateString(undefined, { weekday: "long", month: "long", day: "numeric" });
  return `${heading("WEEK 12 · AUTUMN TERM", "A little more in sync.", "Your campus, made easier to find your way around.", `<span class="heading-date">${esc(today)}</span>`)}
    <section class="hero">
      <div class="hero-content"><span class="hero-kicker">✳ &nbsp;A campus that moves with you</span>
        <h2>Find your place.<br><em>Find your people.</em></h2>
        <p>From a quiet corner for deep work to the thing you didn't know you were looking for.</p>
        <div class="hero-actions">${button(`<span class="button-icon">✳</span> Find your flow`, "discover", "button-dark")}${button("Book a space", "new-booking", "button-light")}</div>
      </div><div class="hero-orbit" aria-hidden="true"><div class="orbit-center">✳</div><span class="orbit-dot"></span><small class="orbit-label">YOU ARE HERE</small></div>
    </section>
    <section class="stat-grid">
      ${statCard("Spaces open now", `${openCount} / ${resources.length}`, "◒", "green")}
      ${statCard("Campus community", state.data.students.length + state.data.faculty.length, "◎", "blue")}
      ${statCard("Coming up this week", eventsThisWeek, "◷", "orange")}
      ${statCard("Bookings today", todaysBookings, "▦", "purple")}
    </section>
    <div class="home-grid">
      <section class="panel"><div class="panel-header"><div><h3>The campus pulse</h3><p>Little signals to help you choose your next move.</p></div><span class="live-pill">${state.live ? "● LIVE" : "○ SAMPLE"}</span></div>
        <div class="pulse-summary"><div class="pulse-metric"><strong>${resources.length}</strong><small>spaces to discover</small></div><div class="pulse-metric"><strong>${state.data.events.length}</strong><small>things happening</small></div><div class="pulse-metric"><strong>${calmest ? `${resourceDemand(calmest).score}%` : "—"}</strong><small>calmest spot now</small></div></div>
        <div class="pulse-chart"><svg viewBox="0 0 600 42" preserveAspectRatio="none" aria-label="Illustrative campus activity wave"><path d="M0 29 C35 26 40 14 74 18 S120 34 153 25 193 8 225 17 264 31 298 23 336 28 365 17 405 8 431 18 469 34 499 22 540 25 568 12 591 13 600 10" fill="none" stroke="#76a17b" stroke-width="2"/></svg></div>
      </section>
      <section class="panel"><div class="panel-header"><div><h3>A good place to begin</h3><p>Quiet score blends room character with next-hour bookings.</p></div><button class="text-link" data-action="navigate" data-view="spaces">All spaces →</button></div>
        <div class="space-list">${[...resources].sort((a, b) => resourceDemand(b).score - resourceDemand(a).score).slice(0, 3).map((resource, index) => {
          const demand = resourceDemand(resource);
          return `<div class="space-row"><div class="space-thumb ${["thumb-sage", "thumb-clay", "thumb-blue"][index]}">${iconFor(resource.type)}</div><div class="space-row-info"><strong>${esc(resource.name)}</strong><small>${esc(resource.location)}</small></div><div class="space-demand"><strong>${demand.score}% calm</strong><small>${demand.label}</small></div></div>`;
        }).join("")}</div>
      </section>
    </div>
    <div class="home-grid">
      <section class="panel"><div class="panel-header"><div><h3>Coming into orbit</h3><p>Make room for something unexpected.</p></div><button class="text-link" data-action="navigate" data-view="events">See the calendar →</button></div>
        <div>${events.length ? events.map(eventMarkup).join("") : `<div class="empty-state">No events on the calendar just yet.</div>`}</div>
      </section>
      <section class="panel"><div class="panel-header"><div><h3>Space reservations</h3><p>Your campus is ready when you are.</p></div><button class="text-link" data-action="new-booking">+ Reserve</button></div>${bookingRows()}</section>
    </div>`;
}

function renderDiscover() {
  const recommended = [...state.data.resources].map((resource) => ({
    resource,
    ...resourceDemand(resource)
  })).sort((a, b) => b.score - a.score);
  return `${heading("THE SMART CAMPUS CONCIERGE", "What's your kind of now?", "Tell us what you need. We'll tune into the spaces that fit.", "")}
    <section class="smart-card"><div class="smart-visual"><span>✳</span></div><div class="smart-copy"><div class="eyebrow">YOUR QUIET-PATH FINDER</div><h2>A little less guesswork.<br>A lot more your kind of place.</h2><p>Recommendations blend each room's atmosphere with reservations during the next hour. A calmer score means fewer overlapping bookings and a better fit for focused work.</p></div></section>
    <div class="section-heading"><h2>In tune with your day</h2><span class="live-pill">${state.live ? "● UPDATING LIVE" : "○ BROWSER PREVIEW"}</span></div>
    <div class="recommendation-list">${recommended.map(({ resource, score, booked }, index) => `<div class="recommendation">
      <span class="recommend-rank">${String(index + 1).padStart(2, "0")}</span><div class="recommend-content"><strong>${esc(resource.name)}</strong><small>${esc(resource.type)} · ${esc(resource.location)} · ${booked ? `${booked} booking overlap in the next hour` : "No booking overlap in the next hour"}</small></div>
      <div class="recommend-score"><strong>${score}%</strong><small>quiet-path fit</small></div>${button(resource.status === "Closed" ? "Closed" : "Book", "book-resource", "button-primary button-small", `data-id="${esc(resource.id)}"${resource.status === "Closed" ? " disabled" : ""}`)}
    </div>`).join("") || `<div class="empty-state">Add a space to get your first recommendation.</div>`}</div>
    <div class="section-heading"><h2>Built around your campus</h2>${button("Add a space", "new-resource", "button-ghost button-small")}</div>
    <div class="cards-grid">${filtered(recommended.map((item) => item.resource)).map(resourceCard).join("")}</div>`;
}

function renderSpaces() {
  const filters = ["All", ...new Set(state.data.resources.map((resource) => resource.type).filter(Boolean))];
  const spaces = filtered(state.data.resources).filter((resource) => state.spaceFilter === "All" || resource.type === state.spaceFilter);
  const filterButtons = filters.map((filter) => `<button class="filter-chip${filter === state.spaceFilter ? " active" : ""}" data-action="space-filter" data-filter="${esc(filter)}">${esc(filter)}</button>`).join("");
  return `${heading("ROOM TO THINK, MAKE & MEET", "Spaces that feel like yours.", "Studying, creating, meeting or just finding a moment to breathe.", `${button("＋ Add a space", "new-resource", "button-primary")}`)}
    <div class="view-toolbar" style="margin-bottom:16px">${filterButtons}</div>
    <div class="cards-grid">${spaces.map(resourceCard).join("") || `<div class="empty-state">No spaces match that search. Try another name or room type.</div>`}</div>
    <div class="section-heading"><h2>On the calendar</h2><span class="eyebrow">RESERVATIONS ACROSS CAMPUS</span></div>
    <section class="panel">${bookingRows()}</section>`;
}

function renderEvents() {
  const events = filtered([...state.data.events].sort((a, b) => a.date.localeCompare(b.date)));
  return `${heading("LITTLE THINGS, BIG CONNECTIONS", "Make a day of it.", "Ideas, meet-ups and moments worth stepping out for.", `${button("＋ Add an event", "new-event", "button-primary")}`)}
    <section class="panel">${events.length ? events.map((event) => `<div class="event-row"><div class="event-date"><strong>${new Date(`${event.date}T12:00:00`).toLocaleDateString(undefined, { day: "2-digit" })}</strong><small>${new Date(`${event.date}T12:00:00`).toLocaleDateString(undefined, { month: "short" })}</small></div>
      <div class="event-info"><strong>${esc(event.name)}</strong><small>${esc(dateLabel(event.date))} · ${esc(event.time)} · ${esc(event.location)}</small></div><span class="event-tag">${esc(event.category || "Campus")}</span>
      <div class="table-actions"><button class="table-action" data-action="edit" data-collection="events" data-id="${esc(event.id)}">Edit</button><button class="table-action" data-action="delete" data-collection="events" data-id="${esc(event.id)}" aria-label="Delete event">×</button></div></div>`).join("") : `<div class="empty-state">No events found. Try a different search or add one to the calendar.</div>`}</section>
    <div class="section-heading"><h2>Bring something to the calendar</h2></div>
    <section class="panel"><div class="panel-header"><div><h3>Good plans start small.</h3><p>Share a gathering, studio session, or community idea.</p></div>${button("Create an event", "new-event", "button-primary button-small")}</div></section>`;
}

function tableRows(items, collection, kind) {
  if (!items.length) return `<tr><td colspan="5"><div class="empty-state">No ${esc(collection)} found.</div></td></tr>`;
  return items.map((item, index) => `<tr><td><div class="person-cell"><span class="avatar ${index % 2 ? "avatar-plum" : "avatar-green"}">${esc(initials(item.name))}</span><span><strong>${esc(item.name)}</strong><small>${esc(item.email || item.code || "")}</small></span></div></td>
    <td>${esc(item.department || item.instructor || "—")}</td><td>${esc(item.program || item.role || "—")}</td><td>${esc(item.year ? `Year ${item.year}` : item.office || "—")}</td>
    <td><div class="table-actions"><button class="table-action" data-action="edit" data-collection="${collection}" data-id="${esc(item.id)}">Edit</button><button class="table-action" data-action="delete" data-collection="${collection}" data-id="${esc(item.id)}" aria-label="Delete ${esc(item.name)}">Remove</button></div></td>
  </tr>`).join("");
}

function renderPeople() {
  const collection = state.peopleTab;
  const items = filtered(state.data[collection]);
  const tab = (name, label) => `<button class="filter-chip${collection === name ? " active" : ""}" data-action="people-tab" data-tab="${name}">${label} <span class="nav-count">${state.data[name].length}</span></button>`;
  const actions = `${button("＋ Add person", "new-person", "button-primary")}`;
  return `${heading("THE PEOPLE WHO MAKE THE PLACE", "Community, not just a directory.", "Find a collaborator, mentor or friendly face around campus.", actions)}
    <div class="view-toolbar" style="margin-bottom:14px">${tab("students", "Students")}${tab("faculty", "Faculty")}</div>
    <div class="directory-table-wrap"><table class="directory-table"><thead><tr><th>Name</th><th>Department</th><th>${collection === "students" ? "Program" : "Role"}</th><th>${collection === "students" ? "Year" : "Office"}</th><th>Manage</th></tr></thead><tbody>${tableRows(items, collection, collection)}</tbody></table></div>`;
}

function renderCourses() {
  const courses = filtered(state.data.courses);
  return `${heading("WHAT WE'RE LEARNING TOGETHER", "The shared syllabus.", "A living snapshot of the classes bringing campus together.", `${button("＋ Add a course", "new-course", "button-primary")}`)}
    <div class="course-grid">${courses.map((course) => {
      const percent = course.capacity ? Math.min(100, Math.round((Number(course.enrolled) / Number(course.capacity)) * 100)) : 0;
      return `<article class="course-card"><div class="course-code">${esc(course.code)}</div><h3>${esc(course.name)}</h3><p>${esc(course.instructor)}</p>
        <div class="course-capacity"><span style="width:${percent}%"></span></div><div class="course-footer"><span>${esc(course.enrolled)} enrolled</span><span>${esc(course.capacity)} seats</span></div>
        <div class="resource-footer"><button class="table-action" data-action="edit" data-collection="courses" data-id="${esc(course.id)}">Edit</button><button class="table-action" data-action="delete" data-collection="courses" data-id="${esc(course.id)}">Remove</button></div>
      </article>`;
    }).join("") || `<div class="empty-state">No courses match your search.</div>`}</div>`;
}

function render() {
  document.getElementById("spaceNavCount").textContent = state.data.resources.length;
  document.getElementById("eventNavCount").textContent = state.data.events.length;
  const views = {
    overview: renderOverview,
    discover: renderDiscover,
    spaces: renderSpaces,
    events: renderEvents,
    people: renderPeople,
    courses: renderCourses
  };
  root.innerHTML = (views[state.activeView] || renderOverview)();
}

function field(name, label, type = "text", value = "", options = {}) {
  const required = options.required === false ? "" : " required";
  const full = options.full ? " full" : "";
  const inputValue = value ?? "";
  if (type === "select") {
    const choices = options.choices || [];
    return `<div class="form-field${full}"><label for="field-${name}">${esc(label)}</label><select id="field-${name}" name="${name}"${required}>${choices.map(([choice, title]) => `<option value="${esc(choice)}"${String(inputValue) === String(choice) ? " selected" : ""}>${esc(title)}</option>`).join("")}</select></div>`;
  }
  if (type === "textarea") {
    return `<div class="form-field${full}"><label for="field-${name}">${esc(label)}</label><textarea id="field-${name}" name="${name}"${required}>${esc(inputValue)}</textarea></div>`;
  }
  return `<div class="form-field${full}"><label for="field-${name}">${esc(label)}</label><input id="field-${name}" name="${name}" type="${type}" value="${esc(inputValue)}"${required}${options.min !== undefined ? ` min="${options.min}"` : ""}${options.max !== undefined ? ` max="${options.max}"` : ""}${options.step ? ` step="${options.step}"` : ""}></div>`;
}

function showModal(title, subtitle, collection, record = {}, presetResource = "") {
  const isEdit = Boolean(record.id);
  const fieldFor = (key, label, type, options = {}) => field(key, label, type, record[key] ?? "", options);
  let fields = "";
  if (collection === "bookings") {
    const resourceChoices = state.data.resources.map((resource) => [resource.id, `${resource.name} · ${resource.location}`]);
    fields = `<div class="form-grid">${fieldFor("name", "Session or booking name")}${fieldFor("organizer", "Your name")}
      ${field("resourceId", "Choose a space", "select", record.resourceId || presetResource, { choices: resourceChoices })}
      ${field("date", "Date", "date", record.date || localDate(), { min: localDate() })}
      ${fieldFor("startTime", "Starts", "time")}${fieldFor("endTime", "Ends", "time")}
      ${fieldFor("purpose", "What are you using it for?", "textarea", { full: true })}
    </div>`;
  } else if (collection === "resources") {
    fields = `<div class="form-grid">${fieldFor("name", "Space name")}
      ${field("type", "Space type", "select", record.type || "Study lounge", { choices: [["Study lounge", "Study lounge"], ["Design lab", "Design lab"], ["Workshop", "Workshop"], ["Media booth", "Media booth"], ["Classroom", "Classroom"]] })}
      ${fieldFor("location", "Building & location")}${fieldFor("capacity", "Seats", "number", { min: 1 })}
      ${fieldFor("quietRating", "Quiet character (0–100)", "number", { min: 0, max: 100 })}
      ${field("status", "Availability", "select", record.status || "Available", { choices: [["Available", "Available"], ["Limited", "Limited"], ["Closed", "Closed"]] })}
      ${fieldFor("note", "What makes this space special?", "textarea", { full: true })}
    </div>`;
  } else if (collection === "events") {
    fields = `<div class="form-grid">${fieldFor("name", "Event name")}
      ${field("category", "Kind of event", "select", record.category || "Community", { choices: [["Community", "Community"], ["Studio talk", "Studio talk"], ["Exhibition", "Exhibition"], ["Wellbeing", "Wellbeing"], ["Workshop", "Workshop"]] })}
      ${field("date", "Date", "date", record.date || localDate(), { min: localDate() })}${fieldFor("time", "Time", "time")}
      ${fieldFor("location", "Where is it?")}${fieldFor("attendees", "Expected guests", "number", { min: 0 })}
      ${fieldFor("note", "A little about it", "textarea", { full: true })}
    </div>`;
  } else if (collection === "students" || collection === "faculty") {
    const student = collection === "students";
    fields = `<div class="form-grid">${fieldFor("name", "Full name")}${fieldFor("email", "Campus email", "email")}
      ${fieldFor("department", "Department")}
      ${student
        ? `${fieldFor("program", "Program")}${fieldFor("year", "Year of study", "number", { min: 1, max: 8 })}`
        : `${fieldFor("role", "Faculty role")}${fieldFor("office", "Office")}`}
    </div>`;
  } else if (collection === "courses") {
    fields = `<div class="form-grid">${fieldFor("name", "Course name")}${fieldFor("code", "Course code")}
      ${fieldFor("instructor", "Instructor")}${fieldFor("enrolled", "Enrolled", "number", { min: 0 })}
      ${fieldFor("capacity", "Seat capacity", "number", { min: 1 })}
    </div>`;
  }
  modalHost.innerHTML = `<div class="modal-backdrop" data-action="close-modal"><section class="modal" role="dialog" aria-modal="true" aria-labelledby="modalTitle">
    <header class="modal-header"><div><div class="eyebrow">${esc(subtitle)}</div><h2 id="modalTitle">${esc(title)}</h2></div><button class="modal-close" data-action="close-modal" aria-label="Close dialog">×</button></header>
    <form class="modal-form" id="recordForm" data-collection="${collection}" data-id="${esc(record.id || "")}">
      ${fields}<div class="modal-actions"><button class="button button-ghost" type="button" data-action="close-modal">Not now</button><button class="button button-primary" type="submit">${isEdit ? "Save changes" : "Save to campus"}</button></div>
    </form></section></div>`;
  modalHost.querySelector("input,select,textarea")?.focus();
}

function editRecord(collection, id) {
  const record = state.data[collection].find((item) => item.id === id);
  if (!record) return toast("That campus record could not be found.", true);
  const titles = { resources: "Tune this space", events: "Update the event", courses: "Edit course details", students: "Update student details", faculty: "Update faculty details" };
  showModal(titles[collection] || "Update record", "A SMALL CAMPUS UPDATE", collection, record);
}

function localConflict(payload, excludingId = "") {
  if (payload.status === "Cancelled") return false;
  return state.data.bookings.some((booking) => booking.id !== excludingId
    && booking.resourceId === payload.resourceId
    && booking.date === payload.date
    && booking.status !== "Cancelled"
    && payload.startTime < booking.endTime
    && payload.endTime > booking.startTime);
}

document.addEventListener("click", async (event) => {
  const buttonElement = event.target.closest("[data-action]");
  if (!buttonElement) return;
  const { action, collection, id } = buttonElement.dataset;
  try {
    if (action === "logout") {
      try {
        const response = await fetch("/api/auth/logout", { method: "POST" });
        if (!response.ok) throw new Error("The server couldn't end this session.");
        location.replace("/login.html");
      } catch (error) {
        toast(error.message || "Sign out failed. Try again.", true);
      }
      return;
    }
    if (action === "navigate") setView(buttonElement.dataset.view);
    if (action === "discover") setView("discover");
    if (action === "new-booking") showModal("Make room for it.", "RESOURCE BOOKING", "bookings");
    if (action === "book-resource") showModal("Make room for it.", "RESOURCE BOOKING", "bookings", {}, id);
    if (action === "new-resource") showModal("Add a space", "RESOURCE DIRECTORY", "resources");
    if (action === "new-event") showModal("Put it on the calendar", "CAMPUS EVENTS", "events");
    if (action === "new-person") showModal(state.peopleTab === "students" ? "Welcome to the directory" : "Add a faculty member", "CAMPUS COMMUNITY", state.peopleTab);
    if (action === "new-course") showModal("Add a course", "COURSE DIRECTORY", "courses");
    if (action === "edit") editRecord(collection, id);
    if (action === "close-modal" && (buttonElement === event.target || buttonElement.classList.contains("modal-close") || buttonElement.type === "button")) {
      modalHost.innerHTML = "";
    }
    if (action === "people-tab") {
      state.peopleTab = buttonElement.dataset.tab;
      render();
    }
    if (action === "space-filter") {
      state.spaceFilter = buttonElement.dataset.filter;
      render();
    }
    if (action === "delete") {
      const item = state.data[collection]?.find((entry) => entry.id === id);
      if (window.confirm(`Remove "${item?.name || "this record"}" from the campus system?`)) {
        await request(collection, "DELETE", id);
        render();
        toast(collection === "bookings" ? "Reservation cancelled." : "Campus record removed.");
      }
    }
  } catch (error) {
    toast(error.message || "That action could not be completed.", true);
  }
});

document.addEventListener("submit", async (event) => {
  if (event.target.id !== "recordForm") return;
  event.preventDefault();
  const form = event.target;
  const payload = Object.fromEntries(new FormData(form).entries());
  for (const [key, value] of Object.entries(payload)) {
    const input = form.elements.namedItem(key);
    if (input?.type === "number") payload[key] = Number(value);
  }
  const collection = form.dataset.collection;
  const id = form.dataset.id;
  if (collection === "bookings" && payload.date === localDate()) {
    const now = new Date();
    const currentTime = `${String(now.getHours()).padStart(2, "0")}:${String(now.getMinutes()).padStart(2, "0")}`;
    if (payload.startTime <= currentTime) {
      toast("Choose a start time that is still in the future.", true);
      return;
    }
  }
  try {
    if (collection === "bookings" && localConflict(payload, id)) {
      throw new Error("That space is already booked for part of this time. Try another slot.");
    }
    await request(collection, id ? "PUT" : "POST", id, payload);
    modalHost.innerHTML = "";
    render();
    toast(id ? "Your changes are in sync." : collection === "bookings" ? "Space reserved. See you there." : "Added to the campus system.");
  } catch (error) {
    toast(error.message || "That change could not be saved.", true);
  }
});

document.getElementById("globalSearch").addEventListener("input", (event) => {
  state.search = event.target.value.trim();
  render();
});
document.addEventListener("keydown", (event) => {
  if (event.key === "/" && !["INPUT", "TEXTAREA", "SELECT"].includes(document.activeElement.tagName)) {
    event.preventDefault();
    document.getElementById("globalSearch").focus();
  }
  if (event.key === "Escape") modalHost.innerHTML = "";
});
document.querySelectorAll(".nav-link").forEach((link) => link.addEventListener("click", () => setView(link.dataset.view)));

if (location.protocol === "file:") {
  try {
    const saved = localStorage.getItem("campuspulse-data");
    if (saved) state.data = { ...seed(), ...JSON.parse(saved) };
  } catch (error) {
    console.error("Could not load saved preview data.", error);
  }
  showMode(false);
  render();
} else {
  loadData();
}
