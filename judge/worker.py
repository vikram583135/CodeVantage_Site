#!/usr/bin/env python3
"""Nano judge worker. Deploy only on a dedicated, independently reviewed gVisor host."""
from __future__ import annotations

import argparse
import dataclasses
import json
import logging
import os
import re
import selectors
import signal
import ssl
import subprocess
import tempfile
import threading
import time
import urllib.error
import urllib.parse
import urllib.request
import uuid

LOG = logging.getLogger("nano-judge")
LABEL = "com.codewintage.nano-judge=true"
MAX_RESPONSE = 5 * 1024 * 1024
MAX_SOURCE = 32768
MAX_TEST_CHARS = 8192
MAX_TESTS = 40
MAX_ARTIFACT = 2 * 1024 * 1024
MAX_OUTPUT = 64 * 1024
COMPILE_MS = 20000
COMPILE_MEMORY_MB = 512
CONTAINER_TMP_MB = 24
DOCKER_COMMAND_TIMEOUT = 12
LEASE_RENEW_SECONDS = 30
MAX_JOB_SECONDS = 300
DIGEST_IMAGE = re.compile(r"^[A-Za-z0-9][A-Za-z0-9._:/-]{0,254}@sha256:[0-9a-f]{64}$")

# There is no host mount or Docker socket inside either sandbox. stdin carries
# source or a trusted-length opaque JAR followed by input; no expected output
# leaves this worker. argv contains only trusted, bounded numbers/constants.
COMPILE_SCRIPT = (
    "set -eu; umask 077; cat > /tmp/Main.java; mkdir /tmp/classes; "
    "javac -J-Xmx256m -J-XX:ActiveProcessorCount=1 -J-XX:-UsePerfData "
    "-proc:none --release 25 -encoding UTF-8 -d /tmp/classes /tmp/Main.java; "
    "jar --create --file /tmp/solution.jar --no-manifest -C /tmp/classes .; "
    "cat /tmp/solution.jar"
)
RUN_SCRIPT = (
    'set -eu; umask 077; head -c "$1" > /tmp/solution.jar; '
    'exec java -XX:ActiveProcessorCount=1 -XX:-UsePerfData -Xms8m '
    '-Xmx"$2"m -XX:MaxMetaspaceSize=32m -XX:ReservedCodeCacheSize=16m '
    '-Dfile.encoding=UTF-8 -Djava.io.tmpdir=/tmp -cp /tmp/solution.jar Main'
)


class InfrastructureError(RuntimeError):
    """A worker/engine problem; do not blame a student."""


class CleanupError(InfrastructureError):
    """Sandbox removal could not be proved. Stop claiming jobs."""


class LeaseLost(InfrastructureError):
    """The server no longer owns this lease, or the service is stopping."""


class ApiError(InfrastructureError):
    def __init__(self, status: int | None):
        super().__init__("judge API unavailable")
        self.status = status


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *args, **kwargs):
        return None


@dataclasses.dataclass(frozen=True)
class TestCase:
    stdin: bytes
    expected: str


@dataclasses.dataclass(frozen=True)
class Job:
    submission_id: str
    lease_token: str
    source: bytes
    time_ms: int
    memory_mb: int
    tests: tuple[TestCase, ...]

    @classmethod
    def parse(cls, obj: dict, runtime_version: str) -> Job:
        try:
            submission_id = str(uuid.UUID(obj["submissionId"]))
            lease_token = str(uuid.UUID(obj["leaseToken"]))
            if obj["language"] != "JAVA" or obj["runtimeVersion"] != runtime_version:
                raise ValueError("runtime mismatch")
            source = obj["source"].encode("utf-8")
            time_ms, memory_mb = obj["timeLimitMs"], obj["memoryLimitMb"]
            tests = obj["tests"]
            if (not 0 < len(source) <= MAX_SOURCE or type(time_ms) is not int
                    or not 250 <= time_ms <= 5000 or type(memory_mb) is not int
                    or not 64 <= memory_mb <= 512 or not isinstance(tests, list)
                    or not 1 <= len(tests) <= MAX_TESTS):
                raise ValueError("lease constraints")
            result = []
            for case in tests:
                raw, expected = case["input"], case["expectedOutput"]
                if (not isinstance(raw, str) or not isinstance(expected, str)
                        or len(raw) > MAX_TEST_CHARS or len(expected) > MAX_TEST_CHARS):
                    raise ValueError("test constraints")
                result.append(TestCase(raw.encode("utf-8"), expected))
            return cls(submission_id, lease_token, source, time_ms, memory_mb, tuple(result))
        except (AttributeError, KeyError, TypeError, ValueError, UnicodeError) as exc:
            raise InfrastructureError("invalid or unsupported lease payload") from None


