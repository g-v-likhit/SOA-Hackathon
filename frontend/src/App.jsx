import { useCallback, useEffect, useMemo, useState } from "react";
import PublicPortal from "./PublicPortal.jsx";

const initialServices = [
  { name: "API Gateway", application: "API-GATEWAY", port: 8080, endpoint: "/actuator/health", kind: "gateway" },
  { name: "Eureka Server", application: "Registry", port: 8761, endpoint: "/eureka/apps", kind: "registry" },
  { name: "Patient Service", application: "PATIENT-SERVICE", port: 8082, endpoint: "/_health/patient", kind: "patient" },
  { name: "Practitioner Service", application: "PRACTITIONER-SERVICE", port: 8083, endpoint: "/_health/practitioner", kind: "practitioner" },
  { name: "Auth Service", application: "AUTH-SERVICE", port: 8086, endpoint: "/_health/auth", kind: "auth" },
  { name: "Appointment Service", application: "APPOINTMENT-SERVICE", port: 8084, endpoint: "/_health/appointment", kind: "appointment" },
  { name: "Prescription Service", application: "PRESCRIPTION-SERVICE", port: 8085, endpoint: "/_health/prescription", kind: "prescription" },
];

async function request(path, options = {}) {
  const response = await fetch(path, {
    ...options,
    headers: {
      ...(options.body ? { "Content-Type": "application/json" } : {}),
      ...options.headers,
    },
  });
  const text = await response.text();
  let data = null;
  if (text) {
    try {
      data = JSON.parse(text);
    } catch {
      data = text;
    }
  }
  if (!response.ok) {
    const message = typeof data === "object" && data
      ? data.message || data.error || data.detail
      : data;
    throw Object.assign(new Error(message || `Request failed with HTTP ${response.status}`), {
      status: response.status,
      data,
    });
  }
  return { status: response.status, data };
}

function StatusPill({ status }) {
  const normalized = status?.toLowerCase();
  const label = normalized === "up" ? "Online" : normalized === "pending" ? "Pending" : normalized === "checking" ? "Checking" : "Offline";
  return <span className={`status-pill status-${normalized || "offline"}`}><i />{label}</span>;
}

function SectionTitle({ eyebrow, title, detail, action }) {
  return (
    <div className="section-title">
      <div>
        <div className="eyebrow">{eyebrow}</div>
        <h2>{title}</h2>
        {detail && <p>{detail}</p>}
      </div>
      {action}
    </div>
  );
}

function WelcomePage({ onStart, services }) {
  const serviceCards = [
    { name: "API Gateway", port: 8080, kind: "gateway" },
    { name: "Eureka registry", port: 8761, kind: "registry" },
    { name: "Patient service", port: 8082, kind: "patient" },
    { name: "Practitioner service", port: 8083, kind: "practitioner" },
    { name: "Auth service", port: 8086, kind: "auth" },
    { name: "Appointment service", port: 8084, kind: "appointment" },
    { name: "Prescription service", port: 8085, kind: "prescription" },
  ];

  return (
    <main className="presentation-shell">
      <header className="presentation-header">
        <a className="brand" href="#welcome">
          <span className="brand-mark">H<span>+</span></span>
          <span><strong>HealthConnect</strong><small>CARE, CONNECTED</small></span>
        </a>
        <span className="presentation-label"><i /> REVIEW 2 · COLLEGE DEMONSTRATION</span>
      </header>
      <section id="welcome" className="welcome-stage">
        <div className="welcome-copy">
          <span className="welcome-kicker"><span className="welcome-kicker-line" /> A CONNECTED CARE PLATFORM</span>
          <h1>Healthcare,<br /><em>without borders.</em></h1>
          <p>HealthConnect brings patients and practitioners together through a multi-vendor telemedicine platform built on secure, independently registered services.</p>
          <button className="welcome-start" onClick={onStart}>Start demonstration <span>→</span></button>
          <div className="welcome-assurance"><span>⌑</span> Sign in through the live Auth Service to begin</div>
        </div>
        <div className="welcome-art" aria-label="Connected healthcare illustration">
          <div className="welcome-halo" /><div className="welcome-halo-inner" />
          <div className="welcome-art-cross">+</div><div className="welcome-art-star">✳</div>
          <div className="welcome-art-doctor">
            <div className="welcome-doctor-hair" /><div className="welcome-doctor-face"><i /><i /><b /></div>
            <div className="welcome-doctor-neck" /><div className="welcome-doctor-body"><span>+</span><i /></div>
            <div className="welcome-doctor-steth"><i /></div>
          </div>
          <div className="welcome-float welcome-float-left"><span className="welcome-float-icon">♡</span><span><b>Patient first</b><small>Care that connects</small></span></div>
          <div className="welcome-float welcome-float-right"><span className="welcome-float-icon green">✓</span><span><b>Services in sync</b><small>Live service registry</small></span></div>
        </div>
      </section>
      <section className="welcome-service-strip">
        <div className="welcome-service-heading"><span>THE PLATFORM</span><b>Built as connected services</b></div>
        {serviceCards.map((service) => {
          const current = services.find((item) => item.kind === service.kind);
          return (
            <div className="welcome-service" key={service.kind}>
              <StatusPill status={current?.status || "checking"} />
              <span><b>{service.name}</b><small>Port {service.port}</small></span>
            </div>
          );
        })}
      </section>
      <footer className="welcome-footer"><span>HEALTHCONNECT · REVIEW 2</span><span>Java 21 · Spring Boot · React</span><span>Demonstration build</span></footer>
    </main>
  );
}

