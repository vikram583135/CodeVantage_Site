"""Independent unit tests. No student code execution or Docker needed."""
import dataclasses
import threading
import unittest
from unittest.mock import Mock

import worker


ARCHIVE = b"PK\x03\x04opaque"
JOB = worker.Job(
    "a0000000-0000-4000-8000-000000000001",
    "b0000000-0000-4000-8000-000000000001",
    b"class Main {}", 2500, 256,
    (worker.TestCase(b"sample", "1\n"), worker.TestCase(b"hidden", "2\n")),
)


class FakeEngine:
    def __init__(self, compiled=None, runs=()):
        self.compiled = compiled or worker.SandboxResult("OK", ARCHIVE, 15)
        self.runs = iter(runs)
        self.compile_calls = []
        self.run_calls = []

    def compile(self, source, cancelled):
        self.compile_calls.append(source)
        return self.compiled

    def execute(self, artifact, stdin, memory_mb, time_ms, cancelled):
        self.run_calls.append((artifact, stdin, memory_mb, time_ms))
        return next(self.runs)


class GradingTests(unittest.TestCase):
    def grade(self, engine, job=JOB, cancelled=lambda: False):
        phases = []
        result = worker.grade(engine, job, cancelled, phases.append)
        return result, phases

    def test_compile_once_and_all_tests_must_pass(self):
        engine = FakeEngine(runs=[
            worker.SandboxResult("OK", b"1  \r\n\n", 18),
            worker.SandboxResult("OK", b"2\n", 42),
        ])
        verdict, phases = self.grade(engine)
        self.assertEqual(verdict, worker.Verdict("ACCEPTED", 2, 42))
        self.assertEqual(phases, ["COMPILING", "TESTING"])
        self.assertEqual(engine.compile_calls, [JOB.source])
        self.assertEqual(engine.run_calls, [
            (ARCHIVE, b"sample", 256, 2500), (ARCHIVE, b"hidden", 256, 2500),
        ])

    def test_wrong_answer_stops_early(self):
        engine = FakeEngine(runs=[worker.SandboxResult("OK", b"wrong", 5)])
        verdict, _ = self.grade(engine)
        self.assertEqual(verdict, worker.Verdict("WRONG_ANSWER", 0, 5))
        self.assertEqual(len(engine.run_calls), 1)

    def test_invalid_utf8_is_wrong_answer(self):
        engine = FakeEngine(runs=[worker.SandboxResult("OK", b"\xff", 7)])
        self.assertEqual(self.grade(engine)[0].status, "WRONG_ANSWER")

    def test_compile_failure_never_executes(self):
        engine = FakeEngine(compiled=worker.SandboxResult("RUNTIME_ERROR", b"", 15))
        self.assertEqual(self.grade(engine)[0], worker.Verdict("COMPILATION_ERROR", 0, None))
        self.assertFalse(engine.run_calls)

    def test_compile_artifact_not_accepted_if_invalid(self):
        engine = FakeEngine(compiled=worker.SandboxResult("OK", b"invalid", 15))
        self.assertEqual(self.grade(engine)[0].status, "COMPILATION_ERROR")

    def test_resource_verdicts_stop_before_later_cases(self):
        for status in ("TIME_LIMIT_EXCEEDED", "MEMORY_LIMIT_EXCEEDED", "OUTPUT_LIMIT_EXCEEDED", "RUNTIME_ERROR"):
            with self.subTest(status=status):
                engine = FakeEngine(runs=[
                    worker.SandboxResult("OK", b"1\n", 5),
                    worker.SandboxResult(status, b"", 19),
                ])
                self.assertEqual(self.grade(engine)[0], worker.Verdict(status, 1, 19))

    def test_cancellation_is_not_student_failure(self):
        engine = FakeEngine()
        with self.assertRaises(worker.LeaseLost):
            self.grade(engine, cancelled=lambda: True)
        self.assertFalse(engine.run_calls)

    def test_output_keeps_internal_whitespace_and_leading_blanks(self):
        self.assertNotEqual(worker.normalized("a  b"), worker.normalized("a b"))
        self.assertNotEqual(worker.normalized("\na"), worker.normalized("a"))
        self.assertEqual(worker.normalized("a \r\n\r\n"), "a")


