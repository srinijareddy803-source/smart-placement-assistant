const $ = (id) => document.getElementById(id);
const student = readStudent();
const data = {jobs: [], resumes: [], applications: [], recommendations: null, recommendationError: null};
const loaded = new Set();
let toastTimer;

function readStudent() {
  try {
    const profile = JSON.parse(sessionStorage.getItem("placementAssistantStudent") || "null");
    if (profile && Number.isInteger(Number(profile.studentId)) && Number(profile.studentId) > 0) return profile;
  } catch (_) { /* an absent or invalid tab profile needs a new sign-in */ }
  window.location.replace("/student/index.html");
  return null;
}

function initials(name) {
  return String(name || "Student").trim().split(/\s+/).slice(0, 2).map((part) => part[0]).join("").toUpperCase();
}

function showSection(name) {
  const section = document.getElementById(`section-${name}`);
  if (!section) return;
  document.querySelectorAll(".view-section").forEach((item) => item.classList.toggle("active", item === section));
  document.querySelectorAll(".nav-item").forEach((item) => item.classList.toggle("active", item.dataset.section === name));
  const title = section.dataset.title || "Dashboard";
  $("breadcrumb-title").textContent = title;
  document.title = `${title} | Placewise`;
  $("sidebar").classList.remove("open");
  $("mobile-menu").setAttribute("aria-expanded", "false");
  const loader = sectionLoaders[name];
  if (loader) loader();
}

function populateProfile() {
  const name = student.fullName || "Student";
  const degree = student.degree || "Student account";
  const avatar = initials(name);
  $("welcome-title").textContent = `Welcome back, ${name.split(/\s+/)[0]}`;
  $("top-name").textContent = name;
  $("top-degree").textContent = degree;
  $("top-avatar").textContent = avatar;
  $("profile-full-name").textContent = name;
  $("profile-email").textContent = student.email || "—";
  $("profile-degree").textContent = student.degree || "Not provided";
  $("profile-year").textContent = student.graduationYear || "Not provided";
}

function escapeHtml(value) {
  return String(value ?? "").replace(/[&<>"']/g, (char) => ({"&":"&amp;","<":"&lt;",">":"&gt;","\"":"&quot;","'":"&#39;"}[char]));
}

function setState(id, message, kind = "info") {
  const box = $(id);
  if (!box) return;
  box.textContent = message;
  box.dataset.kind = kind;
  box.hidden = !message;
}

function showToast(message) {
  const toast = $("toast");
  toast.textContent = message;
  toast.classList.add("visible");
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => toast.classList.remove("visible"), 3200);
}

function formatDate(value) {
  if (!value) return "Date unavailable";
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? "Date unavailable" : date.toLocaleDateString(undefined, {year:"numeric", month:"short", day:"numeric"});
}

async function csrfToken() {
  const response = await fetch("/", {method:"GET", credentials:"same-origin", cache:"no-store"});
  if (!response.ok) throw new Error("Could not refresh the security token. Please reload and sign in again.");
  const token = getCookie("XSRF-TOKEN");
  if (!token) throw new Error("The security cookie is unavailable. Check that cookies are enabled and the site is using HTTPS.");
  return token;
}

function getCookie(name) {
  const prefix = `${name}=`;
  const entry = document.cookie.split(";").map((part) => part.trim()).find((part) => part.startsWith(prefix));
  if (!entry) return "";
  try { return decodeURIComponent(entry.slice(prefix.length)); }
  catch (_) { return entry.slice(prefix.length); }
}

