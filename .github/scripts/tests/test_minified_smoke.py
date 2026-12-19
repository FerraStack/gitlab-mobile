import argparse
import importlib.util
import json
from pathlib import Path
import shutil
import ssl
import subprocess
import tempfile
import unittest
import urllib.error
import urllib.request
import xml.etree.ElementTree as ET
from unittest import mock


SCRIPT = Path(__file__).resolve().parents[1] / "minified-smoke.py"
SPEC = importlib.util.spec_from_file_location("minified_smoke", SCRIPT)
MODULE = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(MODULE)


def node(**attributes):
    """A uiautomator node with no children, the shape of most leaves (and falsy as an Element)."""
    element = ET.Element("node")
    for name, value in attributes.items():
        element.set(name.replace("_", "-"), value)
    return element


def hierarchy(*nodes):
    root = ET.Element("hierarchy")
    for item in nodes:
        root.append(item)
    return root


# Key identifiers are set because strict verifiers (Python 3.13+ enables X509_STRICT) reject a leaf without one.
SERVER_EXT = ("subjectAltName=IP:10.0.2.2,IP:127.0.0.1\nbasicConstraints=CA:FALSE\n"
              "keyUsage=digitalSignature,keyEncipherment\nextendedKeyUsage=serverAuth\n"
              "subjectKeyIdentifier=hash\nauthorityKeyIdentifier=keyid,issuer\n")


class FixtureRoutesTest(unittest.TestCase):
    def test_todos_are_deterministic_and_carry_a_known_target_type(self):
        status, body = MODULE.fixture_response("/api/v4/todos")
        self.assertEqual(200, status)
        self.assertEqual(MODULE.TODOS, body)
        self.assertEqual("Issue", body[0]["target_type"])
        self.assertEqual(MODULE.TODO_TITLE, body[0]["target"]["title"])

    def test_user_and_version_answer_the_connection_probe(self):
        self.assertEqual((200, MODULE.USER), MODULE.fixture_response("/api/v4/user"))
        self.assertEqual("smoke-fixture", MODULE.fixture_response("/api/v4/user")[1]["username"])
        self.assertEqual(200, MODULE.fixture_response("/api/v4/version")[0])

    def test_list_endpoints_answer_empty_lists_and_unknown_paths_are_not_found(self):
        for path in MODULE.EMPTY_LISTS:
            self.assertEqual((200, []), MODULE.fixture_response(path), path)
        self.assertEqual(404, MODULE.fixture_response("/api/v4/unknown")[0])


class PlainFixtureTest(unittest.TestCase):
    def test_port_zero_is_read_back_and_requests_are_counted_then_the_socket_closes(self):
        with MODULE.Fixture() as fixture:
            self.assertGreater(fixture.port, 0)
            with urllib.request.urlopen(f"http://127.0.0.1:{fixture.port}/api/v4/todos?state=pending") as reply:
                self.assertEqual(MODULE.TODOS, json.loads(reply.read()))
            with self.assertRaises(urllib.error.HTTPError) as missing:
                urllib.request.urlopen(f"http://127.0.0.1:{fixture.port}/api/v4/nope")
            self.assertEqual(404, missing.exception.code)
            self.assertEqual(1, fixture.count(MODULE.TODO_PATH))
            self.assertEqual([("/api/v4/todos", 200), ("/api/v4/nope", 404)], fixture.calls)
            port = fixture.port
        with self.assertRaises(OSError):
            urllib.request.urlopen(f"http://127.0.0.1:{port}/api/v4/todos", timeout=5)


