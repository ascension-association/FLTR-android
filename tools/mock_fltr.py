#!/usr/bin/env python3
"""A mock of the FLTR app API v1 for trying the app without an FLTR appliance.

Serves HTTPS on port 8443 with a self-signed certificate, keeps sample
people, devices and blocks in memory, and prints a pairing link. The
Android emulator reaches this machine at 10.0.2.2. It listens on this
machine only, which the emulator can reach; for a phone on the same network,
set MOCK_FLTR_HOST to this machine's address there.

    python3 tools/mock_fltr.py                  # then, in another terminal:
    adb shell am start -a android.intent.action.VIEW -d "'<printed link>'"

Needs only Python 3 and the openssl command. Data resets on restart.
"""
import json, re, ssl, sys
from datetime import datetime, timedelta, timezone
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlparse, parse_qs

import base64, hashlib, os, secrets, subprocess, tempfile, threading
from urllib.parse import urlencode

HOST = os.environ.get("MOCK_FLTR_HOST", "10.0.2.2")  # as the emulator sees this machine
TOKEN = secrets.token_hex(32)
_dir = tempfile.mkdtemp(prefix="mock-fltr-")
CERT, KEY = os.path.join(_dir, "cert.pem"), os.path.join(_dir, "key.pem")
subprocess.run(["openssl", "req", "-x509", "-newkey", "ec", "-pkeyopt", "ec_paramgen_curve:P-256", "-nodes",
                "-keyout", KEY, "-out", CERT, "-days", "30", "-subj", "/CN=fltr"], check=True, capture_output=True)
_pub = subprocess.run(["openssl", "x509", "-in", CERT, "-pubkey", "-noout"], check=True, capture_output=True).stdout
_spki = subprocess.run(["openssl", "pkey", "-pubin", "-outform", "der"], input=_pub, check=True, capture_output=True).stdout
PIN = "sha256/" + base64.b64encode(hashlib.sha256(_spki).digest()).decode()
now = lambda: datetime.now(timezone.utc)
iso = lambda d: d.strftime("%Y-%m-%dT%H:%M:%SZ")
STARTED = now() - timedelta(hours=7, minutes=12)

# name -> state; "settings" holds what the app manages, "rules" devices come from rules.txt
users = {
    "alice": dict(allow=7200, used=2580, extra=1800, paused=False, managed=True,
                  devices=[("mac", "aa:bb:cc:dd:ee:01", "settings")]),
    "bob": dict(allow=3600, used=3600, extra=0, paused=False, managed=True,
                devices=[("mac", "aa:bb:cc:dd:ee:02", "settings"), ("ip", "192.168.1.40/32", "settings")]),
    "sam": dict(allow=5400, used=600, extra=0, paused=True, managed=False,
                devices=[("ip", "192.168.1.23/32", "rules")]),
    "Living_room_TV": dict(allow=10800, used=4200, extra=0, paused=False, managed=True, shared=True,
                devices=[("mac", "aa:bb:cc:dd:ee:07", "settings")]),
    "Game_console": dict(allow=3600, used=1200, extra=0, paused=False, managed=True, shared=True,
                devices=[("mac", "aa:bb:cc:dd:ee:08", "settings")]),
}
seen = [
    dict(ip="192.168.1.10", mac="aa:bb:cc:dd:ee:01", client_label="Chrome (QUIC)", host="www.youtube.com", m=1),
    dict(ip="192.168.1.11", mac="aa:bb:cc:dd:ee:02", client_label="YouTube app (Android)", host="i.ytimg.com", m=4),
    dict(ip="192.168.1.23", client_label="Safari (TCP)", host="www.google.com", m=9),
    dict(ip="192.168.1.31", mac="aa:bb:cc:dd:ee:07", client_label="Smart TV YouTube", host="www.youtube.com", m=26),
    dict(ip="192.168.1.52", mac="aa:bb:cc:dd:ee:09", host="connectivitycheck.gstatic.com", m=95),
    dict(ip="192.168.1.1", mac="aa:bb:cc:dd:ee:fe", host="pool.ntp.org", m=3, router=True),
]
# MOCK_FLTR_PROTECTION=waiting shows the "not protecting" state.
PROT = os.environ.get("MOCK_FLTR_PROTECTION", "steering")
events = [
    dict(id=2, time=iso(now() - timedelta(hours=5)), kind="offline",
         message="FLTR was off or unplugged for about 2 hours, so your devices weren't protected during that time.",
         **{"from": iso(now() - timedelta(hours=7, minutes=12)), "to": iso(now() - timedelta(hours=5))}),
    dict(id=3, time=iso(now() - timedelta(minutes=40)), kind="router_side",
         message="Both of FLTR's ports are in use, but some devices are connected straight to your router (by cable or "
                 "its Wi-Fi). FLTR keeps protecting all of them, including any on its second port."),
    dict(id=4, time=iso(now() - timedelta(hours=15)), kind="night_activity",
         message="Bob was online late at night for 1 hour 20 minutes, between 11:04 PM and 1:19 AM, on iPad.",
         user="bob", minutes=80, devices=["iPad"],
         **{"from": iso(now() - timedelta(hours=15)), "to": iso(now() - timedelta(hours=12, minutes=45))}),
]
blocks = []
for i, (u, ip, reason, h) in enumerate([
    ("bob", "192.168.1.11", "allowance_exhausted", 0.2), ("bob", "192.168.1.11", "allowance_exhausted", 0.5),
    ("sam", "192.168.1.23", "paused", 1.1), (None, "192.168.1.31", "rule", 2.5),
    ("alice", "192.168.1.10", "rule", 20), ("bob", "192.168.1.11", "allowance_exhausted", 27)]):
    e = dict(time=iso(now() - timedelta(hours=h)), proto="udp" if i % 2 else "tcp", client=ip, client_port=50000 + i,
             server="142.250.1.1", server_port=443, **{"class": "QUIC.YouTube" if i % 2 else "TLS.YouTube"},
             host="www.youtube.com", rule=dict(type="ip", value=ip), reason=reason, mode="queue")
    if u: e["user"] = u
    if ip == "192.168.1.31": e["client_label"] = "Smart TV YouTube"
    blocks.append(e)
