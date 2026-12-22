const root = document.querySelector('#admin');
const dialogue = document.querySelector('#admin-dialog');
let csrf;
let session;
let view = 'kyc';
const escape = value => String(value ?? '').replace(/[&<>"']/g, char =>
  ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'})[char]);
const url = encodeURIComponent;
const alerts = document.querySelector('#admin-alert');

async function api(path, method = 'GET', data) {
  const response = await fetch(`/api/admin${path}`, {
    method, headers: {'Content-Type':'application/json', 'X-CSRF-Token': csrf || ''},
    body: data === undefined ? undefined : JSON.stringify(data)
  });
  if (response.status === 204) return;
  const result = await response.json().catch(() => ({}));
  if (!response.ok) throw new Error(result.message || `Request failed (${response.status}).`);
  return result;
}
async function refresh() {
  session = await api('/session');
  csrf = session.csrf;
}
function error(error) { alerts.textContent = error.message; }
function listen(parent, selector, handler) {
  parent.querySelectorAll(selector).forEach(node => node.addEventListener('click', async () => {
    alerts.textContent = '';
    node.disabled = true;
    try { await handler(node); } catch (failure) { error(failure); } finally { node.disabled = false; }
  }));
}
function submit(form, fn) {
  form.addEventListener('submit', async event => {
    event.preventDefault();
    alerts.textContent = '';
    const button = form.querySelector('[type="submit"]');
    button.disabled = true;
    try { await fn(Object.fromEntries(new FormData(form))); } catch (failure) { error(failure); } finally { button.disabled = false; }
  });
}
function confirm(title, explanation, action, username = '') {
  dialogue.innerHTML = `<form class="stack"><h2>${escape(title)}</h2><p>${escape(explanation)}</p>
    ${username ? `<label>Type ${escape(username)} to confirm<input name="username" autocomplete="off" required></label>` : ''}
    <div class="row"><button type="submit" class="primary">Confirm</button><button type="button" data-cancel>Cancel</button></div></form>`;
  listen(dialogue, '[data-cancel]', () => dialogue.close());
  submit(dialogue.querySelector('form'), async data => {
    if (username && data.username !== username) throw new Error('Type the exact username to confirm.');
    await action(data);
    dialogue.close();
  });
  dialogue.showModal();
}
async function list(target, endpoint, insert) {
  let offset = 0;
  async function next() {
    const items = await api(`${endpoint}${endpoint.includes('?') ? '&' : '?'}offset=${offset}`);
    items.forEach(insert);
    if (!offset && !items.length) target.textContent = 'No records found.';
    offset += items.length;
    if (items.length === 30) {
      target.insertAdjacentHTML('beforeend', '<button type="button" data-more>Load more</button>');
      listen(target, '[data-more]', async button => { button.remove(); await next(); });
    }
  }
  await next();
}
async function users(target) {
  target.innerHTML = `<form class="search-form"><input name="query" aria-label="Search accounts" placeholder="Username or email">
    <button type="submit" class="primary">Search</button></form><div class="stack" data-list></div><div class="stack" data-content></div>`;
  const results = target.querySelector('[data-list]');
  const content = target.querySelector('[data-content]');
  async function search(query) {
    results.replaceChildren();
    await list(results, `/users?q=${url(query)}`, user => {
      results.insertAdjacentHTML('beforeend', `<article class="card panel stack">
        <div><strong>@${escape(user.username)}</strong><p>${escape(user.email)}</p><small>${user.verified ? 'Email verified' : 'Email unverified'}${user.suspended ? ' · Suspended' : ''}</small></div>
        <div class="row wrap"><button type="button" data-content>Posts and comments</button>
        <button type="button" data-suspend>${user.suspended ? 'Restore access' : 'Suspend'}</button>
        <button type="button" data-delete class="danger">Delete permanently</button></div></article>`);
      const row = results.lastElementChild;
      listen(row, '[data-suspend]', () => confirm(user.suspended ? 'Restore access?' : 'Suspend account?',
        user.suspended ? 'The user will be able to sign in again.' : 'The user will be signed out and unable to log in.', async () => {
          await api(`/users/${url(user.username)}/suspension`, 'PUT', {value: !user.suspended});
          await search(query);
        }));
      listen(row, '[data-delete]', () => confirm(`Delete @${user.username}?`,
        'This permanently removes the account, posts, photos, videos, comments, likes, follows, blocks, notifications, any archived conversations, and KYC requests. Administrative audit records are retained.',
        async data => { await api(`/users/${url(user.username)}`, 'DELETE', data); content.replaceChildren(); await search(query); }, user.username));
      listen(row, '[data-content]', () => userContent(content, user.username));
    });
  }
  submit(target.querySelector('form'), data => search(data.query));
  await search('');
}
async function userContent(target, username) {
  target.innerHTML = `<h2>Content by @${escape(username)}</h2><div class="stack" data-posts></div><div class="stack" data-comments></div>`;
  for (const category of ['posts','comments']) {
    const result = target.querySelector(`[data-${category}]`);
    await list(result, `/${category}?username=${url(username)}`, item => {
      result.insertAdjacentHTML('beforeend', `<article class="card panel row between wrap">
        <span>${escape(item.caption ?? item.body ?? '(media post)')}</span><button type="button" data-remove>Remove ${category.slice(0,-1)}</button></article>`);
      listen(result.lastElementChild, '[data-remove]', () => confirm('Remove this content?', 'This permanently deletes the selected content and its related records.',
        async () => { await api(`/${category}/${url(item.id)}`, 'DELETE'); await userContent(target, username); }));
    });
  }
}
async function kyc(target) {
  await list(target, '/kyc', item => {
    const samples = item.real && !item.documentsAvailable ? [] : [item.selfie && 'selfie', item.cnic && 'cnic-front', item.cnic && 'cnic-back'].filter(Boolean);
    target.insertAdjacentHTML('beforeend', `<article class="card panel stack">
      <div class="row between wrap"><h2>@${escape(item.username)}</h2><strong class="status">${escape(item.status)}</strong></div>
      <p>${item.real ? (item.documentsAvailable ? 'Private identity evidence. Do not copy or share the images.' : 'Identity images were deleted or expired.')
        : 'Synthetic test evidence.'} Manual review does not establish government identity.</p>
      <div class="row wrap">${samples.map(name =>
        `<a class="button outline" target="_blank" rel="noopener" href="/api/admin/kyc/${url(item.id)}/evidence/${url(name)}">${escape(name.replace('-', ' '))}</a>`).join('')}</div>
      ${item.reason ? `<p>${escape(item.reason)}</p>` : ''}
      ${item.real && item.documentsAvailable ? '<button type="button" data-erase-documents>Delete identity images</button>' : ''}
      ${item.status === 'Pending' && (!item.real || item.documentsAvailable) ? `<form class="stack"><label>Review decision<select name="status"><option>Approved</option><option>Rejected</option></select></label>
        <label>Reason (required to reject)<textarea name="reason" maxlength="300"></textarea></label><button type="submit" class="primary">Save decision</button></form>` : ''}</article>`);
    const current = target.lastElementChild;
    listen(current, '[data-erase-documents]', () => confirm('Delete identity images?',
      'This permanently removes the stored images. A pending request will be closed so the user can resubmit.',
      async () => { await api(`/kyc/${url(item.id)}/documents`, 'DELETE'); await render(); }));
    const form = current.querySelector('form');
    if (form) submit(form, async data => { await api(`/kyc/${url(item.id)}`, 'PUT', data); await render(); });
  });
}
async function log(target) {
  await list(target, '/audit', row => target.insertAdjacentHTML('beforeend', `<article class="card panel">
    <strong>${escape(row.action)}</strong><p>${escape(row.administrator)} · ${escape(row.target)}</p><small>${escape(row.time)}</small></article>`));
}
async function render() {
  if (!session.username) {
    root.innerHTML = `<section class="admin-login card panel stack"><h1>Administrator sign-in</h1>
      <form class="stack"><label>Administrator username<input name="username" autocomplete="username" required></label>
       <label>Password<input name="password" type="password" autocomplete="current-password" required maxlength="128"></label>
       <button class="primary" type="submit">Sign in</button></form><a href="/">Back to She Instagram</a></section>`;
    submit(root.querySelector('form'), async data => { await api('/login','POST',data); await refresh(); await render(); });
    return;
  }
  root.innerHTML = `<header class="page-head"><h1>Admin dashboard</h1><button type="button" data-logout>Log out</button></header>
    <nav class="row wrap admin-tabs"><button type="button" data-view="kyc">KYC review</button>
    ${session.role === 'ADMIN' ? '<button type="button" data-view="users">Accounts</button><button type="button" data-view="audit">Audit log</button>' : ''}</nav>
    <section class="stack" data-results></section>`;
  listen(root, '[data-logout]', async () => { await api('/logout','POST'); await refresh(); await render(); });
  listen(root, '[data-view]', async button => { view = button.dataset.view; await render(); });
  const results = root.querySelector('[data-results]');
  if (view === 'users' && session.role === 'ADMIN') await users(results);
  else if (view === 'audit' && session.role === 'ADMIN') await log(results);
  else await kyc(results);
}
try { await refresh(); await render(); } catch (failure) { error(failure); }
