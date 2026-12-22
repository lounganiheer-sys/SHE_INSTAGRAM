
const { chromium } = require('playwright');
const assert = require('node:assert/strict');
const crypto = require('node:crypto');
const {readFile} = require('node:fs/promises');
const {readFileSync} = require('node:fs');
const {join} = require('node:path');
const {execFileSync} = require('node:child_process');
const mail = process.env.SHE_TEST_MAIL_DIR;
const adminPassword = process.env.SHE_TEST_ADMIN_PASS;
const reviewerPassword = process.env.SHE_TEST_REVIEWER_PASS;
assert.ok(mail && adminPassword && reviewerPassword, 'Set the disposable mail sink and test administrator credentials.');
const sample = name => join(__dirname, '../src/main/resources/static/samples', `${name}.png`);


const base = process.env.SHE_TEST_URL || 'http://127.0.0.1:3000';
const suffix = crypto.randomBytes(4).toString('hex');
const first = {name: 'Jasmine Smoke', username: `jasmine_${suffix}`, password: `Flower-${suffix}!`,
  cnic: `3${crypto.randomInt(10 ** 10, 10 ** 11)}2`};
const second = {name: 'Nadia Smoke', username: `nadia_${suffix}`, password: `Garden-${suffix}!`,
  cnic: `0${crypto.randomInt(10 ** 10, 10 ** 11)}4`};
for (const account of [first, second]) account.email = `${account.username}@example.invalid`;
const png = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jP1sAAAAASUVORK5CYII=', 'base64');
const file = (name, buffer = png) => ({name, mimeType: 'image/png', buffer});