for u, ip, host, lst, cat, h in [
    ("alice", "192.168.1.10", "www.bet365.com", "HaGeZi Gambling", "Gambling", 0.8),
    (None, "192.168.1.31", "www.pornhub.com", "OISD NSFW", "Adult content", 3.2),
    ("bob", "192.168.1.11", "nordvpn.com", "HaGeZi VPN & Proxy Bypass", "VPNs & proxies", 5),
    ("alice", "192.168.1.10", "games.school.example", "HaGeZi Gambling", "Gambling", 1.5)]:
    e = dict(time=iso(now() - timedelta(hours=h)), proto="dns", client=ip, client_port=0, server="", server_port=53,
             **{"class": "DNS"}, host=host, reason="allowed" if host.endswith("school.example") else "blocklist",
             list=lst, category=cat, entry=host.removeprefix("www."))
    if u: e["user"] = u
    blocks.append(e)
# A few blocks a day for six weeks, for the Blocked tab's days and date ranges.
for d in range(1, 43):
    for k, (u, ip) in enumerate([("alice", "192.168.1.10"), ("bob", "192.168.1.11"), ("alice", "192.168.1.10")]):
        blocks.append(dict(time=iso(now() - timedelta(days=d, hours=k)), proto="dns", client=ip, client_port=0, server="",
                           server_port=53, **{"class": "DNS"}, host=f"day{d}-{k}.bet.example", user=u, reason="blocklist",
                           list="HaGeZi Gambling", category="Gambling", entry="bet.example"))
blocks.sort(key=lambda e: e["time"])

def history():
    """Hourly metrics of the last 7 days."""
    top = now().replace(minute=0, second=0, microsecond=0)
    out = []
    for h in range(7 * 24, 0, -1):
        t = iso(top - timedelta(hours=h))
        for n, (u, mac) in enumerate([("alice", "aa:bb:cc:dd:ee:01"), ("bob", "aa:bb:cc:dd:ee:02"),
                                      ("Living_room_TV", "aa:bb:cc:dd:ee:07"), (None, "aa:bb:cc:dd:ee:09")]):
            if (h + n) % 3: continue
            who = {"user": u} if u else {}
            out.append(dict(type="hour", time=t, device="mac " + mac, bytes=(h * 37 + n * 911) % 900 * 10**6, **who,
                            top_lookups=[dict(domain=d, count=c + n) for d, c in [("youtube.com", 40), ("ggpht.com", 31), ("huion.cn", 22),
                                         ("wikipedia.org", 12), ("unknown.example", 7), ("17.253.144.10", 3)]]))
            if u: out.append(dict(type="hour", time=t, user=u, app_seconds={"YouTube": 900, "Roblox": 300 * n, "TLS": 600}))
    return out