async function apiRequest(url, options = {}) {
  const method = (options.method || "GET").toUpperCase();
  const headers = new Headers(options.headers || {});
  let body = options.body;
  if (body && !(body instanceof FormData) && typeof body !== "string") {
    headers.set("Content-Type", "application/json");
    body = JSON.stringify(body);
  }
  if (!["GET", "HEAD", "OPTIONS", "TRACE"].includes(method)) headers.set("X-XSRF-TOKEN", await csrfToken());
  const response = await fetch(url, {method, headers, body, credentials:"same-origin"});
  if (response.status === 401) {
    sessionStorage.removeItem("placementAssistantStudent");
    window.location.assign("/student/index.html?session=expired");
    throw new Error("Your session expired. Please sign in again.");
  }
  let payload = null;
  if (response.status !== 204) {
    try { payload = await response.json(); } catch (_) { /* retain a readable fallback */ }
  }
  if (!response.ok) throw new Error(payload?.message || `Request failed (${response.status}). Please try again.`);
  return payload;
}

function stateError(id, error, fallback) {
  setState(id, error?.message || fallback, "error");
}

function jobCard(job, applyLabel = "Apply") {
  const skills = String(job.requiredSkills || "").split(/[,;\n]/).map((skill) => skill.trim()).filter(Boolean).slice(0, 4).join(" · ");
  const mark = String(job.companyName || "?").trim().slice(0, 1).toUpperCase();
  const location = job.location ? `<span>⌖ ${escapeHtml(job.location)}</span>` : "";
  const cgpa = job.minimumCgpa != null ? `<span>CGPA ${escapeHtml(job.minimumCgpa)}</span>` : "";
  return `<article class="job-card"><div class="job-card-top"><span class="company-mark">${escapeHtml(mark)}</span><span class="job-type-chip">${escapeHtml(job.jobType || "Opportunity")}</span></div><h3>${escapeHtml(job.jobRole)}</h3><p class="company">${escapeHtml(job.companyName)}</p><div class="job-meta">${location}${cgpa}</div>${job.jobDescription ? `<p class="job-description">${escapeHtml(job.jobDescription)}</p>` : ""}<div class="job-card-footer"><span class="job-skills">${skills ? escapeHtml(skills) : "Skills not specified"}</span><button class="apply-button" type="button" data-apply-job="${Number(job.jobId)}">${escapeHtml(applyLabel)}</button></div></article>`;
}

function renderJobs() {
  const query = $("job-search").value.trim().toLowerCase();
  const category = $("job-type-filter").value.toLowerCase();
  const filtered = data.jobs.filter((job) => {
    const text = `${job.companyName || ""} ${job.jobRole || ""}`.toLowerCase();
    return (!query || text.includes(query)) && (!category || String(job.jobType || "").toLowerCase() === category);
  });
  $("jobs-count").textContent = `${filtered.length} ${filtered.length === 1 ? "role" : "roles"}`;
  $("jobs-list").innerHTML = filtered.map((job) => jobCard(job)).join("");
  if (!filtered.length && data.jobs.length) setState("jobs-state", "No opportunities match those filters. Try another search.", "empty");
  else if (!data.jobs.length) setState("jobs-state", "There are no job listings yet. Check back soon for new opportunities.", "empty");
  else setState("jobs-state", "");
}

async function loadJobs(force = false) {
  if (loaded.has("jobs") && !force) { renderJobs(); return; }
  setState("jobs-state", "Loading opportunities…", "info");
  try {
    data.jobs = await apiRequest("/api/jobs");
    loaded.add("jobs");
    renderJobs();
    renderJobSelectors();
    updateMetrics();
  } catch (error) {
    stateError("jobs-state", error, "Could not load job listings.");
  }
}

async function applyToJob(jobId, button) {
  button.disabled = true;
  button.textContent = "Applying…";
  try {
    await apiRequest(`/api/students/${student.studentId}/applications`, {method:"POST", body:{jobId:Number(jobId)}});
    showToast("Application submitted. Nice work taking the next step.");
    loaded.delete("applications");
    $("application-status-filter").value = "";
    await loadApplications(true);
    updateMetrics();
  } catch (error) {
    showToast(error.message || "Your application could not be submitted.");
    button.disabled = false;
    button.textContent = "Apply";
  }
}