function AuthenticationPage({
  mode,
  setMode,
  authForm,
  setAuthForm,
  registrationName,
  setRegistrationName,
  onLogin,
  onRegister,
  busy,
  result,
  onBack,
  serviceStatus,
}) {
  const registering = mode === "register";
  return (
    <main className="auth-page">
      <div className="auth-page-top">
        <button className="auth-back" onClick={onBack}>← <span>Back to welcome</span></button>
        <a className="brand auth-page-brand" href="#auth">
          <span className="brand-mark">H<span>+</span></span>
          <span><strong>HealthConnect</strong><small>REVIEW 2 DEMONSTRATION</small></span>
        </a>
        <span className="auth-service-status"><StatusPill status={serviceStatus} /> Auth · 8086</span>
      </div>
      <section className="auth-stage" id="auth">
        <div className="auth-stage-copy">
          <span className="welcome-kicker"><span className="welcome-kicker-line" /> SECURE ACCESS</span>
          <h1>{registering ? <>Create your<br /><em>demo account.</em></> : <>Welcome<br /><em>back.</em></>}</h1>
          <p>{registering ? "Register through the live HealthConnect Auth API. Your password is BCrypt-hashed by the backend and never returned." : "Use your HealthConnect account to begin the examiner walkthrough. Authentication is verified by the running Auth Service."}</p>
          <div className="auth-stage-facts">
            <div><span>01</span><b>Live authentication</b><small>Requests reach the Auth API</small></div>
            <div><span>02</span><b>Signed access token</b><small>Issued after valid login</small></div>
            <div><span>03</span><b>Examiner dashboard</b><small>Continue to the Review 2 walkthrough</small></div>
          </div>
        </div>
        <div className="auth-card">
          <div className="auth-card-header">
            <span className="auth-card-mark">⌑</span>
            <span><b>{registering ? "Register account" : "Sign in securely"}</b><small>AUTH SERVICE · http://localhost:8086</small></span>
          </div>
          <div className="auth-mode-tabs" role="tablist" aria-label="Authentication mode">
            <button type="button" className={!registering ? "selected" : ""} onClick={() => setMode("login")}>Sign in</button>
            <button type="button" className={registering ? "selected" : ""} onClick={() => setMode("register")}>Create account</button>
          </div>
          <form onSubmit={registering ? onRegister : onLogin}>
            {registering && <>
              <label htmlFor="register-name">Full name</label>
              <input id="register-name" className="form-control auth-page-input" autoComplete="name" value={registrationName} onChange={(event) => setRegistrationName(event.target.value)} placeholder="Your name" required />
            </>}
            <label htmlFor="account-email">Email address</label>
            <input id="account-email" className="form-control auth-page-input" type="email" autoComplete="username" value={authForm.email} onChange={(event) => setAuthForm({ ...authForm, email: event.target.value })} placeholder="you@example.com" required />
            <label htmlFor="account-password">Password</label>
            <input id="account-password" className="form-control auth-page-input" type="password" autoComplete={registering ? "new-password" : "current-password"} minLength={registering ? 8 : undefined} value={authForm.password} onChange={(event) => setAuthForm({ ...authForm, password: event.target.value })} placeholder={registering ? "At least 8 characters" : "Enter your password"} required />
            {result && <div className={`auth-alert ${result.ok ? "auth-success" : "auth-failure"}`} role="status"><b>HTTP {result.status || "Network error"}</b><span>{result.message}</span></div>}
            <button className="btn btn-primary auth-page-submit" disabled={busy}>{busy ? "Contacting Auth Service…" : registering ? "Register with Auth Service" : "Login & start demonstration"} <span>→</span></button>
          </form>
          <div className="auth-card-foot"><span>⌑</span> No credentials or tokens are saved in browser storage.</div>
        </div>
      </section>
      <footer className="welcome-footer auth-footer"><span>HEALTHCONNECT · REVIEW 2</span><span>Secure demonstration access</span><span>Auth service port 8086</span></footer>
    </main>
  );
}

