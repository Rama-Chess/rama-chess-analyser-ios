"""Revoke the DEVELOPMENT certificates that CI builds created (owner OK, 5 Dec 2026).

Every archive on a fresh GitHub runner makes Xcode create a new "Apple Development" certificate through the
App Store Connect API (named "Created via API"); the team hit Apple's certificate limit and uploads failed.
Only development certificates with "Created via API" in their name are revoked: distribution certificates and
certificates made on a Mac are never touched. Apps already shipped are not affected by revoking dev certs.
Env: ASC_KEY_ID, ASC_ISSUER_ID; key file ~/private_keys/AuthKey_<id>.p8.
"""
import json, os, sys, time, urllib.request
import jwt  # pyjwt

kid, iss = os.environ["ASC_KEY_ID"], os.environ["ASC_ISSUER_ID"]
key = open(os.path.expanduser(f"~/private_keys/AuthKey_{kid}.p8")).read()
now = int(time.time())
tok = jwt.encode({"iss": iss, "iat": now, "exp": now + 900, "aud": "appstoreconnect-v1"}, key,
                 algorithm="ES256", headers={"kid": kid, "typ": "JWT"})

def call(method, url):
    req = urllib.request.Request(url, method=method, headers={"Authorization": f"Bearer {tok}"})
    with urllib.request.urlopen(req, timeout=30) as r:
        body = r.read()
        return json.loads(body) if body else None

url = "https://api.appstoreconnect.apple.com/v1/certificates?limit=200"
certs = []
while url:
    page = call("GET", url)
    certs += page.get("data", [])
    url = page.get("links", {}).get("next")

revoked = 0
for c in certs:
    a = c.get("attributes", {})
    ctype = a.get("certificateType") or ""
    label = f'{a.get("name") or ""} {a.get("displayName") or ""}'
    print(f"  {ctype:24} {label.strip()}")   # names only (no keys): shows what kind of certificates fill the slots
    if "DEVELOPMENT" in ctype and "DISTRIBUTION" not in ctype and "Created via API" in label:
        try:
            call("DELETE", f"https://api.appstoreconnect.apple.com/v1/certificates/{c['id']}")
            revoked += 1
            print(f"revoked {ctype} '{label.strip()}' (expires {a.get('expirationDate')})")
        except Exception as e:  # keep going: one failure must not stop the build
            print(f"could not revoke {c['id']}: {e}", file=sys.stderr)
print(f"{len(certs)} certificates on the team, {revoked} CI development certificates revoked")
