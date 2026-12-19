#!/usr/bin/env python3
"""Minified smoke for the hosted emulator (CI only; see docs/releases.md).

verify-apk: checks the smoke APK before anything is installed: applicationId, not debuggable,
  signed with the disposable debug key, and minified by R8 (its mapping renames names).
run: installs that APK on the emulator, serves a deterministic GitLab fixture over local HTTPS,
  and drives the real UI: sign-in, a dashboard refresh, Inbox, Projects and Home visits (each checked
  by its selected tab), the Home Refresh action, and an offline restart that must show the snapshot
  banner. It fails on a process crash in logcat, a timed-out wait, a process that stopped or restarted
  (the PID is pinned per launch), a refresh that never reaches the dashboard routes, or a logcat that
  cannot be read or does not show the app starting. No real account or service is used.

Standard library only. Every wait is bounded. Saved logs and UI dumps are redacted.
"""

from __future__ import annotations

import argparse
import hashlib
import http.server
import json
import os
import re
import ssl
import subprocess
import sys
import threading
import time
import urllib.parse
import xml.etree.ElementTree as ET
from glob import glob
from pathlib import Path

PACKAGE = "com.cboyxd.gitlab.smoke"
BUILD_TOOLS = "36.0.0"
MIN_RENAMED_NAMES = 500  # an R8 mapping of this app renames far more; fewer means no minification
FIXTURE_HOST = "10.0.2.2"  # the emulator's alias for the runner's loopback interface
TOKEN = "glpat-smoke-fixture"  # a fake token: the fixture accepts any token
TODO_TITLE = "Smoke fixture issue"
TODO_PATH = "/api/v4/todos"
DUMP_PATH = "/data/local/tmp/smoke-window.xml"  # uiautomator's dump file on the device

USER = {
    "id": 1,
    "username": "smoke-fixture",
    "name": "Smoke Fixture",
    "state": "active",
    "web_url": "https://10.0.2.2/smoke-fixture",
}
VERSION = {"version": "18.0.0", "revision": "smoke"}
TODOS = [
    {
        "id": 42,
        "action_name": "mentioned",
        "target_type": "Issue",
        "target": {"iid": 7, "project_id": 1, "title": TODO_TITLE},
        "project": {"id": 1, "name": "smoke-project", "path_with_namespace": "smoke-group/smoke-project"},
        "author": {"id": 2, "username": "fixture-author", "name": "Fixture Author"},
        "body": "Deterministic fixture to-do for the minified smoke.",
        "state": "pending",
        "created_at": "2026-12-01T10:00:00.000Z",
        "target_url": "https://10.0.2.2/smoke-group/smoke-project/-/issues/7",
    }
]
EMPTY_LISTS = (
    "/api/v4/projects",
    "/api/v4/groups",
    "/api/v4/issues",
    "/api/v4/merge_requests",
    "/api/v4/events",
)

_BOUNDS = re.compile(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]")
_TOKEN_TEXT = re.compile(r"glpat-[A-Za-z0-9_\-]+")
_CRASH = re.compile(
    r"FATAL EXCEPTION|ANR in com\.cboyxd\.gitlab\.smoke|Fatal signal \d+|Process: com\.cboyxd\.gitlab\.smoke")
_START = re.compile(r"Start proc (\d+):com\.cboyxd\.gitlab\.smoke/")  # ActivityManager, one per launch
DASHBOARD_ROUTES = (  # asked again only by a dashboard refresh; the 60 s notification poll asks for /todos alone
    "/api/v4/projects", "/api/v4/issues", "/api/v4/merge_requests", "/api/v4/events", "/api/v4/groups",
)
SNAPSHOT_BANNER = "Showing cached data"  # shown only when the snapshot store returned a saved time
_DEBUGGABLE = re.compile(r"android:debuggable\([^)]*\)=\(type 0x12\)0xffffffff")


class SmokeFailure(Exception):
    """A step that the smoke could not pass. The message is written to the summary."""