function renderApplications(list, targetId = "applications-list") {
  const target = $(targetId);
  if (!list.length) {
    target.innerHTML = `<div class="empty-inline">No applications yet. When you find a role you like, apply from the Jobs page.</div>`;
    return;
  }
  if (targetId === "dashboard-applications") {
    target.innerHTML = list.slice(0, 3).map((application) => `<div class="recent-application"><span class="recent-company-mark">${escapeHtml(String(application.companyName || "?").slice(0,1).toUpperCase())}</span><span class="recent-application-copy"><strong>${escapeHtml(application.jobRole)}</strong><small>${escapeHtml(application.companyName)} · ${escapeHtml(formatDate(application.applicationDate))}</small></span><span class="status-badge ${escapeHtml(String(application.status || "").toLowerCase())}">${escapeHtml(application.status)}</span></div>`).join("");
    return;
  }
  target.innerHTML = `<table class="application-table"><thead><tr><th>Role</th><th>Company</th><th>Applied</th><th>Status</th></tr></thead><tbody>${list.map((application) => `<tr><td><strong>${escapeHtml(application.jobRole)}</strong></td><td>${escapeHtml(application.companyName)}</td><td>${escapeHtml(formatDate(application.applicationDate))}</td><td><span class="status-badge ${escapeHtml(String(application.status || "").toLowerCase())}">${escapeHtml(application.status)}</span></td></tr>`).join("")}</tbody></table>`;
}

async function loadApplications(force = false) {
  const status = $("application-status-filter").value;
  const cacheKey = `applications:${status}`;
  if (loaded.has(cacheKey) && !force) {
    const cached = status ? data.applications.filter((item) => item.status?.toLowerCase() === status.toLowerCase()) : data.applications;
    renderApplications(cached);
    return;
  }
  setState("applications-state", "Loading your applications…", "info");
  $("applications-list").innerHTML = "";
  try {
    const query = status ? `?status=${encodeURIComponent(status)}` : "";
    const list = await apiRequest(`/api/students/${student.studentId}/applications${query}`);
    if (!status) {
      data.applications = list;
      loaded.add("applications");
    }
    else data.applications = [...data.applications.filter((item) => item.status?.toLowerCase() !== status.toLowerCase()), ...list];
    loaded.add(cacheKey);
    renderApplications(list);
    setState("applications-state", "");
    updateMetrics();
  } catch (error) {
    stateError("applications-state", error, "Could not load your applications.");
    $("applications-list").innerHTML = "";
    if ($("section-dashboard").classList.contains("active")) {
      $("dashboard-applications").innerHTML = `<div class="empty-inline">${escapeHtml(error.message || "Could not load your applications.")}</div>`;
    }
  }
}

async function loadDashboard() {
  setState("", "");
  await Promise.allSettled([loadJobs(), loadApplications(), loadResumes(), loadRecommendations()]);
  renderApplications(data.applications.slice(0, 3), "dashboard-applications");
  updateMetrics();
}

function updateMetrics() {
  $("metric-applications").textContent = loaded.has("applications") ? data.applications.length : "—";
  $("metric-jobs").textContent = loaded.has("jobs") ? data.jobs.length : "—";
  $("metric-resume").textContent = loaded.has("resumes") ? (data.resumes.length ? "Ready" : "Add one") : "—";
  $("metric-resume-note").textContent = data.resumes[0]?.fileName || "Your profile’s starting point";
  const matches = [...(data.recommendations?.itRecommendations || []), ...(data.recommendations?.coreRecommendations || [])];
  if (matches.length) {
    const best = matches.reduce((current, item) => Number(item.matchPercentage) > Number(current.matchPercentage) ? item : current);
    $("metric-match").textContent = `${Number(best.matchPercentage).toFixed(0)}%`;
    $("metric-match-note").textContent = `${best.companyName} · ${best.jobRole}`;
  } else if (data.recommendationError && !data.recommendationError.toLowerCase().includes("no uploaded resume")) {
    $("metric-match").textContent = "Retry";
    $("metric-match-note").textContent = "Recommendations are unavailable";
  } else if (loaded.has("recommendations") && !data.recommendations) {
    $("metric-match").textContent = "Add resume";
    $("metric-match-note").textContent = "Upload a resume to find a fit";
  } else if (loaded.has("recommendations")) {
    $("metric-match").textContent = "Explore";
    $("metric-match-note").textContent = "No matches to show yet";
  }
}