@unittest.skipUnless(shutil.which("openssl"), "needs openssl to make a throwaway CA")
class TlsFixtureTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        work = Path(self.temp.name)
        self.openssl(work, "req", "-x509", "-newkey", "rsa:2048", "-nodes", "-keyout", "ca.key", "-out", "ca.pem",
                     "-days", "1", "-subj", "/CN=test CA", "-addext", "basicConstraints=critical,CA:TRUE",
                     "-addext", "keyUsage=critical,keyCertSign,cRLSign", "-addext", "subjectKeyIdentifier=hash")
        self.openssl(work, "req", "-newkey", "rsa:2048", "-nodes", "-keyout", "server.key", "-out", "server.csr",
                     "-subj", "/CN=10.0.2.2")
        (work / "server.ext").write_text(SERVER_EXT)
        self.openssl(work, "x509", "-req", "-in", "server.csr", "-CA", "ca.pem", "-CAkey", "ca.key",
                     "-CAcreateserial", "-out", "server.pem", "-days", "1", "-extfile", "server.ext")
        self.work = work

    def openssl(self, cwd, *args):
        subprocess.run(["openssl", *args], cwd=cwd, check=True, capture_output=True, timeout=120)

    def server_context(self):
        context = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
        context.load_cert_chain(str(self.work / "server.pem"), str(self.work / "server.key"))
        return context

    def get(self, port, trusted_ca):
        context = ssl.create_default_context(cafile=str(trusted_ca))
        with urllib.request.urlopen(f"https://127.0.0.1:{port}/api/v4/version", context=context, timeout=10) as reply:
            return json.loads(reply.read())

    def test_a_client_that_trusts_the_throwaway_ca_gets_the_fixture(self):
        with MODULE.Fixture(self.server_context()) as fixture:
            self.assertEqual(MODULE.VERSION, self.get(fixture.port, self.work / "ca.pem"))

    def test_a_client_that_trusts_another_ca_is_refused(self):
        other = self.work / "other.pem"
        self.openssl(self.work, "req", "-x509", "-newkey", "rsa:2048", "-nodes", "-keyout", "other.key",
                     "-out", "other.pem", "-days", "1", "-subj", "/CN=other CA")
        with MODULE.Fixture(self.server_context()) as fixture:
            with self.assertRaises(urllib.error.URLError):
                self.get(fixture.port, other)
            self.assertEqual(0, fixture.count("/api/v4/version"))


class ElementMatchingTest(unittest.TestCase):
    def test_a_test_tag_matches_with_or_without_the_package_prefix(self):
        bare = node(resource_id="nav_item_inbox")
        prefixed = node(resource_id="com.cboyxd.gitlab.smoke:id/nav_item_inbox")
        self.assertIs(bare, MODULE.find(hierarchy(bare), res="nav_item_inbox"))
        self.assertIs(prefixed, MODULE.find(hierarchy(prefixed), res="nav_item_inbox"))
        self.assertIsNone(MODULE.find(hierarchy(node(resource_id="nav_item_inbox_extra")), res="nav_item_inbox"))

    def test_leaf_nodes_are_found_even_though_an_element_without_children_is_falsy(self):
        leaf = node(text="Sign in", clickable="true", bounds="[0,0][10,10]")
        self.assertFalse(bool(leaf))  # why find_any tests `is not None`
        self.assertIs(leaf, MODULE.find_any(hierarchy(leaf), dict(res="add_instance_button"),
                                            dict(text="Sign in", clickable=True)))

    def test_clickable_filter_skips_the_sheet_title_with_the_same_text(self):
        title = node(text="Sign in", clickable="false")
        button = node(text="Sign in", clickable="true")
        self.assertIs(button, MODULE.find(hierarchy(title, button), text="Sign in", clickable=True))
        self.assertIsNone(MODULE.find(hierarchy(title), text="Sign in", clickable=True))

    def test_contains_finds_a_title_inside_a_longer_row_text(self):
        row = node(text="Fixture Author mentioned you: Smoke fixture issue")
        self.assertIs(row, MODULE.find(hierarchy(row), contains=MODULE.TODO_TITLE))
        self.assertIsNone(MODULE.find(hierarchy(node(text="Other row")), contains=MODULE.TODO_TITLE))

    def test_field_falls_back_to_position_and_fails_cleanly_when_absent(self):
        url = node(**{"class": "android.widget.EditText", "text": "https://gitlab.com"})
        token = node(**{"class": "android.widget.EditText", "text": ""})
        self.assertIs(url, MODULE.field(hierarchy(url, token), "instance_url_input", 0))
        self.assertIs(token, MODULE.field(hierarchy(url, token), "instance_token_input", -1))
        self.assertIsNone(MODULE.field(hierarchy(), "instance_token_input", -1))

    def test_center_reads_bounds_and_fails_without_them(self):
        self.assertEqual((20, 40), MODULE.center(node(bounds="[10,20][30,60]")))
        with self.assertRaises(MODULE.SmokeFailure):
            MODULE.center(node())

    def test_lowest_picks_the_sheet_button_over_a_same_named_text_behind_it(self):
        # The button's label is a Text with clickable false (its parent is the clickable one).
        behind = node(text="Sign in", clickable="false", bounds="[100,800][980,900]")
        title = node(text="Sign in", clickable="false", bounds="[100,1900][980,1950]")
        sheet = node(text="Sign in", clickable="false", bounds="[486,2000][595,2050]")
        self.assertIs(sheet, MODULE.lowest(hierarchy(behind, title, sheet), text="Sign in"))
        self.assertIsNone(MODULE.lowest(hierarchy(node(text="Other", bounds="[0,0][1,1]")), text="Sign in"))

    def test_hierarchy_is_cut_out_of_the_dump_and_none_when_absent(self):
        raw = ("<?xml version='1.0' encoding='UTF-8' standalone='yes' ?>\r\n"
               "<hierarchy rotation=\"0\"><node text=\"x\" /></hierarchy>\r\n"
               "UI hierchary dumped to: /dev/tty\r\n")
        root = MODULE.parse_hierarchy(raw)
        self.assertEqual("hierarchy", root.tag)
        self.assertIsNone(MODULE.parse_hierarchy("ERROR: null root node returned by UiTestAutomationBridge."))


