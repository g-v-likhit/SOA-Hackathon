import SmartRecommendation from "./SmartRecommendation";
import { useCallback, useEffect, useMemo, useState } from "react";
import "./public-portal.css";
import "./portal-polish.css";

const EMPTY_PATIENT = {
  name: "",
  email: "",
  password: "",
  medicalHistorySummary: "",
};

async function apiRequest(path, options = {}) {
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
    throw Object.assign(new Error("Your request could not be completed."), {
      status: response.status,
    });
  }
  return { status: response.status, data };
}

function apiRequestWithToken(token, path, options = {}) {
  return apiRequest(path, {
    ...options,
    headers: {
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...options.headers,
    },
  });
}

function normalizeRoles(value) {
  const roles = Array.isArray(value) ? value : value ? [value] : [];
  return roles.map((role) => String(role).replace(/^ROLE_/, "").toUpperCase());
}

function formatAvailability(value) {
  const status = String(value || "").toUpperCase();
  if (status === "AVAILABLE") return "Available";
  if (status === "UNAVAILABLE") return "Unavailable";
  return "Availability not listed";
}

function formatAppointmentStatus(value) {
  const words = String(value || "").toLowerCase().split(/[_\s]+/);
  const formatted = words.map((word) => word ? `${word[0].toUpperCase()}${word.slice(1)}` : "").join(" ");
  return formatted || "Status unavailable";
}

function Logo({ onClick }) {
  return (
    <a className="hc-logo" href="#home" onClick={onClick}>
      <span className="hc-logo-mark">H<span>+</span></span>
      <span className="hc-logo-name">Health<span>Connect</span><small>CARE, CONNECTED</small></span>
    </a>
  );
}

function SiteHeader({ onNavigate, onAuth, active = "Home", user, onSignOut }) {
  const items = ["Home", "Find Doctors", "My Appointments", "About Us"];
  return (
    <header className="site-header">
      <Logo onClick={() => onNavigate("Home")} />
      <nav className="public-nav" aria-label="Main navigation">
        {items.map((item) => (
          <a
            href={`#${item.toLowerCase().replaceAll(" ", "-")}`}
            className={active === item ? "selected" : ""}
            key={item}
            onClick={(event) => {
              event.preventDefault();
              onNavigate(item);
            }}
          >
            {item}
          </a>
        ))}
      </nav>
      <div className="header-actions">
        {user ? (
          <>
            <span className="signed-in-chip">{user.name || user.email}</span>
            <button className="site-button site-button-outline header-account" onClick={onSignOut}>Sign out</button>
          </>
        ) : (
          <>
            <button className="site-login-link" onClick={() => onAuth("login")}>Log in</button>
            <button className="site-button site-button-primary header-register" onClick={() => onAuth("register")}>Register</button>
          </>
        )}
      </div>
    </header>
  );
}

function Footer({ onNavigate, onAuth }) {
  return (
    <footer className="site-footer" id="contact">
      <div className="site-footer-main">
        <div className="footer-about">
          <Logo onClick={() => onNavigate("Home")} />
          <p>Thoughtful care, made easier to find. HealthConnect brings patients and independent practitioners together.</p>
        </div>
        <div className="footer-column"><b>Explore</b><button onClick={() => onNavigate("Find Doctors")}>Find doctors</button><button onClick={() => onNavigate("About Us")}>About HealthConnect</button></div>
        <div className="footer-column"><b>Your account</b><button onClick={() => onAuth("login")}>Patient sign in</button><button onClick={() => onAuth("register")}>Create a patient account</button></div>
        <div className="footer-column"><b>Contact</b><span>Questions about care?</span><span>Contact your healthcare provider for assistance.</span></div>
      </div>
      <div className="site-footer-bottom"><span>© {new Date().getFullYear()} HealthConnect</span><span>Healthcare for people, connected with care.</span></div>
    </footer>
  );
}

function ServiceNotice({ children, tone = "info" }) {
  if (!children) return null;
  return <div className={`service-notice notice-${tone}`} role="status">{children}</div>;
}

function DoctorCard({ doctor, onSelect }) {
  const initials = (doctor.name || "Doctor").replace(/^Dr\.?\s*/i, "").split(/\s+/).map((part) => part[0]).slice(0, 2).join("");
  const available = doctor.availabilityStatus?.toUpperCase() === "AVAILABLE";
  return (
    <article className="doctor-card">
      <div className="doctor-card-art">
        <span className="doctor-avatar">{initials}</span>
        <span className={`doctor-availability ${available ? "is-available" : "is-unavailable"}`}><i />{formatAvailability(doctor.availabilityStatus)}</span>
      </div>
      <div className="doctor-card-body">
        <span className="doctor-specialty">{doctor.specialization || "General practice"}</span>
        <h3>{doctor.name}</h3>
        <div className="doctor-card-bottom">
          <span><small>CONSULTATION</small><b>${Number(doctor.consultationFee).toFixed(2)}</b></span>
          <button onClick={() => onSelect(doctor)} aria-label={`View ${doctor.name}`}>View profile <span>→</span></button>
        </div>
      </div>
    </article>
  );
}

