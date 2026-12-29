const $ = (q) => document.querySelector(q),
  dlg = $("dialog"),
  esc = (v) =>
    String(v ?? "")
      .replaceAll("&", "&amp;")
      .replaceAll("<", "&lt;")
      .replaceAll('"', "&quot;"),
  icon = (n) => '<i data-lucide="' + n + '"></i>',
  btn = (n, fn, label = "", cls = "", hint = n) =>
    '<button type=button class="' +
    cls +
    '" aria-label="' +
    esc(label || hint) +
    '" onclick="' +
    fn +
    '">' +
    (n ? icon(n) : "") +
    label +
    "</button>",
  icons = () => lucide.createIcons(),
  main = $("main");
let s,
  page = 0,
  chosen = "",
  filter = "All goals",
  list,
  hold,
  toastTimer;
const cats = {
  Coding: ["code-xml", "#c4a4ff"],
  Motovlogging: ["video", "#ffac71"],
  Content: ["clapperboard", "#73c9ff"],
  Fitness: ["dumbbell", "#95dc83"],
  Learning: ["book-open", "#f597ba"],
  Personal: ["star", "#f9cc66"],
};
const done = (g) => g.n >= g.target,
  linked = (g) => g.auto && s.user,
  total = (d) => (s.days[d] || []).filter(done).length,
  full = (d) => total(d) > 0 && total(d) === s.days[d].length;
function date(d, i = 0) {
  let t = new Date(d + "T12:00:00Z");
  t.setUTCDate(t.getUTCDate() + i);
  return t.toISOString().slice(0, 10);
}
const fmt = (d, options) =>
  new Date(d + "T12:00:00Z").toLocaleDateString("en-US", {
    ...options,
    timeZone: "UTC",
  });
const time = (t) =>
  (+t.slice(0, 2) % 12 || 12) +
  t.slice(2) +
  (+t.slice(0, 2) < 12 ? " AM" : " PM");