class RedactionAndCrashTest(unittest.TestCase):
    def test_tokens_are_redacted_and_other_text_is_kept(self):
        self.assertEqual("token=glpat-REDACTED ok", MODULE.redact("token=glpat-smoke-fixture ok"))
        self.assertEqual("nothing secret", MODULE.redact("nothing secret"))

    def test_crash_lines_catch_our_process_and_ignore_other_lines(self):
        log = "\n".join([
            "05-01 10:00:00.000  1 1 I ActivityManager: start",
            "05-01 10:00:01.000  2 2 E AndroidRuntime: FATAL EXCEPTION: DefaultDispatcher-worker-1",
            "05-01 10:00:01.000  2 2 E AndroidRuntime: Process: com.cboyxd.gitlab.smoke, PID: 2",
            "05-01 10:00:01.000  3 3 E AndroidRuntime: Process: com.other.app, PID: 3",
        ])
        found = MODULE.crash_lines(log)
        self.assertEqual(2, len(found))
        self.assertIn("FATAL EXCEPTION", found[0])
        self.assertEqual([], MODULE.crash_lines("05-01 I ActivityManager: start"))


class IdentityTest(unittest.TestCase):
    GOOD_BADGING = "package: name='com.cboyxd.gitlab.smoke' versionCode='8' versionName='1.6.1-smoke'"
    GOOD_MANIFEST = "A: android:debuggable(0x0101000f)=(type 0x12)0x0\n"
    GOOD_SIGNER = "Signer #1 certificate DN: CN=Android Debug, O=Android, C=US\n"

    def test_a_debug_signed_minified_non_debuggable_smoke_build_has_no_problems(self):
        identity = MODULE.parse_identity(self.GOOD_BADGING, self.GOOD_MANIFEST, self.GOOD_SIGNER, 1200)
        self.assertEqual([], identity["problems"])
        self.assertEqual("com.cboyxd.gitlab.smoke", identity["package"])

    def test_each_wrong_identity_or_missing_minification_is_a_problem(self):
        cases = {
            "wrong id": (self.GOOD_BADGING.replace(".smoke", ""), self.GOOD_MANIFEST, self.GOOD_SIGNER, 1200),
            "debuggable": (self.GOOD_BADGING, "A: android:debuggable(0x0101000f)=(type 0x12)0xffffffff\n",
                           self.GOOD_SIGNER, 1200),
            "release key": (self.GOOD_BADGING, self.GOOD_MANIFEST, "Signer #1 certificate DN: CN=GitLab\n", 1200),
            "no mapping": (self.GOOD_BADGING, self.GOOD_MANIFEST, self.GOOD_SIGNER, 0),
        }
        for name, args in cases.items():
            with self.subTest(name):
                self.assertTrue(MODULE.parse_identity(*args)["problems"])