class Api:
    def __init__(self, base: str, token: str, worker_id: str):
        url = urllib.parse.urlsplit(base)
        if (url.scheme != "https" or not url.hostname or url.username or url.password
                or url.query or url.fragment or url.path not in ("", "/")):
            raise ValueError("JUDGE_API_URL must be an HTTPS origin")
        if not 32 <= len(token) <= 1024 or any(ord(c) < 33 or ord(c) > 126 for c in token):
            raise ValueError("worker token must contain at least 32 printable nonspace characters")
        if not re.fullmatch(r"[A-Za-z0-9_-]{1,64}", worker_id):
            raise ValueError("invalid worker ID")
        self.base = base.rstrip("/")
        self.token = token
        self.worker_id = worker_id
        # Do not use ambient HTTP proxy or follow redirects with a bearer secret.
        self.opener = urllib.request.build_opener(
            urllib.request.ProxyHandler({}), NoRedirect(),
            urllib.request.HTTPSHandler(context=ssl.create_default_context()),
        )

    def post(self, action: str, data: dict):
        if action not in {"claim", "renew", "result"}:
            raise ValueError("unknown worker API action")
        req = urllib.request.Request(
            self.base + "/api/judge/" + action,
            data=json.dumps(data, separators=(",", ":")).encode("utf-8"),
            headers={"Authorization": "Bearer " + self.token, "Content-Type": "application/json"},
            method="POST",
        )
        try:
            with self.opener.open(req, timeout=8) as response:
                raw = response.read(MAX_RESPONSE + 1)
                if len(raw) > MAX_RESPONSE:
                    raise ApiError(None)
                if response.status == 204 or not raw:
                    return {}
                data = json.loads(raw)
                if not isinstance(data, dict):
                    raise ApiError(None)
                return data
        except urllib.error.HTTPError as exc:
            raise ApiError(exc.code) from None
        except (urllib.error.URLError, TimeoutError, OSError, ValueError):
            raise ApiError(None) from None

    def claim(self):
        data = self.post("claim", {"workerId": self.worker_id, "languages": ["JAVA"]})
        if "job" not in data:
            raise InfrastructureError("invalid claim response")
        return data["job"]

    def renew(self, job: Job, phase: str):
        return self.post("renew", {
            "submissionId": job.submission_id, "leaseToken": job.lease_token, "phase": phase
        }).get("renewed") is True

    def result(self, job: Job, verdict: Verdict):
        return self.post("result", {
            "submissionId": job.submission_id, "leaseToken": job.lease_token,
            "verdict": verdict.status, "passedTests": verdict.passed,
            "runtimeMs": verdict.runtime_ms, "memoryKb": None,
        })


@dataclasses.dataclass(frozen=True)
class SandboxResult:
    status: str
    stdout: bytes
    elapsed_ms: int


@dataclasses.dataclass(frozen=True)
class Verdict:
    status: str
    passed: int
    runtime_ms: int | None


