import React, { useState } from "react";

export default function SmartRecommendation({ request, onSelectDoctor }) {
  const [symptoms, setSymptoms] = useState("");
  const [result, setResult] = useState(null);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  async function recommend(e) {
    e.preventDefault();
    setBusy(true);
    setError("");
    setResult(null);

    try {
      const response = await request("/api/practitioners/recommend", {
        method: "POST",
        body: JSON.stringify({ symptoms })
      });
      setResult(response.data);
    } catch {
      setError("Unable to load recommendations. Please try again.");
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="dashboard-section panel-surface">
      <h2>Smart Doctor Recommendation</h2>
      <p>Find a suitable specialist based on your symptoms.</p>

      <div className="alert alert-warning">
        Not a medical diagnosis or emergency assessment.
        For severe or sudden symptoms, seek urgent medical care.
      </div>

      <form onSubmit={recommend}>
        <textarea
          className="form-control mb-3"
          placeholder="Example: skin rash or knee pain"
          value={symptoms}
          onChange={e => {
            setSymptoms(e.target.value);
            setResult(null);
          }}
          maxLength={500}
          rows={3}
          required
        />

        <button
          className="site-button site-button-primary"
          disabled={busy || !symptoms.trim()}
        >
          {busy ? "Searching..." : "Recommend Doctor"}
        </button>
      </form>

      {error && <p className="text-danger mt-3">{error}</p>}

      {result && (
        <div className="mt-4">
          <h4>Suggested specialty: {result.specialization}</h4>

          {!result.doctors?.length && (
            <p>No matching available doctors. Browse the doctor directory.</p>
          )}

          {result.doctors?.map(d => (
            <div className="border rounded p-3 mb-2"
                 key={d.practitionerId}>
              <h5>{d.name}</h5>
              <p>{d.specialization}</p>
              <p>Consultation fee: ${d.consultationFee}</p>

              <button
                className="site-button site-button-primary"
                onClick={() => onSelectDoctor(d)}
              >
                View Doctor and Book
              </button>
            </div>
          ))}
        </div>
      )}
    </section>
  );
}