function Review2Dashboard() {
  const [stage, setStage] = useState("welcome");
  const [authMode, setAuthMode] = useState("login");
  const [services, setServices] = useState(initialServices.map((service) => ({ ...service, status: "checking" })));
  const [practitioners, setPractitioners] = useState([]);
  const [practitionerLoaded, setPractitionerLoaded] = useState(false);
  const [results, setResults] = useState([]);
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState("");
  const [practitionerForm, setPractitionerForm] = useState({
    name: "",
    specialization: "",
    consultationFee: "",
    availabilityStatus: "AVAILABLE",
    authUserId: "",
  });
  const [editingId, setEditingId] = useState(null);
  const [authForm, setAuthForm] = useState({ email: "", password: "" });
  const [registrationName, setRegistrationName] = useState("");
  const [authenticatedEmail, setAuthenticatedEmail] = useState("");
  const [token, setToken] = useState("");
  const [authRoles, setAuthRoles] = useState([]);
  const [tokenVisible, setTokenVisible] = useState(false);
  const [authResult, setAuthResult] = useState(null);
  const [authBusy, setAuthBusy] = useState(false);
  const [activeNav, setActiveNav] = useState("overview");

  const authorizedRequest = useCallback((path, options = {}) => request(path, {
    ...options,
    headers: {
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...options.headers,
    },
  }), [token]);

  const refreshServices = useCallback(async () => {
    const checks = await Promise.all(initialServices.map(async (service) => {
      try {
        if (service.kind === "registry") {
          const response = await fetch("/eureka/apps", { headers: { Accept: "application/json" } });
          if (!response.ok) throw new Error(`HTTP ${response.status}`);
          const registry = await response.json();
          const listedApplications = registry.applications?.application;
          const applications = Array.isArray(listedApplications)
            ? listedApplications
            : listedApplications
              ? [listedApplications]
              : [];
          const registered = applications.flatMap((application) => {
            const instances = Array.isArray(application.instance) ? application.instance : [application.instance].filter(Boolean);
            return instances.map((instance) => ({
              application: application.name,
              status: instance.status,
              port: Number(instance.port?.$),
              host: instance.hostName,
            }));
          });
          return {
            ...service,
            status: "up",
            registered,
          };
        }

        const response = await fetch(service.endpoint, {
          headers: { Accept: "application/json" },
        });
        if (!response.ok) throw new Error(`HTTP ${response.status}`);
        const health = await response.json();
        if (health.status !== "UP") throw new Error("Health endpoint did not report UP");
        return { ...service, status: "up" };
      } catch {
        return { ...service, status: "offline" };
      }
    }));

    setServices(checks);
  }, []);

  useEffect(() => {
    refreshServices();
    const timer = window.setInterval(refreshServices, 20000);
    return () => window.clearInterval(timer);
  }, [refreshServices]);

  useEffect(() => {
    if (stage !== "dashboard") return undefined;
    const sections = ["overview", "services", "security", "gateway", "testing", "mooc"]
      .map((id) => document.getElementById(id))
      .filter(Boolean);
    const observer = new IntersectionObserver((entries) => {
      const visible = entries.filter((entry) => entry.isIntersecting).sort((a, b) => b.intersectionRatio - a.intersectionRatio)[0];
      if (visible) setActiveNav(visible.target.id);
    }, { rootMargin: "-15% 0px -70% 0px", threshold: [0, 0.25, 0.5] });
    sections.forEach((section) => observer.observe(section));
    return () => observer.disconnect();
  }, [stage]);

  const registeredCount = useMemo(() => {
    const registry = services.find((service) => service.kind === "registry");
    return new Set(
      registry?.registered
        ?.filter((instance) => instance.status === "UP")
        .map((instance) => instance.application) ?? [],
    ).size;
  }, [services]);
  const isAdmin = authRoles.includes("ADMIN");

  const updatePractitionerField = (event) => {
    setPractitionerForm((current) => ({ ...current, [event.target.name]: event.target.value }));
  };

  const loadPractitioners = async () => {
    try {
      const result = await authorizedRequest("/api/practitioners");
      setPractitioners(result.data);
      setPractitionerLoaded(true);
      return result;
    } catch (error) {
      setNotice(`Practitioner API error (HTTP ${error.status || "network"}): ${error.message}`);
      throw error;
    }
  };

  const submitPractitioner = async (event) => {
    event.preventDefault();
    setBusy(true);
    setNotice("");
    try {
      const payload = {
        ...practitionerForm,
        consultationFee: Number(practitionerForm.consultationFee),
      };
      const response = await authorizedRequest(editingId ? `/api/practitioners/${editingId}` : "/api/practitioners", {
        method: editingId ? "PUT" : "POST",
        body: JSON.stringify({
          ...payload,
          authUserId: practitionerForm.authUserId ? Number(practitionerForm.authUserId) : null,
        }),
      });
      setNotice(`${editingId ? "Updated" : "Created"} successfully · HTTP ${response.status}`);
      setPractitionerForm({ name: "", specialization: "", consultationFee: "", availabilityStatus: "AVAILABLE", authUserId: "" });
      setEditingId(null);
      await loadPractitioners();
    } catch (error) {
      setNotice(`Request failed${error.status ? ` · HTTP ${error.status}` : ""}: ${error.message}`);
    } finally {
      setBusy(false);
    }
  };

  const editPractitioner = (practitioner) => {
    setEditingId(practitioner.practitionerId);
    setPractitionerForm({
      name: practitioner.name,
      specialization: practitioner.specialization,
      consultationFee: String(practitioner.consultationFee),
      availabilityStatus: practitioner.availabilityStatus,
      authUserId: "",
    });
    document.getElementById("practitioner-form")?.scrollIntoView({ behavior: "smooth", block: "center" });
  };

  const deletePractitioner = async (id) => {
    if (!window.confirm(`Delete practitioner #${id}? This changes the real backend record.`)) return;
    setBusy(true);
    setNotice("");
    try {
      const response = await authorizedRequest(`/api/practitioners/${id}`, { method: "DELETE" });
      setNotice(`Deleted practitioner #${id} · HTTP ${response.status}`);
      await loadPractitioners();
    } catch (error) {
      setNotice(`Delete failed${error.status ? ` · HTTP ${error.status}` : ""}: ${error.message}`);
    } finally {
      setBusy(false);
    }
  };

  const login = async (event) => {
    event.preventDefault();
    setAuthBusy(true);
    setAuthResult(null);
    try {
      const response = await request("/auth/login", {
        method: "POST",
        body: JSON.stringify(authForm),
      });
      const verified = await request("/auth/verify", {
        headers: { Authorization: `Bearer ${response.data.token}` },
      });
      setAuthRoles(verified.data.roles || []);
      setToken(response.data.token);
      setAuthenticatedEmail(authForm.email.trim().toLowerCase());
      setAuthResult({ status: response.status, ok: true, message: `Login successful · token expires in ${response.data.expiresIn} seconds.` });
      setTokenVisible(false);
      setStage("dashboard");
      setActiveNav("overview");
    } catch (error) {
      setAuthResult({ status: error.status || 0, ok: false, message: error.message });
    } finally {
      setAuthBusy(false);
    }
  };

  const register = async (event) => {
    event.preventDefault();
    setAuthBusy(true);
    setAuthResult(null);
    try {
      const response = await request("/auth/register", {
        method: "POST",
        body: JSON.stringify({
          name: registrationName,
          email: authForm.email,
          password: authForm.password,
        }),
      });
      setAuthResult({
        status: response.status,
        ok: true,
        message: `Account registered with the live Auth Service for ${response.data.email}. Sign in to continue.`,
      });
      setAuthForm((current) => ({ ...current, password: "" }));
      setAuthMode("login");
    } catch (error) {
      setAuthResult({ status: error.status || 0, ok: false, message: error.message });
    } finally {
      setAuthBusy(false);
    }
  };

  const startLogin = () => {
    setAuthMode("login");
    setAuthResult(null);
    setStage("auth");
  };

  const logout = () => {
    setToken("");
    setAuthRoles([]);
    setTokenVisible(false);
    setAuthenticatedEmail("");
    setAuthResult(null);
    setStage("welcome");
  };

  const verifyToken = async (candidate = token, label = "Token verification") => {
    setAuthBusy(true);
    try {
      const response = await request("/auth/verify", {
        headers: candidate ? { Authorization: `Bearer ${candidate}` } : {},
      });
      const result = { name: label, status: response.status, passed: response.data?.valid === true, detail: response.data?.valid ? "Token accepted by Auth Service." : "Unexpected verification response." };
      setAuthResult({ status: response.status, ok: result.passed, message: result.detail });
      return result;
    } catch (error) {
      const result = { name: label, status: error.status || 0, passed: error.status === 401, detail: error.message };
      setAuthResult({ status: result.status, ok: false, message: `${label} · HTTP ${result.status}: ${error.message}` });
      return result;
    } finally {
      setAuthBusy(false);
    }
  };

  const copyToken = async () => {
    try {
      await navigator.clipboard.writeText(token);
      setAuthResult({ status: 200, ok: true, message: "JWT copied to clipboard. Treat it as a secret." });
    } catch {
      setAuthResult({ status: 0, ok: false, message: "Clipboard permission unavailable. Select the revealed token to copy." });
    }
  };

  const runSmokeTests = async () => {
    setBusy(true);
    setResults([]);
    const tests = [];
    const run = async (name, action, expectedStatus) => {
      try {
        const response = await action();
        tests.push({ name, status: response.status, passed: response.status === expectedStatus, detail: `Received HTTP ${response.status}; expected ${expectedStatus}.` });
      } catch (error) {
        tests.push({ name, status: error.status || 0, passed: error.status === expectedStatus, detail: error.message });
      }
      setResults([...tests]);
    };

    await run("Gateway health", () => request("/actuator/health"), 200);
    await run("Authenticated token verification", () => authorizedRequest("/auth/verify"), 200);
    await run(
      "Practitioner search role restriction",
      () => authorizedRequest("/api/practitioners"),
      authRoles.some((role) => role === "ADMIN" || role === "PATIENT") ? 200 : 403,
    );
    if (!isAdmin) {
      await run("Admin-only patient listing", () => authorizedRequest("/api/patients"), 403);
    }
    if (!authRoles.includes("PRACTITIONER")) {
      await run("Practitioner self-profile role restriction", () => authorizedRequest("/api/practitioners/me"), 403);
    }
    await run("Missing-token rejection", () => request("/api/patients/me"), 401);
    await run("Invalid-token rejection", () => request("/api/patients/me", {
      headers: { Authorization: "Bearer not-a-valid-signed-jwt" },
    }), 401);

    try {
      if (authRoles.some((role) => role === "ADMIN" || role === "PATIENT")) await loadPractitioners();
    } catch {
      setPractitionerLoaded(false);
    }
    setBusy(false);
  };

  const navItems = [
    { id: "overview", label: "Overview", icon: "⌂" },
    { id: "services", label: "Microservices", icon: "▦" },
    { id: "security", label: "JWT Security", icon: "◈" },
    { id: "gateway", label: "API Gateway", icon: "⇄" },
    { id: "testing", label: "Testing", icon: "✓" },
    { id: "mooc", label: "MOOC Progress", icon: "▤", pending: true },
  ];

  if (stage === "welcome") {
    return <WelcomePage onStart={startLogin} services={services} />;
  }

  if (stage === "auth") {
    return (
      <AuthenticationPage
        mode={authMode}
        setMode={(mode) => { setAuthMode(mode); setAuthResult(null); }}
        authForm={authForm}
        setAuthForm={setAuthForm}
        registrationName={registrationName}
        setRegistrationName={setRegistrationName}
        onLogin={login}
        onRegister={register}
        busy={authBusy}
        result={authResult}
        onBack={() => setStage("welcome")}
        serviceStatus={services.find((service) => service.kind === "auth")?.status || "checking"}
      />
    );
  }

  return (
    <div className="app-shell">
      <aside className="sidebar">
        <a className="brand" href="#overview" onClick={() => setActiveNav("overview")}>
          <span className="brand-mark">H<span>+</span></span>
          <span><strong>HealthConnect</strong><small>CARE, CONNECTED</small></span>
        </a>
        <div className="sidebar-label">DEMONSTRATION</div>
        <div className="demo-mode"><span className="pulse-dot" />Review 2 mode <span className="demo-live">LIVE</span></div>
        <nav className="side-nav" aria-label="Dashboard sections">
          {navItems.map((item) => (
            <a key={item.id} className={activeNav === item.id ? "nav-link active" : "nav-link"} href={`#${item.id}`} onClick={() => setActiveNav(item.id)}>
              <span className="nav-icon">{item.icon}</span><span>{item.label}</span>
              {item.pending && <span className="nav-pending">PENDING</span>}
            </a>
          ))}
        </nav>
        <div className="sidebar-bottom">
          <div className="mini-avatar">HC</div>
          <div><strong>Examiner view</strong><small>Live backend connections</small></div>
          <span className="sidebar-check">●</span>
        </div>
      </aside>

      <main className="main-content">
        <header className="topbar">
          <div className="breadcrumb-line"><span>HealthConnect</span><b>/</b><strong>Review 2 dashboard</strong></div>
          <div className="topbar-right">
            <span className="live-indicator"><i /> Live system check</span>
            <span className="topbar-date">{new Intl.DateTimeFormat("en", { dateStyle: "medium" }).format(new Date())}</span>
            <button className="dashboard-account" onClick={logout} title={`Signed in as ${authenticatedEmail}`}>Sign out</button>
          </div>
        </header>

        <section id="overview" className="page-section hero-section">
          <div className="hero-copy">
            <div className="eyebrow"><span className="eyebrow-line" /> REVIEW 2 · EXAMINER DEMONSTRATION</div>
            <h1>Better care,<br /><span>connected.</span></h1>
            <p>A multi-vendor telemedicine platform bringing patients and practitioners together through secure, service-based healthcare technology.</p>
            <div className="hero-actions">
              <a className="btn btn-primary-soft" href="#services">Explore live services <span>→</span></a>
              <span className="hero-note"><i /> Connected to local backend</span>
            </div>
          </div>
          <div className="hero-illustration" aria-label="Healthcare connection illustration">
            <div className="orbit orbit-one" /><div className="orbit orbit-two" />
            <div className="hero-cross">+</div>
            <div className="float-card float-card-top"><span className="float-icon">⌁</span><span><b>Care, in sync</b><small>Connected services</small></span><i /></div>
            <div className="doctor-art">
              <div className="doctor-hair" /><div className="doctor-head"><span className="eye left" /><span className="eye right" /><span className="smile" /></div>
              <div className="doctor-neck" /><div className="doctor-coat"><div className="coat-neck" /><div className="coat-pocket">+</div></div>
              <div className="doctor-steth"><i /><span /></div>
            </div>
            <div className="float-card float-card-bottom"><span className="float-icon blue">✓</span><span><b>Secure by design</b><small>JWT authentication</small></span></div>
            <div className="hero-sparkle sparkle-a">✳</div><div className="hero-sparkle sparkle-b">✳</div>
          </div>
        </section>

        <section className="page-section metrics-row" aria-label="System summary">
          <div className="metric-card"><div className="metric-icon metric-blue">⌘</div><div className="metric-caption">REGISTERED SERVICES</div><div className="metric-value">{registeredCount}<span> / 6</span></div><div className="metric-foot"><span className="tiny-green-dot" />From live Eureka registry</div></div>
          <div className="metric-card"><div className="metric-icon metric-mint">♙</div><div className="metric-caption">PRACTITIONERS</div><div className="metric-value">{practitionerLoaded ? practitioners.length : "—"}</div><div className="metric-foot">Live record count · names shown below</div></div>
          <div className="metric-card"><div className="metric-icon metric-lilac">♡</div><div className="metric-caption">PATIENT RECORDS</div><div className="metric-value metric-word">Private</div><div className="metric-foot">Only authorized accounts can access patient data</div></div>
          <div className="metric-card"><div className="metric-icon metric-amber">◈</div><div className="metric-caption">JWT SECURITY</div><div className="metric-value metric-word">Enabled</div><div className="metric-foot"><span className="tiny-green-dot" />Live Auth API · port 8086</div></div>
        </section>

        <section className="page-section" aria-labelledby="services-heading">
          <SectionTitle eyebrow="SYSTEM HEALTH" title="Services at a glance" detail="Status is checked against the running APIs and Eureka registry." action={<button className="btn btn-outline-secondary btn-sm refresh-btn" onClick={refreshServices}>↻ Refresh status</button>} />
          <div className="service-grid">
            {services.map((service) => {
              const status = service.kind === "auth" && service.status === "up" && service.application === "AUTH-SERVICE" ? "up" : service.status;
              const registeredStatus = services.find((item) => item.kind === "registry")?.registered
                ?.find((instance) => instance.application === service.application)?.status;
              return (
                <article className="service-card" key={service.kind}>
                  <div className={`service-icon service-icon-${service.kind}`}>{service.kind === "registry" ? "◎" : service.kind === "patient" ? "♡" : service.kind === "practitioner" ? "✚" : service.kind === "gateway" ? "⇄" : "⌑"}</div>
                  <div className="service-head"><span className="service-kind">{service.application}</span><StatusPill status={status} /></div>
                  <h3>{service.name}</h3>
                  <div className="service-meta"><span>PORT</span><strong>{service.port}</strong>{registeredStatus && <span className={`registry-chip ${registeredStatus === "UP" ? "registry-up" : "registry-down"}`}>EUREKA {registeredStatus}</span>}</div>
                </article>
              );
            })}
          </div>
        </section>

        <section id="services" className="page-section anchor-section">
          <SectionTitle eyebrow="RUBRIC 02 · MICROSERVICES" title="Live service implementation" detail="Service registration comes directly from Eureka. REST requests are routed through the secured API Gateway." />
          <div className="registry-panel panel-card">
            <div className="panel-heading"><div><span className="panel-icon">◎</span><div><h3>Eureka service registry</h3><p>GET /eureka/apps · live response</p></div></div><StatusPill status={services.find((service) => service.kind === "registry")?.status} /></div>
            <div className="registry-list">
              {(services.find((service) => service.kind === "registry")?.registered || []).map((instance, index) => (
                <div className="registry-row" key={`${instance.application}-${index}`}>
                  <span className="registry-service-icon">{instance.application === "AUTH-SERVICE" ? "⌑" : instance.application === "PATIENT-SERVICE" ? "♡" : "✚"}</span>
                  <span className="registry-service-name"><b>{instance.application}</b><small>{instance.host}</small></span>
                  <span className="registry-port">:{instance.port}</span>
                  <span className={`registry-state ${instance.status === "UP" ? "text-success" : "text-danger"}`}><i />{instance.status}</span>
                </div>
              ))}
              {registeredCount === 0 && <div className="registry-empty">No registered service instances were returned by Eureka.</div>}
            </div>
          </div>

          <div className="section-split-heading"><div><div className="eyebrow">PRACTITIONER MANAGEMENT</div><h3>Doctor directory</h3><p>Directory access is role-protected; profile management is restricted to administrators.</p></div><button className="btn btn-light-blue btn-sm" disabled={!isAdmin && !authRoles.includes("PATIENT")} onClick={() => loadPractitioners().catch(() => {})}>↻ Refresh records</button></div>
          <div className="crud-layout">
            <form id="practitioner-form" className="panel-card practitioner-form" onSubmit={submitPractitioner}>
              <div className="form-panel-title"><span className="form-title-icon">✚</span><div><h3>{editingId ? `Edit practitioner #${editingId}` : "Add practitioner"}</h3><small>Admin access · API Gateway :8080</small></div></div>
              {!isAdmin && <div className="inline-notice">Only an ADMIN account can create or manage practitioner profiles.</div>}
              <label className="form-label" htmlFor="doctor-name">Full name</label>
              <input id="doctor-name" className="form-control" name="name" value={practitionerForm.name} onChange={updatePractitionerField} placeholder="e.g. Dr. Taylor Morgan" required disabled={!isAdmin} />
              <label className="form-label" htmlFor="doctor-specialization">Specialization</label>
              <input id="doctor-specialization" className="form-control" name="specialization" value={practitionerForm.specialization} onChange={updatePractitionerField} placeholder="e.g. Cardiology" required disabled={!isAdmin} />
              <div className="form-row">
                <div><label className="form-label" htmlFor="doctor-fee">Consultation fee</label><div className="input-group"><span className="input-group-text">$</span><input id="doctor-fee" className="form-control" name="consultationFee" type="number" min="0" step="0.01" value={practitionerForm.consultationFee} onChange={updatePractitionerField} placeholder="0.00" required disabled={!isAdmin} /></div></div>
                <div><label className="form-label" htmlFor="doctor-status">Availability</label><select id="doctor-status" className="form-select" name="availabilityStatus" value={practitionerForm.availabilityStatus} onChange={updatePractitionerField} disabled={!isAdmin}><option>AVAILABLE</option><option>UNAVAILABLE</option></select></div>
              </div>
              {isAdmin && <><label className="form-label" htmlFor="doctor-auth-user-id">Linked Auth user ID</label><input id="doctor-auth-user-id" className="form-control" name="authUserId" type="number" min="1" value={practitionerForm.authUserId} onChange={updatePractitionerField} placeholder="Provision the practitioner account first" required={!editingId} /></>}
              <div className="form-actions"><button className="btn btn-primary" type="submit" disabled={busy || !isAdmin}>{busy ? "Sending…" : editingId ? "Save changes" : "Create practitioner"}</button>{editingId && isAdmin && <button className="btn btn-link cancel-edit" type="button" onClick={() => { setEditingId(null); setPractitionerForm({ name: "", specialization: "", consultationFee: "", availabilityStatus: "AVAILABLE", authUserId: "" }); }}>Cancel</button>}</div>
              {notice && <div className={`inline-notice ${notice.includes("failed") || notice.includes("error") ? "notice-error" : ""}`}>{notice}</div>}
            </form>

            <div className="panel-card table-panel">
              <div className="table-heading"><div><h3>Practitioner records</h3><p>Live API response · {practitioners.length} records</p></div><span className="table-lock">LIVE DATA</span></div>
              {practitionerLoaded && practitioners.length > 0 ? (
                <div className="table-responsive">
                  <table className="table align-middle practitioner-table">
                    <thead><tr><th>PRACTITIONER</th><th>SPECIALTY</th><th>FEE</th><th>STATUS</th><th>ACTIONS</th></tr></thead>
                    <tbody>{practitioners.map((practitioner) => (
                      <tr key={practitioner.practitionerId}>
                        <td><div className="doctor-cell"><span className="doctor-avatar">{practitioner.name?.replace(/^Dr\.?\s*/i, "").split(/\s+/).map((part) => part[0]).slice(0, 2).join("")}</span><span><b>{practitioner.name}</b><small>ID #{practitioner.practitionerId}</small></span></div></td>
                        <td>{practitioner.specialization}</td>
                        <td className="fee-cell">${Number(practitioner.consultationFee).toFixed(2)}</td>
                        <td><span className={`availability ${practitioner.availabilityStatus === "AVAILABLE" ? "available" : "unavailable"}`}><i />{practitioner.availabilityStatus}</span></td>
                        <td>{isAdmin && <div className="table-actions"><button title="Edit practitioner" onClick={() => editPractitioner(practitioner)}>✎</button><button title="Delete practitioner" onClick={() => deletePractitioner(practitioner.practitionerId)} disabled={busy}>×</button></div>}</td>
                      </tr>
                    ))}</tbody>
                  </table>
                </div>
              ) : (
                <div className="empty-table"><span>♙</span><b>{practitionerLoaded ? "No practitioners found" : "Loading live records…"}</b><small>{practitionerLoaded ? "Create a practitioner using the form." : "Waiting for the Practitioner API response."}</small></div>
              )}
              <div className="response-footer"><span><i /> Live backend response</span><code>GET /api/practitioners · HTTP {practitionerLoaded ? "200" : "—"}</code></div>
            </div>
          </div>
        </section>

        <section id="security" className="page-section anchor-section">
          <SectionTitle eyebrow="RUBRIC 03 · SECURITY" title="JWT authentication" detail="Log in against the live Auth Service. Tokens stay in memory and are hidden by default." action={<span className="secure-tag">⌑ JWT ENABLED</span>} />
          <div className="security-layout">
            <div className="panel-card login-panel session-panel">
              <div className="form-panel-title"><span className="form-title-icon lock-icon">⌑</span><div><h3>Authenticated session</h3><small>POST /auth/login · Auth Service :8086</small></div></div>
              <div className="session-user"><span>{authenticatedEmail.slice(0, 1).toUpperCase() || "U"}</span><div><b>{authenticatedEmail || "Signed-in user"}</b><small>Authenticated with the live Auth Service</small></div></div>
              <div className="session-status"><i /> JWT issued for this session. Use the protected endpoint to verify it.</div>
              <button className="btn btn-light-blue w-100 account-action" onClick={() => { setAuthMode("register"); setAuthResult(null); setStage("auth"); }}>Register another account <span>↗</span></button>
              <div className="privacy-hint"><span>⌑</span>This dashboard keeps the token in memory only. Signing out clears it.</div>
            </div>

            <div className="security-right">
              <div className="panel-card token-panel">
                <div className="token-heading"><div><span className="token-symbol">◈</span><div><h3>Signed access token</h3><p>{token ? "Issued by Auth Service · JWT" : "Sign in to generate a live token"}</p></div></div>{token && <span className="token-valid"><i /> ISSUED</span>}</div>
                <div className={`token-box ${token ? "" : "token-empty"}`}>{token ? (tokenVisible ? token : `${token.slice(0, 26)}••••••••••••••••••••${token.slice(-16)}`) : "eyJhbGciOi…  Token appears here after login"}</div>
                <div className="token-actions"><button className="btn btn-sm btn-light-blue" disabled={!token} onClick={() => setTokenVisible(!tokenVisible)}>{tokenVisible ? "Hide token" : "Reveal token"}</button><button className="btn btn-sm btn-outline-secondary" disabled={!token} onClick={copyToken}>Copy token</button></div>
              </div>
              <div className="panel-card verify-panel">
                <div className="verify-header"><div><h3>Protected endpoint verification</h3><p>GET /auth/verify · sends Bearer token</p></div><span className="verify-lock">⌑</span></div>
                <div className="verify-endpoint"><span className="method-chip">GET</span><code>/auth/verify</code><span>Auth :8086</span></div>
                <button className="btn btn-verify" disabled={!token || authBusy} onClick={() => verifyToken()}>{authBusy ? "Verifying…" : "Verify current token"} <span>→</span></button>
                <div className="security-test-buttons"><button disabled={authBusy} onClick={() => verifyToken("not-a-valid-signed-jwt", "Invalid token test")}>Test invalid token <span>401 expected</span></button><button disabled={authBusy} onClick={() => verifyToken("", "Missing token test")}>Test missing token <span>401 expected</span></button></div>
                <div className="expiry-note"><span>◷</span><span><b>Expired token test</b> — PENDING. Live Auth uses a 1-hour expiry; this dashboard will not fabricate an expired token.</span></div>
              </div>
            </div>
          </div>
        </section>

        <section id="gateway" className="page-section anchor-section">
          <SectionTitle eyebrow="RUBRIC 04 · ROUTING" title="API Gateway" detail="Frontend API requests are proxied through the JWT-protected Gateway on port 8080." />
          <div className="route-grid">
            {[
              ["/auth/**", "AUTH-SERVICE"],
              ["/api/patients/**", "PATIENT-SERVICE"],
              ["/api/practitioners/**", "PRACTITIONER-SERVICE"],
              ["/api/appointments/**", "APPOINTMENT-SERVICE"],
              ["/api/prescriptions/**", "PRESCRIPTION-SERVICE"],
              ["/_health/**", "Service health aliases"],
            ].map(([path, target]) => <div className="route-row" key={path}><code>{path}</code><span>lb://{target}</span></div>)}
          </div>
        </section>

        <section id="testing" className="page-section anchor-section">
          <SectionTitle eyebrow="RUBRIC 05 · VALIDATION" title="Live API smoke tests" detail="Run role-aware checks for gateway health, authorized routing and denied/missing/invalid authentication without modifying records." action={<button className="btn btn-primary run-tests-btn" onClick={runSmokeTests} disabled={busy}>{busy ? "Running tests…" : "▶ Run live smoke tests"}</button>} />
          <div className="testing-summary">
            <div className="test-summary-card"><span>SUITE</span><b>{results.length ? "Live API smoke test" : "Ready to run"}</b><small>Gateway-routed requests</small></div>
            <div className="test-summary-card"><span>RESULTS</span><b>{results.filter((result) => result.passed === true).length} <small>passed</small> · {results.filter((result) => result.passed === false).length} <small>failed</small></b><small>{results.filter((result) => result.passed === null).length} pending</small></div>
            <div className="test-summary-card"><span>LAST EXECUTION</span><b>{results.length ? "Completed" : "Not run"}</b><small>{results.length ? "Fresh results shown below" : "Run the suite to fetch actual results"}</small></div>
          </div>
          <div className="panel-card test-results-panel">
            <div className="table-heading"><div><h3>Test execution results</h3><p>HTTP statuses are captured from actual API responses.</p></div><span className="actual-chip">NO SIMULATED SUCCESS</span></div>
            {results.length ? <div className="test-result-list">{results.map((result, index) => (
              <div className="test-result-row" key={`${result.name}-${index}`}>
                <span className={`test-result-icon ${result.passed === true ? "test-pass" : result.passed === false ? "test-fail" : "test-pending"}`}>{result.passed === true ? "✓" : result.passed === false ? "!" : "…"}</span>
                <span className="test-result-name"><b>{result.name}</b><small>{result.detail}</small></span>
                <span className="test-http">{result.status ? `HTTP ${result.status}` : "PENDING"}</span>
                <span className={`test-result-label ${result.passed === true ? "label-pass" : result.passed === false ? "label-fail" : "label-pending"}`}>{result.passed === true ? "PASS" : result.passed === false ? "FAIL" : "PENDING"}</span>
              </div>
            ))}</div> : <div className="test-placeholder"><span>✓</span><b>Ready for a live run</b><small>The suite checks protected Gateway routes, role restrictions, and missing or invalid token responses without creating or changing records.</small></div>}
          </div>
          <div className="coverage-note"><span>ⓘ</span>These are live API smoke tests; JUnit and MockMvc results are run separately through Maven.</div>
        </section>

        <section id="mooc" className="page-section anchor-section">
          <SectionTitle eyebrow="RUBRIC 06 · LEARNING EVIDENCE" title="MOOC course progress" detail="Certificate and completion evidence must come from the student." />
          <div className="pending-feature mooc-pending"><div className="mooc-placeholder-icon">▤</div><div><span className="pending-badge neutral-pending">NOT PROVIDED</span><h3>Course details awaiting evidence</h3><p>No course name, completion percentage, certificate, or proof link has been provided. This section will remain unclaimed until genuine evidence is added.</p><div className="mooc-fields"><span>COURSE <b>Not provided</b></span><span>COMPLETION <b>Not provided</b></span><span>CERTIFICATE <b>Not provided</b></span></div></div></div>
        </section>

        <footer className="page-footer"><div className="footer-brand"><span className="brand-mark mini-brand">H<span>+</span></span><b>HealthConnect</b><span>Review 2 demonstration</span></div><span>Built for connected care · Java 21 · Spring Boot · React</span><a href="#overview">Back to top ↑</a></footer>
      </main>
    </div>
  );
}

function App() {
  const isReviewRoute = window.location.pathname.replace(/\/+$/, "") === "/internal/system";
  return isReviewRoute ? <Review2Dashboard /> : <PublicPortal />;
}

export default App;


