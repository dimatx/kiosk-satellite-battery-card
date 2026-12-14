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
import unittest
import urllib.request


ROOT = Path(__file__).resolve().parents[1]
ORG_JSON_URL = "https://repo1.maven.org/maven2/org/json/json/20240303/json-20240303.jar"
ORG_JSON_SHA256 = "3cf6cd6892e32e2b4c1c39e0f52f5248a2f5b37646fdfbb79a66b46b618414ed"
SOURCES = ["Rollup.java", "TemplateEvents.java", "Providers.java"]


def org_json_jar():
    configured = os.environ.get("ORG_JSON_JAR")
    if configured:
        return Path(configured)
    jar = ROOT / "tests" / ".cache" / "json-20240303.jar"
    if not jar.exists():
        jar.parent.mkdir(parents=True, exist_ok=True)
        with urllib.request.urlopen(ORG_JSON_URL, timeout=60) as response:
            data = response.read()
        jar.write_bytes(data)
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
