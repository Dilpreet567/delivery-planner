import {
  phases,
  colors,
  DAY_MS,
  REFRESH_MS,
  DEFAULT_DURATION,
  DEFAULT_EFFORT,
  WEEKLY_HOURS,
  DEFAULT_SCENARIO,
  DEFAULT_ROLES,
} from "./constants";
import React, { useEffect, useState } from "react";
import { createRoot } from "react-dom/client";
import {
  LayoutDashboard,
  FolderKanban,
  Files,
  History,
  Layers,
  CalendarDays,
  Flag,
  ClipboardCheck,
  AlertTriangle,
  Plus,
  ChevronDown,
  ChevronRight,
  ArrowUpRight,
  Bell,
  Download,
  SlidersHorizontal,
  Search,
  X,
  Check,
  ArrowLeft,
  RefreshCw,
  Clock3,
  FileText,
  Pencil,
  Settings2,
  GitBranch,
  Workflow,
  Box,
  ChartNoAxesGantt,
  LogOut,
  Ellipsis,
  ShieldCheck,
  Send,
  Archive,
  ExternalLink,
  ArrowRight,
  Target,
  Activity,
} from "lucide-react";
import "@fontsource-variable/inter";
import "./style.css";
const $ = (url: string, data?: any) =>
  fetch(
    "/api/" + url,
    data
      ? {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify(data),
        }
      : {},
  ).then(async (r) => {
    if (!r.ok) {
      const e = await r.json().catch(() => ({}));
      throw Error(
        e.message ||
          {
            401: "Sign in to continue",
            403: "This action requires a different account",
          }[r.status] ||
          "Could not save. Check fields and refresh.",
      );
    }
    return r.status == 204
      ? null
      : r.text().then((t) => (t ? JSON.parse(t) : null));
  });
const iso = (d = new Date()) => d.toISOString().slice(0, 10);
const add = (s, n) => iso(new Date(Date.parse(s) + DAY_MS * n));
const diff = (a, b) => Math.round((Date.parse(a) - Date.parse(b)) / DAY_MS);
const date = (s, year = false) =>
  s
    ? new Date(s).toLocaleDateString("en-US", {
        month: "short",
        day: "numeric",
        year: year ? "numeric" : undefined,
        timeZone: "UTC",
      })
    : "—";
const stamp = (s) => new Date(s).toLocaleString();
const color = (t) => colors[phases.indexOf(t.name)] || colors[4];
const sum = (arr, key) => arr.reduce((n, a) => n + (+a[key] || 0), 0);
const initials = (s) =>
  s
    ?.split(" ")
    .map((w) => w[0])
    .join("")
    .slice(0, 2);