function streak() {
  let n = 0,
    d = full(s.date) ? s.date : date(s.date, -1);
  while (full(d)) {
    n++;
    d = date(d, -1);
  }
  return n;
}
function toast(t) {
  let o = $("output");
  o.hidden = false;
  o.textContent = t;
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => (o.hidden = true), 3500);
}
async function api(b) {
  try {
    const next = JSON.parse(Device.request(JSON.stringify({date:s?.date,...b})));
    if (!next) throw Error();
    if (!chosen || chosen === s?.date) chosen = next.date;
    s = next;
    draw();
    if (next.changed) toast("Day changed. Please try again.");
    return !next.changed;
  } catch {
    toast("Could not update. Check your connection or input.");
  }
}
function go(i, d = s.date) {
  page = i;
  chosen = d;
  filter = "All goals";
  draw();
}
function week() {
  let start = date(chosen, -((new Date(chosen).getUTCDay() + 6) % 7));
  return (
    '<div class=card><div class="between flex"><h3>' +
    fmt(chosen, { month: "long", year: "numeric" }) +
    "</h3><div class=flex>" +
    [-7, 7]
      .map((i) =>
        btn(
          i < 0 ? "chevron-left" : "chevron-right",
          "go(1,date(chosen," + i + "))",
        ),
      )
      .join("") +
    "</div></div><div class=week>" +
    Array.from({ length: 7 }, (_, i) => {
      let d = date(start, i);
      return btn(
        "",
        "go(1,'" + d + "')",
        fmt(d, { weekday: "narrow" }) +
          "<b>" +
          Number(d.slice(-2)) +
          '</b><i class="' +
          (full(d) ? "hit" : "") +
          '"></i>',
        d === chosen ? "selected" : "",
      );
    }).join("") +
    '</div><div class="line flex between"><span class=flex>' +
    icon("flame") +
    " Daily streak</span><b class=green>" +
    streak() +
    " days</b></div></div>"
  );
}
function lc() {
  let g = s.days[s.date].find((x) => x.auto),
    n = s.user ? s.solved?.[s.date]?.length || 0 : g?.n || 0;
  return (
    '<div class=card><div class="between flex"><h3 class=flex><span style="color:#ffac45">' +
    icon("code-xml") +
    "</span>LeetCode</h3>" +
    btn("refresh-cw", "syncNow()", "", "", "Sync LeetCode") +
    "</div><p>" +
    esc(s.user || "Manual tracking") +
    '</p><div class=bar><div style="width:' +
    Math.min(100, (n / (g?.target || 1)) * 100) +
    '%"></div></div><div class="flex between"><b>' +
    n +
    (g ? " / " + g.target : "") +
    " solved</b><small class=purple>" +
    (!s.user ? "Offline" : s.error
      ? "Sync failed"
      : s.synced
        ? "Synced " +
          new Date(s.synced).toLocaleTimeString([], {
            hour: "2-digit",
            minute: "2-digit",
          })
        : "Waiting for sync") +
    "</small></div></div>"
  );
}
function syncNow(){ if(!s.user)return toast("Enter your username in Settings");toast("Checking LeetCode…");Device.sync()}
function refreshed(){if(!dlg.open&&page!==3)api()}
function draw() {
  document.body.className = localStorage.theme || "";
  $("nav").innerHTML = ["Today", "Calendar", "Insights", "Ideas"]
    .map((t, i) =>
      btn(
        [
          "layout-dashboard",
          "calendar-days",
          "chart-no-axes-column",
          "lightbulb",
        ][i],
        "go(" + i + ")",
        t,
        page === i ? "active" : "",
      ),
    )
    .join("");
  $("#tools").innerHTML =
    btn("bell", "review()", "", "", "Daily review") +
    btn("settings", "settings()") +
    btn("", "settings()", "DY", "avatar");
  list = s.days[chosen] || [];
  let n = total(chosen),
    pct = Math.round((n / (list.length || 1)) * 100);
  main.innerHTML =
    '<div class="title flex between"><div><h1>' +
    ["Today", "Calendar", "Insights", "Video ideas"][page] +
    "</h1><p>" +
    fmt(chosen, {
      weekday: "long",
      month: "long",
      day: "numeric",
      year: "numeric",
    }) +
    "</p></div><div class=flex>" +
    (page === 0
      ? btn("mic", "voice()", "", "subtle", "Voice reminder") +
        btn("plus", "edit()", "New goal", "primary")
      : btn("arrow-left", "go(0)", "Today", "subtle")) +
    "</div></div>";
  if (page === 2) main.innerHTML += insights();
  else if (page === 3)
    main.innerHTML +=
      '<form class="card flex" onsubmit="event.preventDefault();api({ideas:[this.elements.idea.value,...s.ideas]})"><input class=grow required name=idea placeholder="Save a ride route or video idea…"><button class=primary>Save</button></form>' +
      s.ideas
        .map(
          (v, i) =>
            "<div class=row><div class=grow>" +
            esc(v) +
            "</div>" +
            btn(
              "trash-2",
              "api({ideas:s.ideas.filter((_,i)=>i!==" + i + ")})",
            ) +
            "</div>",
        )
        .join("");
  else {
    main.innerHTML +=
      (page
        ? week()
        : '<section class=hero><div class=ring><svg viewBox="0 0 120 120"><circle cx=60 cy=60 r=54 fill=none stroke="#42414f" stroke-width=10 /><circle cx=60 cy=60 r=54 fill=none stroke="#bdff60" stroke-width=10 stroke-linecap=round pathLength="100" stroke-dasharray="' +
          (pct || 0.01) +
          ' 100"/></svg>' +
          pct +
          "%</div><div><h2>Daily progress</h2><p>" +
          n +
          " of " +
          list.length +
          " goals completed</p><span class=tag>" +
          icon("zap") +
          (pct === 100 ? "All done!" : list.length - n + " goals left") +
          "</span></div></section>") +
      '<div class=columns><section><div class="between flex"><h2>' +
      (page ? "Goals" : "Today’s goals") +
      " <span class=count>" +
      list.length +
      '</span></h2><select aria-label="Filter goals" onchange="filter=this.value;draw()">' +
      [
        ...new Set([
          "All goals",
          "Pending",
          "Completed",
          ...list.map((g) => g.cat),
        ]),
      ]
        .map(
          (c) =>
            "<option " +
            (filter === c ? "selected" : "") +
            ">" +
            esc(c) +
            "</option>",
        )
        .join("") +
      "</select></div>" +
      (list
        .map((g, i) =>
          filter === "All goals" ||
          filter === g.cat ||
          filter === (done(g) ? "Completed" : "Pending")
            ? row(g, i)
            : "",
        )
        .join("") || "<p>No goals here yet.</p>") +
      "</section><aside class=stack>" +
      (page ? "" : week()) +
      lc() +
      btn("moon", "review()", "Daily review", "subtle") +
      "</aside></div>";
  }
  icons();
}
function row(g, i) {
  let [ic, color] = cats[g.cat] || cats.Personal;
  return (
    '<div class="row ' +
    (done(g) ? "done" : "") +
    "\" tabindex=0 onkeydown=\"if(event.key==='Enter'&&event.target===this)detail(" +
    i +
    ')" onpointerdown="press(event,' +
    i +
    ')" onpointercancel="clearTimeout(hold)" onpointerup="release(event,' +
    i +
    ')"><span class=chip style="color:' +
    color +
    '">' +
    icon(ic) +
    "</span><div class=grow><h3>" +
    esc(g.title) +
    '</h3><small><span style="color:' +
    (document.body.className ? "var(--purple)" : color) +
    '">' +
    esc(g.cat) +
    "</span>　" +
    icon("clock-3") +
    " " +
    time(g.time) +
    (g.skip ? " · Skipped" : "") +
    "</small></div>" +
    (g.target > 1 ? "<b class=purple>" + g.n + " / " + g.target + "</b>" : "") +
    (chosen !== s.date
      ? ""
      : linked(g)
        ? btn("refresh-cw", "syncNow()", "", "purple", "Automatic sync")
        : btn(
            done(g) ? "check" : g.target > 1 ? "plus" : "",
            "progress(" + i + ")",
            "",
            "check",
            "Update goal",
          )) +
    "</div>"
  );
}
let x, y, held;
function press(e, i) {
  if (e.target.closest("button")) return;
  x = e.clientX;
  y = e.clientY;
  held = false;
  hold = setTimeout(() => {
    held = true;
    chosen === s.date ? edit(i) : detail(i);
  }, 650);
}
function release(e, i) {
  clearTimeout(hold);
  if (held || e.target.closest("button") || Math.abs(e.clientY - y) > 30)
    return;
  if (e.clientX - x > 60) {
    if (chosen === s.date && !linked(list[i])) progress(i, list[i].target);
  } else detail(i);
}
async function progress(i, n) {
  let g = list[i];
  n ??= done(g) ? 0 : g.n + 1;
  dlg.close();
  if ((await api({ action: "progress", id: g.id, n })) && n >= g.target)
    confetti({ particleCount: 65, colors: ["#bdff60", "#bfa2ff", "#fff"] });
}
function modal(title, body) {
  dlg.innerHTML =
    '<div class="flex between"><h2>' +
    esc(title) +
    "</h2>" +
    btn("x", "dlg.close()") +
    "</div>" +
    body;
  dlg.showModal();
  icons();
}
const field = (name, title, val, type = "text", extra = "") =>
    "<label>" +
    title +
    '<input name="' +
    name +
    '" type="' +
    type +
    '" ' +
    extra +
    ' value="' +
    esc(val) +
    '"></label>',
  check = (name, t, v, disabled = false) =>
    '<label><input type=checkbox name="' +
    name +
    '" ' +
    (v ? "checked" : "") +
    (disabled ? " disabled" : "") +
    "> " +
    t +
    "</label>";
