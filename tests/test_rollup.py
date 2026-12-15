"""Compiles the plugin's SDK-free classes with tests/RollupTest.java and runs it on the JVM.

org.json ships with Android, not with the JDK, so the test downloads the reference implementation
once into tests/.cache (or uses the jar named by ORG_JSON_JAR).
"""
import hashlib
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import time
import unittest
import urllib.request


ROOT = Path(__file__).resolve().parents[1]
ORG_JSON_PATH = "org/json/json/20240303/json-20240303.jar"
# Maven Central, then Google's mirror of it: CI runners are sometimes rate-limited (HTTP 429).
ORG_JSON_MIRRORS = [
    "https://repo1.maven.org/maven2/",
    "https://maven-central.storage-download.googleapis.com/maven2/",
]
ORG_JSON_SHA256 = "3cf6cd6892e32e2b4c1c39e0f52f5248a2f5b37646fdfbb79a66b46b618414ed"
SOURCES = ["Rollup.java", "TemplateEvents.java", "Providers.java", "CardSettings.java"]


def download():
    errors = []
    for attempt in range(3):
        for mirror in ORG_JSON_MIRRORS:
            try:
                with urllib.request.urlopen(mirror + ORG_JSON_PATH, timeout=60) as response:
                    data = response.read()
                if hashlib.sha256(data).hexdigest() == ORG_JSON_SHA256:
                    return data
                errors.append(f"{mirror}: checksum mismatch")
            except OSError as error:
                errors.append(f"{mirror}: {error}")
        time.sleep(5 * (attempt + 1))
    raise SystemExit("could not download org.json: " + "; ".join(errors))


def org_json_jar():
    configured = os.environ.get("ORG_JSON_JAR")
    if configured:
        return Path(configured)
    jar = ROOT / "tests" / ".cache" / "json-20240303.jar"
    if not jar.exists():
        jar.parent.mkdir(parents=True, exist_ok=True)
        jar.write_bytes(download())
    digest = hashlib.sha256(jar.read_bytes()).hexdigest()
    if digest != ORG_JSON_SHA256:
        raise SystemExit(f"{jar} is not the pinned org.json jar (sha256 {digest})")
    return jar


class RollupTest(unittest.TestCase):
    def test_rollup_on_the_jvm(self):
        if not shutil.which("javac") or not shutil.which("java"):
            self.skipTest("javac and java are required")
        jar = org_json_jar()
        src = ROOT / "src" / "dimatx" / "ksbattery"
        with tempfile.TemporaryDirectory() as out:
            files = [str(src / name) for name in SOURCES] + [str(ROOT / "tests" / "RollupTest.java")]
            subprocess.run(["javac", "-encoding", "UTF-8", "-d", out, "-cp", str(jar), *files], check=True)
            classpath = os.pathsep.join([out, str(jar)])
            result = subprocess.run(["java", "-cp", classpath, "dimatx.ksbattery.RollupTest"],
                                    capture_output=True, text=True, encoding="utf-8")
        self.assertEqual(result.returncode, 0, result.stdout + result.stderr)


if __name__ == "__main__":
    unittest.main()
