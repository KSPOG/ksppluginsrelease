"""Compile, test the packaged plugin in isolation and produce a release bundle."""
import argparse
import hashlib
import os
from pathlib import Path
import re
import subprocess
import runpy
from tempfile import TemporaryDirectory
from zipfile import ZipFile, ZipInfo, ZIP_DEFLATED

ROOT = Path(__file__).resolve().parents[1]
PACKAGE = "net.runelite.client.plugins.microbot.kspstandaloneflipper."
MICROBOT = "5c9506001f64cba0f04ef51681a5ac43471f247bd66717824d286f58abc03122"
LOADER = "e20197bab8fc48d3010b3d82cdafc8e8d173f5e7627cbcc87aea1c65a8c60d5c"


def checked(path, expected):
    if hashlib.sha256(path.read_bytes()).hexdigest() != expected:
        raise ValueError(f"Unexpected dependency checksum for {path.name}")
    return str(path.resolve())


def run(*args):
    subprocess.run(args, cwd=ROOT, timeout=120, check=True)


def put(archive, name, data):
    archive.writestr(ZipInfo(name), data, compress_type=ZIP_DEFLATED)


def validate(args, work):
    deps = [checked(args.microbot, MICROBOT), checked(args.loader, LOADER)]
    compiler = ["javac", "--release", "11"]
    if args.ecj:
        compiler = ["java", "-jar", str(args.ecj.resolve()), "-11"]
    version = re.search(r'VERSION = "([0-9.]+)"', (ROOT / "StandaloneFlipperPlugin.java")
                        .read_text(encoding="utf-8")).group(1)
    name = "KSP-Standalone-GE-Flipper-" + version
    classes, tests, support = (work / d for d in ("classes", "tests", "support"))
    jar = work / (name + ".jar")

    def compile_to(target, directory):
        target.mkdir()
        run(*compiler, "-proc:none", "-encoding", "UTF-8", "-cp", os.pathsep.join(deps),
            "-d", target, *sorted(directory.glob("*.java")))

    # Source Loader 2.3.3 synthesizes PluginConstants at compile time. Its JAR and
    # the pinned Microbot JAR do not contain this class, so reproduce that exact
    # compatibility source outside the release classes instead of packaging a shim.
    descriptor_tools = runpy.run_path(str(ROOT.parent / "tools" / "check_plugin_descriptors.py"))
    descriptor_count, descriptor_errors = descriptor_tools["audit"](ROOT.parent)
    if descriptor_errors:
        raise ValueError("Invalid plugin descriptors:\n" + "\n".join(descriptor_errors))
    print(f"PASS: {descriptor_count} production plugin descriptors", flush=True)
    constants_source = descriptor_tools["write_plugin_constants"](work / "constants-source")
    constants = work / "constants"
    constants.mkdir()
    run(*compiler, "-proc:none", "-encoding", "UTF-8", "-d", constants, constants_source)
    deps.insert(0, str(constants))
    compile_to(classes, ROOT)
    with ZipFile(jar, "w") as archive:
        put(archive, "META-INF/MANIFEST.MF", "Manifest-Version: 1.0\r\n"
            f"Implementation-Title: KSP Standalone GE Flipper\r\nImplementation-Version: {version}\r\n\r\n")
        for path in sorted(classes.rglob("*.class")):
            data = path.read_bytes()
            if int.from_bytes(data[6:8], "big") != 55:
                raise ValueError(f"Expected Java 11 bytecode in {path}")
            put(archive, path.relative_to(classes).as_posix(), data)

    deps.insert(0, str(jar))
    compile_to(tests, ROOT / "tests")
    passed = []

    def test(stem):
        # Never allow regression fixtures to share the live client's home or logs.
        with TemporaryDirectory(prefix="suite-", dir=work) as sandbox:
            home = Path(sandbox) / "home"
            home.mkdir()
            logging = Path(sandbox) / "logback-test.xml"
            logging.write_text(
                '<configuration><appender name="CONSOLE" class="ch.qos.logback.core.ConsoleAppender">'
                '<encoder><pattern>[VALIDATION] %level %logger - %msg%n</pattern></encoder>'
                '</appender><root level="INFO"><appender-ref ref="CONSOLE"/></root></configuration>',
                encoding="utf-8")
            run("java", "-ea", "-Xmx256m", "-Djava.awt.headless=true",
                f"-Duser.home={home}", f"-Djava.io.tmpdir={sandbox}",
                f"-Dlogback.configurationFile={logging}", "-cp",
                os.pathsep.join([str(tests), *deps]), PACKAGE + stem)
        passed.append(stem)
        print("PASS", stem, flush=True)

    test("ValidationIsolationProbe")
    suites = sorted((ROOT / "tests").glob("*Test.java"))
    if len(suites) < 133:
        raise ValueError("Incomplete regression checkout")
    for suite in suites:
        test(suite.stem)
    compile_to(support, ROOT.parent / "kspsupport")
    deps.insert(0, str(support))
    test("DebugProbe")

    bundle = work / (name + ".zip")
    with ZipFile(bundle, "w") as archive:
        put(archive, jar.name, jar.read_bytes())
        put(archive, "SHA256SUMS", hashlib.sha256(jar.read_bytes()).hexdigest() + "  " + jar.name + "\n")
        put(archive, "validation.txt", f"Microbot 2.6.74 {MICROBOT}\nSource Loader 2.3.3 {LOADER}\n"
            + "".join(f"PASS {s}\n" for s in passed))
        for path in sorted(ROOT.glob("*.java")):
            put(archive, "source/" + path.name, path.read_bytes())
        for path in [ROOT / "README.md", *sorted((ROOT / "docs").rglob("*"))]:
            if path.is_file():
                put(archive, path.relative_to(ROOT).as_posix(), path.read_bytes())
    args.out.mkdir(parents=True, exist_ok=True)
    for artifact in (jar, bundle):
        with ZipFile(artifact) as archive:
            if archive.testzip() is not None:
                raise ValueError(f"Damaged archive {artifact}")
        (args.out / artifact.name).write_bytes(artifact.read_bytes())
    print(f"{len(suites)} suites, ValidationIsolationProbe and DebugProbe passed for {name}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for key in ("microbot", "loader", "out"):
        parser.add_argument("--" + key, type=Path, required=True)
    parser.add_argument("--ecj", type=Path, help="Optional trusted Eclipse compiler JAR")
    with TemporaryDirectory() as temp:
        validate(parser.parse_args(), Path(temp))
