
const app = document.querySelector('#app');
const dialog = document.querySelector('#dialog');
const toast = document.querySelector('#toast');
const logo = '<span class="logo"><span class="mark" aria-hidden="true">S</span>She Instagram</span>';
let csrf;
let user;
let noticeTimer;
let viewId = 0;
let objectUrls = [];
const esc = (value = '') => String(value ?? '').replace(/[&<>"']/g, char =>
  ({'&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'})[char]);
const url = encodeURIComponent;
const formattedDate = date => new Intl.DateTimeFormat(undefined, {dateStyle: 'medium', timeStyle: 'short'}).format(new Date(date));

async function api(path, {method = 'GET', data} = {}) {
  const headers = {};
  if (method !== 'GET') headers['X-CSRF-Token'] = csrf;
  if (data !== undefined && !(data instanceof FormData)) headers['Content-Type'] = 'application/json';
  const res = await fetch(`/api${path}`, {
    method, headers, body: data instanceof FormData ? data : data === undefined ? undefined : JSON.stringify(data)
  });
  if (res.status === 204) return null;
  const result = await res.json().catch(() => ({}));
  if (!res.ok) throw new Error(result.message || `The request failed (${res.status}). Try again.`);
  return result;
}
async function refreshSession() {
  const session = await api('/session');
  csrf = session.csrf;
  user = session.username;
}
function flash(message) {
  toast.textContent = message;
  toast.hidden = false;
  clearTimeout(noticeTimer);
  noticeTimer = setTimeout(() => { toast.hidden = true; }, 4500);
}
function onClick(root, selector, action) {
  root.querySelectorAll(selector).forEach(button => button.addEventListener('click', async () => {
    button.disabled = true;
    try { await action(button); }
    catch (error) { flash(error.message); }
    finally { button.disabled = false; }
  }));
}
function formAction(form, action) {
  form.addEventListener('submit', async event => {
    event.preventDefault();
    const submit = form.querySelector('[type="submit"]');
    const status = form.querySelector('.form-error');
    if (status) status.hidden = true;
    submit.disabled = true;
    try { await action(new FormData(form)); }
    catch (error) {
      if (status) {
        status.textContent = error.message;
        status.hidden = false;
      } else flash(error.message);
    } finally { submit.disabled = false; }
  });
}
function go(page) {
  if (location.hash === `#${page}`) render();
  else location.hash = page;
}
function confirmAction(title, text, action) {
  dialog.innerHTML = `<div class="stack"><h2>${esc(title)}</h2><p>${esc(text)}</p><div class="row">
    <button type="button" class="primary" data-confirm>Confirm</button><button type="button" data-close>Cancel</button></div></div>`;
  onClick(dialog, '[data-close]', () => dialog.close());
  onClick(dialog, '[data-confirm]', async () => { await action(); dialog.close(); });
  dialog.showModal();
}
function showKey(key) {
  dialog.innerHTML = `<div class="stack"><h2>Save your recovery key</h2>
    <p>Keep this key somewhere private. You’ll need it with your email and CNIC if you forget your password.</p>
    <code>${esc(key)}</code><button type="button" class="primary" data-close>Done</button></div>`;
  onClick(dialog, '[data-close]', () => dialog.close());
  dialog.showModal();
}
function passwordField(label, name, newPassword = false) {
  return `<label>${label}<span class="password"><input type="password" name="${name}" required maxlength="128"
    ${newPassword ? 'minlength="8" autocomplete="new-password"' : 'autocomplete="current-password"'}>
    <button type="button" class="text-button" aria-label="Show ${label.toLowerCase()}" data-password>Show</button></span></label>`;
}
function auth(page) {
  if (page === 'signup') { signupWizard(); return; }
  const recover = page === 'recover';
  const title = recover ? 'Recover your account.' : 'Welcome back.';
  const intro = recover ? 'Use the recovery key you saved when you joined.' : 'Sign in to see what your friends are sharing.';
  const contact = `<label>Email<input name="email" type="email" autocomplete="email" placeholder="you@example.com" required maxlength="160"></label>
    <label>CNIC or B-Form<input name="cnic" autocomplete="off" placeholder="13 digits" inputmode="numeric" required minlength="13" maxlength="16"></label>`;
  let fields;
  if (recover) fields = `${contact}<label>Recovery key<input name="recoveryKey" autocomplete="off" required maxlength="80"></label>
    ${passwordField('New password', 'password', true)}${passwordField('Confirm password', 'confirm', true)}`;
  else fields = `<label>Username, email, or CNIC<input name="identifier" autocomplete="username" placeholder="Enter your username, email, or CNIC" required maxlength="160"></label>
    ${passwordField('Password', 'password')}<a class="auth-reset" href="#recover">Forgot password?</a>`;
  app.innerHTML = `<main class="auth"><aside class="editorial" aria-label="Two friends laughing together">
    ${logo}<div><h2>A photo community<br><em>for women.</em></h2></div>
  </aside><section class="auth-side"><div class="auth-box"><div class="mobile-logo">${logo}</div>
    <h1>${title}</h1><p class="auth-intro">${intro}</p>
    <form class="auth-form">${fields}<div class="form-error" role="alert" hidden></div>
    <button class="primary" type="submit">${recover ? 'Reset password' : 'Log in'}</button></form>
    <p class="auth-switch">${recover ? '<a href="#login">Back to login</a>' : 'New to She Instagram? <a href="#signup">Create an account</a>'}</p>
  </div></section></main>`;
  wirePasswords(app);
  formAction(app.querySelector('form'), async data => {
    const input = Object.fromEntries(data);
    if (recover && input.confirm !== input.password) throw new Error('Passwords do not match.');
    delete input.confirm;
    const result = await api(`/${recover ? 'recover' : 'login'}`, {method: 'POST', data: input});
    await refreshSession();
    go(recover ? 'login' : 'feed');
    if (result.recoveryKey) showKey(result.recoveryKey);
  });
}
function signupWizard() {
  app.innerHTML = `<main class="auth"><aside class="editorial" aria-label="Two friends laughing together">
    ${logo}<div><h2>A photo community<br><em>for women.</em></h2></div>
  </aside><section class="auth-side"><div class="auth-box wizard"><div class="mobile-logo">${logo}</div>
    <h1>Join the community.</h1><div data-wizard></div><p class="auth-switch">Already have an account? <a href="#login">Log in</a></p>
  </div></section></main>`;
  const root = app.querySelector('[data-wizard]');
  const steps = ['Email', 'Details', 'Samples', 'Submit', 'Status'];
  let email;
  let details;
  let samples;
  function stage(index, title, body, submit) {
    root.innerHTML = `<ol class="verification-steps">${steps.map((value, i) => `<li ${i === index ? 'aria-current="step"' : ''}>${value}</li>`).join('')}</ol>
      <form class="auth-form"><h2>${title}</h2>${body}<div class="form-error" role="alert" hidden></div>
      <button class="primary" type="submit">${submit}</button></form>`;
    wirePasswords(root);
    return root.querySelector('form');
  }
  const emailForm = () => formAction(stage(0, 'Verify your email',
    '<label>Email<input name="email" type="email" autocomplete="email" required maxlength="160"></label>', 'Send code'), async data => {
      email = data.get('email');
      await api('/email/start', {method: 'POST', data: {email}});
      codeForm();
    });
  function codeForm() {
    const form = stage(0, 'Enter your code', `<p>We sent a six-digit code to ${esc(email)}.</p>
      <label>Verification code<input name="code" required autocomplete="one-time-code" inputmode="numeric" pattern="[0-9]{6}"></label>
      <div class="row wrap"><button type="button" data-resend>Resend code</button><button type="button" data-change>Change email</button></div>`, 'Verify email');
    onClick(form, '[data-resend]', async () => { await api('/email/start', {method: 'POST', data: {email}}); flash('New code sent.'); });
    onClick(form, '[data-change]', emailForm);
    formAction(form, async data => {
      const result = await api('/email/verify', {method: 'POST', data: {code: data.get('code')}});
      email = result.email;
      detailsForm();
    });
  }
  function detailsForm() {
    const form = stage(1, 'Your account details', `<label>Full name<input name="fullName" autocomplete="name" required maxlength="120"></label>
      <label>Username<input name="username" autocomplete="username" required minlength="3" maxlength="30" pattern="[A-Za-z0-9_]+"></label>
      <label>Demo CNIC<input name="cnic" inputmode="numeric" required minlength="13" maxlength="16">
       <small>Use a fictional number starting with 0 and ending in an even digit, such as 00000-0000000-2.</small></label>
      ${passwordField('Password', 'password', true)}${passwordField('Confirm password', 'confirm', true)}`, 'Continue to samples');
    formAction(form, data => {
      if (data.get('password') !== data.get('confirm')) throw new Error('Passwords do not match.');
      if (!/^0[0-9]{11}[02468]$/.test(String(data.get('cnic')).replaceAll('-', ''))) throw new Error('Enter a valid fictional CNIC.');
      data.delete('confirm');
      details = data;
      sampleForm();
    });
  }
  function sampleForm() {
    const form = stage(2, 'Upload demo evidence', sampleFields(), 'Review submission');
    formAction(form, async data => {
      await validateSamples(data);
      samples = data;
      const summary = stage(3, 'Submit for manual review',
        `<p>Email verified for ${esc(email)}. Only authorized reviewers can see your sample submission.</p>
         <p>Approval is a university-demo review. A sample selfie does not prove government identity.</p>
         <button type="button" data-back>Back to samples</button>`, 'Create account and submit');
      onClick(summary, '[data-back]', sampleForm);
      formAction(summary, async () => {
        const payload = new FormData();
        for (const [key, value] of details) payload.append(key, value);
        for (const [key, value] of samples) if (value.size) payload.append(key, value);
        payload.append('email', email);
        const result = await api('/signup', {method: 'POST', data: payload});
        await refreshSession();
        go('verification');
        showKey(result.recoveryKey);
      });
    });
  }
  emailForm();
}
function wirePasswords(root) {
  onClick(root, '[data-password]', button => {
    const input = button.previousElementSibling;
    const visible = input.type === 'password';
    input.type = visible ? 'text' : 'password';
    button.textContent = visible ? 'Hide' : 'Show';
    button.setAttribute('aria-label', `${visible ? 'Hide' : 'Show'} password`);
  });
}
function sampleFields() {
  const samples = [['selfie','selfie','Sample selfie'], ['front','cnic-front','Sample CNIC front'], ['back','cnic-back','Sample CNIC back']];
  return `<p>Upload the supplied sample selfie, both sides of the sample CNIC, or all three. Real selfies and identity documents are rejected.</p>
    ${samples.map(([name, file, label]) => `<div class="sample-field"><a href="/samples/${file}.png" download>Download ${label.toLowerCase()}</a>
    <label>${label}<input name="${name}" type="file" accept="image/png"></label></div>`).join('')}`;
}
async function validateSamples(data) {
  const selfie = !!data.get('selfie')?.size;
  const front = !!data.get('front')?.size;
  const back = !!data.get('back')?.size;
  if (front !== back || !selfie && !front) throw new Error('Choose a sample selfie or both sides of the sample CNIC.');
  for (const [field, sample] of [['selfie','selfie'], ['front','cnic-front'], ['back','cnic-back']]) {
    const file = data.get(field);
    if (!file?.size) continue;
    if (file.size > 64000) throw new Error('Choose only the downloadable demo samples.');
    const response = await fetch(`/samples/${sample}.png`);
    if (!response.ok) throw new Error('Could not check the selected sample.');
    const expected = new Uint8Array(await response.arrayBuffer());
    const received = new Uint8Array(await file.arrayBuffer());
    if (expected.length !== received.length || !expected.every((byte, index) => byte === received[index])) {
      throw new Error('Choose only the downloadable demo samples.');
    }
  }
}
async function verificationPage(root) {
  const current = await api('/verification');
  if (!root.isConnected) return;
  root.innerHTML = `${head('Verification')}<div class="stack"><section class="card panel stack">
    <div class="row between wrap"><h2>Review status</h2><strong class="status">${esc(current.status)}</strong></div>
    <p>${current.emailVerified ? 'Email verified' : 'Email unverified'} · ${esc(current.email)}</p>
    ${current.reason ? `<p>${esc(current.reason)}</p>` : ''}
    <p class="muted">Reviews use synthetic evidence for the university demo. They do not verify government identity.</p>
    <button type="button" data-refresh-status>Refresh status</button></section>
    ${current.emailVerified && ['Unverified','Rejected'].includes(current.status) ? `<form class="card panel stack" data-resubmit>
      <h2>${current.status === 'Rejected' ? 'Resubmit evidence' : 'Submit evidence'}</h2>${sampleFields()}
      <div class="form-error" role="alert" hidden></div><button type="submit" class="primary">Submit for review</button></form>` : ''}
    <section class="card panel stack" data-email-settings></section></div>`;
  onClick(root, '[data-refresh-status]', render);
  const resubmit = root.querySelector('[data-resubmit]');
  if (resubmit) formAction(resubmit, async data => {
    await validateSamples(data);
    for (const name of ['selfie','front','back']) if (!data.get(name).size) data.delete(name);
    await api('/verification', {method: 'POST', data});
    render();
  });
  const section = root.querySelector('[data-email-settings]');
  section.innerHTML = `<h2>Verify or change email</h2><form class="stack">
    <label>Email<input name="email" type="email" value="${esc(current.email)}" required maxlength="160"></label>
    ${passwordField('Current password', 'password')}
    <div class="form-error" role="alert" hidden></div><button type="submit" class="primary">Send code</button></form>`;
  wirePasswords(section);
  formAction(section.querySelector('form'), async data => {
    const email = data.get('email');
    const password = data.get('password');
    await api('/email/start', {method: 'POST', data: {email, password}});
    section.innerHTML = `<h2>Confirm email address</h2><p>Check ${esc(email)} for your code.</p><form class="stack">
      <label>Verification code<input name="code" autocomplete="one-time-code" inputmode="numeric" pattern="[0-9]{6}" required></label>
      <div class="form-error" role="alert" hidden></div><div class="row wrap"><button type="submit" class="primary">Verify and save</button>
      <button type="button" data-resend>Resend code</button><button type="button" data-cancel>Cancel</button></div></form>`;
    onClick(section, '[data-cancel]', render);
    onClick(section, '[data-resend]', async () => { await api('/email/start', {method: 'POST', data: {email, password}}); flash('New code sent.'); });
    formAction(section.querySelector('form'), async code => {
      await api('/email/verify', {method: 'POST', data: {code: code.get('code')}});
      await api('/account/email', {method: 'POST', data: {email, password}});
      await refreshSession();
      render();
    });
  });
}
async function messaging(root, id, initialRecipient) {
  root.innerHTML = `${head('Messages')}<div class="stack"><form class="card panel search-form">
    <input name="recipient" aria-label="Recipient username" placeholder="Username" required pattern="[A-Za-z0-9_]{3,30}">
    <button type="submit" class="primary">New message</button></form>
    <div class="stack" data-conversations></div><section class="card panel stack" data-conversation hidden></section></div>`;
  const threads = root.querySelector('[data-conversations]');
  formAction(root.querySelector('form'), data => go(`write/${url(data.get('recipient'))}`));
  const conversation = root.querySelector('[data-conversation]');
  let recipient = initialRecipient;
  if (id || recipient) {
    conversation.hidden = false;
    const history = id ? await api(`/messages/${url(id)}`) : {other: recipient, messages: []};
    recipient = history.other;
    conversation.innerHTML = `<h2>@${esc(recipient)}</h2><div class="stack message-history"></div>
      <form class="stack"><label>Message<textarea name="text" required maxlength="2000"></textarea></label>
      <div class="form-error" role="alert" hidden></div><button type="submit" class="primary">Send message</button></form>`;
    const list = conversation.querySelector('.message-history');
    const draw = messages => messages.slice().reverse().map(message => `<article class="message ${message.sender === user ? 'message-mine' : ''}">
      <small>@${esc(message.sender)} · ${esc(formattedDate(message.sentAt))}</small><p>${esc(message.body)}</p></article>`).join('');
    list.innerHTML = draw(history.messages);
    let offset = history.messages.length;
    if (id && offset === 30) {
      list.insertAdjacentHTML('beforebegin', '<button type="button" data-older>Older messages</button>');
      onClick(conversation, '[data-older]', async button => {
        const older = await api(`/messages/${url(id)}?offset=${offset}`);
        list.insertAdjacentHTML('afterbegin', draw(older.messages));
        offset += older.messages.length;
        if (older.messages.length < 30) button.remove();
      });
    }
    formAction(conversation.querySelector('form'), async data => {
      const sent = await api(`/messages/to/${url(recipient)}`, {method: 'POST', data: {text: data.get('text')}});
      go(`messages/${url(sent.id)}`);
    });
  }
  await paged(threads, '/messages', 30, thread => threads.insertAdjacentHTML('beforeend',
    `<a class="person-row row between" href="#messages/${url(thread.id)}"><strong>@${esc(thread.other)}</strong>
    <small>${esc(formattedDate(thread.updatedAt))}</small></a>`), id || recipient ? '' : empty('No conversations yet','Start a message from a profile or enter a username.'));
}
function avatar(person, large = false) {
  const name = person.fullName || person.username;
  const size = large ? ' large' : '';
  if (person.hasAvatar) return `<img class="avatar${size}" alt="" src="/api/profiles/${url(person.username)}/avatar">`;
  return `<span class="avatar${size}" aria-hidden="true">${esc(name.trim().slice(0, 1).toUpperCase())}</span>`;
}
function personCard(person) {
  return `<a class="person" href="#profile/${url(person.username)}">${avatar(person)}
    <span><b>${esc(person.fullName)}</b><small>@${esc(person.username)}</small></span></a>`;
}
function head(title, description = '', action = '') {
  return `<header class="page-head"><div><h1>${esc(title)}</h1>${description ? `<p>${esc(description)}</p>` : ''}</div>${action}</header>`;
}
function empty(title, text, action = '') {
  return `<div class="empty"><h2>${esc(title)}</h2><p class="muted">${esc(text)}</p>${action}</div>`;
}
function layout(page) {
  const nav = [['feed', '⌂', 'Home'], ['explore', '⌕', 'Explore'], ['notifications', '♧', 'Notifications'],
    ['messages', '✉', 'Messages'], ['verification', '✓', 'Verification'], ['reports', '⚐', 'Review reports'], [`profile/${url(user)}`, '◉', 'My profile']];
  const link = ([href, icon, label]) => `<a class="nav-link" href="#${href}" ${href === page ? 'aria-current="page"' : ''}>
    <span class="nav-icon" aria-hidden="true">${icon}</span>${label}</a>`;
  app.innerHTML = `<div class="workspace"><aside class="sidebar"><div class="sidebar-inner"><a href="#feed">${logo}</a>
    <nav aria-label="Account">${nav.map(link).join('')}<a href="#new" class="button primary nav-new">＋ New post</a></nav>
    <button type="button" class="text-button signout" data-logout>Log out</button></div></aside>
    <main class="content" id="content" tabindex="-1"><p>Loading…</p></main>
    <aside class="right-rail"><div class="right-inner" id="rail"></div></aside></div>`;
  onClick(app, '[data-logout]', async () => {
    await api('/logout', {method: 'POST'});
    await refreshSession();
    go('login');
  });
  return app.querySelector('#content');
}
async function sidebar(id) {
  const [profile, people] = await Promise.all([api(`/profiles/${url(user)}`), api('/users')]);
  if (id !== viewId) return;
  const rail = app.querySelector('#rail');
  rail.innerHTML = `<div class="rail-card">${personCard(profile.person)}</div>
    ${people.length ? `<div class="rail-card"><h2>Discover people</h2><div class="rail-list">${people.slice(0, 4).map(personCard).join('')}</div></div>` : ''}`;
}
function tagged(text) {
  return esc(text).replace(/(?<![\w.@])@([a-zA-Z0-9_]{3,30})(?![\w])/g, (_, name) =>
    `<a href="#profile/${url(name.toLowerCase())}">@${name}</a>`);
}
function postCard(post) {
  const mine = post.username === user;
  return `<article class="card post" data-post="${esc(post.id)}">
      <header class="post-head row between">${personCard(post)}<small>${esc(formattedDate(post.createdAt))}</small></header>
      ${post.video ? `<div class="video"><video controls playsinline preload="none" src="/api/posts/${url(post.id)}/video" aria-label="Video by @${esc(post.username)}"></video></div>` :
      `<div class="photo"><a data-original href="/api/posts/${url(post.id)}/photos/0" target="_blank" rel="noopener" aria-label="Open full-size photo">
      <img src="/api/posts/${url(post.id)}/previews/0" alt="Photo shared by @${esc(post.username)}" loading="lazy" decoding="async"></a>
      ${post.photoCount > 1 ? `<div class="carousel-controls"><button type="button" aria-label="Previous photo" data-slide="-1">‹</button>
        <small class="slide-count">1 / ${post.photoCount}</small><button type="button" aria-label="Next photo" data-slide="1">›</button></div>` : ''}</div>`}
      <div class="post-body"><div class="row wrap">
        <button type="button" class="outline ${post.liked ? 'like-active' : ''}" aria-pressed="${post.liked}" data-like>${post.liked ? '♥' : '♡'} ${post.likes} ${post.likes === 1 ? 'like' : 'likes'}</button>
        <button type="button" class="outline" aria-expanded="false" data-comments>${post.comments} ${post.comments === 1 ? 'comment' : 'comments'}</button>
        <button type="button" class="text-button" data-report>Report</button>
        ${mine ? '<button type="button" class="text-button" data-edit>Edit post</button><button type="button" class="text-button danger" data-delete>Delete</button>' : ''}</div>
      ${post.caption ? `<p class="post-caption">${tagged(post.caption)}</p>` : ''}
      <div class="comments" hidden><div class="comment-list stack"></div>
        <div class="row" data-reply-status hidden><small></small><button type="button" class="text-button" data-cancel-reply>Cancel reply</button></div><form class="comment-form"><input name="text" aria-label="Write a comment" placeholder="Write a comment…" required maxlength="1000">
        <button class="primary" type="submit">Send</button></form></div></div>
    </article>`;
}
function wirePost(root, post, refresh) {
  let index = 0;
  const path = `/posts/${url(post.id)}`;
  let parentId = null;
  const replyStatus = root.querySelector('[data-reply-status]');
  const slides = new Map();
  onClick(root, '[data-slide]', button => {
    index = (index + Number(button.dataset.slide) + post.photoCount) % post.photoCount;
    root.querySelector('.photo img').src = slides.get(index)?.src || `/api${path}/previews/${index}`;
    root.querySelector('[data-original]').href = `/api${path}/photos/${index}`;
    const next = (index + 1) % post.photoCount;
    if (!slides.has(next)) {
      if (slides.size >= 3) slides.delete(slides.keys().next().value);
      const image = new Image();
      image.src = `/api${path}/previews/${next}`;
      slides.set(next, image);
    }
    root.querySelector('.slide-count').textContent = `${index + 1} / ${post.photoCount}`;
  });
  onClick(root, '[data-like]', async button => {
    const want = button.getAttribute('aria-pressed') !== 'true';
    await api(`${path}/like`, {method: 'PUT', data: {value: want}});
    post.likes += want ? 1 : -1;
    button.setAttribute('aria-pressed', String(want));
    button.classList.toggle('like-active', want);
    button.textContent = `${want ? '♥' : '♡'} ${post.likes} ${post.likes === 1 ? 'like' : 'likes'}`;
  });
  onClick(root, '[data-report]', () => confirmAction('Report this post?', 'Moderation will check the post and send it for review if needed.', async () => {
    const result = await api(`${path}/reports`, {method: 'POST', data: {}});
    flash(result.message);
    refresh();
  }));
  onClick(root, '[data-edit]', () => {
    dialog.innerHTML = `<form class="stack"><h2>Edit post</h2><label>Caption<textarea name="text" rows="4" maxlength="1000">${esc(post.caption)}</textarea></label>
      <div class="form-error" role="alert" hidden></div><div class="row">
      <button class="primary" type="submit">Save caption</button><button type="button" data-close>Cancel</button></div></form>`;
    onClick(dialog, '[data-close]', () => dialog.close());
    formAction(dialog.querySelector('form'), async data => {
      await api(path, {method: 'PUT', data: Object.fromEntries(data)});
      dialog.close();
      refresh();
    });
    dialog.showModal();
  });
  onClick(root, '[data-delete]', () => confirmAction('Delete this post?', 'Its media, likes, comments, and related reports will be removed.', async () => {
    await api(path, {method: 'DELETE'});
    refresh();
  }));
  const panel = root.querySelector('.comments');
  const list = root.querySelector('.comment-list');
  async function loadComments(after = 0) {
    const comments = await api(`${path}/comments?after=${after}`);
    if (!after) list.replaceChildren();
    const section = document.createElement('div');
    section.className = 'stack';
    list.append(section);
    for (const comment of comments) {
      const parent = comment.parentId && list.querySelector(`[data-children="${comment.parentId}"]`);
      const destination = parent || section;
      destination.insertAdjacentHTML('beforeend', `<div class="comment-thread"><div class="comment-row"><p>
        <a href="#profile/${url(comment.username)}">@${esc(comment.username)}</a> ${tagged(comment.body)}</p>
        <div class="row wrap">${comment.depth < 4 ? '<button type="button" class="text-button" data-reply>Reply</button>' : ''}
        <button type="button" class="text-button" data-report-comment aria-label="Report comment">Report</button></div></div>
        <div class="comment-children" data-children="${comment.id}"></div></div>`);
      const thread = destination.lastElementChild;
      onClick(thread, '[data-reply]', () => {
        parentId = comment.id;
        replyStatus.querySelector('small').textContent = 'Replying to @' + comment.username;
        replyStatus.hidden = false;
        root.querySelector('.comment-form input').focus();
      });
      onClick(thread, '[data-report-comment]', () => confirmAction('Report this comment?', 'Moderation will check the comment.', async () => {
        const result = await api(`${path}/reports`, {method: 'POST', data: {commentId: comment.id}});
        flash(result.message);
        await loadComments();
      }));
    }
    if (!after && !comments.length) list.textContent = 'No comments yet.';
    if (comments.length === 30) {
      section.insertAdjacentHTML('beforeend', '<button type="button" data-more-comments>More comments</button>');
      onClick(section, '[data-more-comments]', async button => { await loadComments(comments.at(-1).id); button.remove(); });
    }
  }
  onClick(root, '[data-comments]', async button => {
    if (panel.hidden) await loadComments();
    panel.hidden = !panel.hidden;
    button.setAttribute('aria-expanded', String(!panel.hidden));
  });
  onClick(root, '[data-cancel-reply]', () => { parentId = null; replyStatus.hidden = true; });
  formAction(root.querySelector('.comment-form'), async data => {
    await api(`${path}/comments`, {method: 'POST', data: {text: data.get('text'), parentId}});
    parentId = null;
    replyStatus.hidden = true;
    root.querySelector('.comment-form').reset();
    post.comments += 1;
    root.querySelector('[data-comments]').textContent = `${post.comments} ${post.comments === 1 ? 'comment' : 'comments'}`;
    await loadComments();
  });
}
async function paged(root, endpoint, batch, display, fallback = '') {
  let offset = 0;
  async function load() {
    const items = await api(`${endpoint}${endpoint.includes('?') ? '&' : '?'}offset=${offset}`);
    if (offset === 0 && items.length === 0) root.innerHTML = fallback;
    for (const item of items) display(item);
    offset += items.length;
    if (items.length === batch) {
      const button = document.createElement('button');
      button.type = 'button';
      button.textContent = 'Load more';
      root.append(button);
      button.addEventListener('click', async () => {
        button.disabled = true;
        try { await load(); button.remove(); }
        catch (error) { flash(error.message); button.disabled = false; }
      });
    }
  }
  await load();
}
function postList(root, endpoint, fallback) {
  return paged(root, endpoint, 20, post => {
    root.insertAdjacentHTML('beforeend', postCard(post));
    wirePost(root.lastElementChild, post, render);
  }, fallback);
}


async function feed(root) {
  root.innerHTML = `${head('Your feed', 'Photos from you and the people you follow.')}
    <div class="stack" data-posts></div>`;
  await postList(root.querySelector('[data-posts]'), '/feed', empty('Nothing in your feed yet', 'Find people to follow or share your first photo.',
    '<a class="button primary" href="#explore">Find people</a>'));
}
async function explore(root) {
  root.innerHTML = `${head('Explore', 'Find people by name or username.')}
    <div class="stack"><form class="search-form"><input name="q" aria-label="Search people" maxlength="120" placeholder="Search by name or username">
    <button type="submit" class="primary">Search</button></form><div class="stack" data-results></div></div>`;
  const results = root.querySelector('[data-results]');
  async function search(q) {
    const list = document.createElement('div');
    list.className = 'stack';
    results.replaceChildren(list);
    await paged(list, `/users?q=${url(q)}`, 30, person => {
      list.insertAdjacentHTML('beforeend', `<div class="person-row row between">${personCard(person)}
        ${person.isPrivate ? '<small>Private</small>' : ''}</div>`);
    }, empty('No people found', 'Try a different name or username.'));
  }
  formAction(root.querySelector('form'), data => search(data.get('q')));
  await search('');
}
async function profile(root, username) {
  const endpoint = `/profiles/${url(username)}`;
  const profile = await api(endpoint);
  if (!root.isConnected) return;
  const {person, relationship, canView} = profile;
  const mine = relationship === 'self';
  root.innerHTML = `${head(mine ? 'My profile' : 'Profile')}<div class="stack"><div class="card profile-card">
    <div class="row">${avatar(person, true)}<div><h2>${esc(person.fullName)}</h2>
      <span class="muted">@${esc(person.username)}${person.isPrivate ? ' · Private' : ''}</span></div></div>
    ${profile.bio ? `<p class="profile-bio">${esc(profile.bio)}</p>` : ''}
    <div class="row wrap">${canView ? `<span><b>${profile.posts}</b> posts</span>` : ''}<span><b>${profile.followers}</b> followers</span><span><b>${profile.following}</b> following</span></div>
    <div class="row wrap">${mine ? '<a class="button primary" href="#edit">Edit profile</a><a class="button outline" href="#blocks">Blocked accounts</a>'
      : `<button class="primary" type="button" data-follow>${relationship === 'following' ? 'Unfollow' : relationship === 'pending' ? 'Cancel request' : person.isPrivate ? 'Request to follow' : 'Follow'}</button>
      <button class="outline" type="button" data-block>Block</button>${canView ? `<a class="button outline" href="#write/${url(username)}">Message</a>` : ''} `}</div></div>
    <div class="stack" data-posts></div></div>`;
  onClick(root, '[data-follow]', async () => {
    await api(`${endpoint}/follow`, {method: 'PUT', data: {value: relationship === 'none'}});
    render();
  });
  onClick(root, '[data-block]', () => confirmAction(`Block @${username}?`, 'You will no longer see each other’s profiles or posts. Any follows between you will be removed.', async () => {
    await api(`${endpoint}/block`, {method: 'PUT', data: {value: true}});
    flash(`Blocked @${username}.`);
    go('explore');
  }));
  const list = root.querySelector('[data-posts]');
  if (canView) await postList(list, `${endpoint}/posts`, empty('No posts yet', mine ? 'Your photos will appear here.' : 'This account hasn’t shared a photo.'));
  else list.innerHTML = empty('This account is private', 'Only approved followers can see these posts.');
}
async function edit(root) {
  const {person, bio} = await api(`/profiles/${url(user)}`);
  if (!root.isConnected) return;
  root.innerHTML = `${head('Edit profile')}<div class="stack"><form class="card panel stack">
    <div class="row">${avatar(person, true)}<label>Profile photo<input type="file" name="avatar" accept="image/jpeg,image/png,image/gif"></label></div>
    ${person.hasAvatar ? '<label class="check"><input type="checkbox" name="removeAvatar" value="true"> Remove profile photo</label>' : ''}
    <label>Full name<input name="name" value="${esc(person.fullName)}" required maxlength="120"></label>
    <label>Bio<textarea name="bio" rows="4" maxlength="500">${esc(bio)}</textarea></label>
    <label class="check"><input name="isPrivate" value="true" type="checkbox" ${person.isPrivate ? 'checked' : ''}> Private account</label>
    <div class="form-error" role="alert" hidden></div>
    <div class="row"><button class="primary" type="submit">Save changes</button><a class="button outline" href="#profile/${url(user)}">Cancel</a></div>
    </form><form class="card panel stack" data-remove-account><h2>Delete account</h2>
    <p class="muted">This permanently removes your account, photos, and activity.</p>
    <label>Confirm your password<input name="password" type="password" autocomplete="current-password" required maxlength="128"></label>
    <button type="submit" class="outline danger">Delete account</button></form></div>`;
  formAction(root.querySelector('form'), async data => {
    if (!data.get('avatar').size) data.delete('avatar');
    await api('/profile', {method: 'POST', data});
    flash('Profile updated.');
    go(`profile/${url(user)}`);
  });
  formAction(root.querySelector('[data-remove-account]'), data => {
    confirmAction('Permanently delete your account?', 'Your account and its content will be removed.', async () => {
      await api('/account', {method: 'DELETE', data: Object.fromEntries(data)});
      await refreshSession();
      go('login');
    });
  });
}
async function blocks(root) {
  const names = await api('/blocks');
  if (!root.isConnected) return;
  root.innerHTML = `${head('Blocked accounts')}<div class="stack">${names.map(name => `<div class="person-row row between">
    <span>@${esc(name)}</span><button type="button" data-unblock="${esc(name)}">Unblock</button></div>`).join('')
    || empty('No blocked accounts', 'Accounts you block will appear here.')}</div>`;
  onClick(root, '[data-unblock]', async button => {
    await api(`/profiles/${url(button.dataset.unblock)}/block`, {method: 'PUT', data: {value: false}});
    render();
  });
}
function compose(root) {
  root.innerHTML = `${head('New post', 'Share up to eight photos or one video.')}
    <form class="card panel stack">
      <label>Photos<input name="images" type="file" multiple accept="image/jpeg,image/png,image/gif">
        <small>PNG, JPEG, or GIF. Up to 6 MB per photo.</small></label>
      <div class="preview-grid" data-preview></div>
      <label>Video<input type="file" name="video" accept="video/mp4,video/webm">
        <small>One MP4 or WebM, up to 24 MB and 90 seconds.</small></label>
      <label>Caption<textarea name="caption" rows="4" maxlength="1000" placeholder="Write a caption…"></textarea></label>
      <label class="check"><input type="checkbox" name="sepia" value="true"> Apply sepia filter</label>
      <label>Sticker<select name="sticker"><option>None</option><option>Girl Power</option><option>Sparkles</option><option>Queen</option><option>Heart</option></select></label>
      <div class="form-error" role="alert" hidden></div>
      <div class="row"><button class="primary" type="submit">Share post</button><a class="button outline" href="#feed">Cancel</a></div>
    </form>`;
  const form = root.querySelector('form');
  function preview() {
    objectUrls.forEach(value => URL.revokeObjectURL(value));
    const images = [...form.elements.images.files].slice(0, 8);
    objectUrls = images.map(image => URL.createObjectURL(image));
    const sticker = form.elements.sticker.value;
    const icons = {'Girl Power': 'Girl Power', Sparkles: '✦', Queen: '♛', Heart: '♥'};
    root.querySelector('[data-preview]').innerHTML = objectUrls.map((value, index) =>
      `<div class="preview-image${form.elements.sepia.checked ? ' sepia' : ''}"><img src="${esc(value)}" alt="Preview ${index + 1}">
      ${icons[sticker] ? `<span>${esc(icons[sticker])}</span>` : ''}</div>`).join('');
  }
  form.addEventListener('change', preview);
  formAction(form, async data => {
    const photos = data.getAll('images').filter(item => item.size);
    const video = data.get('video');
    if ((!photos.length && !video?.size) || (photos.length && video?.size)) throw new Error('Select photos or one video.');
    if (video?.size > 24 * 1024 * 1024) throw new Error('Choose a video up to 24 MB.');
    if (!video?.size) data.delete('video');
    if (!photos.length) data.delete('images');
    if (photos.length > 8 || photos.some(image => image.size > 6 * 1024 * 1024)) {
      throw new Error('Select up to 8 photos, each under 6 MB.');
    }
    await api('/posts', {method: 'POST', data});
    flash('Post shared.');
    go('feed');
  });
}
async function notifications(root) {
  root.innerHTML = `${head('Notifications')}<div class="stack"><h2>Follow requests</h2><div data-requests class="stack"></div>
    <h2>Recent activity</h2><div data-activity class="stack"></div></div>`;
  const requests = root.querySelector('[data-requests]');
  const notices = root.querySelector('[data-activity]');
  await Promise.all([
    paged(requests, '/requests', 30, person => {
      requests.insertAdjacentHTML('beforeend', `<div class="person-row row between wrap">${personCard(person)}
        <div class="row"><button class="primary" type="button" data-answer="true">Approve</button>
        <button class="outline" type="button" data-answer="false">Reject</button></div></div>`);
      const row = requests.lastElementChild;
      onClick(row, '[data-answer]', async button => {
        await api(`/requests/${url(person.username)}`, {method: 'PUT', data: {value: button.dataset.answer === 'true'}});
        render();
      });
    }, '<p class="muted">No pending follow requests.</p>'),
    paged(notices, '/notifications', 30, notice => notices.insertAdjacentHTML('beforeend',
      `<article class="person-row"><p>${esc(notice.message)}</p><small>${esc(formattedDate(notice.createdAt))}</small></article>`),
      '<p class="muted">No activity yet.</p>')
  ]);
}
async function reports(root) {
  root.innerHTML = `${head('Review reports', 'Review reports on your posts and their comments.')}<div class="stack" data-reports></div>`;
  const list = root.querySelector('[data-reports]');
  await paged(list, '/reports', 30, report => {
    list.insertAdjacentHTML('beforeend', `<article class="card panel stack"><h2>Reported ${esc(report.type.toLowerCase())}</h2>
      <p>${esc(report.content || 'Photo post')}</p><div class="row wrap">
      <button class="primary" type="button" data-resolve="true">Remove ${esc(report.type.toLowerCase())}</button>
      <button class="outline" type="button" data-resolve="false">Dismiss report</button></div></article>`);
    onClick(list.lastElementChild, '[data-resolve]', button => {
      const remove = button.dataset.resolve === 'true';
      const apply = async () => {
        await api(`/reports/${report.id}`, {method: 'PUT', data: {value: remove}});
        flash(remove ? 'Content removed.' : 'Report dismissed.');
        render();
      };
      if (remove) confirmAction('Remove this content?', 'This action cannot be undone.', apply);
      else return apply();
    });
  }, empty('No reports to review', 'Reports that need your attention will appear here.'));
}
async function render() {
  objectUrls.forEach(value => URL.revokeObjectURL(value));
  objectUrls = [];
  const id = ++viewId;
  const page = location.hash.slice(1) || (user ? 'feed' : 'login');
  if (!user) { auth(page); return; }
  const current = ['login', 'signup', 'recover'].includes(page) ? 'feed' : page;
  const root = layout(current);
  sidebar(id).catch(() => {});
  try {
    if (current.startsWith('profile/')) await profile(root, decodeURIComponent(current.slice(8)));
    else if (current === 'explore') await explore(root);
    else if (current === 'new') compose(root);
    else if (current === 'messages') await messaging(root);
    else if (current.startsWith('messages/')) await messaging(root, decodeURIComponent(current.slice(9)));
    else if (current.startsWith('write/')) await messaging(root, null, decodeURIComponent(current.slice(6)));
    else if (current === 'verification') await verificationPage(root);
    else if (current === 'notifications') await notifications(root);
    else if (current === 'reports') await reports(root);
    else if (current === 'edit') await edit(root);
    else if (current === 'blocks') await blocks(root);
    else await feed(root);
  } catch (error) {
    if (root.isConnected) root.innerHTML = empty('Could not load this page', error.message,
      '<a class="button outline" href="#feed">Back to feed</a>');
  }
}
window.addEventListener('hashchange', () => {
  window.scrollTo(0, 0);
  render();
});
try {
  await refreshSession();
  await render();
} catch (error) {
  app.innerHTML = `<main class="content">${empty('Could not connect', error.message, '<a class="button" href="/">Try again</a>')}</main>`;
}