function PublicHome({ doctors, loadingDoctors, doctorsError, onNavigate, onAuth }) {
  const specializations = [...new Set(doctors.map((doctor) => doctor.specialization).filter(Boolean))].slice(0, 6);
  return (
    <>
      <section id="home" className="public-hero">
        <div className="public-hero-copy">
          <span className="public-eyebrow"><i /> CARE THAT MEETS YOU WHERE YOU ARE</span>
          <h1>Feel better about<br />finding <em>care.</em></h1>
          <p>Discover independent healthcare practitioners and explore the care options available to you, all in one welcoming place.</p>
          <div className="public-hero-actions">
            <button className="site-button site-button-primary hero-cta" onClick={() => onNavigate("Find Doctors")}>Find a doctor <span>→</span></button>
            <button className="hero-secondary" onClick={() => onNavigate("Find Doctors")}><span className="play-mark">→</span> Book an appointment</button>
          </div>
          <div className="hero-trust"><span className="float-connect-icon">⌕</span><span><b>Care starts with a connection</b><small>Explore practitioner profiles and availability</small></span></div>
        </div>
        <div className="public-hero-visual" aria-label="Healthcare illustration">
          <div className="hero-visual-wash" />
          <div className="hero-visual-circle circle-large" /><div className="hero-visual-circle circle-small" />
          <div className="hero-medical-cross">+</div><div className="hero-visual-spark">✳</div>
          <div className="hero-person">
            <div className="person-hair" /><div className="person-face"><i /><i /><b /></div><div className="person-neck" />
            <div className="person-coat"><span>+</span><i /></div><div className="person-steth"><i /></div>
          </div>
          <div className="hero-float-card float-care"><span className="float-care-icon">♡</span><span><b>Care, your way</b><small>Find a practitioner</small></span></div>
          <div className="hero-float-card float-connect"><span className="float-connect-icon">✓</span><span><b>Connected care</b><small>Profiles at a glance</small></span></div>
        </div>
        <div className="hero-bottom-note"><span>01</span> FIND CARE THAT FITS <i /> <span>02</span> CONNECT WITH A PRACTITIONER <i /> <span>03</span> TAKE YOUR NEXT STEP</div>
      </section>

      <section id="find-doctors" className="public-section specialties-section">
        <div className="public-section-heading">
          <div><span className="public-eyebrow">YOUR HEALTH, YOUR CHOICE</span><h2>Explore specialties</h2><p>Start with a specialty or browse available practitioner profiles.</p></div>
          <button className="text-arrow" onClick={() => onNavigate("Find Doctors")}>Browse practitioners <span>→</span></button>
        </div>
        <div className="specialty-grid">
          {(specializations.length ? specializations : ["Cardiology", "Family Medicine", "Dermatology", "Neurology", "Pediatrics", "Mental Wellness"]).map((specialty, index) => {
            const count = doctors.filter((doctor) => doctor.specialization === specialty).length;
            return (
              <button className="specialty-card" key={specialty} onClick={() => onNavigate("Find Doctors", specialty)}>
                <span className={`specialty-icon specialty-icon-${index % 6}`}>{["♡", "⌖", "✧", "◉", "✚", "☼"][index % 6]}</span>
                <span><b>{specialty}</b><small>{count ? `${count} ${count === 1 ? "practitioner" : "practitioners"}` : "Explore practitioners"}</small></span>
                <i>↗</i>
              </button>
            );
          })}
        </div>
        <ServiceNotice tone={doctorsError ? "error" : "info"}>
          {doctorsError ? "We couldn't load practitioner profiles. Please try again later." : loadingDoctors ? "Loading available care options…" : "Browse common areas of care. Provider profiles appear when they are available."}
        </ServiceNotice>
      </section>

      <section id="about-us" className="public-section how-section">
        <div className="how-intro"><span className="public-eyebrow">A MORE HUMAN WAY TO FIND CARE</span><h2>Good care begins<br />with a <em>clear next step.</em></h2><p>HealthConnect makes it simpler to explore independent practitioner profiles and understand what is currently available.</p><button className="text-arrow" onClick={() => onNavigate("Find Doctors")}>Meet our practitioners <span>→</span></button></div>
        <div className="how-steps">
          <article><span className="step-number">01</span><span className="step-icon">⌕</span><h3>Explore your options</h3><p>Browse real practitioner profiles by specialty and see the consultation fee and current availability.</p></article>
          <article><span className="step-number">02</span><span className="step-icon">♙</span><h3>Create your account</h3><p>Create a patient account to manage your profile and keep your care information together.</p></article>
          <article><span className="step-number">03</span><span className="step-icon">♡</span><h3>Plan your next visit</h3><p>Request a visit with an available practitioner and keep track of your appointments in your account.</p></article>
        </div>
      </section>

      <section className="public-cta">
        <div><span className="public-eyebrow">A BETTER WAY TO CONNECT</span><h2>Your next care connection<br />starts right here.</h2><p>Explore available practitioners and request an appointment from your account.</p></div>
        <button className="site-button site-button-white" onClick={() => onNavigate("Find Doctors")}>Find a doctor <span>→</span></button>
        <div className="cta-decoration">+</div>
      </section>
      <Footer onNavigate={onNavigate} onAuth={onAuth} />
      {doctors.length > 0 && <div className="home-live-preview" aria-live="polite">{doctors.length} practitioner {doctors.length === 1 ? "profile" : "profiles"} available to browse.</div>}
    </>
  );
}

function FindDoctors({ doctors, loading, error, specialization, setSpecialization, search, setSearch, onSelectDoctor, onRetry, requiresSignIn, onSignIn }) {
  const choices = [...new Set(doctors.map((doctor) => doctor.specialization).filter(Boolean))].sort();
  const filtered = doctors.filter((doctor) =>
    (!specialization || doctor.specialization === specialization)
    && (!search || `${doctor.name} ${doctor.specialization}`.toLowerCase().includes(search.toLowerCase())));
  return (
    <main className="portal-content doctors-page" id="find-doctors">
      <div className="page-intro"><span className="public-eyebrow">HEALTHCONNECT PRACTITIONERS</span><h1>Find care that feels <em>right.</em></h1><p>Browse available practitioners, review their fees and check current availability.</p></div>
      <div className="doctor-filters">
        <label className="search-label" htmlFor="doctor-search">Search doctors</label>
        <input id="doctor-search" className="form-control doctor-search-input" value={search} onChange={(event) => setSearch(event.target.value)} placeholder="Name or specialty" />
        <label htmlFor="specialty-filter">Filter by specialty</label>
        <select id="specialty-filter" className="form-select" value={specialization} onChange={(event) => setSpecialization(event.target.value)}><option value="">All specialties</option>{choices.map((choice) => <option key={choice}>{choice}</option>)}</select>
        <span>{loading ? "Loading profiles…" : `${filtered.length} ${filtered.length === 1 ? "practitioner" : "practitioners"}`}</span>
      </div>
      {requiresSignIn && <ServiceNotice>Sign in with your patient account to browse practitioner profiles.</ServiceNotice>}
      {requiresSignIn && <button className="site-button site-button-primary" onClick={onSignIn}>Sign in to find a doctor</button>}
      {error && <ServiceNotice tone="error">{error} <button className="notice-retry" onClick={onRetry}>Try again</button></ServiceNotice>}
      {requiresSignIn ? <div className="directory-empty"><span>⌕</span><b>Sign in to browse care options</b><small>Available practitioner profiles will appear here after you sign in.</small></div>
        : loading ? <div className="directory-empty"><span className="directory-spinner" /><b>Loading practitioner profiles</b><small>Looking for available practitioners…</small></div>
        : filtered.length ? <div className="doctor-directory">{filtered.map((doctor) => <DoctorCard doctor={doctor} onSelect={onSelectDoctor} key={doctor.practitionerId} />)}</div>
          : <div className="directory-empty"><span>⌕</span><b>{error ? "Directory unavailable" : "No practitioners found"}</b><small>{error ? "We couldn't find available profiles. Please try again later." : specialization ? "Try another specialty or view all practitioners." : "Practitioner profiles will appear here when available."}</small></div>}
      <div className="directory-disclaimer">Practitioner information and availability may change. Sign in with your patient account to request an appointment.</div>
    </main>
  );
}

function DoctorProfileModal({ doctor, onClose, onBook }) {
  if (!doctor) return null;
  const available = doctor.availabilityStatus?.toUpperCase() === "AVAILABLE";
  return (
    <div className="modal-backdrop-custom" role="presentation" onClick={onClose}>
      <section className="doctor-modal" role="dialog" aria-modal="true" aria-labelledby="doctor-modal-title" onClick={(event) => event.stopPropagation()}>
        <button className="modal-close" onClick={onClose} aria-label="Close profile">×</button>
        <span className="doctor-avatar modal-doctor-avatar">{doctor.name?.replace(/^Dr\.?\s*/i, "").split(/\s+/).map((part) => part[0]).slice(0, 2).join("")}</span>
        <span className="doctor-specialty">{doctor.specialization}</span><h2 id="doctor-modal-title">{doctor.name}</h2>
        <div className="modal-detail-row"><span>Consultation fee</span><b>${Number(doctor.consultationFee).toFixed(2)}</b></div>
        <div className="modal-detail-row"><span>Availability</span><b className={doctor.availabilityStatus?.toUpperCase() === "AVAILABLE" ? "modal-available" : ""}>{formatAvailability(doctor.availabilityStatus)}</b></div>
        <div className="profile-pending-note"><b>Appointment request</b><span>Choose a time to request an appointment. We'll confirm whether the time is available.</span></div>
        <button className="site-button site-button-primary modal-book" onClick={onBook} disabled={!available}>Request an appointment</button>
      </section>
    </div>
  );
}