BLOCKED_DOMAINS = {"Ads, trackers & malware": 412345, "Adult content": 1288210, "Gambling": 201554, "VPNs & proxies": 9120,
                   "Search engines without safe search": 143}

requests = [
    dict(id="r1", time=iso(now() - timedelta(minutes=12)), kind="site", status="pending", ip="192.168.1.10",
         mac="aa:bb:cc:dd:ee:01", user="alice", host="www.history-games.example", domain="history-games.example",
         list="ShadowWhisperer Risk", category="Risky sites", blocked=3, message="It's for my history homework"),
    dict(id="r2", time=iso(now() - timedelta(minutes=3)), kind="time", status="pending", ip="192.168.1.11",
         mac="aa:bb:cc:dd:ee:02", user="bob", minutes=30, message="Finishing a school video"),
]

companions = [
    dict(id="c0ffee0000000001", user="bob", name="A509DL", linked=iso(now() - timedelta(days=3)),
         last_seen=iso(now() - timedelta(minutes=4)), app_version="0.0.8-trial", protected=True),
]

names = {}  # "mac aa:..." or "ip 1.2.3.4/32" -> name

def device_name(ip, mac):
    return (mac and names.get(f"mac {mac.lower()}")) or names.get(f"ip {ip}/32")

def user_obj(name):
    u = users[name]
    rem = 0 if u["paused"] else max(0, u["allow"] + u["extra"] - u["used"])
    bt, extra = u.get("bedtime"), {}
    if bt:
        # Appliance time: the mock's timezone setting, as fltr does.
        from zoneinfo import ZoneInfo
        loc = ZoneInfo(TIMEZONE["name"])
        local = now().astimezone(loc)
        m, f, t = local.hour * 60 + local.minute, *(int(x[:2]) * 60 + int(x[3:]) for x in (bt["from"], bt["to"]))
        active = (f <= m < t) if f < t else (m >= f or m < t)
        extra["bedtime"] = bt
        if active:
            end = local.replace(hour=t // 60, minute=t % 60, second=0, microsecond=0)
            if end <= local: end += timedelta(days=1)
            extra["bedtime_ends"] = end.isoformat()
        extra["bedtime_now"] = active
    return dict(name=name, allowance_seconds=u["allow"], used_seconds=u["used"], all_seconds=u["used"] + 1320, extra_seconds=u["extra"],
                remaining_seconds=rem, paused=u["paused"], managed=u["managed"], shared=u.get("shared", False), **extra,
                devices=[dict(type=t, value=v, source=s, **({"name": names[f"{t} {v}"]} if f"{t} {v}" in names else {}))
                         for t, v, s in u["devices"]])

def owner(ip, mac):
    for n, u in users.items():
        for t, v, _ in u["devices"]:
            if (t == "mac" and mac and v == mac) or (t == "ip" and v.split("/")[0] == ip):
                return n, f"{t} {v}"
    return None, None

def norm(t, v):
    v = v.strip().lower()
    return v if t == "mac" or "/" in v else v + "/32"

DEFAULT_PROTOCOLS = ["YouTube", "YouTubeUpload", "YouTubeKids"]
TIMEZONE = {"name": "UTC", "source": "default"}  # PUT /timezone
allowlist = ["school.example"]  # GET/PUT/DELETE /allowlist
protocols = None  # set by PUT /protocols; None means DEFAULT_PROTOCOLS
CATEGORIES = {
    "Media": ["Netflix", "Twitch", "YouTube", "YouTubeUpload"], "Children": ["YouTubeKids"],
    "SocialNetwork": ["Facebook", "FbookReelStory", "Instagram", "Reddit", "Snapchat", "TikTok"],
    "Game": ["Fortnite", "Minecraft", "Roblox", "Steam"], "Chat": ["Discord", "WhatsApp"],
    "VPN": ["NordVPN", "OpenVPN", "WireGuard"], "Network": ["DNS", "NTP"], "Web": ["HTTP", "TLS"],
}

def status_obj():
    reset = (now() + timedelta(days=1)).replace(hour=6, minute=0, second=0)
    return dict(mode="queue", fail_closed=True, protocols=protocols or DEFAULT_PROTOCOLS,
        started=iso(STARTED), time=iso(now()), uptime_seconds=int((now() - STARTED).total_seconds()),
        next_reset=reset.astimezone(timezone(timedelta(hours=-7))).isoformat(), rules={"ip": 1, "mac": 3, "ja4": 0},
        users=len(users), timezone=TIMEZONE["name"], timezone_source=TIMEZONE["source"],
        protection=dict(state=PROT, since=iso(STARTED), devices_active=4, message={
            "steering": "FLTR is protecting the devices on your home network.",
            "waiting": "FLTR isn't protecting your home network. Check that its cable goes to your router.",
        }.get(PROT, "")),
        events=sorted(events, key=lambda e: -e["id"]))

def change(kind, host, detail):
    """Records a settings change in the block log, as fltr does (reason "change")."""
    blocks.append(dict(time=iso(now()), proto="app", client="10.0.2.16", client_port=0, server="", server_port=0,
                       **{"class": "Settings"}, host=host, reason="change", change=kind, detail=detail))

def protocols_obj():
    return dict(protocols=protocols or DEFAULT_PROTOCOLS, default=DEFAULT_PROTOCOLS, custom=protocols is not None,
                categories=[dict(name=k, protocols=v) for k, v in sorted(CATEGORIES.items(), key=lambda kv: kv[0].lower())])

class H(BaseHTTPRequestHandler):
    def reply(self, code, obj=None):
        body = b"" if obj is None else json.dumps(obj).encode()
        self.send_response(code)
        if obj is not None: self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body))); self.end_headers(); self.wfile.write(body)

    def handle_any(self):
        global protocols
        if self.headers.get("Authorization") != f"Bearer {TOKEN}":
            return self.reply(401, {"error": "unauthorized"})
        u = urlparse(self.path); p = u.path; m = self.command
        n = int(self.headers.get("Content-Length") or 0)
        body = json.loads(self.rfile.read(n) or b"null") if n else None
        if p == "/api/v1/status" and m == "GET":
            return self.reply(200, status_obj())
        if p == "/api/v1/timezone" and m == "PUT":
            from zoneinfo import ZoneInfo
            tz = ((body or {}).get("timezone") or "").strip()
            try:
                if tz: ZoneInfo(tz)
            except Exception:
                return self.reply(400, {"error": f"timezone: unknown {tz!r}"})
            old = TIMEZONE["name"] if TIMEZONE["source"] == "app" else "the appliance's own"
            TIMEZONE.update(name=tz or "UTC", source="app" if tz else "default")
            change("timezone", "", f"timezone changed from {old} to {tz or 'the appliance' + chr(39) + 's own'}")
            return self.reply(200, status_obj())
        if p == "/api/v1/allowlist" and m == "GET":
            return self.reply(200, dict(domains=allowlist))
        if p.startswith("/api/v1/allowlist/") and m in ("PUT", "DELETE"):
            from urllib.parse import unquote
            d = unquote(p.rsplit("/", 1)[1]).strip().lower().split("://")[-1].split("/")[0].removeprefix("*.").rstrip(".")
            if "." not in d or re.fullmatch(r"[0-9.]+", d): return self.reply(400, {"error": f"domain: {d!r} isn't a domain name"})
            if (m == "PUT") != (d in allowlist):
                change("allowlist_add" if m == "PUT" else "allowlist_remove", d,
                       ("allowed " if m == "PUT" else "stopped allowing ") + d + " on every device")
            if m == "PUT" and d not in allowlist: allowlist.append(d); allowlist.sort()
            if m == "DELETE" and d in allowlist: allowlist.remove(d)
            return self.reply(200, dict(domains=allowlist))
        if p.startswith("/api/v1/check/") and m == "GET":
            from urllib.parse import unquote
            d = unquote(p.removeprefix("/api/v1/check/")).strip().lower().split("://")[-1].split("/")[0].removeprefix("*.").rstrip(".")
            if "." not in d: return self.reply(400, {"error": f"domain: {d!r} isn't a domain name"})
            known = {"bet365.com": dict(list="HaGeZi Gambling", category="Gambling", entry="bet365.com"),
                     "exampleadultsite.com": dict(list="FLTR's test sites", category="Adult content", entry="exampleadultsite.com", locked=True)}
            r = dict(domain=d, host=d, blocked=False, screen_time=True)
            if d in known:
                ok = d in allowlist and not known[d].get("locked")
                r.update(known[d], blocked=not ok, **({"allowed": True} if ok else {}))
            elif d == "abroad.example": r.update(blocked=True, address_blocked=True)
            elif d == "nosuch.example": r.update(no_address=True)
            elif d.endswith("youtube.com"): r.update(safe_search=True, app="YouTube")
            elif d.endswith("signal.org"): r.update(app="SignalVoip", screen_time=False)
            return self.reply(200, r)
        if p == "/api/v1/protocols" and m == "GET":
            return self.reply(200, protocols_obj())
        if p == "/api/v1/protocols" and m == "PUT":
            lst = (body or {}).get("protocols")
            if lst is not None:
                known = {x.lower() for v in CATEGORIES.values() for x in v} | {"category:" + k.lower() for k in CATEGORIES}
                lst = list({x.strip().lower(): x.strip() for x in lst if x.strip()}.values())
                if not lst: return self.reply(400, {"error": "protocols: choose at least one"})
                bad = [x for x in lst if x.lower() not in known]
                if bad: return self.reply(400, {"error": f"unknown nDPI protocol {bad[0]!r}"})
            old, new = protocols or DEFAULT_PROTOCOLS, lst or DEFAULT_PROTOCOLS
            was, will = {x.lower() for x in old}, {x.lower() for x in new}
            add = [x for x in new if x.lower() not in was]
            rem = [x for x in old if x.lower() not in will]
            if add or rem:
                change("protocols", "", "; ".join((["back to the appliance's default"] if lst is None else []) +
                    (["now manages " + ", ".join(add)] if add else []) + (["no longer manages " + ", ".join(rem)] if rem else [])))
            protocols = lst
            return self.reply(200, protocols_obj())
        if p == "/api/v1/users" and m == "GET":
            return self.reply(200, [user_obj(k) for k in sorted(users)])
        if p == "/api/v1/devices" and m == "GET":
            out = []
            for d in seen:
                o = {k: v for k, v in d.items() if k != "m"}
                o["last_seen"] = iso(now() - timedelta(minutes=d["m"]))
                who, rule = owner(d["ip"], d.get("mac"))
                if who: o["user"], o["rule"] = who, rule
                if device_name(d["ip"], d.get("mac")): o["name"] = device_name(d["ip"], d.get("mac"))
                out.append(o)
            return self.reply(200, out)
        if p == "/api/v1/requests" and m == "GET":
            return self.reply(200, requests)
        if p.startswith("/api/v1/requests/") and m == "POST":
            r = next((r for r in requests if r["id"] == p.rsplit("/", 1)[1]), None)
            if r is None: return self.reply(404, {"error": "no such request"})
            d = (body or {}).get("decision")
            if r["status"] != "pending" and d != "deny": return self.reply(409, {"error": "already decided"})
            r.update(status="denied" if d == "deny" else "allowed", decision=d, decided=iso(now()))
            if d == "allow_hour": r["until"] = iso(now() + timedelta(hours=1))
            if r["kind"] == "time" and d == "allow": users[r["user"]]["extra"] += 60 * r["minutes"]
            return self.reply(200, r)
        if p == "/api/v1/names" and m == "GET":
            return self.reply(200, [dict(type=k.split(" ", 1)[0], value=k.split(" ", 1)[1], name=v) for k, v in sorted(names.items())])
        if p == "/api/v1/names" and m == "PUT":
            if body.get("type") not in ("ip", "mac"): return self.reply(400, {"error": "invalid device type"})
            t, v, nm = body["type"], norm(body["type"], body.get("value", "")), body.get("name", "").strip()
            if len(nm) > 64: return self.reply(400, {"error": "name: at most 64 characters"})
            if nm: names[f"{t} {v}"] = nm
            else: names.pop(f"{t} {v}", None)
            return self.reply(200, dict(type=t, value=v, name=nm))
        if p == "/api/v1/metrics" and m == "GET":
            return self.reply(200, dict(blocked_domains=BLOCKED_DOMAINS, blocked_domains_total=sum(BLOCKED_DOMAINS.values()),
                                        speed_test=dict(available=True, running=False)))
        if p == "/api/v1/history" and m == "GET":
            return self.reply(200, history())
        if p == "/api/v1/blocks" and m == "GET":
            q = parse_qs(u.query); lim = int(q.get("limit", ["100"])[0])
            when = lambda k: datetime.fromisoformat(q[k][0].replace("Z", "+00:00"))
            at = lambda b: datetime.fromisoformat(b["time"].replace("Z", "+00:00"))
            r = [b for b in blocks if ("user" not in q or b.get("user") == q["user"][0])
                 and ("since" not in q or at(b) > when("since")) and ("until" not in q or at(b) < when("until"))]
            return self.reply(200, r[-lim:])
        if p == "/api/v1/companions" and m == "GET":
            return self.reply(200, companions)
        if p.startswith("/api/v1/companions/") and m == "DELETE":
            c = next((c for c in companions if c["id"] == p.rsplit("/", 1)[1]), None)
            if c is None: return self.reply(404, {"error": "no such phone"})
            if parse_qs(u.query).get("forget") == ["true"]: companions.remove(c)
            else: c["releasing"] = True
            return self.reply(200, companions)
        mm = re.fullmatch(r"/api/v1/users/([A-Za-z0-9_.-]+)(/extra|/pause|/bedtime|/companions)?", p)
        if not mm: return self.reply(404, {"error": "not found"})
        name, sub = mm.groups()
        if sub is None and m == "PUT":
            if body.get("allowance_seconds") is None and not body.get("devices"):
                return self.reply(400, {"error": "a user needs allowance_seconds or at least one device"})
            new = [(d["type"], norm(d["type"], d["value"]), "settings") for d in body.get("devices") or []]
            cur = users.get(name, dict(allow=0, used=0, extra=0, paused=False, managed=True, devices=[]))
            cur["devices"] = [d for d in cur["devices"] if d[2] == "rules"] + new
            if body.get("allowance_seconds") is not None: cur["allow"] = body["allowance_seconds"]
            cur["managed"] = True; users[name] = cur
            return self.reply(200, user_obj(name))
        if name not in users: return self.reply(404, {"error": f'no user "{name}"'})
        if sub is None and m == "GET": return self.reply(200, user_obj(name))
        if sub == "/companions" and m == "POST":
            # As if a phone scanned the code a few seconds later.
            threading.Timer(8, lambda: companions.append(
                dict(id=secrets.token_hex(8), user=name, name="SM-G991U", linked=iso(now()), last_seen=iso(now()), can_lock=False, mac="aa:bb:cc:dd:ee:09",
                     protected=False))).start()
            return self.reply(201, dict(token=secrets.token_hex(32), expires=iso(now() + timedelta(minutes=10))))
        if sub is None and m == "DELETE":
            if any(c["user"] == name for c in companions):
                return self.reply(409, {"error": f"release {name}'s phone with Roam Companion first"})
            if not users[name]["managed"]: return self.reply(404, {"error": "no settings"})
            rules = [d for d in users[name]["devices"] if d[2] == "rules"]
            if rules: users[name].update(devices=rules, managed=False)
            else: del users[name]
            return self.reply(204)
        if sub == "/bedtime" and m in ("PUT", "DELETE"):
            old = users[name].get("bedtime")
            if m == "PUT":
                f, t = (body or {}).get("from", ""), (body or {}).get("to", "")
                if not (re.fullmatch(r"([01]\d|2[0-3]):[0-5]\d", f) and re.fullmatch(r"([01]\d|2[0-3]):[0-5]\d", t)) or f == t:
                    return self.reply(400, {"error": "bedtime: want HH:MM to a different HH:MM"})
                users[name]["bedtime"] = {"from": f, "to": t}
                if old != users[name]["bedtime"]: change("bedtime", "", f"bedtime for {name} set to {f} to {t}")
            else:
                users[name].pop("bedtime", None)
                if old: change("bedtime", "", f"bedtime for {name} turned off")
            return self.reply(200, user_obj(name))
        if sub == "/extra" and m == "POST":
            users[name]["extra"] = max(0, users[name]["extra"] + body["seconds"]); return self.reply(200, user_obj(name))
        if sub == "/pause":
            users[name]["paused"] = m == "PUT"; return self.reply(200, user_obj(name))
        return self.reply(405, {"error": "method"})

    do_GET = do_PUT = do_POST = do_DELETE = handle_any
    # %a: a request can hold terminal control characters.
    def log_message(self, fmt, *a): sys.stderr.write("%a\n" % (fmt % a))

class Server(ThreadingHTTPServer):
    """Each connection's TLS handshake is in its own thread, with a time limit: one that says nothing holds up no other."""
    def finish_request(self, request, client_address):
        request.settimeout(10)
        try:
            with ctx.wrap_socket(request, server_side=True) as tls: self.RequestHandlerClass(tls, client_address, self)
        except OSError as e:  # not TLS, too slow, or gone
            sys.stderr.write("%s: %a\n" % (client_address[0], str(e)))

print("Pairing link:\n  fltr://pair?" + urlencode({"url": f"https://{HOST}:8443", "token": TOKEN, "pin": PIN}), flush=True)
ctx = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER); ctx.load_cert_chain(CERT, KEY)
Server(("0.0.0.0" if "MOCK_FLTR_HOST" in os.environ else "127.0.0.1", 8443), H).serve_forever()