const sectionLoaders = {
  dashboard: loadDashboard,
  jobs: loadJobs,
  applications: loadApplications,
  resume: loadResumes,
  recommendations: loadRecommendations,
  "skill-gap": loadAnalysisOptions,
  roadmap: loadAnalysisOptions
};

function renderJobSelectors() {
  const options = data.jobs.map((job) => `<option value="${Number(job.jobId)}">${escapeHtml(job.companyName)} · ${escapeHtml(job.jobRole)}</option>`).join("");
  ["gap-job-select", "roadmap-job-select"].forEach((id) => {
    const select = $(id);
    const value = select.value;
    select.innerHTML = `<option value="">Choose a job</option>${options}`;
    if (value) select.value = value;
  });
}

function renderResumeSelectors() {
  const options = data.resumes.map((resume) => `<option value="${Number(resume.resumeId)}">${escapeHtml(resume.fileName)} · ${escapeHtml(formatDate(resume.uploadedAt))}</option>`).join("");
  ["gap-resume-select", "roadmap-resume-select"].forEach((id) => {
    const select = $(id);
    const value = select.value;
    select.innerHTML = `<option value="">Choose a resume</option>${options}`;
    if (value) select.value = value;
  });
}

function renderResumes() {
  $("resume-count").textContent = `${data.resumes.length} ${data.resumes.length === 1 ? "file" : "files"}`;
  if (!data.resumes.length) {
    setState("resume-state", "No resumes uploaded yet. Add a PDF above to unlock resume analysis and personalized matches.", "empty");
    $("resume-list").innerHTML = "";
  } else {
    setState("resume-state", "");
    $("resume-list").innerHTML = data.resumes.map((resume) => `<article class="resume-card"><span class="resume-file-icon" aria-hidden="true">PDF</span><span class="resume-card-main"><strong>${escapeHtml(resume.fileName)}</strong><small>Uploaded ${escapeHtml(formatDate(resume.uploadedAt))}</small></span>${resume.resumeScore == null ? `<span class="score-pill">Not scored</span>` : `<span class="score-pill">${Number(resume.resumeScore).toFixed(0)} score</span>`}<button class="secondary-action" type="button" data-analyze-resume="${Number(resume.resumeId)}">Analyze</button></article>`).join("");
  }
  renderResumeSelectors();
}

async function loadResumes(force = false) {
  if (loaded.has("resumes") && !force) { renderResumes(); return; }
  setState("resume-state", "Loading your resumes…", "info");
  try {
    data.resumes = await apiRequest(`/api/students/${student.studentId}/resumes`);
    loaded.add("resumes");
    renderResumes();
    updateMetrics();
  } catch (error) {
    stateError("resume-state", error, "Could not load your resumes.");
  }
}

function renderAnalysis(result) {
  const sections = result.detectedSections?.length ? result.detectedSections.map((item) => `<span class="skill-tag">${escapeHtml(item)}</span>`).join("") : `<span class="empty-inline">No recognized sections found</span>`;
  const skills = result.identifiedSkills?.length ? result.identifiedSkills.map((item) => `<span class="skill-tag">${escapeHtml(item)}</span>`).join("") : `<span class="empty-inline">No supported skills detected</span>`;
  $("resume-analysis-results").innerHTML = `<article class="results-card"><div class="panel-heading"><div><h3>Resume analysis</h3><p>Heuristic review of your resume content.</p></div><span class="score-pill">${Number(result.resumeScore).toFixed(0)} / 100</span></div><div class="skills-columns"><div class="skill-group"><h3>Detected skills</h3><div class="skill-tags">${skills}</div></div><div class="skill-group"><h3>Detected sections</h3><div class="skill-tags">${sections}</div></div></div><p class="analysis-criteria">${escapeHtml(result.scoringCriteria || "")}</p></article>`;
  $("resume-analysis-results").hidden = false;
}