class PollTest(unittest.TestCase):
    class FakeClock:
        def __init__(self):
            self.now = 0.0

        def __call__(self):
            return self.now

        def sleep(self, seconds):
            self.now += seconds

    def test_returns_the_first_found_value_before_the_deadline(self):
        clock = self.FakeClock()
        answers = iter([None, None, "found"])
        result = MODULE.poll("the thing", lambda _: next(answers), 60, fetch=lambda: None,
                             clock=clock, sleep=clock.sleep)
        self.assertEqual("found", result)
        self.assertEqual(4.0, clock.now)

    def test_times_out_with_what_it_waited_for(self):
        clock = self.FakeClock()
        with self.assertRaises(MODULE.SmokeFailure) as timed_out:
            MODULE.poll("the inbox", lambda _: None, 10, fetch=lambda: None, clock=clock, sleep=clock.sleep)
        self.assertIn("timed out after 10s waiting for the inbox", str(timed_out.exception))
        self.assertLessEqual(clock.now, 12)

    def test_a_failed_process_check_stops_the_wait_at_once(self):
        clock = self.FakeClock()

        def stopped():
            raise MODULE.SmokeFailure("stopped")

        with self.assertRaises(MODULE.SmokeFailure):
            MODULE.poll("x", lambda _: None, 60, fetch=lambda: None, check=stopped, clock=clock, sleep=clock.sleep)
        self.assertEqual(0.0, clock.now)


class OneApkTest(unittest.TestCase):
    def test_exactly_one_apk_is_accepted_and_others_are_refused(self):
        with tempfile.TemporaryDirectory() as directory:
            with self.assertRaises(MODULE.SmokeFailure):
                MODULE.one_apk(directory)
            (Path(directory) / "a.apk").write_bytes(b"")
            self.assertEqual("a.apk", MODULE.one_apk(directory).name)
            (Path(directory) / "b.apk").write_bytes(b"")
            with self.assertRaises(MODULE.SmokeFailure):
                MODULE.one_apk(directory)


class FixtureVaryTest(unittest.TestCase):
    def test_every_answer_says_vary_star_so_the_http_cache_stores_nothing(self):
        with MODULE.Fixture() as fixture:
            with urllib.request.urlopen(f"http://127.0.0.1:{fixture.port}/api/v4/todos") as reply:
                self.assertEqual("*", reply.headers.get("Vary"))


class SnapshotBannerTest(unittest.TestCase):
    def test_the_offline_banner_without_the_snapshot_text_proves_no_snapshot(self):
        # The old probe matched the banner's test tag alone, so this dump passed although no snapshot was read.
        banner = node(resource_id="com.cboyxd.gitlab.smoke:id/offline_banner")
        plain = node(text="You're offline")
        self.assertIsNone(MODULE.snapshot_banner(hierarchy(banner, plain)))
        cached = node(text="You're offline \u00b7 Showing cached data")
        self.assertIs(cached, MODULE.snapshot_banner(hierarchy(banner, cached)))


