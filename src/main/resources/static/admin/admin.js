const $ = (id) => document.getElementById(id);
const knownStatuses = ["Applied", "Shortlisted", "Interview", "Selected", "Rejected"];
let toastTimer;

function escapeHtml(value) {
  return String(value ?? "").replace(/[&<>"']/g, (char) => ({"&":"&amp;","<":"&lt;",">":"&gt;","\"":"&quot;","'":"&#39;"}[char]));
}

function csrfToken() {
  const item = document.cookie.split(";").map((part) => part.trim()).find((part) => part.startsWith("XSRF-TOKEN="));
  return item ? decodeURIComponent(item.slice("XSRF-TOKEN=".length)) : "";
}

async function request(url, options = {}) {
  const method = (options.method || "GET").toUpperCase();
  const headers = new Headers(options.headers || {});
  if (options.body) headers.set("Content-Type", "application/json");
  if (!["GET", "HEAD", "OPTIONS", "TRACE"].includes(method)) headers.set("X-XSRF-TOKEN", csrfToken());
  const response = await fetch(url, {...options, method, headers, credentials: "same-origin"});
  if (response.status === 401) { window.location.assign("/login"); throw new Error("Please sign in to the admin dashboard."); }
  if (!response.ok) {
    let message = `Request failed (${response.status})`;
    try { message = (await response.json()).message || message; } catch (_) { /* retain generic message */ }
    throw new Error(message);
  }
  if (response.status === 204) return null;
  return response.json();
}

function notify(message) {
  const toast = $("toast"); toast.textContent = message; toast.classList.add("visible");
  clearTimeout(toastTimer); toastTimer = setTimeout(() => toast.classList.remove("visible"), 3200);
}

function showError(error) { notify(error.message || "Something went wrong."); }

function navigate(section) {
  document.querySelectorAll(".section-view").forEach((node) => node.classList.toggle("hidden", node.id !== section));
  document.querySelectorAll(".nav-link").forEach((node) => node.classList.toggle("active", node.dataset.section === section));
  const titles = {overview:"Overview", students:"Students", jobs:"Job listings", applications:"Applications"};
  $("page-title").textContent = titles[section] || "Overview";
  history.replaceState(null, "", `#${section}`);
  if (section === "students") loadStudents();
  if (section === "jobs") loadJobs();
  if (section === "applications") loadApplications();
}

async function loadStats() {
  try {
    const stats = await request("/api/admin/dashboard/stats");
    $("stat-students").textContent = stats.totalStudents;
    $("stat-jobs").textContent = stats.totalJobs;
    $("stat-it").textContent = stats.itJobs;
    $("stat-core").textContent = stats.coreJobs;
    $("stat-applications").textContent = stats.totalApplications;
    $("status-stats").innerHTML = knownStatuses.map((status) => `<div class="status-item"><span>${status}</span><strong>${stats.applicationsByStatus?.[status] ?? 0}</strong></div>`).join("");
  } catch (error) { showError(error); }
}

async function loadStudents() {
  try {
    const students = await request("/api/admin/students");
    $("students-body").innerHTML = students.map((student) => `<tr><td><strong>${escapeHtml(student.fullName)}</strong></td><td>${escapeHtml(student.email)}</td><td>${escapeHtml(student.degree || "—")}</td><td>${escapeHtml(student.graduationYear || "—")}</td><td><button class="table-action" data-student="${student.studentId}">View details</button></td></tr>`).join("");
    $("students-empty").classList.toggle("hidden", students.length > 0);
  } catch (error) { showError(error); }
}

async function showStudent(studentId) {
  try {
    const student = await request(`/api/admin/students/${studentId}`);
    $("student-details").innerHTML = `<h2>${escapeHtml(student.fullName)}</h2><div class="detail-grid"><div><span>Student ID</span><strong>${student.studentId}</strong></div><div><span>Email</span><strong>${escapeHtml(student.email)}</strong></div><div><span>Degree</span><strong>${escapeHtml(student.degree || "Not provided")}</strong></div><div><span>Graduation year</span><strong>${escapeHtml(student.graduationYear || "Not provided")}</strong></div></div>`;
    $("student-dialog").showModal();
  } catch (error) { showError(error); }
}

async function loadJobs() {
  try {
    const jobs = await request("/api/jobs");
    $("jobs-body").innerHTML = jobs.map((job) => `<tr><td><strong>${escapeHtml(job.companyName)}</strong></td><td>${escapeHtml(job.jobRole)}</td><td><span class="status-badge">${escapeHtml(job.jobType || "—")}</span></td><td>${escapeHtml(job.location || "—")}</td><td><div class="action-group"><button class="table-action" data-edit-job="${job.jobId}">Edit</button><button class="table-action danger-link" data-delete-job="${job.jobId}">Delete</button></div></td></tr>`).join("");
    $("jobs-empty").classList.toggle("hidden", jobs.length > 0);
    window.adminJobs = jobs;
  } catch (error) { showError(error); }
}