def fixture_response(path: str) -> tuple[int, object]:
    """The fixture's answers. Pure, so the unit tests can check it without a socket."""
    if path == "/api/v4/user":
        return 200, USER
    if path == "/api/v4/version":
        return 200, VERSION
    if path == TODO_PATH:
        return 200, TODOS
    if path in EMPTY_LISTS:
        return 200, []
    return 404, {"message": "404 Not Found"}


class _Handler(http.server.BaseHTTPRequestHandler):
    def do_GET(self) -> None:  # noqa: N802 - the name http.server requires
        path = urllib.parse.urlsplit(self.path).path
        status, body = fixture_response(path)
        self.server.fixture.record(path, status)  # type: ignore[attr-defined]
        data = json.dumps(body).encode()
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(data)))
        # Vary: * makes OkHttp store nothing, so the HTTP disk cache never answers offline: the snapshot must.
        self.send_header("Vary", "*")
        self.end_headers()
        self.wfile.write(data)

    def log_message(self, *_args: object) -> None:  # keep request lines out of the CI log
        return


class Fixture:
    """The only server the smoke talks to. It binds port 0 and reports the port it got.

    It stops only the thread and socket it created.
    """

    def __init__(self, ssl_context: ssl.SSLContext | None = None) -> None:
        self.calls: list[tuple[str, int]] = []  # (path, status): no headers, no bodies
        self._lock = threading.Lock()
        self._httpd = http.server.ThreadingHTTPServer(("127.0.0.1", 0), _Handler)
        self._httpd.fixture = self  # type: ignore[attr-defined]
        if ssl_context is not None:
            self._httpd.socket = ssl_context.wrap_socket(self._httpd.socket, server_side=True)
        self.port: int = self._httpd.server_address[1]
        self._thread = threading.Thread(target=self._httpd.serve_forever, name="smoke-fixture", daemon=True)

    def __enter__(self) -> "Fixture":
        self._thread.start()
        return self

    def __exit__(self, *_exc: object) -> None:
        self.stop()

    def stop(self) -> None:
        self._httpd.shutdown()
        self._httpd.server_close()
        self._thread.join(timeout=10)

    def record(self, path: str, status: int) -> None:
        with self._lock:
            self.calls.append((path, status))

    def count(self, path: str) -> int:
        with self._lock:
            return sum(1 for seen, _status in self.calls if seen == path)


def redact(text: str) -> str:
    return _TOKEN_TEXT.sub("glpat-REDACTED", text)


def parse_hierarchy(raw: str) -> ET.Element | None:
    """Pulls the XML out of `uiautomator dump /dev/tty`, which adds a trailing status line."""
    start = raw.find("<?xml")
    end = raw.rfind("</hierarchy>")
    if start == -1 or end == -1:
        return None
    return ET.fromstring(raw[start : end + len("</hierarchy>")])


def find(root: ET.Element, *, res: str | None = None, text: str | None = None, contains: str | None = None,
         desc: str | None = None, selected: bool | None = None, clickable: bool = False) -> ET.Element | None:
    """The first node that passes every test given: a resource id (a Compose test tag), an exact text,
    a text part, an exact content description, a selected state. A test that is not given is not checked."""
    for node in root.iter("node"):
        if clickable and node.get("clickable") != "true":
            continue
        if res is not None:
            rid = node.get("resource-id", "")
            if not (rid == res or rid.endswith((":id/" + res, "/" + res))):
                continue
        if text is not None and node.get("text") != text:
            continue
        if contains is not None and contains not in node.get("text", ""):
            continue
        if desc is not None and node.get("content-desc") != desc:
            continue
        if selected is not None and (node.get("selected") == "true") != selected:
            continue
        return node
    return None


def system_wait_button(root: ET.Element) -> ET.Element | None:
    """Only the two known Android first-boot ANRs. Never dismiss a dialog for the app under test."""
    title = find(root, res="android:id/alertTitle")
    if title is None or title.get("package") != "android" or title.get("text") not in {
        "Pixel Launcher isn't responding", "com.google.android.googlesdksetup isn't responding",
    }:
        return None
    button = find(root, res="android:id/aerr_wait", text="Wait", clickable=True)
    return button if button is not None and button.get("package") == "android" else None


