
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
  const signup = page === 'signup';
  const recover = page === 'recover';
  const title = signup ? 'Join the community.' : recover ? 'Recover your account.' : 'Welcome back.';
  const intro = signup ? 'Create an account to share photos with friends.'
    : recover ? 'Use the recovery key you saved when you joined.' : 'Sign in to see what your friends are sharing.';
  const contact = `<label>Email<input name="email" type="email" autocomplete="email" placeholder="you@example.com" required maxlength="160"></label>
    <label>CNIC or B-Form<input name="cnic" autocomplete="off" placeholder="13 digits" inputmode="numeric" required minlength="13" maxlength="16">${signup ? '<small>Use a 13-digit number ending in an even digit.</small>' : ''}</label>`;
  let fields;
  if (signup) fields = `<label>Full name<input name="fullName" autocomplete="name" placeholder="Your name" required maxlength="120"></label>
    <label>Username<input name="username" autocomplete="username" placeholder="Choose a username" required minlength="3" maxlength="30" pattern="[A-Za-z0-9_]+"></label>
    ${contact}${passwordField('Password', 'password', true)}${passwordField('Confirm password', 'confirm', true)}`;
  else if (recover) fields = `${contact}<label>Recovery key<input name="recoveryKey" autocomplete="off" required maxlength="80"></label>
    ${passwordField('New password', 'password', true)}${passwordField('Confirm password', 'confirm', true)}`;
  else fields = `<label>Username, email, or CNIC<input name="identifier" autocomplete="username" placeholder="Enter your username, email, or CNIC" required maxlength="160"></label>
    ${passwordField('Password', 'password')}<a class="auth-reset" href="#recover">Forgot password?</a>`;
  app.innerHTML = `<main class="auth"><aside class="editorial" aria-label="Two friends laughing together">
    ${logo}<div><h2>A photo community<br><em>for women.</em></h2></div>
  </aside><section class="auth-side"><div class="auth-box"><div class="mobile-logo">${logo}</div>
    <h1>${title}</h1><p class="auth-intro">${intro}</p>
    <form class="auth-form">${fields}<div class="form-error" role="alert" hidden></div>
    <button class="primary" type="submit">${signup ? 'Create account' : recover ? 'Reset password' : 'Log in'}</button></form>
    <p class="auth-switch">${signup ? 'Already have an account? <a href="#login">Log in</a>'
      : recover ? '<a href="#login">Back to login</a>' : 'New to She Instagram? <a href="#signup">Create an account</a>'}</p>
  </div></section></main>`;
  onClick(app, '[data-password]', button => {
    const input = button.previousElementSibling;
    input.type = input.type === 'password' ? 'text' : 'password';
    const visible = input.type === 'text';
    button.textContent = visible ? 'Hide' : 'Show';
    button.setAttribute('aria-label', `${visible ? 'Hide' : 'Show'} password`);
  });
  formAction(app.querySelector('form'), async data => {
    const input = Object.fromEntries(data);
    if ((signup || recover) && input.confirm !== input.password) throw new Error('Passwords do not match.');
    delete input.confirm;
    const result = await api(`/${signup ? 'signup' : recover ? 'recover' : 'login'}`, {method: 'POST', data: input});
    await refreshSession();
    go(recover ? 'login' : 'feed');
    if (result.recoveryKey) showKey(result.recoveryKey);
  });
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
    ['reports', '⚐', 'Review reports'], [`profile/${url(user)}`, '◉', 'My profile']];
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
function postCard(post) {
  const mine = post.username === user;
  return `<article class="card post" data-post="${esc(post.id)}">
      <header class="post-head row between">${personCard(post)}<small>${esc(formattedDate(post.createdAt))}</small></header>
      <div class="photo"><img src="/api/posts/${url(post.id)}/photos/0" alt="Photo shared by @${esc(post.username)}" loading="lazy">
      ${post.photoCount > 1 ? `<div class="carousel-controls"><button type="button" aria-label="Previous photo" data-slide="-1">‹</button>
        <small class="slide-count">1 / ${post.photoCount}</small><button type="button" aria-label="Next photo" data-slide="1">›</button></div>` : ''}</div>
      <div class="post-body"><div class="row wrap">
        <button type="button" class="outline ${post.liked ? 'like-active' : ''}" aria-pressed="${post.liked}" data-like>${post.liked ? '♥' : '♡'} ${post.likes} ${post.likes === 1 ? 'like' : 'likes'}</button>
        <button type="button" class="outline" aria-expanded="false" data-comments>${post.comments} ${post.comments === 1 ? 'comment' : 'comments'}</button>
        <button type="button" class="text-button" data-report>Report</button>
        ${mine ? '<button type="button" class="text-button danger" data-delete>Delete</button>' : ''}</div>
      ${post.caption ? `<p class="post-caption">${esc(post.caption)}</p>` : ''}
      <div class="comments" hidden><div class="comment-list stack"></div>
        <form class="comment-form"><input name="text" aria-label="Write a comment" placeholder="Write a comment…" required maxlength="1000">
        <button class="primary" type="submit">Send</button></form></div></div>
    </article>`;
}
function wirePost(root, post, refresh) {
  let index = 0;
  const path = `/posts/${url(post.id)}`;
  onClick(root, '[data-slide]', button => {
    index = (index + Number(button.dataset.slide) + post.photoCount) % post.photoCount;
    root.querySelector('.photo img').src = `/api${path}/photos/${index}`;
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
  onClick(root, '[data-delete]', () => confirmAction('Delete this post?', 'Its photos and comments will be removed.', async () => {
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
    section.innerHTML = comments.map(comment => `<div class="comment-row"><p><a href="#profile/${url(comment.username)}">@${esc(comment.username)}</a> ${esc(comment.body)}</p>
      <button type="button" class="text-button" data-report-comment="${comment.id}" aria-label="Report comment">Report</button></div>`).join('');
    list.append(section);
    onClick(section, '[data-report-comment]', button => confirmAction('Report this comment?', 'Moderation will check the comment.', async () => {
      const result = await api(`${path}/reports`, {method: 'POST', data: {commentId: Number(button.dataset.reportComment)}});
      flash(result.message);
      await loadComments();
    }));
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
  formAction(root.querySelector('.comment-form'), async data => {
    await api(`${path}/comments`, {method: 'POST', data: Object.fromEntries(data)});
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
      <button class="outline" type="button" data-block>Block</button>`}</div></div>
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
  root.innerHTML = `${head('New post', 'Share a single photo or a carousel of up to eight.')}
    <form class="card panel stack">
      <label>Photos<input name="images" type="file" multiple accept="image/jpeg,image/png,image/gif" required>
        <small>PNG, JPEG, or GIF. Up to 6 MB per photo.</small></label>
      <div class="preview-grid" data-preview></div>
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
    const photos = data.getAll('images');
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