async function loadApplications() {
  const query = new URLSearchParams();
  const company = $("filter-company").value.trim(); const role = $("filter-role").value.trim(); const status = $("filter-status").value;
  if (company) query.set("company", company); if (role) query.set("role", role); if (status) query.set("status", status);
  try {
    const applications = await request(`/api/admin/applications?${query.toString()}`);
    $("applications-body").innerHTML = applications.map((application) => {
      const statusClass = application.status.toLowerCase();
      return `<tr><td><strong>${escapeHtml(application.studentName)}</strong><div class="muted-cell">ID ${application.studentId}</div></td><td>${escapeHtml(application.companyName)}</td><td>${escapeHtml(application.jobRole)}</td><td>${escapeHtml(new Date(application.applicationDate).toLocaleString())}</td><td><span class="status-badge ${escapeHtml(statusClass)}">${escapeHtml(application.status)}</span></td></tr>`;
    }).join("");
    $("applications-empty").classList.toggle("hidden", applications.length > 0);
  } catch (error) { showError(error); }
}

function resetJobForm() {
  $("job-form").reset(); $("job-id").value = ""; $("job-form-title").textContent = "Add a job"; $("job-form-panel").classList.add("hidden");
}

function beginEdit(jobId) {
  const job = (window.adminJobs || []).find((item) => item.jobId === Number(jobId)); if (!job) return;
  $("job-id").value = job.jobId; $("company-name").value = job.companyName; $("job-role").value = job.jobRole;
  $("job-type").value = job.jobType || ""; $("job-location").value = job.location || ""; $("job-cgpa").value = job.minimumCgpa ?? "";
  $("job-link").value = job.applicationLink || ""; $("job-skills").value = job.requiredSkills || ""; $("job-description").value = job.jobDescription || "";
  $("job-form-title").textContent = "Edit job listing"; $("job-form-panel").classList.remove("hidden"); $("job-form-panel").scrollIntoView({behavior:"smooth"});
}

async function submitJob(event) {
  event.preventDefault();
  const jobId = $("job-id").value;
  const payload = {companyName:$("company-name").value.trim(), jobRole:$("job-role").value.trim(), jobType:$("job-type").value,
    location:$("job-location").value.trim() || null, minimumCgpa:$("job-cgpa").value || null, applicationLink:$("job-link").value.trim() || null,
    requiredSkills:$("job-skills").value.trim() || null, jobDescription:$("job-description").value.trim() || null};
  try {
    await request(jobId ? `/api/jobs/${jobId}` : "/api/jobs", {method:jobId ? "PUT" : "POST", body:JSON.stringify(payload)});
    resetJobForm(); await loadJobs(); await loadStats(); notify(jobId ? "Job listing updated." : "Job listing created.");
  } catch (error) { showError(error); }
}

async function deleteJob(jobId) {
  if (!window.confirm("Delete this job listing? Jobs with student applications cannot be deleted.")) return;
  try { await request(`/api/jobs/${jobId}`, {method:"DELETE"}); await loadJobs(); await loadStats(); notify("Job listing deleted."); }
  catch (error) { showError(error); }
}

document.querySelectorAll(".nav-link").forEach((link) => link.addEventListener("click", (event) => { event.preventDefault(); navigate(link.dataset.section); }));
$("logout-form").addEventListener("submit", (event) => {
  const csrf = document.createElement("input"); csrf.type = "hidden"; csrf.name = "_csrf"; csrf.value = csrfToken(); event.currentTarget.appendChild(csrf);
});
document.querySelectorAll("[data-go]").forEach((button) => button.addEventListener("click", () => navigate(button.dataset.go)));
$("new-job-button").addEventListener("click", () => { resetJobForm(); $("job-form-panel").classList.remove("hidden"); $("job-form-panel").scrollIntoView({behavior:"smooth"}); });
$("cancel-job").addEventListener("click", resetJobForm); $("cancel-job-secondary").addEventListener("click", resetJobForm);
$("job-form").addEventListener("submit", submitJob);
$("students-body").addEventListener("click", (event) => { const button = event.target.closest("[data-student]"); if (button) showStudent(button.dataset.student); });
$("jobs-body").addEventListener("click", (event) => { const edit = event.target.closest("[data-edit-job]"); const del = event.target.closest("[data-delete-job]"); if (edit) beginEdit(edit.dataset.editJob); if (del) deleteJob(del.dataset.deleteJob); });
$("application-filters").addEventListener("submit", (event) => { event.preventDefault(); loadApplications(); });
$("application-filters").addEventListener("reset", () => setTimeout(loadApplications, 0));
$("clear-filters").addEventListener("click", () => setTimeout(loadApplications, 0));

loadStats();
const initialSection = location.hash.slice(1);
if (["students", "jobs", "applications"].includes(initialSection)) navigate(initialSection);