def snapshot_banner(root: ET.Element) -> ET.Element | None:
    """The offline banner's text that names the snapshot. "You're offline" alone means no snapshot was read."""
    return find(root, contains=SNAPSHOT_BANNER)


def dashboard_refreshed(before: dict[str, int], now: dict[str, int]) -> bool:
    """True once every dashboard-only route has been asked again since `before`."""
    return all(now.get(route, 0) > before.get(route, 0) for route in DASHBOARD_ROUTES)


def app_started(log: str) -> bool:
    """True when logcat shows the app's process starting. Empty or unreadable logs prove nothing."""
    return _START.search(log) is not None


def process_problem(expected_pid: str, current_pid: str) -> str | None:
    """Why the app is not the process that was launched, or None. A restart is a failure unless launch() ran."""
    if not current_pid:
        return "stopped"
    if current_pid != expected_pid:
        return f"restarted (pid {expected_pid} became {current_pid})"
    return None


def find_any(root: ET.Element, *queries: dict) -> ET.Element | None:
    """The first query that finds a node. Tests `is not None`: an Element without children is falsy."""
    for query in queries:
        node = find(root, **query)
        if node is not None:
            return node
    return None


def lowest(root: ET.Element, *, text: str) -> ET.Element | None:
    """The node with this exact text that sits lowest on screen (a bottom sheet is below the page).

    No clickable filter: a button's label is a Text whose clickable flag is on its parent.
    """
    matches = [node for node in root.iter("node") if node.get("text") == text]
    if not matches:
        return None
    return max(matches, key=lambda node: center(node)[1])


def editable_fields(root: ET.Element) -> list[ET.Element]:
    return [node for node in root.iter("node") if node.get("class") == "android.widget.EditText"]


def field(root: ET.Element, res: str, position: int) -> ET.Element | None:
    """A text field by its test tag, else by its place among the sheet's text fields."""
    node = find(root, res=res)
    if node is not None:
        return node
    fields = editable_fields(root)
    try:
        return fields[position]
    except IndexError:
        return None


def center(node: ET.Element) -> tuple[int, int]:
    match = _BOUNDS.fullmatch(node.get("bounds", ""))
    if match is None:
        raise SmokeFailure(f"a node has no bounds: {dict(node.attrib)!r}")
    x1, y1, x2, y2 = (int(value) for value in match.groups())
    return (x1 + x2) // 2, (y1 + y2) // 2


def crash_lines(log: str) -> list[str]:
    return [line for line in log.splitlines() if _CRASH.search(line)]


def poll(what: str, probe, timeout_s: float, fetch, check=lambda: None, *, clock=time.monotonic,
         sleep=time.sleep, interval_s: float = 2.0):
    """Calls check, fetch and probe(fetch()) until probe returns a value; raises once timeout_s passes."""
    deadline = clock() + timeout_s
    while True:
        check()
        found = probe(fetch())
        if found is not None:
            return found
        if clock() >= deadline:
            raise SmokeFailure(f"timed out after {timeout_s:g}s waiting for {what}")
        sleep(interval_s)


def parse_identity(badging: str, manifest: str, signer: str, renamed_names: int) -> dict:
    """Checks the APK's identity and minified configuration; returns what was found and the problems."""
    match = re.search(r"package: name='([^']+)'", badging)
    package = match.group(1) if match else ""
    debuggable = bool(_DEBUGGABLE.search(manifest))
    debug_signed = "CN=Android Debug" in signer
    problems = []
    if package != PACKAGE:
        problems.append(f"applicationId is {package or 'missing'}, not {PACKAGE}")
    if debuggable:
        problems.append("the smoke APK is debuggable")
    if not debug_signed:
        problems.append("the smoke APK is not signed with the disposable debug key")
    if renamed_names < MIN_RENAMED_NAMES:
        problems.append(f"the R8 mapping renames {renamed_names} names (at least {MIN_RENAMED_NAMES} expected)")
    return {
        "package": package,
        "debuggable": debuggable,
        "debug_signed": debug_signed,
        "renamed_names": renamed_names,
        "problems": problems,
    }