class DashboardRefreshTest(unittest.TestCase):
    def test_a_todo_poll_alone_is_not_a_dashboard_refresh(self):
        before = {route: 1 for route in MODULE.DASHBOARD_ROUTES}
        polled = dict(before)
        polled[MODULE.TODO_PATH] = 2
        self.assertFalse(MODULE.dashboard_refreshed(before, polled))

    def test_every_dashboard_route_asked_again_is_a_refresh_but_one_missing_is_not(self):
        before = {route: 1 for route in MODULE.DASHBOARD_ROUTES}
        after = {route: 2 for route in MODULE.DASHBOARD_ROUTES}
        self.assertTrue(MODULE.dashboard_refreshed(before, after))
        after["/api/v4/groups"] = 1
        self.assertFalse(MODULE.dashboard_refreshed(before, after))


class HomeRefreshStepTest(unittest.TestCase):
    def smoke(self, fixture, out, on_tap):
        smoke = MODULE.Smoke(out, fixture)
        smoke.shell = lambda *args, **kwargs: on_tap(smoke) if args[:1] == ("input",) else ""
        smoke.frame = lambda name: None
        smoke.dump = lambda: hierarchy(node(content_desc="Refresh", bounds="[0,0][10,10]"))
        return smoke

    def test_a_refresh_that_only_polls_todos_fails_the_step(self):
        with tempfile.TemporaryDirectory() as directory, MODULE.Fixture() as fixture:
            def no_op_tap(smoke):
                fixture.record(MODULE.TODO_PATH, 200)  # the 60 s poll, not the tap
            smoke = self.smoke(fixture, Path(directory), no_op_tap)
            with self.assertRaises(MODULE.SmokeFailure) as failure:
                smoke.home_refresh(window_s=0, settle_s=0)
            self.assertIn("dashboard route", str(failure.exception))

    def test_a_refresh_that_asks_every_dashboard_route_passes(self):
        with tempfile.TemporaryDirectory() as directory, MODULE.Fixture() as fixture:
            def refreshing_tap(smoke):
                for route in MODULE.DASHBOARD_ROUTES:
                    fixture.record(route, 200)
            smoke = self.smoke(fixture, Path(directory), refreshing_tap)
            smoke.home_refresh(window_s=0, settle_s=0)
            self.assertTrue(all(fixture.count(route) == 1 for route in MODULE.DASHBOARD_ROUTES))


class TabSelectionTest(unittest.TestCase):
    def test_a_tab_that_stays_unselected_fails_the_visit(self):
        with tempfile.TemporaryDirectory() as directory, MODULE.Fixture() as fixture:
            smoke = MODULE.Smoke(Path(directory), fixture)
            smoke.shell = lambda *args, **kwargs: ""
            smoke.dump = lambda: hierarchy(
                node(resource_id="com.cboyxd.gitlab.smoke:id/nav_item_projects", clickable="true",
                     bounds="[0,0][10,10]", selected="false"),
                node(resource_id="com.cboyxd.gitlab.smoke:id/nav_item_inbox", selected="true"),
            )
            with self.assertRaises(MODULE.SmokeFailure):
                smoke.tab("nav_item_projects", "Projects", selected_within_s=0)

    def test_the_selected_tab_is_the_one_the_visit_checks(self):
        projects = node(resource_id="com.cboyxd.gitlab.smoke:id/nav_item_projects", selected="true")
        inbox = node(resource_id="com.cboyxd.gitlab.smoke:id/nav_item_inbox", selected="false")
        self.assertIsNotNone(MODULE.find(hierarchy(projects, inbox), res="nav_item_projects", selected=True))
        self.assertIsNone(MODULE.find(hierarchy(projects, inbox), res="nav_item_inbox", selected=True))


class SystemDialogTest(unittest.TestCase):
    def test_only_the_known_system_dialogs_can_click_wait(self):
        title = node(package="android", resource_id="android:id/alertTitle")
        wait = node(package="android", text="Wait", resource_id="android:id/aerr_wait", clickable="true")
        for app in ("Pixel Launcher", "com.google.android.googlesdksetup"):
            title.set("text", f"{app} isn't responding")
            self.assertIs(wait, MODULE.system_wait_button(hierarchy(title, wait)))
        title.set("text", "GitLab (smoke) isn't responding")
        self.assertIsNone(MODULE.system_wait_button(hierarchy(title, wait)))
        title.set("text", "Pixel Launcher isn't responding")
        wait.set("package", MODULE.PACKAGE)
        self.assertIsNone(MODULE.system_wait_button(hierarchy(title, wait)))
        self.assertIsNone(MODULE.system_wait_button(hierarchy(title)))


