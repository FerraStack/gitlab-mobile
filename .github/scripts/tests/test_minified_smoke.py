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

    def test_screen_size_reads_the_first_size_wm_prints_and_fails_without_one(self):
        self.assertEqual((1080, 2400), MODULE.screen_size("Physical size: 1080x2400\n"))
        with self.assertRaises(MODULE.SmokeFailure):
            MODULE.screen_size("")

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


if __name__ == "__main__":
    unittest.main()