def one_apk(directory: str) -> Path:
    paths = sorted(glob(str(Path(directory) / "*.apk")))
    if len(paths) != 1:
        raise SmokeFailure(f"expected one smoke APK in {directory}, found {len(paths)}")
    return Path(paths[0])


def run_tool(path: Path, *args: str) -> str:
    return subprocess.run([str(path), *args], capture_output=True, text=True, check=True, timeout=300).stdout


def sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1 << 20), b""):
            digest.update(chunk)
    return digest.hexdigest()


def verify_apk(args: argparse.Namespace) -> int:
    apk = one_apk(args.apk_dir)
    tools = Path(args.sdk) / "build-tools" / BUILD_TOOLS
    badging = run_tool(tools / "aapt2", "dump", "badging", str(apk))
    manifest = run_tool(tools / "aapt2", "dump", "xmltree", "--file", "AndroidManifest.xml", str(apk))
    signer = run_tool(tools / "apksigner", "verify", "--print-certs", str(apk))
    mapping = Path(args.mapping)
    renamed = sum(1 for line in mapping.read_text().splitlines() if " -> " in line) if mapping.is_file() else 0
    identity = parse_identity(badging, manifest, signer, renamed)
    identity.update({"apk": apk.name, "apk_sha256": sha256(apk)})
    out = Path(args.out)
    out.mkdir(parents=True, exist_ok=True)
    (out / "identity.json").write_text(json.dumps(identity, indent=2) + "\n")
    print(json.dumps(identity, indent=2))
    if identity["problems"]:
        raise SmokeFailure("; ".join(identity["problems"]))
    return 0