class SecurityContractTests(unittest.TestCase):
    def test_no_mutable_tag_or_ordinary_runtime(self):
        with self.assertRaises(ValueError):
            worker.Engine("eclipse-temurin:25-jdk")
        image = "eclipse-temurin@sha256:" + "a" * 64
        engine = worker.Engine(image)
        args = engine.create_args("nano-judge-unit", "constant", ("1", "2"), 256)
        for flag in ["--runtime=runsc", "--network=none", "--read-only",
                     "--user=65534:65534", "--cap-drop=ALL", "--pull=never",
                     "--memory=256m", "--memory-swap=256m", "--pids-limit=96",
                     "--security-opt=no-new-privileges:true", "--log-driver=none"]:
            self.assertIn(flag, args)
        for forbidden in ["--privileged", "--network=host", "-v", "--volume", "--mount", "--pid=host", "--use-api-socket"]:
            self.assertFalse(any(a == forbidden or a.startswith(forbidden + "=") for a in args))
        engine._json = Mock(return_value={"runc": {"path": "runc"}})
        with self.assertRaises(worker.InfrastructureError):
            engine.preflight()
        self.assertEqual(engine._json.call_count, 1)

    def test_isolation_inspection_fails_closed(self):
        engine = worker.Engine("example/image@sha256:" + "a" * 64)
        good = {"HostConfig": {"Runtime": "runsc", "NetworkMode": "none", "ReadonlyRootfs": True,
                              "CapDrop": ["ALL"], "SecurityOpt": ["no-new-privileges:true"],
                              "IpcMode": "private", "CgroupnsMode": "private", "Memory": 256*1024**2,
                              "MemorySwap": 256*1024**2, "PidsLimit": 96, "NanoCpus": 1000000000,
                              "Tmpfs": {"/tmp": "rw,nosuid,nodev,noexec,size=24m,mode=1777"},
                              "LogConfig": {"Type": "none"},
                              "Ulimits": [{"Name": "nofile", "Soft": 64, "Hard": 64},
                                          {"Name": "core", "Soft": 0, "Hard": 0},
                                          {"Name": "fsize", "Soft": 4194304, "Hard": 4194304}]},
                "Config": {"User": "65534:65534"}, "Mounts": []}
        engine._json = Mock(return_value=good)
        engine._verify("unit", 256)
        good["HostConfig"]["Runtime"] = "runc"
        with self.assertRaises(worker.InfrastructureError):
            engine._verify("unit", 256)
        good["HostConfig"]["Runtime"] = "runsc"
        good["Mounts"] = [{"Type": "bind", "Destination": "/host"}]
        with self.assertRaises(worker.InfrastructureError):
            engine._verify("unit", 256)

    def test_attachment_failure_cannot_accept_missing_output(self):
        state = {"Status": "exited", "ExitCode": 0, "OOMKilled": False, "Running": False}
        with self.assertRaises(worker.InfrastructureError):
            worker.Engine._exit_result(state, 1, b"", 10)
        with self.assertRaises(worker.InfrastructureError):
            worker.Engine._exit_result(state, -9, b"", 10)
        self.assertEqual(worker.Engine._exit_result(state, 0, b"", 10),
                         worker.SandboxResult("OK", b"", 10))
        state["ExitCode"] = 3
        self.assertEqual(worker.Engine._exit_result(state, 3, b"partial", 10).status,
                         "RUNTIME_ERROR")
        state["ExitCode"] = 137
        state["OOMKilled"] = True
        self.assertEqual(worker.Engine._exit_result(state, 137, b"", 10).status,
                         "MEMORY_LIMIT_EXCEEDED")

    def test_payload_validation_and_runtime_version(self):
        payload = {"submissionId": JOB.submission_id, "leaseToken": JOB.lease_token,
                   "language": "JAVA", "runtimeVersion": "java25-v1", "source": "class Main {}",
                   "timeLimitMs": 2500, "memoryLimitMb": 256,
                   "tests": [{"input": "sample", "expectedOutput": "1"}]}
        parsed = worker.Job.parse(payload, "java25-v1")
        self.assertEqual(parsed.tests, (worker.TestCase(b"sample", "1"),))
        for invalid in [
            dict(payload, language="PYTHON"), dict(payload, runtimeVersion="other"),
            dict(payload, source="x"*32769), dict(payload, timeLimitMs=0),
            dict(payload, memoryLimitMb=1024), dict(payload, tests=[]),
            dict(payload, tests=[{"input": "x"*8193, "expectedOutput": "1"}]),
        ]:
            with self.assertRaises(worker.InfrastructureError):
                worker.Job.parse(invalid, "java25-v1")

    def test_https_only(self):
        with self.assertRaises(ValueError):
            worker.Api("http://example.test", "s"*32, "test")
        with self.assertRaises(ValueError):
            worker.Api("https://secret@example.test", "s"*32, "test")
        with self.assertRaises(ValueError):
            worker.Api("https://example.test", "short", "test")
        self.assertIsNone(worker.NoRedirect().redirect_request(None, None, 302, "", {}, "https://other.test"))

    def test_result_protocol_has_no_source_or_hidden_output_and_null_memory(self):
        api = worker.Api("https://example.test", "s"*32, "test")
        api.post = Mock(return_value={})
        api.result(JOB, worker.Verdict("ACCEPTED", 2, 29))
        api.post.assert_called_once_with("result", {
            "submissionId": JOB.submission_id, "leaseToken": JOB.lease_token,
            "verdict": "ACCEPTED", "passedTests": 2,
            "runtimeMs": 29, "memoryKb": None,
        })


if __name__ == "__main__":
    unittest.main()
