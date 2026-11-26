const form = document.getElementById("loginForm");
const errorMessage = document.getElementById("loginError");
const submitButton = document.getElementById("loginButton");

async function checkExistingSession() {
  try {
    const response = await fetch("/api/auth/session");
    if (response.ok) location.replace("/");
  } catch (error) {
    errorMessage.textContent = "The campus server is unavailable. Try again when it is back online.";
    errorMessage.hidden = false;
  }
}

form.addEventListener("submit", async (event) => {
  event.preventDefault();
  errorMessage.hidden = true;
  submitButton.disabled = true;
  submitButton.textContent = "Checking access…";

  const credentials = Object.fromEntries(new FormData(form).entries());
  try {
    const response = await fetch("/api/auth/login", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(credentials)
    });
    const result = await response.json();
    if (response.ok) {
      location.replace("/");
      return;
    }
    errorMessage.textContent = result.error || "Sign in could not be completed.";
  } catch (error) {
    errorMessage.textContent = "The campus server is unavailable. Try again when it is back online.";
  } finally {
    submitButton.disabled = false;
    submitButton.innerHTML = 'Sign in <span aria-hidden="true">→</span>';
    errorMessage.hidden = false;
  }
});

checkExistingSession();