class Smoke:
    """Drives the installed smoke app through the UI and keeps the evidence of each step."""

    def __init__(self, out: Path, fixture: Fixture) -> None:
        self.out = out
        self.fixture = fixture
        self.url = f"https://{FIXTURE_HOST}:{fixture.port}"
        self.frames = 0
        self.expect_running = False
        self.app_pid = ""  # pinned by launch(): any other PID while the app should run is a failure
        self.steps: list[dict] = []
        (out / "frames").mkdir(parents=True, exist_ok=True)

    # device access ---------------------------------------------------------------------------

    def adb(self, *args: str, timeout: float = 60, check: bool = True) -> str:
        return subprocess.run(["adb", *args], capture_output=True, text=True, timeout=timeout, check=check).stdout

    def shell(self, *args: str, timeout: float = 60, check: bool = True) -> str:
        return self.adb("shell", *args, timeout=timeout, check=check)

    def logcat(self) -> str:
        # check=True: an unreadable log raises. Read as "no crash" it would pass a run that proved nothing.
        return self.shell("logcat", "-d", "-v", "time", timeout=120)

    def pid(self) -> str:
        return self.shell("pidof", "-s", PACKAGE, timeout=30, check=False).strip()

    def assert_running(self, what: str) -> None:
        if not self.expect_running:
            return
        problem = process_problem(self.app_pid, self.pid())
        if problem is None:
            return
        try:
            crashes = "; ".join(crash_lines(self.logcat())[:5]) or "no crash line in logcat"
        except (subprocess.SubprocessError, OSError) as log_error:
            crashes = f"logcat could not be read: {log_error}"
        raise SmokeFailure(f"{PACKAGE} {problem} while waiting for {what}: {redact(crashes)}")

    def dump(self) -> ET.Element:
        # Written to a device file and read back: the dump to /dev/tty gave no XML on the hosted emulator. The
        # status line uiautomator prints is kept, so a failure names its cause.
        status = ""
        for _ in range(3):
            status = self.shell("uiautomator", "dump", DUMP_PATH, timeout=45, check=False)
            root = parse_hierarchy(self.shell("cat", DUMP_PATH, timeout=30, check=False))
            if root is not None:
                return root
            time.sleep(1)
        raise SmokeFailure(f"uiautomator returned no window hierarchy three times: {redact(status.strip()[:200])}")

    def wait(self, what: str, probe, timeout_s: float = 90) -> ET.Element:
        try:
            return poll(what, probe, timeout_s, fetch=self.dump, check=lambda: self.assert_running(what))
        except SmokeFailure as timeout:
            # A crash between two checks still names itself: the app's own "Process:" line in logcat.
            try:
                own = [line for line in crash_lines(self.logcat()) if PACKAGE in line]
            except (subprocess.SubprocessError, OSError):
                own = []
            if own:
                raise SmokeFailure(f"{PACKAGE} crashed while waiting for {what}: {redact(own[0])}") from timeout
            raise

    def maybe_wait(self, what: str, probe, timeout_s: float) -> ET.Element | None:
        """Like wait, but returns None at the deadline: for a step with a fallback."""
        try:
            return self.wait(what, probe, timeout_s)
        except SmokeFailure:
            return None

    def tap(self, node: ET.Element) -> None:
        x, y = center(node)
        self.shell("input", "tap", str(x), str(y))

    def frame(self, name: str) -> None:
        self.frames += 1
        png = subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True, timeout=60, check=True).stdout
        (self.out / "frames" / f"{self.frames:02d}-{name}.png").write_bytes(png)

    def set_network(self, enabled: bool) -> None:
        for service in ("wifi", "data"):
            self.shell("svc", service, "enable" if enabled else "disable", check=False)

    # app control -----------------------------------------------------------------------------

    def prepare(self, apk: Path) -> None:
        self.adb("wait-for-device", timeout=300)
        self.shell("svc", "power", "stayon", "true", check=False)
        self.shell("input", "keyevent", "KEYCODE_WAKEUP", check=False)
        self.shell("wm", "dismiss-keyguard", check=False)
        self.adb("install", "-r", "-g", str(apk), timeout=300)
        if "package:" not in self.shell("pm", "path", PACKAGE, check=False):
            raise SmokeFailure(f"{PACKAGE} did not install")
        # On a manually dispatched run, start Compose with normal motion, including
        # the first read of the system scale. PR and notification tests are unchanged.
        if os.environ.get("GITHUB_EVENT_NAME") == "workflow_dispatch":
            self.shell("settings", "put", "global", "animator_duration_scale", "1")
        self.shell("logcat", "-c", check=False)

    def launch(self) -> None:
        self.shell("monkey", "-p", PACKAGE, "-c", "android.intent.category.LAUNCHER", "1")
        # The launch returns before the process exists; arm the crash check and pin the PID once it does.
        self.app_pid = poll(f"{PACKAGE} to start", lambda _: self.pid() or None, 60, fetch=lambda: None)
        self.expect_running = True

    def stop_app(self) -> None:
        self.expect_running = False
        self.shell("am", "force-stop", PACKAGE)

    def step(self, name: str, action) -> None:
        started = time.monotonic()
        try:
            action()
        except SmokeFailure as failure:
            self.steps.append({"name": name, "ok": False, "detail": redact(str(failure)),
                               "seconds": round(time.monotonic() - started, 1)})
            raise
        self.steps.append({"name": name, "ok": True, "seconds": round(time.monotonic() - started, 1)})

    # the traversal ---------------------------------------------------------------------------

    def run_traversal(self) -> None:
        self.step("launch and sign in to the fixture", self.sign_in)
        self.step("first dashboard refresh reaches the fixture", self.first_refresh)
        self.step("Inbox shows the fixture to-do", self.inbox)
        self.step("Home, Inbox and Projects visits, twice", self.traverse)
        if os.environ.get("GITHUB_EVENT_NAME") == "workflow_dispatch":
            self.step("animated tabs, Issues and Back, at normal speed", self.motion)
        self.step("Home Refresh action asks every dashboard route again", self.home_refresh)
        self.step("offline restart shows the snapshot banner and the cached to-do", self.offline_restart)

    def sign_in(self) -> None:
        self.launch()

        # The banner's label is a Text; the clickable flag sits on its parent button, so no clickable filter.
        def banner(r: ET.Element) -> ET.Element | None:
            wait = system_wait_button(r)
            if wait is not None:
                print("::warning::Waiting for a first-boot Android system process in front of Home")
                self.tap(wait)
                return None
            return find_any(r, dict(res="add_instance_button"), dict(text="Sign in"))

        self.tap(self.wait("the first-run Sign in action", banner, timeout_s=120))
        time.sleep(1)  # the sheet slides up; taps on its fields need it settled
        url_field = self.maybe_wait("the server address field", lambda r: field(r, "instance_url_input", 0), 15)
        if url_field is None:
            # A tap that lands before the banner is live does nothing: tap it once more, then wait for the sheet.
            self.tap(self.wait("the first-run Sign in action, again", banner, timeout_s=30))
            time.sleep(1)
            url_field = self.wait("the server address field",
                                  lambda r: field(r, "instance_url_input", 0), timeout_s=30)
        self.tap(url_field)
        self.shell("input", "keyevent", "123")  # move to the end of the pre-filled address
        self.shell("i=0; while [ $i -lt 40 ]; do input keyevent 67; i=$((i+1)); done", timeout=120)
        self.shell("input", "text", self.url)
        def typed(root: ET.Element) -> ET.Element | None:
            node = field(root, "instance_url_input", 0)
            return node if node is not None and node.get("text") == self.url else None

        self.wait("the typed server address", typed, timeout_s=20)
        token_field = self.wait("the access token field",
                                lambda r: field(r, "instance_token_input", -1), timeout_s=30)
        self.tap(token_field)
        time.sleep(1)
        self.shell("input", "text", TOKEN)
        # The Home screen's own "Sign in" can still be in the dump behind the sheet; the sheet's button is the lowest.
        def sign_in_button(root: ET.Element) -> ET.Element | None:
            node = find(root, res="sign_in_button")
            return node if node is not None else lowest(root, text="Sign in")

        self.tap(self.wait("the sign-in button", sign_in_button, timeout_s=30))
        self.wait("the sheet to close after sign-in", lambda r: None if find_any(
            r, dict(res="instance_url_input"), dict(text="Access token")) is not None else True, timeout_s=180)

    def first_refresh(self) -> None:
        poll("the first dashboard refresh to reach the fixture", lambda _: True if self.fixture.count(TODO_PATH) >= 1
             else None, 120, fetch=lambda: None, check=lambda: self.assert_running("the first refresh"))
        self.frame("home-after-sign-in")

    def tab(self, res: str, text: str, selected_within_s: float = 30) -> None:
        """Taps a bottom-bar tab, then waits until the bar marks it selected: a tap that changes nothing fails."""
        node = self.wait(f"the {text} tab", lambda r: find_any(
            r, dict(res=res), dict(text=text)), 60)
        self.tap(node)
        self.wait(f"the {text} tab to be selected",
                  lambda r: True if find(r, res=res, selected=True) is not None else None, selected_within_s)

    def route_counts(self) -> dict[str, int]:
        return {route: self.fixture.count(route) for route in DASHBOARD_ROUTES}

    def inbox(self) -> None:
        self.tab("nav_item_inbox", "Inbox")
        self.wait("the fixture to-do in Inbox", lambda r: find(r, contains=TODO_TITLE), 90)
        self.frame("inbox")

    def traverse(self) -> None:
        for _round in range(2):
            self.tab("nav_item_home", "Home")
            self.tab("nav_item_projects", "Projects")
            time.sleep(3)
            self.assert_running("the Projects screen")
            self.frame("projects")
            self.tab("nav_item_inbox", "Inbox")
            self.wait("the fixture to-do in Inbox again", lambda r: find(r, contains=TODO_TITLE), 60)
            self.assert_running("the Inbox screen")
        self.tab("nav_item_home", "Home")

    def motion(self) -> None:
        """Profile the warmed-up minified UI. Record a separate pass, never the measured frames."""
        scale = self.shell("settings", "get", "global", "animator_duration_scale").strip()
        if scale not in ("1", "1.0"):
            raise SmokeFailure(f"Expected normal animation duration, got {scale}")
        issues = self.wait("Issues on Home", lambda r: find(r, text="Issues"), 30)

        def details() -> None:
            self.tap(issues)
            self.wait("the Issues screen", lambda r: find(r, desc="Search issues"), 30)
            self.shell("input", "keyevent", "KEYCODE_BACK")
            self.wait("Home after Back", lambda r: find(r, res="nav_item_home", selected=True), 30)

        details()
        self.frame("motion-home")
        routes = ("Projects", "Inbox", "Home")
        count = 3 if os.environ.get("COMPARE_MOTION") == "true" else 1
        for index in range(count):
            self.shell("dumpsys", "gfxinfo", PACKAGE, "reset")
            for title in routes:
                self.tab(f"nav_item_{title.lower()}", title)
            details()
            report = self.shell("dumpsys", "gfxinfo", PACKAGE, "framestats")
            suffix = "" if index == 0 else f"-{index + 1}"
            (self.out / f"motion-frames{suffix}.txt").write_text(redact(report))
            if not re.search(r"Total frames rendered:\s*[1-9]", report):
                raise SmokeFailure("No rendered frames for the motion traversal")

        # Only synthetic signed-in data is on screen. No keyboard or sign-in is recorded.
        root = self.dump()
        tabs = [find(root, res=f"nav_item_{t.lower()}") for t in routes]
        if any(node is None for node in tabs):
            raise SmokeFailure("Missing tab controls on Home after motion traversal")
        path = "/sdcard/navigation-main.mp4" if self.out.name == "main" else "/sdcard/navigation.mp4"
        with subprocess.Popen(
            ["adb", "shell", "screenrecord", "--size", "720x1600", "--time-limit", "12",
             "--bit-rate", "4000000", path], stdin=subprocess.DEVNULL,
        ) as recorder:
            try:
                time.sleep(1.2)
                for node in tabs:
                    self.tap(node)
                    time.sleep(1.2)
                self.tap(issues)
                time.sleep(1.5)
                self.shell("input", "keyevent", "KEYCODE_BACK")
                recorder.wait(timeout=30)
            finally:
                if recorder.poll() is None:
                    recorder.terminate()
        if recorder.returncode == 0:
            self.adb("pull", path, str(self.out / "navigation.mp4"))
        elif os.environ.get("COMPARE_MOTION") == "true":
            raise SmokeFailure("A paired comparison requires both motion recordings")
        else:
            print("::warning::Screen recording unavailable. See motion-frames.txt for the unrecorded pass.")
        self.wait("Home after the capture", lambda r: find(r, res="nav_item_home", selected=True), 30)

    def home_refresh(self, window_s: float = 45, settle_s: float = 10) -> None:
        # The Refresh action runs the dashboard refresh. The notification poll asks only for /todos every 60 s,
        # so a dashboard route moving within 45 s can only come from this tap.
        before = self.route_counts()
        self.tap(self.wait("the Refresh action on Home", lambda r: find(r, desc="Refresh"), 60))
        poll("the Home Refresh to ask every dashboard route again",
             lambda _: True if dashboard_refreshed(before, self.route_counts()) else None, window_s,
             fetch=lambda: None, check=lambda: self.assert_running("the Home refresh"))
        time.sleep(settle_s)  # the offline snapshot is written after the last feed; a crash lands here
        self.assert_running("the snapshot write after the refresh")
        self.frame("home-after-refresh")

    def offline_restart(self) -> None:
        self.set_network(False)
        self.stop_app()
        self.launch()
        # "Showing cached data" needs a snapshot the store returned. The fixture's Vary: * keeps OkHttp from storing
        # responses, so the to-do below cannot come from the HTTP cache either.
        self.wait("the offline banner that shows the snapshot", snapshot_banner, timeout_s=120)
        self.tab("nav_item_inbox", "Inbox")
        self.wait("the to-do from the cached snapshot", lambda r: find(r, contains=TODO_TITLE), 90)
        self.frame("offline-restart-inbox")


