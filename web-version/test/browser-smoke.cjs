
const { chromium } = require('playwright');
const assert = require('node:assert/strict');
const crypto = require('node:crypto');

const base = process.env.SHE_TEST_URL || 'http://127.0.0.1:3000';
const suffix = crypto.randomBytes(4).toString('hex');
const first = {name: 'Jasmine Smoke', username: `jasmine_${suffix}`, password: `Flower-${suffix}!`,
  cnic: `0${crypto.randomInt(10 ** 10, 10 ** 11)}2`};
const second = {name: 'Nadia Smoke', username: `nadia_${suffix}`, password: `Garden-${suffix}!`,
  cnic: `0${crypto.randomInt(10 ** 10, 10 ** 11)}4`};
for (const account of [first, second]) account.email = `${account.username}@example.invalid`;
const png = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jP1sAAAAASUVORK5CYII=', 'base64');
const file = (name, buffer = png) => ({name, mimeType: 'image/png', buffer});

async function request(context, path, method = 'GET', data) {
  const csrf = await (await context.request.get(`${base}/api/session`)).json();
  return context.request.fetch(`${base}/api${path}`, {method, data, headers: {'X-CSRF-Token': csrf.csrf}});
}
async function register(page, account) {
  await page.goto(`${base}/#signup`);
  await page.getByLabel('Full name').fill(account.name);
  await page.getByLabel('Username', {exact: true}).fill(account.username);
  await page.getByLabel('Email', {exact: true}).fill(account.email);
  await page.getByLabel('CNIC or B-Form').fill(account.cnic);
  await page.locator('input[name=password]').fill(account.password);
  await page.locator('input[name=confirm]').fill(account.password);
  await page.getByRole('button', {name: 'Create account'}).click();
  const recovery = page.locator('dialog code');
  await recovery.waitFor();
  account.recovery = await recovery.innerText();
  await page.getByRole('button', {name: 'Done'}).click();
  await page.getByRole('heading', {name: 'Your feed', exact: true}).waitFor();
}
async function click(page, name) {
  await page.getByRole('button', {name, exact: true}).click();
}
async function goto(page, hash, heading) {
  const target = `${base}/#${hash}`;
  if (page.url() === target) await page.reload();
  else await page.goto(target);
  await page.getByRole('heading', {name: heading, exact: true}).waitFor();
}
async function create(page, caption, multiple) {
  await goto(page, 'new', 'New post');
  const fixture = await page.evaluate(() => {
    const canvas = document.createElement('canvas');
    canvas.width = 96;
    canvas.height = 64;
    const ctx = canvas.getContext('2d');
    ctx.fillStyle = 'rgb(20,160,60)';
    ctx.fillRect(0, 0, canvas.width, canvas.height);
    return canvas.toDataURL().split(',')[1];
  });
  const photo = Buffer.from(fixture, 'base64');
  await page.getByLabel('Photos').setInputFiles(multiple ? [file('one.png', photo), file('two.png', photo)] : [file('one.png', photo)]);
  await page.getByLabel('Caption').fill(caption);
  if (multiple) {
    await page.getByLabel('Apply sepia filter').check();
    await page.getByLabel('Sticker').selectOption('Heart');
  }
  await click(page, 'Share post');
  const card = page.locator('article.post').filter({hasText: caption});
  await card.waitFor();
  return card;
}
async function run(browser) {
  const desktop = await browser.newContext({viewport: {width: 1440, height: 920}});
  const mobile = await browser.newContext({viewport: {width: 390, height: 844}, isMobile: true, hasTouch: true, deviceScaleFactor: 2});
  const a = await desktop.newPage();
  const b = await mobile.newPage();
  a.setDefaultTimeout(9000);
  b.setDefaultTimeout(9000);
  try {
    await a.goto(base);
    await a.getByRole('heading', {name: 'Welcome back.'}).waitFor();
    if (process.env.SHE_TEST_SCREENSHOT) await a.screenshot({path: process.env.SHE_TEST_SCREENSHOT});
    const denied = await request(desktop, '/signup', 'POST', {...first, fullName: first.name, cnic: first.cnic.slice(0, -1) + '3'});
    assert.equal(denied.status(), 400);
    const noCsrf = await desktop.request.post(`${base}/api/login`, {data: {identifier: 'missing', password: 'invalid'}});
    assert.equal(noCsrf.status(), 403);
    await register(a, first);
    await register(b, second);
    assert.equal(await b.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth), true);
    console.log('PASS registration, CNIC validation, CSRF, and mobile layout');

    await goto(a, 'edit', 'Edit profile');
    await a.getByLabel('Bio').fill('A real smoke-test profile.');
    await a.getByLabel('Profile photo').setInputFiles(file('avatar.png'));
    await a.getByLabel('Private account').check();
    await click(a, 'Save changes');
    await a.getByRole('heading', {name: 'My profile'}).waitFor();
    await a.getByText('A real smoke-test profile.', {exact: true}).waitFor();
    const avatar = await request(desktop, `/profiles/${first.username}/avatar`);
    assert.equal(avatar.status(), 200);
    assert.match(avatar.headers()['content-type'], /image\/png/);

    const carousel = await create(a, 'Our photo walk', true);
    const id = await carousel.getAttribute('data-post');
    await carousel.getByRole('button', {name: 'Next photo'}).click();
    await carousel.getByText('2 / 2').waitFor();
    await a.waitForFunction(() => {
      const image = document.querySelector('.post .photo img');
      return image?.complete && image.naturalWidth > 0;
    });
    const renderedPixels = await carousel.locator('.photo img').evaluate(image => {
      const canvas = document.createElement('canvas');
      canvas.width = image.naturalWidth;
      canvas.height = image.naturalHeight;
      const ctx = canvas.getContext('2d');
      ctx.drawImage(image, 0, 0);
      const base = [...ctx.getImageData(0, 0, 1, 1).data];
      const topRight = ctx.getImageData(70, 0, 26, 26).data;
      return {base, stickerPresent: topRight.some((channel, index) => channel !== base[index % 4])};
    });
    assert.deepEqual(renderedPixels.base, [142, 126, 98, 255]);
    assert.equal(renderedPixels.stickerPresent, true);
    const protectedPhoto = `/posts/${id}/photos/0`;
    assert.equal((await request(mobile, protectedPhoto)).status(), 404);
    const anonymous = await browser.newContext();
    assert.equal((await request(anonymous, protectedPhoto)).status(), 401);
    await anonymous.close();

    await goto(b, 'explore', 'Explore');
    await b.getByLabel('Search people').fill(first.username);
    await click(b, 'Search');
    await b.locator(`main a[href="#profile/${first.username}"]`).click();
    await b.getByRole('heading', {name: 'This account is private'}).waitFor();
    await click(b, 'Request to follow');
    await b.getByRole('button', {name: 'Cancel request'}).waitFor();
    await goto(a, 'notifications', 'Notifications');
    await click(a, 'Reject');
    await a.getByText('No pending follow requests.').waitFor();
    await b.reload();
    await click(b, 'Request to follow');
    await b.getByRole('button', {name: 'Cancel request'}).waitFor();
    await a.reload();
    await click(a, 'Approve');
    await a.getByText('No pending follow requests.').waitFor();
    await goto(b, 'feed', 'Your feed');
    const received = b.locator('article.post').filter({hasText: 'Our photo walk'});
    await received.waitFor();
    assert.equal((await request(mobile, protectedPhoto)).status(), 200);
    console.log('PASS profile photo, private media, carousel effects, search, rejection, approval, and feed');

    await received.getByRole('button', {name: '0 likes'}).click();
    await received.getByRole('button', {name: '1 like'}).waitFor();
    await received.getByRole('button', {name: '1 like'}).click();
    await received.getByRole('button', {name: '0 likes'}).waitFor();
    await received.getByRole('button', {name: '0 likes'}).click();
    await received.getByRole('button', {name: '0 comments'}).click();
    await b.getByRole('textbox', {name: 'Write a comment'}).fill('Love this photo!');
    await click(b, 'Send');
    await b.getByText('Love this photo!', {exact: false}).waitFor();
    const rejected = await request(mobile, `/posts/${id}/comments`, 'POST', {text: 'a scam link'});
    assert.equal(rejected.status(), 400);
    await received.getByRole('button', {name: 'Report comment'}).click();
    await click(b, 'Confirm');
    await goto(a, 'notifications', 'Notifications');
    await a.locator('main').getByText(`@${second.username} liked your post.`, {exact: true}).first().waitFor();
    await goto(a, 'reports', 'Review reports');
    await a.getByRole('heading', {name: 'Reported comment'}).waitFor();
    await click(a, 'Remove comment');
    await click(a, 'Confirm');
    await a.getByRole('heading', {name: 'No reports to review'}).waitFor();
    assert.deepEqual(await (await request(mobile, `/posts/${id}/comments`)).json(), []);
    assert.equal((await request(mobile, `/posts/${id}/reports`, 'POST', {})).status(), 200);
    await a.reload();
    await click(a, 'Dismiss report');
    await a.getByRole('heading', {name: 'No reports to review'}).waitFor();

    const flagged = await create(a, 'free money promotion', false);
    const flaggedId = await flagged.getAttribute('data-post');
    const report = await request(mobile, `/posts/${flaggedId}/reports`, 'POST', {});
    assert.equal(report.status(), 200);
    assert.match((await report.json()).message, /removed by moderation/);
    assert.equal((await request(desktop, `/posts/${flaggedId}/photos/0`)).status(), 404);
    console.log('PASS likes, comments, activity notifications, banned-word rejection, automatic removal, owner removal, and dismissal');

    await goto(a, `profile/${second.username}`, 'Profile');
    await click(a, 'Follow');
    await a.getByRole('button', {name: 'Unfollow', exact: true}).waitFor();
    await create(b, 'A public post for followers', false);
    await goto(a, 'feed', 'Your feed');
    await a.locator('article.post').filter({hasText: 'A public post for followers'}).waitFor();
    await goto(a, 'notifications', 'Notifications');
    await a.getByText(`@${second.username} shared a new post: A public post for followers`, {exact: true}).waitFor();
    await goto(a, `profile/${second.username}`, 'Profile');
    await click(a, 'Unfollow');
    await a.getByRole('button', {name: 'Follow', exact: true}).waitFor();
    await click(a, 'Block');
    await click(a, 'Confirm');
    await a.getByRole('heading', {name: 'Explore'}).waitFor();
    assert.equal((await request(mobile, protectedPhoto)).status(), 404);
    assert.equal((await request(mobile, `/profiles/${first.username}`)).status(), 404);
    await goto(a, 'blocks', 'Blocked accounts');
    await click(a, 'Unblock');
    await a.getByRole('heading', {name: 'No blocked accounts'}).waitFor();
    assert.equal((await request(mobile, protectedPhoto)).status(), 404);

    const cloned = await browser.newContext();
    const otherLogin = await request(cloned, '/login', 'POST', {identifier: second.email, password: second.password});
    assert.equal(otherLogin.status(), 200);
    assert.equal((await request(cloned, '/feed')).status(), 200);
    await click(b, 'Log out');
    await b.getByRole('heading', {name: 'Welcome back.', exact: true}).waitFor();
    await goto(b, 'recover', 'Recover your account.');
    const nextPassword = `${second.password}new`;
    await b.getByLabel('Email').fill(second.email);
    await b.getByLabel('CNIC or B-Form').fill(second.cnic);
    await b.getByLabel('Recovery key').fill(second.recovery);
    await b.locator('input[name=password]').fill(nextPassword);
    await b.locator('input[name=confirm]').fill(nextPassword);
    await click(b, 'Reset password');
    const newKey = await b.locator('dialog code').innerText();
    assert.notEqual(newKey, second.recovery);
    second.password = nextPassword;
    await click(b, 'Done');
    assert.equal((await request(cloned, '/feed')).status(), 401);
    await cloned.close();
    await b.getByLabel('Username, email, or CNIC').fill(second.cnic);
    await b.locator('input[name=password]').fill(second.password);
    await click(b, 'Log in');
    await b.getByRole('heading', {name: 'Your feed', exact: true}).waitFor();
    console.log('PASS blocking, unblocking, recovery-key rotation, session invalidation, and CNIC sign-in');
  } finally {
    for (const [context, account] of [[desktop, first], [mobile, second]]) {
      if (!account.recovery) continue;
      let response = await request(context, '/account', 'DELETE', {password: account.password});
      if (response.status() === 401) {
        await request(context, '/login', 'POST', {identifier: account.username, password: account.password});
        response = await request(context, '/account', 'DELETE', {password: account.password});
      }
      if (response.status() !== 204) console.error(`Could not remove test account ${account.username}: HTTP ${response.status()}`);
    }
    await desktop.close();
    await mobile.close();
  }
}

(async () => {
  const browser = await chromium.launch({executablePath: process.env.SHE_CHROMIUM_PATH, headless: true});
  try { await run(browser); }
  finally { await browser.close(); }
})().catch(error => { console.error(error); process.exitCode = 1; });