function AppointmentBookingModal({ doctor, patientId, token, onClose, onBooked }) {
  const [appointmentTime, setAppointmentTime] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [confirmation, setConfirmation] = useState(null);
  const minimumTime = new Date(Date.now() - new Date().getTimezoneOffset() * 60000).toISOString().slice(0, 16);

  if (!doctor) return null;

  const submit = async (event) => {
    event.preventDefault();
    setBusy(true);
    setError("");
    try {
      if (!patientId) throw new Error("Your patient profile could not be loaded. Please try again later.");
      const response = await apiRequestWithToken(token, "/api/appointments", {
        method: "POST",
        body: JSON.stringify({
          patientId,
          practitionerId: doctor.practitionerId,
          appointmentTime,
        }),
      });
      setConfirmation(response.data);
      onBooked(response.data);
    } catch (requestError) {
      setError(requestError.status === 409
        ? "That time is no longer available. Please choose another time."
        : "We couldn't send your appointment request. Please try again later.");
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="modal-backdrop-custom" role="presentation" onClick={onClose}>
      <section className="doctor-modal booking-modal" role="dialog" aria-modal="true" aria-labelledby="booking-title" onClick={(event) => event.stopPropagation()}>
        <button className="modal-close" onClick={onClose} aria-label="Close booking">×</button>
        {confirmation ? (
          <>
            <span className="booking-success-mark">✓</span>
            <h2 id="booking-title">Request received</h2>
            <p className="booking-confirmation">Appointment #{confirmation.appointmentId} is {String(confirmation.appointmentStatus || "submitted").toLowerCase()} with {doctor.name}.</p>
            <button className="site-button site-button-primary modal-book" onClick={onClose}>Done</button>
          </>
        ) : (
          <>
            <span className="doctor-specialty">APPOINTMENT REQUEST</span>
            <h2 id="booking-title">Request a visit with {doctor.name}</h2>
            <p className="booking-confirmation">Select a future date and time. Your request is confirmed only when HealthConnect accepts it.</p>
            <form onSubmit={submit} className="booking-form">
              <label htmlFor="appointment-time">Date and time</label>
              <input id="appointment-time" className="form-control" type="datetime-local" min={minimumTime} value={appointmentTime} onChange={(event) => setAppointmentTime(event.target.value)} required />
              {error && <ServiceNotice tone="error">{error}</ServiceNotice>}
              <button className="site-button site-button-primary modal-book" disabled={busy || !appointmentTime}>{busy ? "Submitting…" : "Submit appointment request"}</button>
            </form>
          </>
        )}
      </section>
    </div>
  );
}

function AuthPage({ mode, setMode, form, setForm, onSubmit, busy, error, result, onBack }) {
  const registering = mode === "register";
  return (
    <main className="account-page">
      <div className="account-top"><Logo onClick={onBack} /><button className="auth-back-link" onClick={onBack}>← Back to HealthConnect</button></div>
      <div className="account-layout">
        <section className="account-welcome"><span className="public-eyebrow">HEALTHCONNECT ACCOUNT</span><h1>{registering ? <>Care begins<br />with a <em>connection.</em></> : <>Welcome<br /><em>back.</em></>}</h1><p>{registering ? "Create a patient account to manage your appointments and connect with available practitioners." : "Sign in to your HealthConnect account to continue to your care portal."}</p><div className="account-trust"><span>⌑</span><span><b>Private, secure access</b><small>Your account protects your personal care information.</small></span></div></section>
        <section className="account-card">
          <div className="account-card-head"><span className="account-shield">⌑</span><div><h2>{registering ? "Create a patient account" : "Sign in to HealthConnect"}</h2><p>{registering ? "Patient accounts are available here. Practitioner accounts are arranged through HealthConnect." : "Your account takes you to the right care dashboard."}</p></div></div>
          <form onSubmit={onSubmit} className="account-form">
            {registering && <>
              <label htmlFor="account-name">Full name</label>
              <input id="account-name" autoComplete="name" className="form-control" value={form.name} onChange={(event) => setForm({ ...form, name: event.target.value })} placeholder="Your full name" required />
            </>}
            <label htmlFor="account-email">Email address</label>
            <input id="account-email" className="form-control" type="email" autoComplete="username" value={form.email} onChange={(event) => setForm({ ...form, email: event.target.value })} placeholder="you@example.com" required />
            <label htmlFor="account-password">Password</label>
            <input id="account-password" className="form-control" type="password" autoComplete={registering ? "new-password" : "current-password"} minLength={registering ? 8 : undefined} value={form.password} onChange={(event) => setForm({ ...form, password: event.target.value })} required placeholder={registering ? "At least 8 characters" : "Your password"} />
            {registering && <><label htmlFor="patient-history">Medical history summary <span className="optional-label">Optional</span></label><textarea id="patient-history" className="form-control" rows="2" value={form.medicalHistorySummary} onChange={(event) => setForm({ ...form, medicalHistorySummary: event.target.value })} placeholder="Optional summary to include in your patient profile" /></>}
            {error && <ServiceNotice tone="error">{error}</ServiceNotice>}
            {result && <ServiceNotice tone="success">{result}</ServiceNotice>}
            <button className="site-button site-button-primary account-submit" disabled={busy}>{busy ? registering ? "Creating your account…" : "Signing in…" : registering ? "Create your account" : "Sign in"} <span>→</span></button>
          </form>
          <div className="account-switch">{registering ? "Already have an account?" : "New to HealthConnect?"} <button onClick={() => { setMode(registering ? "login" : "register"); }}>{registering ? "Sign in" : "Create an account"}</button></div>
          <div className="role-boundary-note">Your health information is protected and available only to you and authorized care providers.</div>
        </section>
      </div>
    </main>
  );
}

function formatAppointmentTime(value) {
  if (!value) return "Time not provided";
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString([], { dateStyle: "medium", timeStyle: "short" });
}

function PatientDashboard({ token, user, profile, doctors, loadingDoctors, doctorError, onSearch, onSelectDoctor, selectedDoctor, onCloseDoctor, onSignOut }) {
  const [selectedSpecialty, setSelectedSpecialty] = useState("");
  const [filter, setFilter] = useState("");
  const [appointments, setAppointments] = useState([]);
  const [appointmentsLoading, setAppointmentsLoading] = useState(true);
  const [appointmentsError, setAppointmentsError] = useState("");
  const [prescriptions, setPrescriptions] = useState([]);
  const [prescriptionsLoading, setPrescriptionsLoading] = useState(true);
  const [prescriptionsError, setPrescriptionsError] = useState("");
  const [bookingDoctor, setBookingDoctor] = useState(null);
  const [bookingNotice, setBookingNotice] = useState("");
  const [cancellingId, setCancellingId] = useState(null);
  const specialties = [...new Set(doctors.map((doctor) => doctor.specialization).filter(Boolean))].sort();
  const visibleDoctors = doctors.filter((doctor) =>
    (!selectedSpecialty || doctor.specialization === selectedSpecialty)
    && (!filter || `${doctor.name} ${doctor.specialization}`.toLowerCase().includes(filter.toLowerCase())));

  const loadAppointments = useCallback(async () => {
    setAppointmentsLoading(true);
    setAppointmentsError("");
    setPrescriptionsLoading(true);
    setPrescriptionsError("");
    try {
      const response = await apiRequestWithToken(token, "/api/appointments");
      const rows = Array.isArray(response.data) ? response.data : [];
      setAppointments(rows);
      const prescriptionResults = await Promise.all(rows.map(async (appointment) => {
        try {
          const result = await apiRequestWithToken(token, `/api/prescriptions?appointmentId=${appointment.appointmentId}`);
          return Array.isArray(result.data) ? result.data : [];
        } catch {
          setPrescriptionsError("Prescription details could not be loaded. Please try again later.");
          return [];
        }
      }));
      setPrescriptions(prescriptionResults.flat());
    } catch {
      setAppointments([]);
      setPrescriptions([]);
      setAppointmentsError("Your appointments could not be loaded. Please try again later.");
      setPrescriptionsError("Prescription details will appear when your appointments are available.");
    } finally {
      setAppointmentsLoading(false);
      setPrescriptionsLoading(false);
    }
  }, [token]);

  useEffect(() => {
    loadAppointments();
  }, [loadAppointments]);

  const cancelAppointment = async (appointmentId) => {
    setCancellingId(appointmentId);
    setBookingNotice("");
    try {
      await apiRequestWithToken(token, `/api/appointments/${appointmentId}/status`, {
        method: "PATCH",
        body: JSON.stringify({ appointmentStatus: "CANCELLED" }),
      });
      setBookingNotice("Your appointment was cancelled.");
      await loadAppointments();
    } catch {
      setBookingNotice("We couldn't cancel this appointment. Please try again later.");
    } finally {
      setCancellingId(null);
    }
  };

  return (
    <div className="portal-dashboard">
      <PortalHeader role="patient" user={user} onSignOut={onSignOut} />
      <div className="portal-dashboard-layout">
        <aside className="portal-sidebar"><span className="portal-sidebar-label">YOUR CARE</span><a className="portal-side-link active" href="#patient-home">⌂ <span>Overview</span></a><a className="portal-side-link" href="#patient-doctors">⌕ <span>Find doctors</span></a><a className="portal-side-link" href="#patient-appointments">◷ <span>My appointments</span></a><a className="portal-side-link" href="#patient-prescriptions">▤ <span>Prescriptions</span></a><a className="portal-side-link" href="#patient-profile">♙ <span>My profile</span></a><div className="portal-side-help">Need help?<small>Contact your healthcare provider.</small></div></aside>
        <main className="portal-workspace">
          <section id="patient-home" className="portal-welcome-banner"><div><span className="public-eyebrow">YOUR HEALTHCONNECT ACCOUNT</span><h1>Welcome, {user.name?.split(" ")[0] || "back"}.</h1><p>Explore care, manage appointments and keep your health information close.</p><div className="dashboard-quick-actions"><button className="site-button site-button-primary" onClick={onSearch}>Find a doctor</button><a className="site-button site-button-outline" href="#patient-appointments">My appointments</a></div></div><div className="patient-welcome-mark">♡</div></section>
          {bookingNotice && <ServiceNotice tone={bookingNotice.startsWith("Your appointment") ? "success" : "error"}>{bookingNotice}</ServiceNotice>}
          <section className="patient-search panel-surface"><div><span className="public-eyebrow">PRACTITIONER DIRECTORY</span><h2>Who would you like to see?</h2></div><div className="patient-search-controls"><div className="search-field"><span>⌕</span><input value={filter} onChange={(event) => setFilter(event.target.value)} placeholder="Search name or specialty" aria-label="Search doctors" /></div><select className="form-select" value={selectedSpecialty} onChange={(event) => setSelectedSpecialty(event.target.value)} aria-label="Filter by specialization"><option value="">All specialties</option>{specialties.map((specialty) => <option key={specialty}>{specialty}</option>)}</select><button className="site-button site-button-primary" onClick={onSearch}>Search</button></div></section>
          <SmartRecommendation
  request={(path, options) => apiRequestWithToken(token, path, options)}
  onSelectDoctor={onSelectDoctor}
/>
<section id="patient-doctors" className="dashboard-section"><div className="dashboard-section-heading"><div><h2>Practitioners for you</h2><p>Profiles, fees and current availability.</p></div><span className="live-data-label">AVAILABLE PRACTITIONERS</span></div>{doctorError && <ServiceNotice tone="error">{doctorError}</ServiceNotice>}{loadingDoctors ? <div className="directory-empty"><span className="directory-spinner" /><b>Loading practitioners…</b></div> : visibleDoctors.length ? <div className="doctor-directory patient-doctor-grid">{visibleDoctors.map((doctor) => <DoctorCard doctor={doctor} onSelect={onSelectDoctor} key={doctor.practitionerId} />)}</div> : <div className="dashboard-empty">{doctorError ? "The practitioner list is temporarily unavailable." : "No practitioners match this search."}</div>}</section>
          <div className="patient-dashboard-columns">
            <section id="patient-appointments" className="dashboard-section panel-surface"><div className="dashboard-section-heading"><div><h2>My appointments</h2><p>Your upcoming and past consultations.</p></div><button className="text-arrow" onClick={onSearch}>Book a visit →</button></div>
              {appointmentsError && <ServiceNotice tone="error">{appointmentsError}</ServiceNotice>}
              {appointmentsLoading ? <div className="dashboard-empty"><span className="directory-spinner" /> Loading your appointments…</div>
                : appointments.length ? <div className="appointment-list">{appointments.map((appointment) => <article className="appointment-row" key={appointment.appointmentId}><div className="appointment-date-mark">◷</div><div className="appointment-row-main"><b>Appointment #{appointment.appointmentId}</b><span>{formatAppointmentTime(appointment.appointmentTime)}</span><small>Practitioner #{appointment.practitionerId}</small></div><span className={`appointment-status status-${String(appointment.appointmentStatus || "").toLowerCase()}`}>{formatAppointmentStatus(appointment.appointmentStatus)}</span>{["SCHEDULED", "CONFIRMED"].includes(appointment.appointmentStatus) && <button className="appointment-cancel" onClick={() => cancelAppointment(appointment.appointmentId)} disabled={cancellingId === appointment.appointmentId}>{cancellingId === appointment.appointmentId ? "Cancelling…" : "Cancel"}</button>}</article>)}</div>
                  : <div className="dashboard-empty">{appointmentsError ? "Appointment information is unavailable right now." : "You do not have any appointments yet. Find a doctor to request your first visit."}</div>}
            </section>
            <section id="patient-prescriptions" className="dashboard-section panel-surface"><div className="dashboard-section-heading"><div><h2>Prescriptions</h2><p>Medication and care instructions from your consultations.</p></div></div>
              {prescriptionsError && <ServiceNotice tone="error">{prescriptionsError}</ServiceNotice>}
              {prescriptionsLoading ? <div className="dashboard-empty"><span className="directory-spinner" /> Loading your prescriptions…</div>
                : prescriptions.length ? <div className="prescription-list">{prescriptions.map((prescription) => <article className="prescription-card" key={prescription.prescriptionId}><div className="prescription-card-top"><b>Prescription #{prescription.prescriptionId}</b><span>{prescription.issuedDate || "Date unavailable"}</span></div><p><strong>Medication</strong>{prescription.medicationDetails}</p><p><strong>Instructions</strong>{prescription.instructions}</p></article>)}</div>
                  : <div className="dashboard-empty">{prescriptionsError ? "Prescription information is unavailable right now." : "No prescriptions are available for your appointments."}</div>}
            </section>
          </div>
          <section id="patient-profile" className="dashboard-section panel-surface patient-profile"><div className="dashboard-section-heading"><div><h2>My patient profile</h2><p>Your personal care profile.</p></div><span className="live-data-label">MY PROFILE</span></div>{profile ? <div className="profile-details"><div className="profile-avatar">{profile.name?.slice(0, 1)?.toUpperCase() || "P"}</div><div><span>FULL NAME</span><b>{profile.name}</b></div><div><span>EMAIL</span><b>{profile.email}</b></div><div><span>PATIENT ID</span><b>#{profile.patientId}</b></div><div className="profile-history"><span>MEDICAL HISTORY SUMMARY</span><b>{profile.medicalHistorySummary || "No summary provided."}</b></div></div> : <div className="dashboard-empty">Your profile could not be loaded. Details are not inferred from other patient records.</div>}</section>
          <PortalFooter />
        </main>
      </div>
      <DoctorProfileModal doctor={selectedDoctor} onClose={onCloseDoctor} onBook={() => { setBookingDoctor(selectedDoctor); onCloseDoctor(); }} />
      <AppointmentBookingModal doctor={bookingDoctor} patientId={profile?.patientId} token={token} onClose={() => setBookingDoctor(null)} onBooked={() => { loadAppointments(); }} />
    </div>
  );
}

function PractitionerCare({ token }) {
  const [appointments, setAppointments] = useState([]);
  const [prescriptions, setPrescriptions] = useState({});
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [busyId, setBusyId] = useState(null);
  const [drafts, setDrafts] = useState({});

  const loadCare = useCallback(async () => {
    setLoading(true);
    setError("");
    try {
      const response = await apiRequestWithToken(token, "/api/appointments");
      const rows = Array.isArray(response.data) ? response.data : [];
      setAppointments(rows);
      const prescriptionEntries = await Promise.all(rows.map(async (appointment) => {
        try {
          const result = await apiRequestWithToken(token, `/api/prescriptions?appointmentId=${appointment.appointmentId}`);
          return [appointment.appointmentId, Array.isArray(result.data) ? result.data : []];
        } catch {
          return [appointment.appointmentId, null];
        }
      }));
      setPrescriptions(Object.fromEntries(prescriptionEntries));
    } catch {
      setAppointments([]);
      setPrescriptions({});
      setError("Your consultations couldn't be loaded. Please try again later.");
    } finally {
      setLoading(false);
    }
  }, [token]);

  useEffect(() => {
    loadCare();
  }, [loadCare]);

  const updateStatus = async (appointment, appointmentStatus) => {
    setBusyId(appointment.appointmentId);
    setNotice("");
    try {
      await apiRequestWithToken(token, `/api/appointments/${appointment.appointmentId}/status`, {
        method: "PATCH",
        body: JSON.stringify({ appointmentStatus }),
      });
      setNotice(`Appointment #${appointment.appointmentId} updated to ${formatAppointmentStatus(appointmentStatus).toLowerCase()}.`);
      await loadCare();
    } catch {
      setNotice("Appointment update could not be completed. Please try again.");
    } finally {
      setBusyId(null);
    }
  };

  const createPrescription = async (event, appointment) => {
    event.preventDefault();
    const draft = drafts[appointment.appointmentId] || { medicationDetails: "", instructions: "" };
    setBusyId(appointment.appointmentId);
    setNotice("");
    try {
      await apiRequestWithToken(token, "/api/prescriptions", {
        method: "POST",
        body: JSON.stringify({
          appointmentId: appointment.appointmentId,
          medicationDetails: draft.medicationDetails,
          instructions: draft.instructions,
        }),
      });
      setDrafts((current) => ({ ...current, [appointment.appointmentId]: { medicationDetails: "", instructions: "" } }));
      setNotice(`Prescription created for completed appointment #${appointment.appointmentId}.`);
      await loadCare();
    } catch {
      setNotice("Prescription could not be created. Please try again.");
    } finally {
      setBusyId(null);
    }
  };

  const setDraftField = (appointmentId, field, value) => {
    setDrafts((current) => ({
      ...current,
      [appointmentId]: { medicationDetails: "", instructions: "", ...current[appointmentId], [field]: value },
    }));
  };

  return (
    <>
      <section id="practitioner-appointments" className="dashboard-section panel-surface">
        <div className="dashboard-section-heading"><div><h2>Assigned consultations</h2><p>Appointments assigned to your practitioner profile.</p></div><button className="text-arrow" onClick={loadCare}>Refresh</button></div>
        {error && <ServiceNotice tone="error">{error}</ServiceNotice>}
        {notice && <ServiceNotice tone={notice.includes("failed") || notice.includes("could not") ? "error" : "success"}>{notice}</ServiceNotice>}
        {loading ? <div className="dashboard-empty"><span className="directory-spinner" /> Loading assigned consultations…</div>
          : appointments.length ? <div className="appointment-list">{appointments.map((appointment) => {
            const draft = drafts[appointment.appointmentId] || { medicationDetails: "", instructions: "" };
            const existingPrescriptions = prescriptions[appointment.appointmentId];
            return (
              <article className="practitioner-appointment" key={appointment.appointmentId}>
                <div className="appointment-row">
                  <div className="appointment-date-mark">◷</div>
                  <div className="appointment-row-main"><b>Appointment #{appointment.appointmentId}</b><span>{formatAppointmentTime(appointment.appointmentTime)}</span><small>Patient #{appointment.patientId}</small></div>
                  <span className={`appointment-status status-${String(appointment.appointmentStatus || "").toLowerCase()}`}>{formatAppointmentStatus(appointment.appointmentStatus)}</span>
                  {appointment.appointmentStatus === "SCHEDULED" && <button className="site-button site-button-outline" disabled={busyId === appointment.appointmentId} onClick={() => updateStatus(appointment, "CONFIRMED")}>Confirm</button>}
                  {appointment.appointmentStatus === "CONFIRMED" && <button className="site-button site-button-outline" disabled={busyId === appointment.appointmentId} onClick={() => updateStatus(appointment, "COMPLETED")}>Mark completed</button>}
                </div>
                {existingPrescriptions?.length > 0 && <div className="practitioner-prescriptions">{existingPrescriptions.map((prescription) => <p key={prescription.prescriptionId}><b>Prescription #{prescription.prescriptionId}:</b> {prescription.medicationDetails}</p>)}</div>}
                {existingPrescriptions === null && <ServiceNotice tone="info">Prescription records for this consultation are unavailable.</ServiceNotice>}
                {appointment.appointmentStatus === "COMPLETED" && !existingPrescriptions?.length && <form className="prescription-form" onSubmit={(event) => createPrescription(event, appointment)}>
                  <b>Write a prescription</b>
                  <textarea className="form-control" rows="2" maxLength="4000" required placeholder="Medication details" value={draft.medicationDetails} onChange={(event) => setDraftField(appointment.appointmentId, "medicationDetails", event.target.value)} />
                  <textarea className="form-control" rows="2" maxLength="4000" required placeholder="Instructions" value={draft.instructions} onChange={(event) => setDraftField(appointment.appointmentId, "instructions", event.target.value)} />
                  <button className="site-button site-button-primary" disabled={busyId === appointment.appointmentId}>{busyId === appointment.appointmentId ? "Saving…" : "Create prescription"}</button>
                </form>}
              </article>
            );
          })}</div>
            : <div className="dashboard-empty">No assigned consultations were returned.</div>}
      </section>
      <section id="practitioner-prescriptions" className="dashboard-section panel-surface">
        <div className="dashboard-section-heading"><div><h2>Prescription records</h2><p>Records attached to your completed consultations.</p></div></div>
        {loading ? <div className="dashboard-empty">Loading prescription records…</div> : (() => {
          const records = Object.values(prescriptions).flatMap((items) => Array.isArray(items) ? items : []);
          return records.length
            ? <div className="prescription-list">{records.map((item) => <article className="prescription-card" key={item.prescriptionId}><div className="prescription-card-top"><b>Prescription #{item.prescriptionId}</b><span>{item.issuedDate || "Date unavailable"}</span></div><p><strong>Medication</strong>{item.medicationDetails}</p><p><strong>Instructions</strong>{item.instructions}</p></article>)}</div>
            : <div className="dashboard-empty">No prescriptions are available for your consultations yet.</div>;
        })()}
      </section>
    </>
  );
}

function PractitionerDashboard({ token, user, profile, onUpdateProfile, busy, notice, onSignOut }) {
  const [availability, setAvailability] = useState(profile?.availabilityStatus || "AVAILABLE");
  useEffect(() => setAvailability(profile?.availabilityStatus || "AVAILABLE"), [profile]);
  return (
    <div className="portal-dashboard">
      <PortalHeader role="practitioner" user={user} onSignOut={onSignOut} />
      <div className="portal-dashboard-layout">
        <aside className="portal-sidebar"><span className="portal-sidebar-label">YOUR PRACTICE</span><a className="portal-side-link active" href="#practitioner-home">⌂ <span>Overview</span></a><a className="portal-side-link" href="#practitioner-profile">♙ <span>My profile</span></a><a className="portal-side-link" href="#practitioner-availability">◷ <span>Availability</span></a><a className="portal-side-link" href="#practitioner-appointments">▦ <span>Appointments</span></a><a className="portal-side-link" href="#practitioner-prescriptions">▤ <span>Prescriptions</span></a><div className="portal-side-help">Practitioner account<small>{user.email}</small></div></aside>
        <main className="portal-workspace">
          <section id="practitioner-home" className="portal-welcome-banner doctor-welcome-banner"><div><span className="public-eyebrow">YOUR HEALTHCONNECT PRACTICE</span><h1>Good day, {profile?.name?.replace(/^Dr\.?\s*/i, "").split(" ")[0] || "practitioner"}.</h1><p>Manage your care profile, availability and assigned consultations.</p></div><div className="patient-welcome-mark">✚</div></section>
          {notice && <ServiceNotice tone={notice.tone}>{notice.message}</ServiceNotice>}
          <section id="practitioner-profile" className="dashboard-section panel-surface"><div className="dashboard-section-heading"><div><h2>My practitioner profile</h2><p>Share your practice details with patients.</p></div><span className="live-data-label">MY PROFILE</span></div>{profile ? <div className="practitioner-profile-layout"><div className="profile-avatar doctor-profile-avatar">{profile.name?.replace(/^Dr\.?\s*/i, "").slice(0, 1) || "D"}</div><div className="practitioner-profile-main"><span className="doctor-specialty">{profile.specialization}</span><h3>{profile.name}</h3><div className="practitioner-profile-facts"><span>Consultation fee <b>${Number(profile.consultationFee).toFixed(2)}</b></span><span>Availability <b>{formatAvailability(profile.availabilityStatus)}</b></span></div></div></div> : <div className="dashboard-empty">We couldn't load your practice profile. Please sign out and back in, or contact HealthConnect support.</div>}</section>
          <section id="practitioner-availability" className="dashboard-section panel-surface"><div className="dashboard-section-heading"><div><h2>Availability</h2><p>Set whether patients can find you in the directory.</p></div><span className={profile ? "live-data-label" : "pending-label"}>{profile ? "PROFILE READY" : "PROFILE SETUP NEEDED"}</span></div>{profile ? <div className="availability-editor"><label htmlFor="practitioner-status">Directory availability</label><div><select id="practitioner-status" className="form-select" value={availability} onChange={(event) => setAvailability(event.target.value)}><option value="AVAILABLE">Available</option><option value="UNAVAILABLE">Unavailable</option></select><button className="site-button site-button-primary" disabled={busy || availability === profile.availabilityStatus} onClick={() => onUpdateProfile(availability)}>{busy ? "Saving…" : "Save availability"}</button></div></div> : <ServiceNotice tone="info">Complete your practitioner profile before changing your availability.</ServiceNotice>}</section>
          <PractitionerCare token={token} />
          <PortalFooter />
        </main>
      </div>
    </div>
  );
}

function PortalHeader({ role, user, onSignOut }) {
  return <header className="portal-topbar"><Logo onClick={() => window.scrollTo({ top: 0, behavior: "smooth" })} /><span className="portal-role-badge">{role === "admin" ? "ADMIN PORTAL" : role === "patient" ? "PATIENT PORTAL" : "PRACTITIONER PORTAL"}</span><div className="portal-user"><span>{user.name?.slice(0, 1)?.toUpperCase() || user.email.slice(0, 1).toUpperCase()}</span><div><b>{user.name || user.email}</b><small>{role === "admin" ? "Administrator" : role === "patient" ? "Patient account" : "Practitioner account"}</small></div><button onClick={onSignOut}>Sign out</button></div></header>;
}

function PortalFooter() {
  return <footer className="portal-footer"><Logo onClick={() => window.scrollTo({ top: 0, behavior: "smooth" })} /><span>Your personal care information is available only within your account.</span></footer>;
}

function AdminDashboard({ token, user, onSignOut }) {
  const empty = {
    name: "",
    specialization: "",
    consultationFee: "",
    availabilityStatus: "AVAILABLE",
    authUserId: ""
  };

  const [form, setForm] = useState(empty);
  const [editing, setEditing] = useState(null);
  const [records, setRecords] = useState([]);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [message, setMessage] = useState("");

  const load = useCallback(async () => {
    try {
      const result = await apiRequestWithToken(
        token, "/api/practitioners"
      );
      setRecords(result.data);
      setError("");
    } catch (e) {
      setError(`Unable to load directory (${e.status || "network error"}).`);
    }
  }, [token]);

  useEffect(() => {
    load();
  }, [load]);

  const field = (key) => ({
    value: form[key],
    onChange: e => setForm(old => ({
      ...old,
      [key]: e.target.value
    }))
  });

  const save = async e => {
    e.preventDefault();
    setBusy(true);
    setError("");
    setMessage("");

    try {
      await apiRequestWithToken(
        token,
        editing === null
          ? "/api/practitioners"
          : `/api/practitioners/${editing}`,
        {
          method: editing === null ? "POST" : "PUT",
          body: JSON.stringify({
            ...form,
            consultationFee: Number(form.consultationFee),
            authUserId: editing === null
              ? Number(form.authUserId)
              : null
          })
        }
      );

      setMessage(
        editing === null
          ? "Practitioner added."
          : "Practitioner updated."
      );

      setEditing(null);
      setForm(empty);
      await load();

    } catch(e) {
      setError(`Unable to save (${e.status || "network error"}). Check the account ID and profile details.`);
    } finally {
      setBusy(false);
    }
  };

  const remove = async doctor => {
    if (!window.confirm(
      `Permanently delete the profile for ${doctor.name}?`
    )) return;

    setBusy(true);
    setError("");
    setMessage("");

    try {
      await apiRequestWithToken(
        token,
        `/api/practitioners/${doctor.practitionerId}`,
        { method: "DELETE" }
      );

      setMessage("Practitioner profile deleted.");

      if (editing === doctor.practitionerId) {
        setEditing(null);
        setForm(empty);
      }

      await load();

    } catch(e) {
      setError(`Unable to delete (${e.status || "network error"}).`);
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="portal-dashboard">
      <PortalHeader
        role="admin"
        user={user}
        onSignOut={onSignOut}
      />

      <div className="portal-dashboard-layout">
        <aside className="portal-sidebar">
          <span className="portal-sidebar-label">
            ADMINISTRATION
          </span>

          <a className="portal-side-link active"
             href="#admin-directory">
            Practitioner directory
          </a>

          <a className="portal-side-link"
             href="#admin-editor">
            Manage profiles
          </a>
        </aside>

        <main className="portal-workspace">

          <section className="portal-welcome-banner">
            <div>
              <span className="public-eyebrow">
                HEALTHCONNECT ADMINISTRATION
              </span>
              <h1>Manage your care network.</h1>
              <p>
                Maintain practitioner profiles and
                directory availability.
              </p>
            </div>
          </section>

          <ServiceNotice tone="error">
            {error}
          </ServiceNotice>

          <ServiceNotice tone="success">
            {message}
          </ServiceNotice>

          <section id="admin-editor"
                   className="dashboard-section panel-surface">

            <h2>
              {editing === null
                ? "Add practitioner"
                : "Edit practitioner"}
            </h2>

            <form onSubmit={save}>
              <fieldset disabled={busy}>
                <div className="row g-3">

                  {[
                    ["name", "Full name"],
                    ["specialization", "Specialization"]
                  ].map(([key, label]) => (
                    <label className="col-md-6" key={key}>
                      {label}
                      <input
                        className="form-control"
                        required
                        maxLength={255}
                        {...field(key)}
                      />
                    </label>
                  ))}

                  <label className="col-md-6">
                    Consultation fee ($)
                    <input
                      className="form-control"
                      type="number"
                      min="0"
                      max="99999999.99"
                      step="0.01"
                      required
                      {...field("consultationFee")}
                    />
                  </label>

                  <label className="col-md-6">
                    Availability
                    <select
                      className="form-select"
                      {...field("availabilityStatus")}
                    >
                      <option value="AVAILABLE">
                        Available
                      </option>
                      <option value="UNAVAILABLE">
                        Unavailable
                      </option>
                    </select>
                  </label>

                  {editing === null && (
                    <label className="col-md-6">
                      Existing practitioner account ID
                      <input
                        className="form-control"
                        type="number"
                        min="1"
                        step="1"
                        required
                        {...field("authUserId")}
                      />
                    </label>
                  )}

                </div>

                <div className="mt-3 d-flex gap-2">
                  <button
                    className="site-button site-button-primary"
                    type="submit"
                  >
                    {busy ? "Saving..." : "Save profile"}
                  </button>

                  <button
                    type="button"
                    className="site-button site-button-outline"
                    onClick={() => {
                      setEditing(null);
                      setForm(empty);
                    }}
                  >
                    Clear
                  </button>
                </div>

              </fieldset>
            </form>
          </section>

          <section id="admin-directory"
                   className="dashboard-section panel-surface">

            <div className="dashboard-section-heading">
              <h2>Practitioner directory</h2>

              <button
                className="site-button site-button-outline"
                disabled={busy}
                onClick={load}
              >
                Refresh
              </button>
            </div>

            <div className="table-responsive">
              <table className="table align-middle">
                <thead>
                  <tr>
                    <th>Name</th>
                    <th>Specialization</th>
                    <th>Fee ($)</th>
                    <th>Availability</th>
                    <th>Actions</th>
                  </tr>
                </thead>

                <tbody>
                  {records.map(d => (
                    <tr key={d.practitionerId}>
                      <td>{d.name}</td>
                      <td>{d.specialization}</td>
                      <td>{d.consultationFee}</td>
                      <td>
                        {formatAvailability(d.availabilityStatus)}
                      </td>
                      <td>
                        <button
                          className="btn btn-sm btn-outline-primary me-2"
                          disabled={busy}
                          onClick={() => {
                            setEditing(d.practitionerId);
                            setForm({
                              ...empty,
                              name: d.name,
                              specialization: d.specialization,
                              consultationFee: String(d.consultationFee),
                              availabilityStatus: d.availabilityStatus
                            });

                            document
                              .getElementById("admin-editor")
                              ?.scrollIntoView();
                          }}
                        >
                          Edit
                        </button>

                        <button
                          className="btn btn-sm btn-outline-danger"
                          disabled={busy}
                          onClick={() => remove(d)}
                        >
                          Delete
                        </button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </section>

          <PortalFooter />
        </main>
      </div>
    </div>
  );
}

function PublicPortal() {
  const [view, setView] = useState(window.location.pathname === "/login" ? "auth" : "home");
  const [authMode, setAuthMode] = useState("login");
  const [form, setForm] = useState({ ...EMPTY_PATIENT });
  const [authBusy, setAuthBusy] = useState(false);
  const [authError, setAuthError] = useState("");
  const [authResult, setAuthResult] = useState("");
  const [token, setToken] = useState("");
  const [user, setUser] = useState(null);
  const [patientProfile, setPatientProfile] = useState(null);
  const [practitionerProfile, setPractitionerProfile] = useState(null);
  const [doctors, setDoctors] = useState([]);
  const [loadingDoctors, setLoadingDoctors] = useState(true);
  const [doctorError, setDoctorError] = useState("");
  const [specialization, setSpecialization] = useState("");
  const [doctorSearch, setDoctorSearch] = useState("");
  const [selectedDoctor, setSelectedDoctor] = useState(null);
  const [notice, setNotice] = useState(null);
  const [profileBusy, setProfileBusy] = useState(false);

  const loadDoctors = useCallback(async (accessToken = token) => {
    setLoadingDoctors(true);
    setDoctorError("");
    try {
      const response = await apiRequestWithToken(accessToken, "/api/practitioners");
      setDoctors(Array.isArray(response.data) ? response.data : []);
    } catch {
      setDoctors([]);
      setDoctorError("We couldn't load practitioner profiles. Please try again later.");
    } finally {
      setLoadingDoctors(false);
    }
  }, [token]);

  useEffect(() => {
    if (token && user?.role === "PATIENT") {
      loadDoctors(token);
      return;
    }
    setDoctors([]);
    setLoadingDoctors(false);
    setDoctorError("");
  }, [loadDoctors, token, user?.role]);

  const navigateHome = (section) => {
    if (section === "My Appointments") {
      if (user?.role === "PATIENT") {
        setView("patient");
        setTimeout(() => document.getElementById("patient-appointments")?.scrollIntoView({ behavior: "smooth" }), 30);
      } else {
        openAuth("login");
      }
      return;
    }
    if (section === "Find Doctors") {
      setView("doctors");
      setTimeout(() => document.getElementById("specialty-filter")?.scrollIntoView({ behavior: "smooth", block: "center" }), 30);
      return;
    }
    setView("home");
    setSelectedDoctor(null);
    setTimeout(() => {
      const id = section === "Home" ? "home" : section === "Contact" ? "contact" : "about-us";
      document.getElementById(id)?.scrollIntoView({ behavior: "smooth", block: "start" });
    }, 30);
  };

  const openAuth = (mode = "login") => {
    setAuthMode(mode);
    setAuthError("");
    setAuthResult("");
    setView("auth");
    window.scrollTo({ top: 0, behavior: "smooth" });
  };

  const registerAccount = async (event) => {
    event.preventDefault();
    setAuthBusy(true);
    setAuthError("");
    setAuthResult("");
    try {
      await apiRequest("/auth/register", {
        method: "POST",
        body: JSON.stringify({ name: form.name, email: form.email, password: form.password }),
      });
      const login = await apiRequest("/auth/login", {
        method: "POST",
        body: JSON.stringify({ email: form.email, password: form.password }),
      });
      const accessToken = login.data?.token;
      if (!accessToken) throw new Error("Please try signing in again.");
      const verified = await apiRequest("/auth/verify", {
        headers: { Authorization: `Bearer ${accessToken}` },
      });
      if (verified.data?.valid !== true) throw new Error("Please try creating your account again.");
      const roles = normalizeRoles(verified.data.roles || verified.data.role);
      if (!roles.includes("PATIENT")) {
        throw new Error("Your account could not be set up for patient care. Please contact HealthConnect for help.");
      }
      const createdProfile = await apiRequestWithToken(accessToken, "/patient-api/patients", {
        method: "POST",
        body: JSON.stringify({
          name: form.name,
          email: form.email,
          password: form.password,
          medicalHistorySummary: form.medicalHistorySummary,
        }),
      });
      const signedInUser = {
        email: verified.data.subject,
        name: createdProfile.data.name,
        role: "PATIENT",
      };
      setToken(accessToken);
      setUser(signedInUser);
      setPatientProfile(createdProfile.data);
      setForm((current) => ({ ...current, password: "" }));
      setAuthResult("Your account and patient profile are ready.");
      setView("patient");
    } catch (error) {
      const message = error.status === 409
        ? "An account with this email already exists. Please sign in instead."
        : error.status === 400
          ? "Please check your information and try again."
          : "We couldn't complete your registration. Please try again later. If an account may already have been created, sign in or contact HealthConnect for help.";
      setAuthError(message);
    } finally {
      setAuthBusy(false);
    }
  };

  const loginAccount = async (event) => {
    event.preventDefault();
    setAuthBusy(true);
    setAuthError("");
    setAuthResult("");
    try {
      const response = await apiRequest("/auth/login", {
        method: "POST",
        body: JSON.stringify({ email: form.email, password: form.password }),
      });
      if (!response.data?.token) throw new Error("Please try signing in again.");

      const verified = await apiRequest("/auth/verify", {
        headers: { Authorization: `Bearer ${response.data.token}` },
      });
      if (verified.data?.valid !== true) throw new Error("Please try signing in again.");

      const roles = normalizeRoles(verified.data.roles || verified.data.role);
      const accountRole = roles.includes("ADMIN") ? "ADMIN" : roles.includes("PATIENT")
        ? "PATIENT"
        : roles.includes("PRACTITIONER")
          ? "PRACTITIONER"
          : null;
      if (!accountRole) throw new Error("This account isn't set up for this care portal. Please contact HealthConnect for help.");

      let profile = null;
      if (accountRole !== "ADMIN") try {
        const path = accountRole === "PATIENT" ? "/patient-api/patients/me" : "/api/practitioners/me";
        profile = (await apiRequestWithToken(response.data.token, path)).data;
      } catch (profileError) {
        if (profileError.status !== 404) throw profileError;
      }

      const signedInUser = {
        email: verified.data.subject,
        name: profile?.name || "",
        role: accountRole,
      };
      setToken(response.data.token);
      setUser(signedInUser);
      if (accountRole === "PATIENT") setPatientProfile(profile);
      else if (accountRole === "PRACTITIONER") setPractitionerProfile(profile);
      setView(accountRole.toLowerCase());
      setForm((current) => ({ ...current, password: "" }));
      setAuthResult("");
      setNotice(null);
      window.scrollTo({ top: 0, behavior: "smooth" });
    } catch (error) {
      setAuthError(error.status === 401
        ? "Email or password is incorrect."
        : error.status === 403
          ? "This account isn't set up for this care portal. Please contact HealthConnect for help."
          : "We couldn't sign you in. Please try again later.");
    } finally {
      setAuthBusy(false);
    }
  };

  const signOut = () => {
    setToken("");
    setUser(null);
    setPatientProfile(null);
    setPractitionerProfile(null);
    setDoctors([]);
    setView("home");
    setNotice(null);
    setSelectedDoctor(null);
    window.scrollTo({ top: 0, behavior: "smooth" });
  };

  const updatePractitioner = async (availabilityStatus) => {
    setProfileBusy(true);
    setNotice(null);
    try {
      const response = await apiRequestWithToken(token, "/api/practitioners/me/availability", {
        method: "PATCH",
        body: JSON.stringify({ availabilityStatus }),
      });
      setPractitionerProfile(response.data);
      setNotice({ tone: "success", message: "Your availability has been updated." });
    } catch {
      setNotice({ tone: "error", message: "We couldn't update your availability. Please try again." });
    } finally {
      setProfileBusy(false);
    }
  };

  const filteredDoctors = useMemo(() => specialization
    ? doctors.filter((doctor) => doctor.specialization === specialization)
    : doctors, [doctors, specialization]);

  if (view === "auth") {
    return (
      <AuthPage
        mode={authMode}
        setMode={(mode) => { setAuthMode(mode); setAuthError(""); setAuthResult(""); }}
        form={form}
        setForm={setForm}
        onSubmit={authMode === "register" ? registerAccount : loginAccount}
        busy={authBusy}
        error={authError}
        result={authResult}
        onBack={() => setView("home")}
      />
    );
  }

  if (view === "admin" && user?.role === "ADMIN") {
    return <AdminDashboard token={token} user={user} onSignOut={signOut} />;
  }

if (view === "patient" && user?.role === "PATIENT") {
    return <PatientDashboard token={token} user={user} profile={patientProfile} doctors={doctors} loadingDoctors={loadingDoctors} doctorError={doctorError} onSearch={() => { document.getElementById("patient-doctors")?.scrollIntoView({ behavior: "smooth" }); }} onSelectDoctor={setSelectedDoctor} selectedDoctor={selectedDoctor} onCloseDoctor={() => setSelectedDoctor(null)} onSignOut={signOut} />;
  }

  if (view === "practitioner" && user?.role === "PRACTITIONER") {
    return <PractitionerDashboard token={token} user={user} profile={practitionerProfile} onUpdateProfile={updatePractitioner} busy={profileBusy} notice={notice} onSignOut={signOut} />;
  }

  return (
    <div className="public-site">
      <SiteHeader onNavigate={navigateHome} onAuth={openAuth} active={view === "doctors" ? "Find Doctors" : "Home"} user={user} onSignOut={signOut} />
      {view === "doctors" ? (
        <FindDoctors
          doctors={filteredDoctors}
          loading={loadingDoctors}
          error={doctorError}
          specialization={specialization}
          setSpecialization={setSpecialization}
          search={doctorSearch}
          setSearch={setDoctorSearch}
          onSelectDoctor={setSelectedDoctor}
          onRetry={loadDoctors}
          requiresSignIn={!token || user?.role !== "PATIENT"}
          onSignIn={() => openAuth("login")}
        />
      ) : (
        <PublicHome
          doctors={doctors}
          loadingDoctors={loadingDoctors}
          doctorsError={doctorError}
          onNavigate={(section, filter) => {
            if (section === "Find Doctors") {
              setSpecialization(filter || "");
              setView("doctors");
              window.scrollTo({ top: 0, behavior: "smooth" });
            } else {
              navigateHome(section);
            }
          }}
          onAuth={openAuth}
        />
      )}
      <DoctorProfileModal doctor={selectedDoctor} onClose={() => setSelectedDoctor(null)} onBook={() => setSelectedDoctor(null)} />
    </div>
  );
}

export default PublicPortal;