def run_smoke(args: argparse.Namespace) -> int:
    apk = one_apk(args.apk_dir)
    out = Path(args.out)
    out.mkdir(parents=True, exist_ok=True)
    certs = Path(args.certs_dir)
    context = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
    context.load_cert_chain(str(certs / "server.pem"), str(certs / "server.key"))
    summary: dict = {"package": PACKAGE, "apk": apk.name, "result": "fail"}
    with Fixture(context) as fixture:
        smoke = Smoke(out, fixture)
        try:
            smoke.prepare(apk)
            smoke.run_traversal()
            crashes = crash_lines(smoke.logcat())
            if crashes:
                raise SmokeFailure("crash lines in logcat: " + "; ".join(crashes[:5]))
            summary["result"] = "pass"
        except (SmokeFailure, subprocess.SubprocessError, OSError) as failure:
            summary["failure"] = redact(str(failure))
            try:
                smoke.frame("failure")
                (out / "ui-failure.xml").write_text(
                    redact(ET.tostring(smoke.dump(), encoding="unicode")))
            except (SmokeFailure, subprocess.SubprocessError, OSError) as evidence_error:
                summary["evidence_error"] = redact(str(evidence_error))
        finally:
            smoke.set_network(True)
            try:
                log = smoke.logcat()
            except (subprocess.SubprocessError, OSError) as log_error:
                log = f"logcat could not be read: {log_error}"
            (out / "logcat-redacted.txt").write_text(redact(log))
            summary.update(
                steps=smoke.steps,
                frames=smoke.frames,
                fixture_todo_requests=fixture.count(TODO_PATH),
                fixture_calls=[{"path": path, "status": status} for path, status in fixture.calls],
                app_started=app_started(log),
                crash_lines=[redact(line) for line in crash_lines(log)[:20]],
            )
            # The verdict is settled before summary.json is written, so the file and the exit code agree.
            if summary["result"] == "pass" and not summary["app_started"]:
                summary["result"] = "fail"
                summary["failure"] = f"logcat does not show {PACKAGE} starting, so the run cannot prove the app ran"
            if summary["result"] == "pass" and summary["fixture_todo_requests"] == 0:
                summary["result"] = "fail"
                summary["failure"] = "the run never reached the fixture"
            (out / "summary.json").write_text(json.dumps(summary, indent=2) + "\n")
    print(json.dumps({k: summary[k] for k in ("result", "fixture_todo_requests") if k in summary}))
    return 0 if summary["result"] == "pass" else 1


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Minified smoke for the hosted emulator.")
    commands = parser.add_subparsers(dest="command", required=True)

    verify = commands.add_parser("verify-apk", help="check the smoke APK before install")
    verify.add_argument("--sdk", default=os.environ.get("ANDROID_HOME", ""))
    verify.add_argument("--apk-dir", required=True)
    verify.add_argument("--mapping", required=True)
    verify.add_argument("--out", required=True)

    run = commands.add_parser("run", help="install, drive the UI and check the snapshot")
    run.add_argument("--apk-dir", required=True)
    run.add_argument("--certs-dir", required=True)
    run.add_argument("--out", required=True)

    args = parser.parse_args(argv)
    try:
        return verify_apk(args) if args.command == "verify-apk" else run_smoke(args)
    except SmokeFailure as failure:
        print(f"::error::{redact(str(failure))}")
        return 1


if __name__ == "__main__":
    sys.exit(main())