async function analyzeResume(resumeId, button) {
  button.disabled = true;
  button.textContent = "Analyzing…";
  $("resume-analysis-results").hidden = true;
  try {
    const result = await apiRequest(`/api/students/${student.studentId}/resumes/${resumeId}/analyze`, {method:"POST"});
    renderAnalysis(result);
    await loadResumes(true);
    showToast("Resume analysis is ready.");
  } catch (error) {
    showToast(error.message || "Could not analyze this resume.");
    button.disabled = false;
    button.textContent = "Analyze";
  }
}

async function uploadResume(event) {
  event.preventDefault();
  const input = $("resume-file");
  const file = input.files?.[0];
  if (!file) { setState("resume-upload-state", "Choose a PDF file first.", "error"); return; }
  if (!file.name.toLowerCase().endsWith(".pdf") || (file.type && file.type !== "application/pdf")) {
    setState("resume-upload-state", "Please select a PDF file.", "error"); return;
  }
  if (file.size > 10 * 1024 * 1024) { setState("resume-upload-state", "The PDF must be 10 MB or smaller.", "error"); return; }
  const button = $("upload-button");
  button.disabled = true;
  button.textContent = "Uploading…";
  setState("resume-upload-state", "Uploading and reading your PDF…", "info");
  try {
    const form = new FormData();
    form.append("file", file);
    await apiRequest(`/api/students/${student.studentId}/resumes`, {method:"POST", body:form});
    input.value = "";
    $("file-label").textContent = "Choose a PDF to upload";
    setState("resume-upload-state", "Resume uploaded. You can analyze it below.", "success");
    $("resume-analysis-results").hidden = true;
    loaded.delete("recommendations");
    await loadResumes(true);
    await loadRecommendations(true);
    updateMetrics();
  } catch (error) {
    setState("resume-upload-state", error.message || "The resume could not be uploaded.", "error");
  } finally {
    button.disabled = false;
    button.innerHTML = 'Upload resume <span aria-hidden="true">→</span>';
  }
}

function renderRecommendationGroup(items, targetId) {
  $(targetId).innerHTML = items.map((item) => {
    const matched = (item.matchingSkills || []).slice(0, 4).map((skill) => `<span class="skill-tag">${escapeHtml(skill)}</span>`).join("");
    const missing = (item.missingSkills || []).slice(0, 4).map((skill) => `<span class="skill-tag missing">${escapeHtml(skill)}</span>`).join("");
    return `<article class="recommendation-card"><div class="job-card-top"><div><h3>${escapeHtml(item.jobRole)}</h3><p>${escapeHtml(item.companyName)}</p></div><span class="job-type-chip">${escapeHtml(item.jobType)}</span></div><div class="match-row"><div class="match-track"><i style="width:${Math.max(0, Math.min(100, Number(item.matchPercentage) || 0))}%"></i></div><span class="match-label">${Number(item.matchPercentage).toFixed(0)}% match</span></div><div class="skill-tags">${matched}${missing}</div><p class="recommendation-reason">${escapeHtml(item.recommendationExplanation || "Skill match based on your latest resume.")}</p><p class="recommendation-eligibility">${escapeHtml(item.eligibilityExplanation || "Eligibility requirements checked.")}</p><button class="apply-button" type="button" data-apply-job="${Number(item.jobId)}">Apply</button><button class="text-button analyze-match" type="button" data-gap-job="${Number(item.jobId)}">View skill gap</button></article>`;
  }).join("");
  if (!items.length) $(targetId).innerHTML = `<div class="empty-inline">No matching roles in this category yet.</div>`;
}

