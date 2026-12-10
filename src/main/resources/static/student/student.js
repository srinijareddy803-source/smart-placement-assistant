const $ = (id) => document.getElementById(id);
const authForm = $("auth-form");
let mode = "login";

function showMessage(message, kind = "info") {
  const box = $("form-message");
  box.textContent = message;
  box.className = `message ${kind}`;
  box.hidden = false;
}

function clearMessage() {
  const box = $("form-message");
  box.textContent = "";
  box.hidden = true;
  box.className = "message";
}

function getCookie(name) {
  const prefix = `${name}=`;
  const entry = document.cookie.split(";").map((part) => part.trim()).find((part) => part.startsWith(prefix));
  if (!entry) return "";
  try {
    return decodeURIComponent(entry.slice(prefix.length));
  } catch (_) {
    return entry.slice(prefix.length);
  }
}

async function refreshCsrfToken() {
  const response = await fetch("/", {method: "GET", credentials: "same-origin", cache: "no-store"});
  if (!response.ok) throw new Error("Could not prepare a secure request. Please refresh and try again.");
  const token = getCookie("XSRF-TOKEN");
  if (!token) throw new Error("The security cookie is unavailable. Check that cookies are enabled and the site is using HTTPS.");
  return token;
}

async function postJson(url, body, csrfToken) {
  const response = await fetch(url, {
    method: "POST",
    credentials: "same-origin",
    headers: {"Content-Type": "application/json", "X-XSRF-TOKEN": csrfToken},
    body: JSON.stringify(body)
  });

  let payload = null;
  try { payload = await response.json(); } catch (_) { /* use a safe generic message below */ }

  if (!response.ok) {
    const message = payload?.message || (response.status === 409
      ? "An account with this email already exists. Sign in instead."
      : response.status === 401
        ? "That email and password combination was not recognized."
        : `We couldn't complete that request (${response.status}). Please try again.`);
    throw new Error(message);
  }
  return payload;
}

function setMode(nextMode) {
  mode = nextMode;
  const registering = mode === "register";
  $("login-tab").classList.toggle("active", !registering);
  $("register-tab").classList.toggle("active", registering);
  $("login-tab").setAttribute("aria-selected", String(!registering));
  $("register-tab").setAttribute("aria-selected", String(registering));
  $("name-field").hidden = !registering;
  $("optional-fields").hidden = !registering;
  $("full-name").required = registering;
  $("password").minLength = registering ? 8 : 0;
  $("password").maxLength = registering ? 72 : 256;
  $("password").autocomplete = registering ? "new-password" : "current-password";
  $("password-note").hidden = !registering;
  $("form-title").textContent = registering ? "Create your account" : "Welcome back";
  $("form-subtitle").textContent = registering
    ? "Set up your profile and take the first step."
    : "Sign in to continue building your future.";
  $("submit-label").textContent = registering ? "Create account" : "Sign in";
  $("password-toggle").textContent = "Show";
  $("password-toggle").setAttribute("aria-label", "Show password");
  $("password-toggle").setAttribute("aria-pressed", "false");
  $("password").type = "password";
  clearMessage();
}

function setBusy(isBusy, label = "Please wait…") {
  const button = $("submit-button");
  button.disabled = isBusy;
  $("submit-label").textContent = isBusy ? label : mode === "register" ? "Create account" : "Sign in";
}

function initials(name) {
  return String(name || "Student").trim().split(/\s+/).slice(0, 2).map((part) => part[0]).join("").toUpperCase();
}

async function signIn(email, password) {
  const token = await refreshCsrfToken();
  const student = await postJson("/api/students/login", {email, password}, token);
  // Login rotates JSESSIONID and invalidates the pre-authentication CSRF token.
  // This safe request obtains a new token for the authenticated session.
  await refreshCsrfToken();
  sessionStorage.setItem("placementAssistantStudent", JSON.stringify({
    studentId: student.studentId,
    fullName: student.fullName,
    email: student.email,
    degree: student.degree,
    graduationYear: student.graduationYear
  }));
  showSignedIn(student);
}

function showSignedIn(student) {
  $("auth-view").hidden = true;
  $("signed-in-view").hidden = false;
  $("welcome-name").textContent = `Welcome, ${student.fullName || "student"}`;
  $("account-email").textContent = student.email || "";
  $("account-degree").textContent = student.degree || "Student account";
  $("account-initials").textContent = initials(student.fullName);
}

async function handleSubmit(event) {
  event.preventDefault();
  clearMessage();

  if (!authForm.reportValidity()) return;
  const email = $("email").value.trim();
  const password = $("password").value;
  setBusy(true, mode === "register" ? "Creating account…" : "Signing in…");

  try {
    if (mode === "register") {
      const fullName = $("full-name").value.trim();
      const degree = $("degree").value.trim();
      const graduationYearValue = $("graduation-year").value.trim();
      const request = {fullName, email, password};
      if (degree) request.degree = degree;
      if (graduationYearValue) request.graduationYear = Number(graduationYearValue);

      const csrfToken = await refreshCsrfToken();
      await postJson("/api/students/register", request, csrfToken);
      showMessage("Your account is ready. Signing you in…", "success");
    }
    await signIn(email, password);
  } catch (error) {
    showMessage(error.message || "Something went wrong. Please try again.", "error");
    if (error.message?.includes("account already exists")) setMode("login");
  } finally {
    setBusy(false);
  }
}

async function signOut() {
  const button = $("sign-out-button");
  button.disabled = true;
  button.textContent = "Signing out…";
  try {
    const token = await refreshCsrfToken();
    const response = await fetch("/logout", {
      method: "POST",
      credentials: "same-origin",
      headers: {"X-XSRF-TOKEN": token}
    });
    if (!response.ok) throw new Error(`Sign out failed (${response.status}). Please try again.`);
    window.location.reload();
  } catch (error) {
    button.disabled = false;
    button.textContent = "Sign out";
    showMessage(error.message || "Could not sign out. Please try again.", "error");
  }
}

document.querySelectorAll(".mode-tab").forEach((tab) => {
  tab.addEventListener("click", () => setMode(tab.dataset.mode));
});
authForm.addEventListener("submit", handleSubmit);
$("password-toggle").addEventListener("click", () => {
  const isVisible = $("password").type === "text";
  $("password").type = isVisible ? "password" : "text";
  $("password-toggle").textContent = isVisible ? "Show" : "Hide";
  $("password-toggle").setAttribute("aria-label", isVisible ? "Show password" : "Hide password");
  $("password-toggle").setAttribute("aria-pressed", String(!isVisible));
});
$("sign-out-button").addEventListener("click", signOut);

if (new URLSearchParams(window.location.search).get("session") === "expired") {
  showMessage("Your student session expired. Please sign in again.", "info");
}