class ProcessAndLogTest(unittest.TestCase):
    def test_only_a_start_line_for_our_process_proves_the_app_ran(self):
        self.assertFalse(MODULE.app_started(""))
        self.assertFalse(MODULE.app_started("I ActivityManager: Start proc 2627:com.other.app/u0a1 for x"))
        self.assertTrue(MODULE.app_started(
            "05-01 I ActivityManager: Start proc 2627:com.cboyxd.gitlab.smoke/u0a1 for activity"))

    def test_a_pinned_pid_must_stay_the_same_while_the_app_should_run(self):
        self.assertEqual("stopped", MODULE.process_problem("2627", ""))
        self.assertIsNone(MODULE.process_problem("2627", "2627"))
        self.assertIn("restarted", MODULE.process_problem("2627", "5286"))

    def test_an_anr_of_our_process_is_a_crash_with_or_without_a_component(self):
        self.assertEqual(1, len(MODULE.crash_lines("E ActivityManager: ANR in com.cboyxd.gitlab.smoke")))
        self.assertEqual(1, len(MODULE.crash_lines(
            "E ActivityManager: ANR in com.cboyxd.gitlab.smoke (com.cboyxd.gitlab.smoke/.MainActivity)")))
        self.assertEqual([], MODULE.crash_lines("E ActivityManager: ANR in com.other.app"))


class RunVerdictTest(unittest.TestCase):
    """run_smoke with the device stubbed: the verdict depends on a readable log that shows the app starting."""

    def run_with(self, logcat_text: str | None):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            (root / "apk").mkdir()
            (root / "apk" / "app-smoke.apk").write_bytes(b"x")

            def shell(smoke, *args, **kwargs):
                if args[:1] == ("logcat",):
                    if logcat_text is None:
                        raise subprocess.CalledProcessError(1, ["adb", "shell", "logcat"])
                    return logcat_text
                return ""

            def traversal(smoke):
                smoke.fixture.record(MODULE.TODO_PATH, 200)

            patches = [
                mock.patch.object(MODULE.Smoke, "shell", shell),
                mock.patch.object(MODULE.Smoke, "prepare", lambda smoke, apk: None),
                mock.patch.object(MODULE.Smoke, "run_traversal", traversal),
                mock.patch.object(MODULE.Smoke, "frame", lambda smoke, name: None),
                mock.patch.object(MODULE.Smoke, "dump", lambda smoke: ET.Element("hierarchy")),
                mock.patch.object(MODULE.ssl.SSLContext, "load_cert_chain", lambda self, *a, **k: None),
            ]
            for patch in patches:
                patch.start()
            try:
                code = MODULE.run_smoke(argparse.Namespace(apk_dir=str(root / "apk"), out=str(root / "out"),
                                                           certs_dir=str(root)))
            finally:
                for patch in patches:
                    patch.stop()
            return code, json.loads((root / "out" / "summary.json").read_text())

    def test_a_log_that_shows_the_app_starting_and_no_crash_passes(self):
        code, summary = self.run_with("I ActivityManager: Start proc 2627:com.cboyxd.gitlab.smoke/u0a1 for activity")
        self.assertEqual(0, code)
        self.assertEqual("pass", summary["result"])

    def test_an_unreadable_logcat_fails_the_run(self):
        code, summary = self.run_with(None)
        self.assertEqual(1, code)
        self.assertEqual("fail", summary["result"])

    def test_an_empty_logcat_fails_the_run_because_no_start_line_is_shown(self):
        code, summary = self.run_with("")
        self.assertEqual(1, code)
        self.assertIn("does not show", summary["failure"])


if __name__ == "__main__":
    unittest.main()
