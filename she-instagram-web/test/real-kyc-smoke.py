"""Exercise real-document mode with fictional image fixtures on isolated HTTPS and SMTP."""
from http.cookiejar import CookieJar
from pathlib import Path
from time import sleep
import json
import os
import secrets
import ssl
from urllib.error import HTTPError
from urllib.request import HTTPSHandler, HTTPCookieProcessor, Request, build_opener

base = os.environ["SHE_TEST_HTTPS_URL"].rstrip("/")
mailbox = Path(os.environ["SHE_TEST_MAIL_DIR"])
fixtures = Path(__file__).resolve().parents[1] / "src/main/resources/static/samples"
tls = ssl.create_default_context(cafile=os.environ["SHE_TEST_CA"])

class Client:
    def __init__(self, admin=False):
        self.admin = admin
        self.token = ""
        self.opener = build_opener(HTTPCookieProcessor(CookieJar()), HTTPSHandler(context=tls))
        self.refresh()

    def refresh(self):
        path = "/admin/session" if self.admin else "/session"
        self.token = json.loads(self.call(path)[1])["csrf"]

    def call(self, path, method="GET", body=None, headers=None):
        options = {"X-CSRF-Token": self.token}
        if isinstance(body, dict):
            options["Content-Type"] = "application/json"
            body = json.dumps(body).encode()
        options.update(headers or {})
        request = Request(base + "/api" + path, data=body, method=method, headers=options)
        try:
            with self.opener.open(request, timeout=12) as result:
                return result.status, result.read(), result.headers
        except HTTPError as error:
            return error.code, error.read(), error.headers

    def expect(self, code, *args, **kwargs):
        status, body, headers = self.call(*args, **kwargs)
        assert status == code, (args[0], code, status, body[:160])
        return body, headers

    def form(self, code, path, fields):
        boundary = secrets.token_hex(16)
        body = "".join(f'--{boundary}\r\nContent-Disposition: form-data; name="{key}"\r\n\r\n{value}\r\n'
                       for key, value in fields.items())
        return self.expect(code, path, "POST", (body + f"--{boundary}--\r\n").encode(),
                           {"Content-Type": f"multipart/form-data; boundary={boundary}"})

def sign_in_admin(client, username, secret_name):
    client.expect(204, "/admin/login", "POST", {"username": username, "password": os.environ[secret_name]})
    client.refresh()

def find_case(client, username):
    cases = json.loads(client.expect(200, "/admin/kyc")[0])
    return next(case for case in cases if case["username"] == username and case["status"] == "Pending")

def run():
    user = Client()
    admin = Client(admin=True)
    reviewer = Client(admin=True)
    sign_in_admin(admin, "demo_admin", "SHE_TEST_ADMIN_PASS")
    sign_in_admin(reviewer, "demo_reviewer", "SHE_TEST_REVIEWER_PASS")
    config = json.loads(user.expect(200, "/verification/config")[0])
    assert config["real"]
    consent = config["consent"]
    photo = (fixtures / "selfie.png").read_bytes()
    upload_headers = {"Content-Type": "application/octet-stream", "X-KYC-Consent": consent}

    username = "real_" + secrets.token_hex(4)
    email = username + "@example.invalid"
    password = secrets.token_urlsafe(18)
    opened = False
    user.expect(403, "/verification/draft/selfie", "PUT", photo, upload_headers)
    user.expect(204, "/email/start", "POST", {"email": email})
    for _ in range(30):
        delivered = mailbox / email
        if delivered.exists():
            break
        sleep(0.1)
    user.expect(200, "/email/verify", "POST", {"code": delivered.read_text()})

    denied = {**upload_headers, "X-KYC-Consent": "declined"}
    user.expect(403, "/verification/draft/selfie", "PUT", photo, denied)
    user.expect(400, "/verification/draft/selfie", "PUT", b"invalid image", upload_headers)
    user.expect(204, "/verification/draft/selfie", "PUT", photo, upload_headers)
    digits = str(10**10 + secrets.randbelow(8*10**10))
    details = {"username": username, "email": email, "password": password, "fullName": "Fictional Test",
               "cnic": "3" + digits + "2", "consent": consent}
    user.form(400, "/signup", {**details, "cnic": "3" + digits + "3"})
    user.form(201, "/signup", details)
    opened = True
    user.refresh()

    try:
        case = find_case(reviewer, username)
        assert case["real"] and case["documentsAvailable"] and case["selfie"]
        evidence = f'/admin/kyc/{case["id"]}/evidence/selfie'
        assert all(item["username"] != username for item in json.loads(admin.expect(200, "/admin/kyc")[0]))
        admin.expect(403, evidence)
        user.expect(401, evidence)
        payload, headers = reviewer.expect(200, evidence)
        assert payload.startswith(b"\xff\xd8") and "no-store" in headers["Cache-Control"]
        reviewer.expect(204, f'/admin/kyc/{case["id"]}/documents', "DELETE")
        reviewer.expect(404, evidence)
        status = json.loads(user.expect(200, "/verification")[0])
        assert status["status"] == "Rejected" and not status["documentsAvailable"]

        user.expect(204, "/verification/draft/front", "PUT", (fixtures / "cnic-front.png").read_bytes(), upload_headers)
        user.expect(204, "/verification/draft/back", "PUT", (fixtures / "cnic-back.png").read_bytes(), upload_headers)
        user.form(201, "/verification", {"consent": consent})
        case = find_case(reviewer, username)
        assert case["cnic"]
        reviewer.expect(204, f'/admin/kyc/{case["id"]}', "PUT", {"status": "Approved", "reason": ""})
        user.expect(401, "/verification/documents", "DELETE", {"password": "invalid"})
        user.expect(204, "/verification/documents", "DELETE", {"password": password})
        reviewer.expect(404, f'/admin/kyc/{case["id"]}/evidence/cnic-front')
        status = json.loads(user.expect(200, "/verification")[0])
        assert status["status"] == "Approved" and not status["documentsAvailable"]
        print("PASS real-mode HTTPS, SMTP gating, consent, CNIC rule, image validation, allowlisted access, review and owner/reviewer deletion")
    finally:
        if opened:
            user.expect(204, "/account", "DELETE", {"password": password})

if __name__ == "__main__":
    run()