function Status({ s }) {
  return <span className={"tag " + (s || "").replaceAll(" ", "")}>{s}</span>;
}
function Empty({ children }) {
  return <p className="empty">{children}</p>;
}
function Bar({ n, total, c = "#0b9986" }) {
  return (
    <div className="bar">
      <i
        style={{
          width: Math.min(100, (100 * n) / (total || 1)) + "%",
          background: c,
        }}
      />
    </div>
  );
}
function App() {
  const [session, S] = useState<any>(),
    [projects, P] = useState<any[]>([]),
    [selected, select] = useState(
      new URLSearchParams(location.search).get("project"),
    ),
    [page, go] = useState("Overview"),
    [modal, M] = useState(""),
    [f, F] = useState<any>({}),
    [error, E] = useState(""),
    [toast, T] = useState(""),
    [busy, B] = useState(false),
    [log, L] = useState<any>({ history: [], mail: [] }),
    [query, Q] = useState(""),
    [filter, H] = useState("All services"),
    [zoom, Z] = useState("Weeks"),
    [scenario, R] = useState<any>(),
    [mockMode, setMockMode] = useState(DEFAULT_SCENARIO),
    [kind, K] = useState("All"),
    [expanded, A] = useState("");
  const p = projects.find((x) => x.id === selected) || projects[0],
    u = session?.user || {},
    admin = u.role === "PMO",
    write = p?.editable && p.state !== "Complete",
    viewer = u.role === "Leadership" || p?.state === "Complete";
  useEffect(
    () => setMockMode(p?.mockScenario || DEFAULT_SCENARIO),
    [p?.id, p?.mockScenario],
  );
  const services = (p?.services || []).filter((x) => !x.archived),
    tasks = services.flatMap((x) => x.tasks),
    docs = p?.docs || [],
    req = docs.filter((x) => x.required),
    approved = req.filter((x) => x.status === "Approved").length;
  const actions = p?.actions || [],
    openActions = actions.filter((x) => x.active || x.status !== "Closed"),
    completed = tasks.filter((x) => x.ended).length,
    percent = Math.round((completed * 100) / (tasks.length || 1));
  const visible = services.filter(
    (x) =>
      (filter === "All services" || [x.kind, x.status].includes(filter)) &&
      [x.name, x.owner, x.team]
        .join(" ")
        .toLowerCase()
        .includes(query.toLowerCase()),
  );
  const refresh = async () => {
    try {
      S(await $("session"));
      P(await $("projects"));
    } catch (e) {
      M("Sign in");
      F({});
    }
  };
  useEffect(() => {
    refresh();
  }, []);
  useEffect(() => {
    if (!modal && session) {
      let timer = setInterval(refresh, REFRESH_MS);
      return () => clearInterval(timer);
    }
  }, [modal, !!session]);
  useEffect(() => {
    if (p)
      $("projects/" + p.id + "/log")
        .then(L)
        .catch((e) => E(e.message));
  }, [p?.id, p?.revision]);
  useEffect(() => {
    if (toast) {
      let t = setTimeout(() => T(""), 3200);
      return () => clearTimeout(t);
    }
  }, [toast]);
  function nav(n) {
    go(n);
    M("");
    E("");
    Q("");
    H("All services");
    K("All");
    A("");
  }
  function pick(id) {
    L({ history: [], mail: [] });
    select(id);
    history.replaceState({}, "", "?project=" + id);
    nav("Overview");
  }
  function show(name, data: any = {}) {
    F(structuredClone(data));
    E("");
    R(null);
    M(name);
  }
  const set = (k, v) => F((old) => ({ ...old, [k]: v }));
  async function run(op, data = f) {
    if (busy) return;
    B(true);
    E("");
    try {
      if (["login", "logout"].includes(op)) {
        await $(op, data);
        M("");
        S(null);
        L({ history: [], mail: [] });
        P([]);
        nav("Overview");
        await refresh();
        return;
      }
      const result = await $(
        op === "new" ? "projects" : "projects/" + p.id + "/" + op,
        { ...data, revision: p?.revision },
      );
      if (op === "scenario") {
        R(result);
        return;
      }
      M("");
      await refresh();
      if (op === "new") pick(result.id);
      T(
        result.syncError && op === "sync"
          ? result.syncError
          : "Saved successfully",
      );
    } catch (e) {
      E(e.message);
    } finally {
      B(false);
    }
  }
  function field(
    label,
    k,
    type: any = "text",
    required = true,
    source = f,
    fn = set,
  ) {
    const props = {
      value: source[k] ?? "",
      required,
      onChange: (e) =>
        fn(
          k,
          type === "number" && e.target.value !== ""
            ? +e.target.value
            : e.target.value,
        ),
    };
    return (
      <label className={type === "area" ? "wide" : ""}>
        {label}
        {!required && <small> · optional</small>}
        {Array.isArray(type) ? (
          <select {...props}>
            {type.map((v) => (
              <option key={v}>{v}</option>
            ))}
          </select>
        ) : type === "area" ? (
          <textarea {...props} />
        ) : (
          <input
            {...props}
            type={type}
            min={type === "number" ? 0 : undefined}
            step="any"
          />
        )}
      </label>
    );
  }
  function checkbox(k, title) {
    return (
      <label className="cb">
        <input
          type="checkbox"
          checked={!!f[k]}
          onChange={(e) => set(k, e.target.checked)}
        />
        {title}
      </label>
    );
  }
  function project() {
    const now = new Date();
    const localDay = iso(
      new Date(now.getTime() - now.getTimezoneOffset() * 60_000),
    );
    show("New project", {
      start: localDay,
      target: add(localDay, DEFAULT_DURATION),
      zone: Intl.DateTimeFormat().resolvedOptions().timeZone,
      pm: u.name,
    });
  }
  function service() {
    show("Add service", {
      kind: "New",
      required: true,
      tasks: phases.map((name, i) => ({
        name,
        role: DEFAULT_ROLES[i],
        weekly: WEEKLY_HOURS,
        estimate: DEFAULT_EFFORT[i],
        remaining: DEFAULT_EFFORT[i],
      })),
    });
  }
  function progress(v, t) {
    show("Phase progress", {
      ...t,
      service: v.id,
      serviceName: v.name,
      at: p.today,
      mode: t.ended ? "update" : t.started ? "update" : "start",
      comment: "",
    });
  }
  function exportCSV() {
    const lines = [
      [
        p.name,
        page,
        "Generated",
        new Date().toISOString(),
        "Last sync",
        p.synced || "Manual",
        filter,
        query,
        kind,
      ],
      [
        "Service",
        "Kind",
        "Owner",
        "Phase",
        "Role",
        "Estimate",
        "Remaining",
        "Status",
        "Baseline",
        "Forecast",
        "Actual",
      ],
      ...visible.flatMap((v) =>
        v.tasks.map((t) => [
          v.name,
          v.kind,
          v.owner,
          t.name,
          t.role,
          t.estimate,
          t.remaining,
          t.status,
          t.baseEnd,
          t.to,
          t.ended,
        ]),
      ),
      ["Document", "Owner", "Reviewer", "Due", "Status"],
      ...filteredDocs.map((d) => [
        d.title,
        d.owner,
        d.reviewer,
        d.due,
        d.status,
      ]),
      ["Recovery", "Owner", "Due", "Status"],
      ...filteredActions.map((a) => [a.title, a.owner, a.due, a.status]),
      ["Portfolio project", "PM", "Target", "Approved", "Forecast", "Status"],
      ...(page === "Portfolio"
        ? projects.map((x) => [
            x.name,
            x.pm,
            x.target,
            x.baseline,
            x.forecast,
            x.state,
          ])
        : []),
    ];
    const a = document.createElement("a");
    a.href = URL.createObjectURL(
      new Blob(
        [
          lines
            .map((line) =>
              line
                .map(
                  (x) =>
                    '"' +
                    String(x ?? "")
                      .replace(/^[+=@-]/, "'$&")
                      .replaceAll('"', '""') +
                    '"',
                )
                .join(","),
            )
            .join("\r\n"),
        ],
        { type: "text/csv" },
      ),
    );
    a.download = p.name + ".csv";
    a.click();
    URL.revokeObjectURL(a.href);
  }
  function timeline() {
    if (!tasks.length)
      return (
        <div className="card">
          <Empty>Add a service to start the delivery timeline.</Empty>
        </div>
      );
    const dates = tasks
      .flatMap((x) => [x.from, x.to, x.baseEnd])
      .concat(p.today)
      .filter(Boolean)
      .sort();
    const low = dates[0],
      high = dates.at(-1),
      start = add(low, -((new Date(low).getUTCDay() + 6) % 7)),
      days = zoom === "Months" ? 28 : 7;
    const count = Math.ceil((diff(high, start) + 3) / days),
      width = Math.max(1, count) * days;
    const pos = (d) => (diff(d, start) / width) * 100 + "%";
    const now = parseFloat(pos(p.today));
    return (
      <section className="card chart">
        <div className="head">
          <h2>Delivery timeline</h2>
          <div className="buttons">
            <select
              aria-label="Service filter"
              value={filter}
              onChange={(e) => H(e.target.value)}
            >
              {[
                "All services",
                "New",
                "Reused",
                "Urgent",
                "At risk",
                "Blocked",
                "Unscheduled",
                "Completed",
              ].map((x) => (
                <option key={x}>{x}</option>
              ))}
            </select>
            <select
              aria-label="Scale"
              value={zoom}
              onChange={(e) => Z(e.target.value)}
            >
              <option>Weeks</option>
              <option value="Months">4 weeks</option>
            </select>
          </div>
        </div>
        <div className="legend">
          {[...new Set<string>(tasks.map((t) => t.name))].map((name) => (
            <span key={name}>
              <i style={{ background: color({ name }) }} />
              {name}
            </span>
          ))}
          <span>
            <b className="tick" />
            Baseline finish
          </span>
        </div>
        <div className="scroll">
          <div style={{ minWidth: Math.max(850, 360 + count * 82) }}>
            <div className="gantt header">
              <div>Microservice</div>
              <div className="scale">
                {Array.from({ length: count }, (_, i) => (
                  <span key={i}>{date(add(start, i * days))}</span>
                ))}
                <em style={{ left: now + "%" }}>Today</em>
              </div>
              <div>Status</div>
            </div>
            {visible.map((v, i) => (
              <React.Fragment key={v.id}>
                <div className="gantt">
                  <button
                    className="svc"
                    onClick={() => A(expanded === v.id ? "" : v.id)}
                  >
                    <ChevronRight
                      size={14}
                      style={{
                        transform: expanded === v.id ? "rotate(90deg)" : "",
                      }}
                    />
                    <span>
                      {v.name}
                      <small>
                        {v.kind} · {v.owner}
                      </small>
                    </span>
                  </button>
                  <div
                    className="track"
                    style={{ backgroundSize: 100 / count + "% 100%" }}
                  >
                    {v.tasks.map(
                      (t) =>
                        t.from &&
                        t.to && (
                          <button
                            key={t.id}
                            aria-label={v.name + " " + t.name}
                            title={
                              t.name +
                              " · " +
                              date(t.from) +
                              " – " +
                              date(t.to) +
                              " · " +
                              t.status
                            }
                            onClick={() => progress(v, t)}
                            style={{
                              background: color(t),
                              left: pos(t.from),
                              width:
                                ((diff(t.to, t.from) + 1) / width) * 100 + "%",
                            }}
                          >
                            {t.ended && <Check size={12} />}
                          </button>
                        ),
                    )}
                    {v.tasks.at(-1).baseEnd && (
                      <b
                        className="base"
                        style={{ left: pos(add(v.tasks.at(-1).baseEnd, 1)) }}
                      />
                    )}
                    <b className="today" style={{ left: now + "%" }} />
                  </div>
                  <div>
                    <Status s={v.status} />
                  </div>
                </div>
                {expanded === v.id && detail(v)}
              </React.Fragment>
            ))}
            {!visible.length && <Empty>No matching services</Empty>}
          </div>
        </div>
      </section>
    );
  }
  function detail(v) {
    return (
      <div className="detail">
        <p>
          {v.scope} · {v.team} · {sum(v.tasks, "estimate")}h planned
        </p>
        {page === "Services" && (
          <p>
            {[
              v.version && v.kind === "Reused" ? "Version " + v.version : "",
              v.changes,
              v.criteria,
              v.exclusions ? "Excludes " + v.exclusions : "",
              v.assumptions,
            ]
              .filter(Boolean)
              .join(" · ")}
          </p>
        )}
        <table>
          <thead>
            <tr>
              {[
                "Phase",
                "Role",
                "Remaining",
                "Start",
                "Baseline finish",
                "Forecast",
                "Actual",
                "Status",
              ].map((n) => (
                <th key={n}>{n}</th>
              ))}
            </tr>
          </thead>
          <tbody>
            {v.tasks.map((t) => (
              <tr key={t.id}>
                <td>
                  <button className="link" onClick={() => progress(v, t)}>
                    {t.name}
                  </button>
                </td>
                <td>{t.role}</td>
                <td>{t.remaining}h</td>
                <td>{date(t.from)}</td>
                <td>{date(t.baseEnd)}</td>
                <td>{date(t.to)}</td>
                <td>{date(t.ended)}</td>
                <td>
                  <Status s={t.status} />
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    );
  }
  const filteredDocs = docs.filter(
    (d) =>
      (kind === "All" ||
        kind === d.status ||
        (kind === "Overdue" && d.status !== "Approved" && d.due < p.today)) &&
      [d.title, d.owner, d.scope]
        .join(" ")
        .toLowerCase()
        .includes(query.toLowerCase()),
  );
  const filteredActions = actions.filter(
    (a) =>
      (kind === "All" ||
        kind === a.status ||
        (kind === "Urgent" && a.active)) &&
      [a.title, a.owner].join(" ").toLowerCase().includes(query.toLowerCase()),
  );
  function search(options = []) {
    return (
      <div className="buttons">
        <label className="search">
          <Search size={15} />
          <input
            aria-label="Search"
            placeholder="Search by name or owner"
            value={query}
            onChange={(e) => Q(e.target.value)}
          />
        </label>
        {options.length > 0 && (
          <select value={kind} onChange={(e) => K(e.target.value)}>
            {["All", ...options].map((x) => (
              <option key={x}>{x}</option>
            ))}
          </select>
        )}
      </div>
    );
  }
  function capacity() {
    const rows = services.map((v) => {
      const t = v.tasks.find((t) => !t.ended);
      const actual = t?.slots
        ? sum(
            Object.entries(t.slots)
              .filter(([k]) => k >= p.today && k < add(p.today, 7))
              .map((x) => x[1]),
            "hours",
          )
        : t?.weekly || 0;
      return { v, t, actual };
    });
    return (
      <section className="card">
        <div className="head">
          <h2>Resource capacity</h2>
          <small>Next 7 days · hours</small>
        </div>
        <div className="pad">
          {rows
            .filter((x) => x.t)
            .map(({ v, t, actual }) => (
              <div className="cap" key={v.id}>
                <span>
                  {v.name}
                  <small>
                    {t.role} · {t.name}
                  </small>
                </span>
                <Bar
                  n={actual}
                  total={Math.max(
                    WEEKLY_HOURS,
                    actual,
                    Math.min(WEEKLY_HOURS, t.remaining),
                  )}
                  c={
                    actual < Math.min(WEEKLY_HOURS, t.remaining)
                      ? "#dc9442"
                      : "#15a68f"
                  }
                />
                <strong>
                  {actual} / {Math.min(WEEKLY_HOURS, t.remaining)}
                </strong>
              </div>
            ))}
          <small>Allocated / remaining demand capped at 40h per phase</small>
        </div>
      </section>
    );
  }
  function summary() {
    return (
      <>
        <div className="metrics">
          {[
            [
              CalendarDays,
              "Forecast finish",
              date(p.forecast),
              p.baseline
                ? "Base " +
                  date(p.baseline) +
                  (p.variance
                    ? " · " +
                      (p.variance > 0 ? "+" : "") +
                      p.variance +
                      " workdays"
                    : "")
                : "Target " + date(p.target),
              "blue",
              "Plan",
            ],
            [
              Activity,
              "Phase progress",
              percent + "%",
              completed + " of " + tasks.length + " completed",
              "green",
              "Services",
            ],
            [
              AlertTriangle,
              "Urgent items",
              actions.filter((a) => a.active).length,
              openActions.length + " recovery actions",
              "red",
              "PMO",
            ],
            [
              Files,
              "Documentation",
              approved + " / " + req.length,
              p.ready ? "Ready for closure" : "Required approvals",
              "purple",
              "Documents",
            ],
          ].map(([I, label, value, note, c, link]: any) => (
            <button className="metric" key={label} onClick={() => nav(link)}>
              <span>
                <I size={17} />
                {label}
              </span>
              <strong>{value || 0}</strong>
              <small>{note}</small>
              <ArrowUpRight className="jump" size={15} />
              {label === "Phase progress" && <Bar n={percent} total={100} />}
            </button>
          ))}
        </div>
        {timeline()}
        <div className="grid">
          {capacity()}
          <section className="card">
            <div className="head">
              <h2>Delivery by phase</h2>
              <small>Completed services</small>
            </div>
            <div className="pad">
              {[...new Set<string>(tasks.map((x) => x.name))].map((name) => {
                let ts = tasks.filter((t) => t.name === name),
                  n = ts.filter((t) => t.ended).length;
                return (
                  <div className="cap" key={name}>
                    <span>
                      {name}
                      <small>{sum(ts, "estimate")}h estimated</small>
                    </span>
                    <Bar n={n} total={ts.length} c={color({ name })} />
                    <strong>
                      {n} / {ts.length}
                    </strong>
                  </div>
                );
              })}
            </div>
          </section>
        </div>
      </>
    );
  }
  const saveMap = {
    "Edit estimate": "estimate",
    "New project": "new",
    "Edit project": "edit",
    "Add service": "service",
    "Edit service": "service",
    "Phase progress": "progress",
    "Approve baseline": "approve",
    "Recovery action": "action",
    "Add document": "document",
    "Edit document": "document",
    "Submit evidence": "evidence",
    "Review revision": "review",
    "Test capacity": "scenario",
    "Sign in": "login",
    "Demo account": "login",
  };
  const assignee = (name) => name?.toLowerCase() === u.name?.toLowerCase();
  function form() {
    if (["New project", "Edit project"].includes(modal))
      return (
        <>
          {field("Project name", "name")}
          {field("Project manager", "pm")}
          {field("Introduction", "introduction", "area", false)}
          {field("Business outcome", "outcome", "area", false)}
          {field("Sponsor", "sponsor", "text", false)}
          {field("PMO email", "email", "email")}
          {field("Start", "start", "date")}
          {field("Target release", "target", "date")}
          {field("Time zone (IANA)", "zone")}
          {field("Planisware project ID", "external", "text", false)}
          {field("Member accounts, comma separated", "members", "area", false)}
          {field(
            "Nonworking dates, YYYY-MM-DD separated by commas",
            "holidays",
            "area",
            false,
          )}
        </>
      );
    if (["Add service", "Edit service"].includes(modal))
      return (
        <>
          {field("Service name", "name")}
          {field("Implementation", "kind", ["New", "Reused"])}
          {field("Owner", "owner")}
          {field("Team", "team")}
          {checkbox("required", "Required for release")}
          {f.kind === "Reused" && (
            <>
              {field("Existing version", "version")}
              {field(
                "Integration and regression work",
                "changes",
                "area",
                false,
              )}
            </>
          )}
          {field("Scope and deliverables", "scope", "area")}
          {field("Exclusions", "exclusions", "text", false)}
          {field("Assumptions", "assumptions", "text", false)}
          {field("Completion criteria", "criteria", "area", false)}
          <div className="wide">
            <h3>Phase estimates</h3>
            <p>
              Phases run in order. Add cross-service prerequisites below. Synced
              allocations override manual capacity.
            </p>
          </div>
          {f.tasks.map((t, i) => {
            const update = (k, v) =>
              set(
                "tasks",
                f.tasks.map((a, j) =>
                  j === i
                    ? {
                        ...a,
                        [k]: v,
                        ...(k === "estimate" && !a.started
                          ? { remaining: v }
                          : {}),
                      }
                    : a,
                ),
              );
            const input = (l, k, ty = "text", req = true) =>
              field(l, k, ty, req, t, update);
            return (
              <fieldset className="wide" key={i}>
                <legend>
                  {i + 1} · {t.name}
                </legend>
                <div className="form">
                  {input("Phase", "name")}
                  {input("Role", "role")}
                  {input("Estimate (h)", "estimate", "number")}
                  {input("Remaining (h)", "remaining", "number")}
                  {input("Weekly hours", "weekly", "number")}
                  {input("Resource key", "resource", "text", false)}
                  {input("Planisware work ID", "mapping", "text", false)}
                  {t.estimate === 0 && input("Zero effort reason", "reason")}
                  {services.some((v) => v.id !== f.id) && (
                    <label>
                      Extra prerequisites
                      <select
                        multiple
                        value={t.deps || []}
                        onChange={(e) =>
                          update(
                            "deps",
                            Array.from(
                              e.target.selectedOptions,
                              (x) => x.value,
                            ),
                          )
                        }
                      >
                        {services
                          .filter((v) => v.id !== f.id)
                          .flatMap((v) =>
                            v.tasks.map((a) => (
                              <option key={a.id} value={a.id}>
                                {v.name} · {a.name}
                              </option>
                            )),
                          )}
                      </select>
                    </label>
                  )}
                </div>
              </fieldset>
            );
          })}
          <button
            type="button"
            onClick={() =>
              set("tasks", [
                ...f.tasks,
                {
                  name: "Release gate",
                  role: "PM",
                  weekly: WEEKLY_HOURS,
                  estimate: 1,
                  remaining: 1,
                },
              ])
            }
          >
            + Add phase
          </button>
        </>
      );
    if (modal === "Edit estimate")
      return (
        <>
          {field("Estimated hours", "estimate", "number")}
          {field("Remaining hours", "remaining", "number")}
          {f.estimate === 0 && field("Reason", "reason")}
          <p className="wide">
            Changing estimates returns the plan to draft. Existing baseline
            dates are preserved.
          </p>
        </>
      );
    if (modal === "Phase progress")
      return (
        <>
          <h3 className="wide">
            {f.serviceName} / {f.name}
          </h3>
          <p className="wide">
            {f.status} · {f.role} · {f.estimate}h estimated · {f.remaining}h
            left
            <br />
            Approved {date(f.baseStart)} – {date(f.baseEnd)} · Forecast{" "}
            {date(f.from)} – {date(f.to)}
            <br />
            {f.gap || f.blocker}
          </p>
          {!silent && (
            <>
              <button
                type="button"
                className="wide"
                onClick={() => show("Edit estimate", f)}
              >
                Edit estimate
              </button>
              {field(
                "Update",
                "mode",
                f.started
                  ? ["update", "finish"]
                  : ["start", "update", "finish"],
              )}
              {field("Actual date", "at", "date")}
              {field("Remaining (h)", "remaining", "number")}
              {field("Blocker", "blocker", "text", false)}
              {field("Comment", "comment", "area", false)}
            </>
          )}
          {f.slots && (
            <details className="wide">
              <summary>
                Planisware allocations · {Object.keys(f.slots).length} days
              </summary>
              {Object.entries(f.slots).map(([day, slot]: any) => (
                <p key={day}>
                  {day} · {slot.resource} · {slot.hours}h
                </p>
              ))}
            </details>
          )}
          {(f.events || []).map((e, i) => (
            <p className="wide" key={i}>
              {e.date} · {e.actor} · {e.event} {e.comment}
            </p>
          ))}
        </>
      );
    if (modal === "Approve baseline")
      return (
        <>
          <p className="wide">
            Freeze current scope, capacity and dates as version{" "}
            {p.baselines.length + 1}. Release forecast {date(p.forecast, true)}.
          </p>
          {field("Approval reason", "reason", "area")}
        </>
      );
    if (modal === "Recovery action")
      return (
        <>
          <h3 className="wide">{f.title}</h3>
          {field("Responsible person", "owner")}
          {field("Recovery due", "due", "date")}
          {field("Status", "status", [
            "Open",
            "Acknowledged",
            "Escalated",
            "Closed",
          ])}
          {field("Root cause", "cause", "area", false)}
          {field("Closure evidence", "evidence", "area", f.status === "Closed")}
        </>
      );
    if (["Add document", "Edit document"].includes(modal))
      return (
        <>
          {field("Document name", "title")}
          {field("Service or phase", "scope", "text", false)}
          {field("Owner", "owner")}
          {field("Reviewer account", "reviewer")}
          {field("Approval due", "due", "date")}
          {checkbox("required", "Required for completion")}
          <p className="wide">
            Editing a requirement resets its approval and checklist
            confirmation.
          </p>
        </>
      );
    if (
      ["Submit evidence", "Review revision", "Version history"].includes(modal)
    )
      return (
        <>
          <h3 className="wide">{f.title}</h3>
          {f.url && (
            <a href={f.url} target="_blank" rel="noreferrer" className="wide">
              Open revision {f.version} ↗
            </a>
          )}
          {modal === "Submit evidence" && (
            <>
              {field("Revision", "version")}
              {field("HTTPS evidence URL", "url", "url")}
            </>
          )}
          {modal === "Review revision" &&
            checkbox(
              "approve",
              "Approve this revision (clear to request changes)",
            )}
          {modal !== "Version history" &&
            field(
              "Review notes",
              "comment",
              "area",
              !f.approve && modal === "Review revision",
            )}
          {f.history?.map((a, i) => (
            <div className="wide" key={i}>
              <a href={a.url} target="_blank" rel="noreferrer">
                {a.version}
              </a>{" "}
              · {a.actor} · {a.status} · {stamp(a.at)}
              <p>{a.comment}</p>
            </div>
          ))}
        </>
      );
    if (modal === "Test capacity")
      return (
        <>
          <label>
            Phase
            <select
              required
              value={f.id || ""}
              onChange={(e) => set("id", e.target.value)}
            >
              <option value="">Choose a phase</option>
              {services.flatMap((v) =>
                v.tasks
                  .filter((t) => !t.ended)
                  .map((t) => (
                    <option value={t.id} key={t.id}>
                      {v.name} / {t.name}
                    </option>
                  )),
              )}
            </select>
          </label>
          {field("Weekly hours", "weekly", "number")}
          <p className="wide">
            Temporarily replaces this phase’s allocation. No project data
            changes.
          </p>
          {scenario && (
            <h3 className="wide">
              {date(p.forecast, true)} →{" "}
              {date(scenario.forecast, true) || "Unknown"} {scenario.conflicts}
            </h3>
          )}
        </>
      );
    if (modal === "Sign in" || modal === "Demo account")
      return (
        <>
          {field("Account name", "name")}
          {modal === "Sign in"
            ? field("Password", "password", "password")
            : field("Role", "role", ["PMO", "PM", "Owner", "Leadership"])}
          <p className="wide">
            {session?.demo
              ? "Try Jordan Lee (PM), Priya Shah (Owner) or Alex Morgan (PMO)."
              : ""}
          </p>
        </>
      );
    if (modal === "Export")
      return (
        <>
          <button type="button" onClick={exportCSV}>
            Download CSV
          </button>
          <button
            type="button"
            onClick={() => {
              M("");
              setTimeout(() => window.print(), 150);
            }}
          >
            Print / Save PDF
          </button>
        </>
      );
    if (modal === "Revision")
      return <pre className="wide">{JSON.stringify(f, null, 2)}</pre>;
    if (modal === "Projects")
      return (
        <>
          {projects.map((a) => (
            <button
              type="button"
              className="wide"
              key={a.id}
              onClick={() => pick(a.id)}
            >
              {a.name} · {a.state} <ChevronRight size={16} />
            </button>
          ))}
          {["PMO", "PM"].includes(u.role) && (
            <button type="button" onClick={project}>
              <Plus size={15} />
              New project
            </button>
          )}
          <button type="button" onClick={() => nav("Portfolio")}>
            View portfolio
          </button>
        </>
      );
    if (modal === "Confirm") return <p className="wide">{f.text}</p>;
  }
  function confirmAction(op, text, id = "") {
    show("Confirm", { op, text, id });
  }
  const silent =
    modal === "Phase progress" &&
    (viewer ||
      f.ended ||
      (!write && !assignee(services.find((x) => x.id === f.service)?.owner)));
  const submit = modal === "Confirm" ? f.op : saveMap[modal];
  function documents() {
    return (
      <>
        <div className="card pad">
          <div className="head">
            <h2>
              {approved} of {req.length} required documents approved
            </h2>
            <Status s={p.ready ? "Ready" : "Pending"} />
          </div>
          <Bar n={approved} total={req.length} />
          <p>
            {p.confirmed ? "Checklist confirmed" : "PMO confirmation required"}{" "}
            · {req.length - approved} pending approvals. All required work and
            current revisions must be complete before closure.
          </p>
          <div className="buttons">
            {write && (
              <>
                <button
                  onClick={() =>
                    show("Add document", {
                      required: true,
                      due: p.target,
                      reviewer: u.name,
                    })
                  }
                >
                  + Document
                </button>
                <select
                  aria-label="Checklist template"
                  value=""
                  onChange={(e) =>
                    show("Add document", {
                      required: true,
                      title: e.target.value,
                      due: p.target,
                      reviewer: u.name,
                    })
                  }
                >
                  <option value="" disabled>
                    From template
                  </option>
                  {[
                    "Project brief",
                    "Architecture and ERD",
                    "Infrastructure checklist",
                    "Verification report",
                    "Deployment and rollback plan",
                    "Operations handover",
                  ].map((x) => (
                    <option key={x}>{x}</option>
                  ))}
                </select>
              </>
            )}
            {admin && write && (
              <>
                <button
                  onClick={() =>
                    confirmAction(
                      "confirm",
                      "Confirm all mandatory documents are listed?",
                    )
                  }
                >
                  Confirm coverage
                </button>
                <button
                  className="primary"
                  onClick={() =>
                    confirmAction(
                      "close",
                      "Check all gates and close this project?",
                    )
                  }
                >
                  Close project
                </button>
              </>
            )}
            {admin && !write && (
              <button onClick={() => run("reopen", {})}>Reopen</button>
            )}
          </div>
        </div>
        <section className="card">
          <div className="head">
            <h2>Documentation</h2>
            {search([
              "Missing",
              "In review",
              "Changes requested",
              "Approved",
              "Overdue",
            ])}
          </div>
          {filteredDocs.map((d) => (
            <div className="line" key={d.id}>
              <FileText size={19} />
              <div className="grow">
                <b>{d.title}</b>
                <small>
                  {d.required ? "Required" : "Optional"} · {d.scope} {d.owner} →{" "}
                  {d.reviewer} · Due {date(d.due, true)}{" "}
                  {d.due < p.today && d.status !== "Approved"
                    ? " · Overdue"
                    : ""}
                </small>
              </div>
              <Status s={d.status} />
              <button onClick={() => show("Version history", d)}>
                Versions
              </button>
              {write && (
                <button
                  aria-label="Edit document"
                  onClick={() => show("Edit document", d)}
                >
                  <Pencil size={14} />
                </button>
              )}
              {!viewer && (write || assignee(d.owner)) && (
                <button onClick={() => show("Submit evidence", d)}>
                  Submit
                </button>
              )}
              {!viewer && assignee(d.reviewer) && d.status === "In review" && (
                <button
                  className="primary"
                  onClick={() =>
                    show("Review revision", { ...d, approve: true })
                  }
                >
                  Review
                </button>
              )}
            </div>
          ))}
          {!filteredDocs.length && <Empty>No documents in this view</Empty>}
        </section>
      </>
    );
  }
  function plan() {
    return (
      <>
        <section className="card pad">
          <div className="head">
            <h2>Project brief</h2>
            {write && (
              <button onClick={() => show("Edit project", p)}>
                Edit brief
              </button>
            )}
          </div>
          <p>{p.introduction}</p>
          <b>{p.outcome}</b>
          <p>
            Sponsor · {p.sponsor} &nbsp; / &nbsp; Project manager · {p.pm}{" "}
            &nbsp; / &nbsp; {p.zone}
          </p>
          <div className="dates">
            {[
              ["Start", p.start],
              ["Target", p.target],
              ["Baseline", p.baseline],
              ["Previous forecast", p.previous],
              ["Forecast", p.forecast],
              ["Actual", p.actual],
            ].map(([x, y]) => (
              <div key={x}>
                <small>{x}</small>
                <b>{date(y, true)}</b>
              </div>
            ))}
          </div>
          <p>
            {p.forecast
              ? "Last required finish · " +
                services
                  .filter((v) => v.required && v.finish === p.forecast)
                  .map((v) => v.name)
                  .join(", ")
              : "Forecast unavailable. Check required services, dependencies and allocations."}
          </p>
          <div className="buttons">
            {write && (
              <>
                <button
                  onClick={() =>
                    show("Test capacity", { weekly: WEEKLY_HOURS })
                  }
                >
                  Test capacity
                </button>
                {p.state !== "Submitted" && (
                  <button className="primary" onClick={() => run("submit", {})}>
                    Submit plan
                  </button>
                )}
                {admin && p.state === "Submitted" && (
                  <button
                    className="primary"
                    onClick={() => show("Approve baseline")}
                  >
                    Approve baseline
                  </button>
                )}
              </>
            )}
          </div>
          {p.baselines.map((b) => (
            <p key={b.version}>
              v{b.version} · {date(b.finish, true)} · {b.actor} · {b.reason} ·{" "}
              {stamp(b.date)}
            </p>
          ))}
        </section>
        <section className="card pad">
          <div className="head">
            <h2>Planisware allocations</h2>
            {session.mock && admin && write && p.mockScenario && (
              <button disabled={busy} onClick={() => run("manual", {})}>
                Use manual capacity
              </button>
            )}
            {session.mock && <Status s="Mock API" />}
            {session.mock && admin && write && (
              <label>
                Scenario
                <select
                  aria-label="Allocation scenario"
                  value={mockMode}
                  onChange={(e) => setMockMode(e.target.value)}
                >
                  <option value="standard">Standard · 20h/week QA</option>
                  <option value="reduced">Reduced · 10h/week QA</option>
                  <option value="recovery">Recovery · 40h/week QA</option>
                  <option value="missing">Missing Payments QA</option>
                  <option value="duplicate">Duplicate record</option>
                  <option value="outage">API outage (503)</option>
                </select>
              </label>
            )}
            {admin && write && (
              <button
                disabled={!session.configured || busy}
                onClick={() =>
                  run("sync", session.mock ? { scenario: mockMode } : {})
                }
              >
                <RefreshCw size={15} />
                Sync now
              </button>
            )}
          </div>
          <p>
            {p.synced
              ? "Last successful import " + stamp(p.synced)
              : session.configured
                ? "Awaiting import"
                : "Manual planning · Planisware connection not configured"}{" "}
            · {p.unmapped || 0} unmatched phases
          </p>
          {session.mock && (
            <>
              <p>
                Sample project ONBOARDING ·{" "}
                <a
                  href="/api/mock/planisware/projects/ONBOARDING/work"
                  target="_blank"
                  rel="noreferrer"
                >
                  Work IDs
                </a>{" "}
                ·{" "}
                <a
                  href={
                    "/api/mock/planisware/projects/ONBOARDING/allocations?scenario=" +
                    mockMode
                  }
                  target="_blank"
                  rel="noreferrer"
                >
                  View response
                </a>
              </p>
              <p>
                Sync replaces manual capacity with 12 weeks of sample
                allocations. The selected scenario repeats hourly after sync.{" "}
                {p.lastMockScenario &&
                  "Last applied: " + p.lastMockScenario + ". "}
                Forecast finish:{" "}
                <b>{p.forecast ? date(p.forecast, true) : "Unavailable"}</b>
              </p>
            </>
          )}
          {tasks
            .filter((t) => t.gap || (t.slots && !Object.keys(t.slots).length))
            .map((t) => (
              <p key={t.id}>
                {t.mapping || "Missing ID"} · {t.name} ·{" "}
                {t.gap || "No allocations"}
              </p>
            ))}
        </section>
        {capacity()}
      </>
    );
  }
  function content() {
    if (page === "Portfolio" || !p)
      return (
        <section className="card">
          <div className="head">
            <h2>Portfolio · {projects.length} projects</h2>
            {p && <button onClick={() => show("Export")}>Export</button>}
            {["PMO", "PM"].includes(u.role) && (
              <button className="primary" onClick={project}>
                + New project
              </button>
            )}
          </div>
          {projects.map((a) => (
            <button className="line full" key={a.id} onClick={() => pick(a.id)}>
              <div className="grow">
                <b>{a.name}</b>
                <small>
                  {a.pm} · {a.services.filter((x) => !x.archived).length}{" "}
                  services
                </small>
              </div>
              <Status s={a.state} />
              <span>{a.actions.filter((x) => x.active).length} urgent</span>
              <span>
                {a.variance > 0
                  ? "+" + a.variance + " workdays"
                  : a.ready
                    ? "Docs ready"
                    : "Docs pending"}
              </span>
              <span>Forecast {date(a.forecast, true)}</span>
              <ChevronRight size={16} />
            </button>
          ))}
          {!p && <Empty>No accessible projects</Empty>}
        </section>
      );
    if (page === "Overview") return summary();
    if (page === "Services")
      return (
        <section className="card">
          <div className="head">
            <h2>Microservices · {visible.length}</h2>
            {search()}
          </div>
          {visible.map((v) => (
            <div key={v.id}>
              <div className="line">
                <Box size={19} />
                <div className="grow">
                  <b>{v.name}</b>
                  <small>
                    {v.kind} · {v.owner}
                  </small>
                </div>
                <Status s={v.status} />
                {write && (
                  <>
                    <button onClick={() => show("Edit service", v)}>
                      Edit
                    </button>
                    <button
                      aria-label="Archive service"
                      onClick={() =>
                        confirmAction(
                          "archive",
                          "Archive " +
                            v.name +
                            " and exclude it from forecasts?",
                          v.id,
                        )
                      }
                    >
                      <Archive size={15} />
                    </button>
                  </>
                )}
              </div>
              <div className="scroll">{detail(v)}</div>
            </div>
          ))}
          {!visible.length && (
            <Empty>Add a microservice or change your search.</Empty>
          )}
        </section>
      );
    if (page === "Plan") return plan();
    if (page === "Documents") return documents();
    if (page === "PMO")
      return (
        <>
          <section className="card">
            <div className="head">
              <h2>Recovery actions</h2>
              {search([
                "Urgent",
                "Open",
                "Acknowledged",
                "Escalated",
                "Closed",
              ])}
            </div>
            {filteredActions.map((a) => (
              <div className="line" key={a.id}>
                <div className="grow">
                  <b>{a.title}</b>
                  <small>
                    {a.owner} · Missed {date(a.missed)} · Recovery {date(a.due)}{" "}
                    · {a.cause}
                  </small>
                </div>
                {a.active && <Status s="Urgent" />}
                <Status s={a.status} />
                {write && (
                  <button onClick={() => show("Recovery action", a)}>
                    Manage
                  </button>
                )}
              </div>
            ))}
            {!filteredActions.length && <Empty>No matching actions</Empty>}
          </section>
          <section className="card pad">
            <h2>Overdue milestones by week</h2>
            {[5, 4, 3, 2, 1, 0].map((i) => {
              const day = add(p.today, -7 * i),
                count = actions.filter(
                  (a) => a.opened <= day && (!a.resolved || a.resolved > day),
                ).length;
              return (
                <div key={i} className="cap">
                  {date(day)}
                  <Bar n={count} total={actions.length} c="#e48063" />
                  {count}
                </div>
              );
            })}
          </section>
          <section className="card pad">
            <h2>PMO outbox</h2>
            <p>
              {session.smtp
                ? "SMTP enabled"
                : "Preview only · No email will be sent"}
            </p>
            {log.mail.map((m, i) => (
              <details key={i}>
                <summary>
                  {m.subject} · {m.state}
                </summary>
                <pre>
                  {m.recipient} · {stamp(m.created)} · {m.attempts} attempts
                  {"\n"}
                  {m.body}
                </pre>
              </details>
            ))}
          </section>
        </>
      );
    return (
      <section className="card">
        <div className="head">
          <h2>Change history</h2>
          <small>Open a revision to inspect its snapshot</small>
        </div>
        {log.history.map((a) => (
          <button
            key={a.revision}
            className="line full"
            onClick={async () =>
              show(
                "Revision",
                await $("projects/" + p.id + "/history/" + a.revision),
              )
            }
          >
            <b>#{a.revision}</b>
            <div className="grow">
              {a.event}
              <small>
                {a.actor} · {stamp(a.recorded)}
              </small>
            </div>
            Forecast {date(a.forecast)}
            <ChevronRight size={16} />
          </button>
        ))}
      </section>
    );
  }
  return (
    <>
      <header>
        <div className="wrap top">
          <div className="brand">
            <span>
              <Layers size={22} />
            </span>
            Waypoint
          </div>
          <button className="switch" onClick={() => show("Projects")}>
            <FolderKanban size={17} />
            {p?.name || "Projects"}
            <ChevronDown size={14} />
          </button>
          <div className="grow" />
          {session?.demo && <span className="demo">Demo workspace</span>}
          <button
            aria-label="Notifications"
            className="bell"
            onClick={() => nav("PMO")}
          >
            <Bell size={19} />
            {openActions.length > 0 && <i />}
          </button>
          <button
            className="user"
            onClick={() =>
              session?.demo ? show("Demo account", u) : run("logout", {})
            }
          >
            <strong>{initials(u.name)}</strong>
            <span>
              {u.name}
              <small>{u.role}</small>
            </span>
            {session?.demo ? <ChevronDown size={15} /> : <LogOut size={14} />}
          </button>
        </div>
      </header>
      <div className="sub">
        <nav className="wrap">
          {[
            [LayoutDashboard, "Overview"],
            [Layers, "Services"],
            [CalendarDays, "Plan"],
            [Files, "Documents"],
            [ClipboardCheck, "PMO"],
            [History, "History"],
            [FolderKanban, "Portfolio"],
          ].map(([Icon, n]: any) => (
            <button
              key={n}
              className={page === n ? "active" : ""}
              onClick={() => nav(n)}
            >
              <Icon size={16} />
              {n}
              {n === "PMO" && openActions.length > 0 && (
                <b>{openActions.length}</b>
              )}
            </button>
          ))}
        </nav>
      </div>
      <main className="wrap">
        {p && page !== "Portfolio" && (
          <>
            <div className="title">
              <div>
                <div className="buttons">
                  <h1>{p.name}</h1>
                  <Status s={p.state} />
                </div>
                <div className="meta">
                  <span>
                    <CalendarDays size={14} />
                    {date(p.start)} – {date(p.target, true)}
                  </span>
                  <span>{services.length} microservices</span>
                  <span>{p.pm}</span>
                </div>
              </div>
              <div className="buttons">
                <button onClick={() => show("Export")}>
                  <Download size={16} />
                  Export
                </button>
                {write && (
                  <button className="primary" onClick={service}>
                    <Plus size={17} />
                    Add service
                  </button>
                )}
              </div>
            </div>
            {p.stale && (
              <p className="warning">
                {p.syncError || "Allocation data is stale"}
              </p>
            )}
            {p.conflicts && (
              <p className="warning">
                Shared resource constrained to 8h/day · {p.conflicts}
              </p>
            )}
            <div className="print">
              {page} · {filter} · {query} · {kind} ·{" "}
              {new Date().toLocaleString()} · {p.synced || "Manual data"}
            </div>
          </>
        )}
        {error && !modal && <p className="warning">{error}</p>}
        {session && content()}
      </main>
      {toast && (
        <div role="status" className="toast">
          {toast}
        </div>
      )}
      {modal && (
        <div
          className="overlay"
          onMouseDown={(e) => {
            if (e.target === e.currentTarget && modal !== "Sign in") M("");
          }}
        >
          <form
            role="dialog"
            aria-label={modal}
            className="modal"
            onSubmit={(e) => {
              e.preventDefault();
              if (submit && !silent) run(submit);
            }}
          >
            <div className="head">
              <h2>{modal}</h2>
              {modal !== "Sign in" && (
                <button aria-label="Close" type="button" onClick={() => M("")}>
                  <X size={16} />
                </button>
              )}
            </div>
            <div className="form pad">{form()}</div>
            {error && (
              <div role="alert" className="warning">
                {error}
              </div>
            )}
            {submit && !silent && (
              <footer>
                {modal !== "Sign in" && (
                  <button type="button" onClick={() => M("")}>
                    Cancel
                  </button>
                )}
                <button className="primary" disabled={busy}>
                  {busy
                    ? "Saving…"
                    : modal === "Test capacity"
                      ? "Calculate"
                      : modal === "Sign in"
                        ? "Sign in"
                        : modal === "Confirm"
                          ? "Confirm"
                          : "Save"}
                </button>
              </footer>
            )}
          </form>
        </div>
      )}
    </>
  );
}
createRoot(document.getElementById("root")!).render(<App />);