async function loadRecommendations(force = false) {
  if (loaded.has("recommendations") && !force) { renderRecommendations(); return; }
  const cgpaText = $("recommendation-cgpa").value.trim();
  if (cgpaText) {
    const cgpaValue = Number(cgpaText);
    if (!Number.isFinite(cgpaValue) || cgpaValue < 0 || cgpaValue > 10) {
      setState("recommendation-state", "Enter a CGPA between 0.0 and 10.0.", "error");
      return;
    }
  }
  setState("recommendation-state", "Finding roles that fit your skills…", "info");
  try {
    const cgpaQuery = cgpaText ? `?cgpa=${encodeURIComponent(cgpaText)}` : "";
    data.recommendations = await apiRequest(`/api/students/${student.studentId}/recommendations${cgpaQuery}`);
    data.recommendationError = null;
    loaded.add("recommendations");
    renderRecommendations();
    updateMetrics();
  } catch (error) {
    data.recommendations = null;
    data.recommendationError = error.message || "Recommendations unavailable";
    if (error.message?.toLowerCase().includes("no uploaded resume")) setState("recommendation-state", "Upload a resume first. Recommendations are based on your latest resume.", "empty");
    else stateError("recommendation-state", error, "Could not load recommendations.");
    loaded.add("recommendations");
    renderRecommendationGroup([], "it-recommendations");
    renderRecommendationGroup([], "core-recommendations");
    $("it-count").textContent = "0";
    $("core-count").textContent = "0";
    updateMetrics();
  }
}

function renderRecommendations() {
  const cgpaProvided = $("recommendation-cgpa").value.trim();
  const it = data.recommendations?.itRecommendations || [];
  const core = data.recommendations?.coreRecommendations || [];
  $("it-count").textContent = String(it.length);
  $("core-count").textContent = String(core.length);
  renderRecommendationGroup(it, "it-recommendations");
  renderRecommendationGroup(core, "core-recommendations");
  const notices = [];
  if (data.recommendations?.jobsSkippedWithoutValidRequirements) notices.push(`${data.recommendations.jobsSkippedWithoutValidRequirements} listing(s) had no usable skill requirements.`);
  if (data.recommendations?.jobsSkippedWithoutMatchingSkills) notices.push(`${data.recommendations.jobsSkippedWithoutMatchingSkills} listing(s) had no matching resume skills.`);
  if (data.recommendations?.jobsSkippedForCgpa) {
    notices.push(cgpaProvided
      ? `${data.recommendations.jobsSkippedForCgpa} listing(s) were below your entered CGPA.`
      : `${data.recommendations.jobsSkippedForCgpa} listing(s) require a CGPA; enter yours to check eligibility.`);
  }
  setState("recommendation-state", notices.join(" "), notices.length ? "info" : "");
}

async function loadAnalysisOptions() {
  await Promise.all([loadResumes(), loadJobs()]);
  renderResumeSelectors();
  renderJobSelectors();
}

async function analyzeSkillGap() {
  const resumeId = $("gap-resume-select").value;
  const jobId = $("gap-job-select").value;
  if (!resumeId || !jobId) { setState("gap-state", "Choose both a resume and an opportunity to continue.", "error"); return; }
  const button = $("analyze-gap-button");
  button.disabled = true;
  button.textContent = "Analyzing…";
  setState("gap-state", "Comparing your resume with this role…", "info");
  $("gap-results").hidden = true;
  try {
    const result = await apiRequest(`/api/students/${student.studentId}/resumes/${resumeId}/jobs/${jobId}/skill-gap`);
    renderSkillGap(result);
    setState("gap-state", "");
  } catch (error) {
    stateError("gap-state", error, "Could not analyze this skill gap.");
  } finally {
    button.disabled = false;
    button.innerHTML = 'Analyze skills <span aria-hidden="true">→</span>';
  }
}