class Engine:
    """Docker CLI is a trusted host-side control plane; gVisor is mandatory."""
    def __init__(self, image: str):
        if not DIGEST_IMAGE.fullmatch(image):
            raise ValueError("JUDGE_JAVA_IMAGE must be an approved immutable image digest")
        self.image = image
        self._docker_env = {
            "PATH": "/usr/sbin:/usr/bin:/sbin:/bin",
            "HOME": "/nonexistent",
            "LANG": "C.UTF-8",
        }
        self._docker = ["/usr/bin/docker", "--host", "unix:///var/run/docker.sock"]

    def _cli(self, *args: str, timeout: int = DOCKER_COMMAND_TIMEOUT) -> str:
        try:
            result = subprocess.run(
                [*self._docker, *args], env=self._docker_env, stdin=subprocess.DEVNULL,
                capture_output=True, timeout=timeout, check=False,
            )
        except (OSError, subprocess.TimeoutExpired):
            raise InfrastructureError("Docker control operation failed") from None
        if result.returncode != 0 or len(result.stdout) > MAX_RESPONSE:
            raise InfrastructureError("Docker control operation failed")
        try:
            return result.stdout.decode("utf-8").strip()
        except UnicodeError:
            raise InfrastructureError("invalid Docker response") from None

    def _json(self, *args: str):
        try:
            return json.loads(self._cli(*args))
        except ValueError:
            raise InfrastructureError("invalid Docker response") from None

    def preflight(self):
        runtimes = self._json("info", "--format", "{{json .Runtimes}}")
        runtime = runtimes.get("runsc") if isinstance(runtimes, dict) else None
        # Docker may use an explicit runtime path or runtimeType; require the
        # configured runsc name and a path whose basename is runsc.
        if not isinstance(runtime, dict) or not isinstance(runtime.get("path"), str):
            raise InfrastructureError("runsc runtime is not configured")
        if runtime["path"].rsplit("/", 1)[-1] != "runsc":
            raise InfrastructureError("runsc runtime configuration not recognized")
        image = self._json("image", "inspect", self.image, "--format", "{{json .}}")
        if not isinstance(image, dict) or self.image not in image.get("RepoDigests", []):
            raise InfrastructureError("approved local image digest not present")
        if image.get("Config", {}).get("Volumes"):
            raise InfrastructureError("approved image must not declare writable volumes")
        leftovers = self._cli("ps", "-aq", "--filter", "label=" + LABEL)
        if leftovers:
            raise CleanupError("leftover judge sandboxes require operator cleanup")

    def create_args(self, name: str, script: str, args: tuple[str, ...], memory_mb: int) -> list[str]:
        # No ports, bind mounts, privilege, host PID namespace, API socket, env
        # passthrough, or ordinary-runtime fallback.
        return [
            "create", "--name", name, "--label", LABEL, "--pull=never",
            "--runtime=runsc", "--interactive", "--network=none",
            "--read-only", "--user=65534:65534", "--workdir=/tmp",
            "--ipc=private", "--cgroupns=private", "--cap-drop=ALL",
            "--security-opt=no-new-privileges:true", "--pids-limit=96",
            "--cpus=1.0", "--memory=" + str(memory_mb) + "m",
            "--memory-swap=" + str(memory_mb) + "m",
            "--ulimit=nofile=64:64", "--ulimit=core=0:0", "--ulimit=fsize=4194304:4194304",
            "--tmpfs=/tmp:rw,nosuid,nodev,noexec,size=" + str(CONTAINER_TMP_MB) + "m,mode=1777",
            "--env=HOME=/tmp", "--env=LANG=C.UTF-8", "--log-driver=none",
            "--entrypoint=/bin/sh", self.image, "-c", script, "nano", *args,
        ]

    def _verify(self, name: str, memory_mb: int):
        data = self._json("inspect", "--format", "{{json .}}", name)
        host, config = data.get("HostConfig", {}), data.get("Config", {})
        tmpfs = host.get("Tmpfs") or {}
        tmp_options = set(tmpfs.get("/tmp", "").split(","))
        ulimits = {x.get("Name"): (x.get("Soft"), x.get("Hard")) for x in (host.get("Ulimits") or [])}
        if (host.get("Runtime") != "runsc" or host.get("NetworkMode") != "none"
                or not host.get("ReadonlyRootfs") or host.get("Privileged")
                or config.get("User") != "65534:65534"
                or host.get("CapAdd") or "ALL" not in (host.get("CapDrop") or [])
                or not any(opt.startswith("no-new-privileges") for opt in (host.get("SecurityOpt") or []))
                or host.get("Binds") or host.get("Devices") or host.get("DeviceRequests")
                or host.get("PidMode") == "host" or host.get("IpcMode") != "private"
                or host.get("CgroupnsMode") != "private"
                or host.get("Memory") != memory_mb * 1024 * 1024
                or host.get("MemorySwap") != memory_mb * 1024 * 1024
                or host.get("PidsLimit") != 96 or host.get("NanoCpus") != 1000000000
                or set(tmpfs) != {"/tmp"}
                or not {"nosuid", "nodev", "noexec", "size=24m"}.issubset(tmp_options)
                or host.get("LogConfig", {}).get("Type") != "none"
                or host.get("PublishAllPorts") or host.get("PortBindings")
                or any(ulimits.get(k) != v for k, v in {"nofile": (64, 64), "core": (0, 0), "fsize": (4194304, 4194304)}.items())
                or any(m.get("Type") != "tmpfs" or m.get("Destination") != "/tmp"
                       for m in (data.get("Mounts") or []))):
            raise InfrastructureError("sandbox isolation configuration mismatch")

    def _cleanup(self, name: str):
        # create may have succeeded before a CLI timeout; remove by generated
        # name and positively verify absence rather than relying on --rm.
        try:
            ids = self._cli("ps", "-aq", "--filter", "name=^/" + name + "$")
            if ids:
                self._cli("rm", "-f", name)
            if self._cli("ps", "-aq", "--filter", "name=^/" + name + "$"):
                raise InfrastructureError("container remains")
        except InfrastructureError:
            raise CleanupError("judge sandbox could not be removed") from None

    def run(self, script: str, args: tuple[str, ...], payload: bytes, memory_mb: int,
            time_ms: int, stdout_cap: int, cancelled) -> SandboxResult:
        if cancelled():
            raise LeaseLost("lease ended")
        name = "nano-judge-" + uuid.uuid4().hex
        try:
            self._cli(*self.create_args(name, script, args, memory_mb))
            self._verify(name, memory_mb)
            if cancelled():
                raise LeaseLost("lease ended")
            # stdin file is a bounded host-side subprocess input, not a mount.
            # Stream both output channels with hard caps; avoid communicate()
            # accumulating unlimited student output and avoid temp logs.
            with tempfile.TemporaryFile() as inp:
                inp.write(payload)
                inp.seek(0)
                start = time.monotonic()
                deadline = start + time_ms / 1000
                proc = subprocess.Popen(
                    [*self._docker, "start", "-a", "-i", name], env=self._docker_env,
                    stdin=inp, stdout=subprocess.PIPE, stderr=subprocess.PIPE,
                )
                out, err = bytearray(), bytearray()
                forced = None
                try:
                    with selectors.DefaultSelector() as sel:
                        sel.register(proc.stdout, selectors.EVENT_READ, (out, stdout_cap))
                        sel.register(proc.stderr, selectors.EVENT_READ, (err, MAX_OUTPUT))
                        while sel.get_map():
                            if cancelled():
                                raise LeaseLost("lease ended")
                            if time.monotonic() >= deadline:
                                forced = "TIME_LIMIT_EXCEEDED"
                                break
                            for key, _ in sel.select(timeout=min(0.05, max(0, deadline - time.monotonic()))):
                                dest, limit = key.data
                                chunk = os.read(key.fileobj.fileno(), 8192)
                                if not chunk:
                                    sel.unregister(key.fileobj)
                                    continue
                                if len(dest) + len(chunk) > limit:
                                    forced = "OUTPUT_LIMIT_EXCEEDED"
                                    break
                                dest.extend(chunk)
                            if forced:
                                break
                    if not forced:
                        remaining = deadline - time.monotonic()
                        if remaining <= 0:
                            forced = "TIME_LIMIT_EXCEEDED"
                        else:
                            try:
                                proc.wait(timeout=remaining)
                            except subprocess.TimeoutExpired:
                                forced = "TIME_LIMIT_EXCEEDED"
                    elapsed = max(0, round((time.monotonic() - start) * 1000))
                finally:
                    # Killing the attach client alone is not isolation cleanup;
                    # the outer finally forcibly removes the actual sandbox.
                    if proc.poll() is None:
                        proc.kill()
                    proc.wait(timeout=2)
                    proc.stdout.close()
                    proc.stderr.close()
                if forced:
                    return SandboxResult(forced, b"", elapsed)
                state = self._json("inspect", "--format", "{{json .State}}", name)
                return self._exit_result(state, proc.returncode, bytes(out), elapsed)
        except (OSError, subprocess.TimeoutExpired):
            raise InfrastructureError("sandbox control failed") from None
        finally:
            self._cleanup(name)

    @staticmethod
    def _exit_result(state: dict, attach_code: int, output: bytes, elapsed: int) -> SandboxResult:
        if state.get("Error") or state.get("Running") or state.get("Status") != "exited":
            raise InfrastructureError("sandbox did not exit normally")
        code = state.get("ExitCode")
        # Docker start -a forwards the container's exit status. A failed or
        # interrupted attach can truncate output even when the container exits
        # successfully; never grade potentially incomplete output.
        if type(code) is not int or type(attach_code) is not int or code != attach_code:
            raise InfrastructureError("sandbox exit status and attachment disagree")
        if state.get("OOMKilled"):
            return SandboxResult("MEMORY_LIMIT_EXCEEDED", b"", elapsed)
        if code != 0:
            return SandboxResult("RUNTIME_ERROR", b"", elapsed)
        return SandboxResult("OK", output, elapsed)

    def compile(self, source: bytes, cancelled) -> SandboxResult:
        return self.run(COMPILE_SCRIPT, (), source, COMPILE_MEMORY_MB,
                        COMPILE_MS, MAX_ARTIFACT, cancelled)

    def execute(self, artifact: bytes, stdin: bytes, memory_mb: int, time_ms: int, cancelled) -> SandboxResult:
        # head -c reads exactly the trusted byte length of the opaque archive
        # from stdin. The remaining bytes are the single test's stdin.
        return self.run(RUN_SCRIPT, (str(len(artifact)), str(max(16, memory_mb // 2))),
                        artifact + stdin, memory_mb, time_ms, MAX_OUTPUT, cancelled)

    def smoke(self):
        src = b"public class Main { public static void main(String[] args) { System.out.print(Runtime.version().feature()); } }"
        artifact = self.compile(src, lambda: False)
        if artifact.status != "OK" or not artifact.stdout.startswith(b"PK\x03\x04"):
            raise InfrastructureError("Java compile isolation smoke test failed")
        result = self.execute(artifact.stdout, b"", 256, 5000, lambda: False)
        if result.status != "OK" or result.stdout != b"25":
            raise InfrastructureError("Java run isolation smoke test failed")


def normalized(text: str) -> str:
    """Exact UTF-8 lines, ignore line-ending style, trailing space and blank lines."""
    return "\n".join(line.rstrip(" \t") for line in text.replace("\r\n", "\n").split("\n")).rstrip("\n")


def grade(engine: Engine, job: Job, cancelled, set_phase) -> Verdict:
    start = time.monotonic()
    over_budget = lambda: cancelled() or time.monotonic() - start > MAX_JOB_SECONDS
    set_phase("COMPILING")
    compile_result = engine.compile(job.source, over_budget)
    if compile_result.status == "RUNTIME_ERROR":
        return Verdict("COMPILATION_ERROR", 0, None)
    if compile_result.status != "OK":
        return Verdict(compile_result.status, 0, None)
    if not compile_result.stdout.startswith(b"PK\x03\x04"):
        # No usable class archive is a compiler/artifact failure, not a
        # fabricated accepted result. The host never opens the archive.
        return Verdict("COMPILATION_ERROR", 0, None)
    set_phase("TESTING")
    passed, max_runtime = 0, None
    for case in job.tests:
        if over_budget():
            raise LeaseLost("job cancelled or worker budget exhausted")
        # Each test runs in a completely fresh isolated container; no test can
        # modify its successor. Expected outputs remain on the trusted worker.
        result = engine.execute(compile_result.stdout, case.stdin, job.memory_mb,
                                job.time_ms, over_budget)
        max_runtime = max(max_runtime or 0, result.elapsed_ms)
        if result.status != "OK":
            return Verdict(result.status, passed, max_runtime)
        try:
            correct = normalized(result.stdout.decode("utf-8", errors="strict")) == normalized(case.expected)
        except UnicodeError:
            correct = False
        if not correct:
            return Verdict("WRONG_ANSWER", passed, max_runtime)
        passed += 1
    return Verdict("ACCEPTED", passed, max_runtime)


class Lease:
    def __init__(self, api: Api, job: Job, stopping: threading.Event):
        self.api, self.job, self.stopping = api, job, stopping
        self.finished = threading.Event()
        self.lost = threading.Event()
        self.phase = "COMPILING"
        self.thread = threading.Thread(target=self._renew, daemon=True)

    def _renew(self):
        while not self.finished.wait(LEASE_RENEW_SECONDS):
            if self.stopping.is_set():
                self.lost.set()
                return
            try:
                if not self.api.renew(self.job, self.phase):
                    self.lost.set()
                    return
            except ApiError:
                # Fail closed; abandon the job rather than run beyond a
                # potentially invalid lease. The durable queue will retry it.
                self.lost.set()
                return

    def __enter__(self):
        self.thread.start()
        return self

    def __exit__(self, *exc):
        self.finished.set()
        self.thread.join(timeout=10)

    def cancelled(self):
        return self.stopping.is_set() or self.lost.is_set()

    def set_phase(self, phase):
        self.phase = phase


def report_result(api: Api, job: Job, verdict: Verdict, cancelled):
    for attempt in range(3):
        if cancelled():
            return False
        try:
            api.result(job, verdict)
            return True
        except ApiError as exc:
            if exc.status in {400, 401, 403, 404, 409, 503}:
                LOG.warning("result not accepted; server will reconcile lease")
                return False
            if attempt < 2:
                time.sleep(2 ** attempt)
    LOG.warning("result delivery unavailable; server will reconcile lease")
    return False


def serve(api: Api, engine: Engine, runtime_version: str, stopping: threading.Event):
    delay = 1.0
    while not stopping.is_set():
        try:
            raw = api.claim()
            delay = 1.0
            if raw is None:
                stopping.wait(2)
                continue
            job = Job.parse(raw, runtime_version)
            with Lease(api, job, stopping) as lease:
                try:
                    verdict = grade(engine, job, lease.cancelled, lease.set_phase)
                except CleanupError:
                    raise
                except LeaseLost:
                    LOG.warning("job abandoned; lease will expire")
                    continue
                except InfrastructureError:
                    verdict = Verdict("SYSTEM_ERROR", 0, None)
                if report_result(api, job, verdict, lease.cancelled):
                    LOG.info("job result accepted: %s", verdict.status)
        except CleanupError:
            raise
        except InfrastructureError:
            # Do not log request/response body, source, hidden test data or token.
            LOG.warning("judge API or job unavailable; retrying")
            stopping.wait(delay)
            delay = min(30.0, delay * 2)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--check", action="store_true", help="local synthetic preflight only; no API calls")
    args = parser.parse_args()
    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(message)s")
    try:
        if args.check:
            if os.environ.get("JUDGE_STAGING_TESTS_ACK") != "true":
                raise ValueError("synthetic checks require a dedicated reviewed staging host")
        elif os.environ.get("JUDGE_WORKER_ISOLATION_VERIFIED") != "true":
            raise ValueError("worker isolation must be independently verified before claiming jobs")
        engine = Engine(os.environ["JUDGE_JAVA_IMAGE"])
        engine.preflight()
        engine.smoke()
        if args.check:
            LOG.info("local gVisor/Java smoke test passed; independent staging review still required")
            return 0
        version = os.environ.get("JUDGE_RUNTIME_VERSION", "java25-v1")
        if not re.fullmatch(r"[A-Za-z0-9._-]{1,64}", version):
            raise ValueError("invalid runtime version")
        api = Api(os.environ["JUDGE_API_URL"], os.environ["JUDGE_WORKER_TOKEN"],
                  os.environ["JUDGE_WORKER_ID"])
        stopping = threading.Event()
        signal.signal(signal.SIGTERM, lambda *_: stopping.set())
        signal.signal(signal.SIGINT, lambda *_: stopping.set())
        serve(api, engine, version, stopping)
        return 0
    except (KeyError, ValueError, InfrastructureError):
        # Avoid logging user code or endpoint credentials, even in traceback.
        LOG.error("judge worker failed closed; inspect reviewed configuration and sandbox health")
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
