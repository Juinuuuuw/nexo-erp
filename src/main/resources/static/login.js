const form = document.querySelector('#loginForm');
const errorBox = document.querySelector('#loginError');

fetch('/api/auth/me').then((response) => {
  if (response.ok) location.replace('/');
}).catch(() => {});

form.addEventListener('submit', async (event) => {
  event.preventDefault();
  if (!form.reportValidity()) return;
  const button = document.querySelector('#loginButton');
  button.disabled = true;
  button.textContent = 'Entrando...';
  errorBox.hidden = true;
  try {
    const response = await fetch('/api/auth/login', {
      method: 'POST', headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ email: document.querySelector('#loginEmail').value,
        senha: document.querySelector('#loginPassword').value })
    });
    const body = await response.json();
    if (!response.ok) throw new Error(body.erro || 'Não foi possível entrar.');
    location.replace('/');
  } catch (error) {
    errorBox.textContent = error.message;
    errorBox.hidden = false;
    button.disabled = false;
    button.innerHTML = 'Entrar no Nexo <span>→</span>';
  }
});