function renderSkillGap(result) {
  const coverage = Math.max(0, Math.min(100, Number(result.skillCoveragePercentage) || 0));
  const existing = (result.existingSkills || []).map((skill) => `<span class="skill-tag">${escapeHtml(skill)}</span>`).join("") || `<span class="empty-inline">No matched skills found</span>`;
  const missing = (result.missingSkills || []).map((skill) => `<span class="skill-tag missing">${escapeHtml(skill)}</span>`).join("") || `<span class="empty-inline">You cover all listed skills</span>`;
  const priorities = (result.prioritizedMissingSkills || []).map((item) => `<div class="priority-item"><span class="priority-badge">${escapeHtml(item.priority)}</span><span><strong>${escapeHtml(item.skill)}</strong><small>${escapeHtml(item.suggestion)}</small></span></div>`).join("");
  $("gap-results").innerHTML = `<article class="results-card"><div class="coverage-overview"><div class="coverage-ring" style="--coverage:${coverage}%"><strong>${coverage.toFixed(0)}%</strong></div><div class="coverage-copy"><h2>${escapeHtml(result.jobRole)} · ${escapeHtml(result.companyName)}</h2><p>${escapeHtml(result.strengthsSummary || "Your current skills are compared with the listed requirements.")} ${escapeHtml(result.missingSkillsSummary || "")}</p></div></div><div class="skills-columns"><div class="skill-group"><h3>Skills you have</h3><div class="skill-tags">${existing}</div></div><div class="skill-group"><h3>Skills to build</h3><div class="skill-tags">${missing}</div></div></div>${priorities ? `<div class="priority-list">${priorities}</div>` : ""}</article>`;
  $("gap-results").hidden = false;
}

async function createRoadmap() {
  const resumeId = $("roadmap-resume-select").value;
  const jobId = $("roadmap-job-select").value;
  if (!resumeId || !jobId) { setState("roadmap-state", "Choose both a resume and an opportunity to create a roadmap.", "error"); return; }
  const button = $("create-roadmap-button");
  button.disabled = true;
  button.textContent = "Building plan…";
  setState("roadmap-state", "Putting together a practical learning plan…", "info");
  $("roadmap-results").hidden = true;
  try {
    const result = await apiRequest(`/api/students/${student.studentId}/resumes/${resumeId}/jobs/${jobId}/learning-roadmap`);
    renderRoadmap(result);
    setState("roadmap-state", "");
  } catch (error) {
    stateError("roadmap-state", error, "Could not create a learning roadmap.");
  } finally {
    button.disabled = false;
    button.innerHTML = 'Create roadmap <span aria-hidden="true">→</span>';
  }
}