async function request(context, path, method = 'GET', data) {
  const csrf = await (await context.request.get(`${base}/api/session`)).json();
  return context.request.fetch(`${base}/api${path}`, {method, data, headers: {'X-CSRF-Token': csrf.csrf}});
}
async function otp(email) {
  for (let attempt=0; attempt<30; attempt++) {
    try { return await readFile(join(mail,email), 'utf8'); }
    catch (error) {
      if (error.code !== 'ENOENT') throw error;
      await new Promise(resolve => setTimeout(resolve,100));
    }
  }
  throw new Error('Verification email did not reach the local SMTP sink.');
}
async function admin(context, path, method = 'GET', data) {
  const session = await (await context.request.get(`${base}/api/admin/session`)).json();
  return context.request.fetch(`${base}/api/admin${path}`, {method, data, headers: {'X-CSRF-Token': session.csrf}});
}
async function register(page, account) {
  await page.goto(`${base}/#signup`);
  await page.getByLabel('Email', {exact: true}).fill(account.email);
  await click(page, 'Send code');
  await page.getByLabel('Verification code').fill(await otp(account.email));
  await click(page, 'Verify email');
  await page.getByLabel('Full name').fill(account.name);
  await page.getByLabel('Username', {exact: true}).fill(account.username);
  await page.getByLabel('CNIC Number').fill(account.cnic);
  await page.locator('input[name=password]').fill(account.password);
  await page.locator('input[name=confirm]').fill(account.password);
  await click(page, 'Continue to Identity Verification');
  assert.equal(await page.getByRole('link', {name:/download/i}).count(), 0);
  await click(page, 'Use selfie test image');
  await page.getByRole('img', {name:'Selfie preview'}).waitFor();
  await page.getByRole('button', {name:'Remove Selfie'}).click();
  assert.equal(await page.getByRole('img', {name:'Selfie preview'}).count(), 0);
  await click(page, 'Use selfie test image');
  await click(page, 'Review submission');
  await click(page, 'Create account and submit');
  const recovery = page.locator('dialog code');
  await recovery.waitFor();
  account.recovery = await recovery.innerText();
  await click(page, 'Done');
  await page.getByText('Pending', {exact: true}).waitFor();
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
  const adminContext = await browser.newContext();
  const reviewerContext = await browser.newContext();
  const dashboard = await adminContext.newPage();
  a.setDefaultTimeout(9000);
  b.setDefaultTimeout(9000);
  try {
    await a.goto(base);
    await a.getByRole('heading', {name: 'Welcome back.'}).waitFor();
    if (process.env.SHE_TEST_SCREENSHOT) await a.screenshot({path: process.env.SHE_TEST_SCREENSHOT});
    const {csrf} = await (await desktop.request.get(`${base}/api/session`)).json();
    const denied = await desktop.request.post(`${base}/api/signup`, {headers: {'X-CSRF-Token': csrf},
      multipart: {...first, fullName: first.name, selfie: file('selfie.png', readFileSync(sample('selfie')))}});
    assert.equal(denied.status(), 400);
    const lockedEmail = `locked_${suffix}@example.invalid`;
    assert.equal((await request(desktop,'/email/start','POST',{email:lockedEmail})).status(),204);
    const lockedCode = await otp(lockedEmail);
    assert.equal((await request(desktop,'/email/start','POST',{email:lockedEmail})).status(),429);
    const wrong = lockedCode === '000000' ? '000001' : '000000';
    for (let i=0; i<5; i++) assert.equal((await request(desktop,'/email/verify','POST',{code:wrong})).status(),400);
    assert.equal((await request(desktop,'/email/verify','POST',{code:lockedCode})).status(),400);
    const noCsrf = await desktop.request.post(`${base}/api/login`, {data: {identifier: 'missing', password: 'invalid'}});
    assert.equal(noCsrf.status(), 403);
    await register(a, first);
    await register(b, second);
    assert.equal(await b.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth), true);
    console.log('PASS registration, CNIC validation, CSRF, and mobile layout');
    assert.equal((await admin(desktop,'/users')).status(),401);
    await dashboard.goto(`${base}/admin.html`);
    await dashboard.getByLabel('Administrator username').fill('demo_admin');
    await dashboard.getByLabel('Password').fill(adminPassword);
    await click(dashboard,'Sign in');
    await dashboard.getByRole('heading',{name:'Admin dashboard'}).waitFor();
    assert.equal((await admin(reviewerContext,'/login','POST',{username:'demo_reviewer',password:reviewerPassword})).status(),204);
    assert.equal((await admin(reviewerContext,'/users')).status(),403);
    const caseFor = async username => (await (await admin(adminContext,'/kyc')).json()).find(entry => entry.username === username);
    let firstCase = await caseFor(first.username);
    assert.ok(firstCase);
    assert.equal((await admin(desktop,`/kyc/${firstCase.id}/evidence/selfie`)).status(),401);
    assert.equal((await admin(reviewerContext,`/kyc/${firstCase.id}/evidence/selfie`)).status(),200);
    assert.equal((await admin(reviewerContext,`/kyc/${firstCase.id}`,'PUT',{status:'Rejected',reason:'Add both card samples.'})).status(),204);
    await goto(a,'verification','Verification');
    await a.getByText('Rejected',{exact:true}).waitFor();
    assert.equal(await a.getByRole('button',{name:'Send code'}).count(),0);
    assert.equal((await request(desktop,'/email/start','POST',{email:first.email,password:first.password})).status(),400);
    const invalidSample = a.getByLabel('Selfie',{exact:true});
    await invalidSample.setInputFiles(file('not-an-approved-sample.png'));
    await click(a,'Submit for review');
    await a.getByRole('alert').filter({hasText:'Use only the supplied test images.'}).waitFor();
    await click(a,'Use selfie test image');
    await click(a,'Use cnic front test image');
    await click(a,'Use cnic back test image');
    await click(a,'Submit for review');
    await a.getByText('Pending',{exact:true}).waitFor();
    firstCase = await caseFor(first.username);
    assert.equal(firstCase.status,'Pending');
    assert.ok(firstCase.selfie && firstCase.cnic);
    assert.equal((await admin(adminContext,`/kyc/${firstCase.id}`,'PUT',{status:'Approved',reason:''})).status(),204);
    await click(a,'Refresh status');
    await a.getByText('Approved',{exact:true}).waitFor();
    console.log('PASS real SMTP delivery, resend cooldown, OTP attempt exhaustion, synthetic KYC rejection/resubmission, admin/reviewer roles');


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
    const renderedPixels = await carousel.locator('[data-original]').evaluate(async link => {
      const image = new Image();
      image.src = link.href;
      await image.decode();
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
    assert.equal((await request(mobile,`/posts/${id}`,'PUT',{text:'someone else'})).status(),403);
    assert.equal(await b.getByRole('navigation').getByRole('link',{name:'Messages'}).count(),0);
    assert.equal((await request(mobile,'/messages')).status(),404);
    assert.ok([404,405].includes((await request(mobile,`/messages/to/${first.username}`,'POST',{text:'removed'})).status()));

    const video = execFileSync('ffmpeg', ['-loglevel','error','-f','lavfi','-i','color=pink:s=160x96:r=10','-t','1',
      '-c:v','libx264','-threads','1','-pix_fmt','yuv420p','-movflags','frag_keyframe+empty_moov','-f','mp4','pipe:1']);
    await goto(a,'new','New post');
    await a.getByLabel('Video').setInputFiles({name:'sample.mp4',mimeType:'video/mp4',buffer:video});
    await a.getByLabel('Caption').fill('Private video clip');
    await click(a,'Share post');
    const videoCard = a.locator('article.post').filter({hasText:'Private video clip'});
    await videoCard.locator('video').waitFor();
    const metadata = await videoCard.locator('video').evaluate(video => new Promise((resolve, reject) => {
      const timeout = setTimeout(() => reject(new Error('Video metadata did not arrive')), 10000);
      video.onloadedmetadata = () => { clearTimeout(timeout); resolve({width:video.videoWidth, duration:video.duration}); };
      video.onerror = () => { clearTimeout(timeout); reject(new Error('Browser could not load video metadata')); };
      video.preload = 'metadata';
      video.load();
    }));
    assert.ok(metadata.width > 0 && metadata.duration > 0);
    const videoId = await videoCard.getAttribute('data-post');
    const range = await mobile.request.get(`${base}/api/posts/${videoId}/video`,{headers:{Range:'bytes=0-31'}});
    assert.equal(range.status(),206);
    assert.equal((await range.body()).length,32);
    assert.equal((await mobile.request.get(`${base}/api/posts/${videoId}/video`,{headers:{Range:'bytes=99999999-'}})).status(),416);
    const badVideo = await desktop.request.post(`${base}/api/posts`,{
      headers:{'X-CSRF-Token':(await (await desktop.request.get(`${base}/api/session`)).json()).csrf},
      multipart:{video:{name:'fake.mp4',mimeType:'video/mp4',buffer:Buffer.from('invalid')}}});
    assert.equal(badVideo.status(),400);
    console.log('PASS post editing/ownership, messaging removal, and transcoded video byte ranges');


    await received.getByRole('button', {name: '0 likes'}).click();
    await received.getByRole('button', {name: '1 like'}).waitFor();
    await received.getByRole('button', {name: '1 like'}).click();
    await received.getByRole('button', {name: '0 likes'}).waitFor();
    await received.getByRole('button', {name: '0 likes'}).click();
    await received.getByRole('button', {name: '0 comments'}).click();
    await b.getByRole('textbox', {name: 'Write a comment'}).fill('Love this photo!');
    await click(b, 'Send');
    await b.getByText('Love this photo!', {exact: false}).waitFor();
    await received.getByRole('button',{name:'Reply',exact:true}).click();
    await b.getByRole('textbox',{name:'Write a comment'}).fill(`Thanks @${first.username}!`);
    await click(b,'Send');
    await received.locator('.comment-children').getByText('Thanks',{exact:false}).waitFor();
    const tree = await (await request(mobile,`/posts/${id}/comments`)).json();
    assert.equal(tree[1].parentId,tree[0].id);
    assert.equal(tree[1].depth,1);
    const notices = await (await request(desktop,'/notifications')).json();
    assert.ok(notices.some(notice=>notice.message.includes('mentioned you in a comment')));

    const rejected = await request(mobile, `/posts/${id}/comments`, 'POST', {text: 'a scam link'});
    assert.equal(rejected.status(), 400);
    await received.getByRole('button', {name: 'Report comment'}).last().click();
    await click(b, 'Confirm');
    await goto(a, 'notifications', 'Notifications');
    await a.locator('main').getByText(`@${second.username} liked your post.`, {exact: true}).first().waitFor();
    await goto(a, 'reports', 'Review reports');
    await a.getByRole('heading', {name: 'Reported comment'}).waitFor();
    await click(a, 'Remove comment');
    await click(a, 'Confirm');
    await a.getByRole('heading', {name: 'No reports to review'}).waitFor();
    assert.equal((await (await request(mobile, `/posts/${id}/comments`)).json()).length, 1);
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
    const changedEmail = `updated_${suffix}@example.invalid`;
    assert.equal((await request(mobile,'/email/start','POST',{email:changedEmail,password:'wrong-password'})).status(),401);
    await goto(b,'email-settings','Account settings');
    await b.getByLabel('Email',{exact:true}).fill(changedEmail);
    await b.locator('input[name=password]').fill(second.password);
    await click(b,'Send code');
    await b.getByLabel('Verification code').fill(await otp(changedEmail));
    await click(b,'Verify and save');
    await b.getByRole('heading',{name:'Change email'}).waitFor();
    const updated = await (await request(mobile,'/verification')).json();
    assert.equal(updated.email,changedEmail);
    assert.equal(updated.emailVerified,true);

    assert.equal((await admin(adminContext,`/users/${second.username}/suspension`,'PUT',{value:true})).status(),204);
    assert.equal((await request(mobile,'/feed')).status(),401);
    assert.equal((await request(mobile,'/login','POST',{identifier:changedEmail,password:second.password})).status(),401);
    assert.equal((await admin(adminContext,`/users/${second.username}/suspension`,'PUT',{value:false})).status(),204);
    assert.equal((await request(mobile,'/login','POST',{identifier:changedEmail,password:second.password})).status(),200);
    const secondPosts = await (await admin(adminContext,`/posts?username=${second.username}`)).json();
    assert.equal((await admin(adminContext,`/posts/${secondPosts[0].id}`,'DELETE')).status(),204);
    const comments = await (await admin(adminContext,`/comments?username=${second.username}`)).json();
    assert.ok(comments.length > 0);
    assert.equal((await admin(adminContext,`/comments/${comments[0].id}`,'DELETE')).status(),204);
    await click(dashboard,'Accounts');
    await dashboard.getByRole('textbox',{name:'Search accounts'}).fill(second.username);
    await click(dashboard,'Search');
    const row = dashboard.locator('article').filter({hasText:second.username});
    await row.getByRole('button',{name:'Delete permanently'}).click();
    await dashboard.locator('dialog').getByText(/archived conversations, and KYC requests/).waitFor();
    await dashboard.locator('dialog').getByRole('button',{name:'Cancel'}).click();
    assert.equal((await admin(adminContext,`/users/${second.username}`,'DELETE',{username:'wrong'})).status(),400);
    assert.equal((await admin(adminContext,`/users/${second.username}`,'DELETE',{username:second.username})).status(),204);
    assert.equal((await admin(adminContext,'/users/demo_admin','DELETE',{username:'demo_admin'})).status(),404);
    const audit = await (await admin(adminContext,'/audit')).json();
    assert.ok(audit.some(row=>row.action==='DELETE_USER' && row.target===second.username));
    second.recovery = null;
    console.log('PASS secure email change, suspension/session revocation, admin content/account deletion, audit log, and administrator isolation');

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
    await adminContext.close();
    await reviewerContext.close();
  }
}

(async () => {
  const browser = await chromium.launch({executablePath: process.env.SHE_CHROMIUM_PATH, headless: true});
  try { await run(browser); }
  finally { await browser.close(); }
})().catch(error => { console.error(error); process.exitCode = 1; });