function form(html, fn, label = "Save") {
  return (
    '<form onsubmit="event.preventDefault();' +
    fn +
    '(Object.fromEntries(new FormData(this)));dlg.close()">' +
    html +
    "<button class=primary>" +
    label +
    "</button></form>"
  );
}
let current;
function edit(i, seed = {}) {
  const g = list[i] || seed;
  current = g.id;
  modal(
    g.id ? "Edit goal" : "New goal",
    form(
      field("title", "Goal", g.title, "text", "required maxlength=90") +
        field(
          "cat",
          "Category",
          g.cat || "Personal",
          "text",
          "list=cats required",
        ) +
        "<datalist id=cats>" +
        Object.keys(cats)
          .map((c) => "<option>" + c + "</option>")
          .join("") +
        "</datalist>" +
        field("time", "Reminder time", g.time || "19:00", "time", "required") +
        field(
          "target",
          "Daily target",
          g.target || 1,
          "number",
          "required min=1",
        ) +
        check("daily", "Repeat every day", g.daily ?? true) +
        check("auto", "Track using LeetCode", g.auto),
      "saveGoal",
    ) + (g.id ? btn("trash-2", "removeGoal()", "Delete goal") : ""),
  );
}
function saveGoal(b) {
  filter = "All goals";
  api({ ...b, id: current, action: "edit", daily: !!b.daily, auto: !!b.auto });
}
function removeGoal() {
  if (confirm("Delete this goal from today and future days?")) {
    api({ action: "delete", id: current });
    dlg.close();
  }
}
function detail(i) {
  const g = list[i];
  current = g.id;
  modal(
    g.title,
    "<p>" +
      esc(g.cat) +
      " · " +
      time(g.time) +
      " · " +
      g.n +
      " / " +
      g.target +
      "</p><p>" +
      esc(g.skip || g.reason) +
      "</p>" +
      (linked(g)
        ? "<p>Accepted problems</p>" +
          (s.solved?.[chosen] || [])
            .map(
              (sl) =>
                '<p><a target=_blank href="https://leetcode.com/problems/' +
                encodeURIComponent(sl) +
                '/">' +
                esc(sl) +
                "</a></p>",
            )
            .join("")
        : "") +
      (chosen !== s.date
        ? ""
        : (g.cat === "Motovlogging"
            ? [
                "Charge camera",
                "Check microphone",
                "Plan route",
                "Shoot footage",
                "Transfer files",
                "Edit",
                "Thumbnail",
                "Upload",
              ]
                .map(
                  (t, j) =>
                    "<label><input type=checkbox " +
                    (g.checks?.[j] ? "checked" : "") +
                    ' onchange="checklist(' +
                    i +
                    "," +
                    j +
                    ',this.checked)"> ' +
                    t +
                    "</label>",
                )
                .join("")
            : "") +
          '<div class="flex line">' +
          btn("pencil", "edit(" + i + ")", "Edit", "subtle") +
          (!linked(g)
            ? btn("minus", "progress(" + i + "," + (g.n - 1) + ")") +
              btn(
                "check",
                "progress(" + i + "," + (done(g) ? 0 : g.target) + ")",
                done(g) ? "Undo" : "Complete",
                "primary",
              )
            : "") +
          "</div>" +
          (!done(g)
            ? btn("skip-forward", "skip()", "Skip or reschedule")
            : "")),
  );
}
function checklist(i, j, val) {
  let g = list[i];
  (g.checks ??= {})[j] = val;
  api({ id: g.id, checks: g.checks });
}
function skip() {
  modal(
    "Check in",
    form(
      field("reason", "What got in the way?", "", "text", "required") +
        field(
          "time",
          "Try again today, or leave blank to skip",
          "",
          "time",
          'min="' + s.now + '"',
        ),
      "saveSkip",
      "Confirm",
    ),
  );
}
function saveSkip(b) {
  api({ ...b, id: current, action: "skip" });
}
function review() {
  modal(
    "Daily review",
    "<p>" +
      total(chosen) +
      " completed · " +
      (list.length - total(chosen)) +
      " incomplete</p>" +
      list
        .map(
          (g) =>
            '<div class="flex line">' +
            icon(done(g) ? "circle-check" : "circle-dashed") +
            "<span class=grow>" +
            esc(g.title) +
            "</span><small>" +
            (done(g)
              ? "Done"
              : g.skip
                ? "Skipped"
                : chosen < s.date || s.now >= g.time
                  ? "Missed"
                  : "Upcoming") +
            "</small></div>",
        )
        .join("") +
      btn("settings", "settings()", "Notification settings"),
  );
}
function insights() {
  let days = Array.from({ length: 98 }, (_, i) => date(s.date, i - 97)),
    sum = (a) => a.reduce((n, d) => n + total(d), 0),
    n = sum(days.slice(-7)),
    last = sum(days.slice(-14, -7));
  return (
    '<div class="columns"><div class="card"><h2>Last 7 days</h2><p>' +
    n +
    " goals completed · " +
    last +
    " the previous week</p><div class=heat>" +
    days
      .map(
        (d) =>
          '<div title="' +
          d +
          " · " +
          total(d) +
          ' completed" style="background:' +
          (total(d)
            ? "color-mix(in srgb,var(--accent) " +
              Math.ceil((total(d) / s.days[d].length) * 100) +
              "%,var(--line))"
            : "var(--line)") +
          '"></div>',
      )
      .join("") +
    "</div><small>14 weeks · Brighter squares show higher completion</small>" +
    days
      .slice(-7)
      .reverse()
      .map(
        (d) =>
          '<div class="line flex between">' +
          fmt(d, { weekday: "long" }) +
          "<b>" +
          total(d) +
          " / " +
          (s.days[d]?.length || 0) +
          "</b></div>",
      )
      .join("") +
    "</div><div class=stack><div class=card><h2>Achievements</h2>" +
    [
      ["First goal", sum(days) > 0],
      ["Perfect day", days.some(full)],
      [
        "7-day streak",
        days.some((d, i) => i >= 6 && days.slice(i - 6, i + 1).every(full)),
      ],
    ]
      .map(
        ([t, v]) =>
          '<div class="line flex ' +
          (v ? "green" : "muted") +
          '">' +
          icon(v ? "trophy" : "lock") +
          t +
          "</div>",
      )
      .join("") +
    "</div>" +
    lc() +
    "</div></div>"
  );
}
function settings() {
  modal(
    "Settings",
    btn(
      "sun",
      "localStorage.theme=document.body.className?'':'light';draw();settings()",
      "Switch theme",
    ) +
      btn(
        "bell",
        "alerts()",
        s.alerts ? "Notification settings" : "Enable notifications",
        "subtle",
      ) +
      "<p>" +
      esc(
        "Clear the username to track manually offline. Follow-ups use your ringtone."
      ) +
      "</p>" +
      form(
        field(
          "user",
          "Public LeetCode username",
          s.user,
          "text",
          'pattern="[A-Za-z0-9_\\-]{0,50}"',
        ) +
          field(
            "review",
            "Nightly review",
            s.review || "22:00",
            "time",
            "required",
          ) +
          field(
            "delay",
            "Minutes before follow-up",
            s.delay || 15,
            "number",
            "min=1 max=60 required",
          ) +
          check(
            "calls",
            "Ring again if incomplete",
            s.calls,
            !s.ready || !s.alerts,
          ) +
          check("ride", "Riding mode · silence follow-ups", s.ride),
        "saveSettings",
      ),
  );
}
function saveSettings(b) {
  api({ ...b, action: "settings", calls: !!b.calls, ride: !!b.ride });
}
function alerts(){dlg.close();Device.notifications()}
function voice() {
  Device.speak();
  modal(
    "Voice reminder",
    form(
      field(
        "phrase",
        "Speak or type your reminder",
        "",
        "text",
        'required placeholder="Solve three LeetCode problems at 7 PM"',
      ),
      "parseVoice",
      "Review goal",
    ),
  );
}
function parseVoice({ phrase }) {
  let m = phrase.match(/at (\d{1,2})(?::(\d\d))?\s*([ap])?\.?m?/i),
    l = /leetcode/i.test(phrase),
    title = phrase
      .replace(/^remind me to /i, "")
      .split(/ every day| at \d/i)[0],
    n = title.match(/\b(\d+|one|two|three|four|five)\b/i)?.[1]?.toLowerCase();
  setTimeout(() =>
    edit(-1, {
      title,
      cat: l ? "Coding" : /vlog/i.test(title) ? "Motovlogging" : "Personal",
      auto: l,
      target:
        +n ||
        (["", "one", "two", "three", "four", "five"].indexOf(n) > 0 &&
          ["", "one", "two", "three", "four", "five"].indexOf(n)) ||
        1,
      daily: /daily|every day/i.test(phrase),
      time: m
        ? String(
            m[3] ? (+m[1] % 12) + (/p/i.test(m[3]) ? 12 : 0) : +m[1],
          ).padStart(2, "0") +
          ":" +
          (m[2] || "00")
        : "19:00",
    }),
  );
}
api({ zone: Intl.DateTimeFormat().resolvedOptions().timeZone });
setInterval(() => {
  if (!dlg.open && (page !== 3 || new Date().toLocaleDateString("sv-SE") !== s?.date)) api();
}, 30000);