function renderRoadmap(result) {
  const weeks = (result.weeklyPlan || []).map((week) => `<article class="week-card"><div class="week-label">WEEK ${Number(week.weekNumber)}</div><div><h3>${escapeHtml((week.focusSkills || []).join(" · ") || "Build your foundation")}</h3><ul>${(week.activities || []).map((activity) => `<li>${escapeHtml(activity)}</li>`).join("")}</ul></div></article>`).join("");
  const plans = (result.skills || []).map((plan) => `<article class="skill-plan"><div class="skill-plan-top"><h3>${escapeHtml(plan.skill)}</h3><span class="priority-level">${escapeHtml(plan.priority)} · ${Number(plan.estimatedDurationWeeks)} ${Number(plan.estimatedDurationWeeks) === 1 ? "week" : "weeks"}</span></div>${(plan.learningObjectives || []).length ? `<p><strong>Focus:</strong> ${escapeHtml(plan.learningObjectives.join(" · "))}</p>` : ""}${(plan.suggestedStudyActivities || []).length ? `<p><strong>Practice:</strong> ${escapeHtml(plan.suggestedStudyActivities.join(" · "))}</p>` : ""}${plan.miniProjectOrExercise ? `<p><strong>Try this:</strong> ${escapeHtml(plan.miniProjectOrExercise)}</p>` : ""}</article>`).join("");
  $("roadmap-results").innerHTML = `<div class="roadmap-summary"><div><h2>${escapeHtml(result.jobRole)} learning plan</h2><p>${escapeHtml(result.methodology || "A role-focused plan based on your current skill gaps.")}</p></div><span class="duration-chip">${Number(result.totalEstimatedDurationWeeks)} ${Number(result.totalEstimatedDurationWeeks) === 1 ? "week" : "weeks"}</span></div>${weeks ? `<div class="week-list">${weeks}</div>` : `<div class="state-message" data-kind="empty">No weekly plan is available for this combination.</div>`}${plans ? `<div class="section-heading"><div><div class="section-eyebrow">SKILL-BY-SKILL</div><h2>Ways to build each skill</h2></div></div><div class="skill-plan-list">${plans}</div>` : ""}`;
  $("roadmap-results").hidden = false;
}

document.querySelectorAll(".nav-item").forEach((button) => button.addEventListener("click", () => showSection(button.dataset.section)));
document.querySelectorAll("[data-go]").forEach((button) => button.addEventListener("click", () => showSection(button.dataset.go)));
$("mobile-menu").addEventListener("click", () => {
  const open = $("sidebar").classList.toggle("open");
  $("mobile-menu").setAttribute("aria-expanded", String(open));
});
$("profile-button").addEventListener("click", () => window.dispatchEvent(new CustomEvent("student-sign-out-request")));

async function signOut() {
  try {
    await apiRequest("/logout", {method:"POST"});
    sessionStorage.removeItem("placementAssistantStudent");
    window.location.assign("/student/index.html");
  } catch (error) {
    showToast(error.message || "Could not sign out. Please try again.");
  }
}

window.addEventListener("student-sign-out-request", signOut);
$("job-search").addEventListener("input", renderJobs);
$("job-type-filter").addEventListener("change", renderJobs);
$("application-status-filter").addEventListener("change", () => loadApplications(true));
$("refresh-recommendations").addEventListener("click", () => loadRecommendations(true));
$("recommendation-cgpa").addEventListener("input", () => {
  loaded.delete("recommendations");
  data.recommendations = null;
  renderRecommendationGroup([], "it-recommendations");
  renderRecommendationGroup([], "core-recommendations");
  $("it-count").textContent = "0";
  $("core-count").textContent = "0";
  updateMetrics();
  setState("recommendation-state", "Refresh matches to apply the CGPA eligibility check.", "info");
});
$("resume-form").addEventListener("submit", uploadResume);
$("resume-file").addEventListener("change", () => {
  const file = $("resume-file").files?.[0];
  $("file-label").textContent = file?.name || "Choose a PDF to upload";
  setState("resume-upload-state", "");
});
$("analyze-gap-button").addEventListener("click", analyzeSkillGap);
$("create-roadmap-button").addEventListener("click", createRoadmap);
document.addEventListener("click", (event) => {
  const applyButton = event.target.closest("[data-apply-job]");
  if (applyButton) applyToJob(applyButton.dataset.applyJob, applyButton);
  const analyzeButton = event.target.closest("[data-analyze-resume]");
  if (analyzeButton) analyzeResume(analyzeButton.dataset.analyzeResume, analyzeButton);
  const gapButton = event.target.closest("[data-gap-job]");
  if (gapButton) {
    showSection("skill-gap");
    loadAnalysisOptions().then(() => {
      $("gap-job-select").value = gapButton.dataset.gapJob;
      if (data.resumes.length) analyzeSkillGap();
    });
  }
});

if (student) {
  populateProfile();
  showSection("dashboard");
}
