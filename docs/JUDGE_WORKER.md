# Nano code judge — owner staging runbook

**Default: disabled.** This is a separate execution service, not a part of Spring Boot or the ordinary web/DB Compose stack. Nothing here provisions AWS or enables student execution. Independent review and real isolated-host testing are mandatory before changing either backend gate or the worker gate. Do not run the worker on the Pro/Nano app host, database host, shared desktop, or ordinary Docker-only host.

## Design and trust boundary

- Java 25 only, `Main` in the default package with standard input/output; compile with annotation processing disabled. The server stores the exact version and ordered test cases (cheap/sample checks first). Worker claims one job, compiles once into an opaque JAR, tests in order and stops at first failure. Every test starts a fresh gVisor sandbox. The worker never unpacks or executes the JAR on its host.
- A dedicated, trusted Python 3 worker controls a local Docker daemon configured to use gVisor `runsc` (mandatory; there is no ordinary OCI fallback). Only the trusted control process can access the Docker socket. The sandbox receives only source on compile or JAR + one stdin case on execution. No student process receives a token, DB credentials, host mounts, service socket, cloud metadata route, hidden expected output or another student's data. Expected outputs are compared outside the sandbox.
- Each container has a pinned, locally pre-pulled immutable image, nonroot user, read-only root, 24 MiB ephemeral tmpfs, no network, dropped capabilities, no-new-privileges, no host namespaces/devices, one CPU, hard memory and swap bound, pids/file/core limits and no Docker logs. Worker checks its actual runtime/container config before start. Output is streamed into bounded memory, attachment client terminated on deadline and the entire named sandbox forcibly removed and checked absent even on failure. If cleanup cannot be proved, worker fails closed until an operator inspects it. No live student source or test data is logged. The canonical output rule is strict UTF-8 text, normalizing CRLF and stripping only trailing spaces/tabs per line and trailing blank lines; interior whitespace and leading blank lines stay significant.
- The accepted verdict requires all expected outputs and successful exit; syntax errors fail compilation, failed test ends early. Time limit is measured wall-clock including attach/JVM/container run startup (not CPU-only); result reports max observed per-test elapsed milliseconds, or null if no execution. Memory limit verdict is based on the engine OOM flag; JVM heap exhaustion may instead surface as runtime error. Reliable peak-memory attribution is not implemented, so `memoryKb` is null, never fabricated. Benchmark budgets on the actual target and author realistic limits (Java startup overhead can exceed 250 ms; start with 2–5 seconds and 256–512 MiB).
- Worker requests use TLS-validated HTTPS only, no environment proxy or redirects. A restricted worker bearer token and per-job lease token are passed only in the private claim/renew/result protocol. Lease is renewed every 30 seconds; failure stops grading and lets durable lease retry. Source/output not retried indefinitely; queue controls and retry/dead-letter semantics live in the backend.
- gVisor is a defense-in-depth sandbox, not proof of an impenetrable boundary. See [gVisor installation](https://gvisor.dev/docs/user_guide/install/), [Docker quick start](https://gvisor.dev/docs/user_guide/quick_start/docker/), [production guidance](https://gvisor.dev/docs/user_guide/production/), and [Docker create options](https://docs.docker.com/reference/cli/docker/container/create/). A valid configuration name alone does not prove the expected runtime binary or isolation; inspect versions, signatures, daemon config and host boundaries independently.

## AWS staging topology (owner-managed)

1. Provision a separate small dedicated Linux EC2 staging instance with a supported kernel and cgroups v2. No public IP/SSH; use an independently approved private management method. Put it in a restrictive private subnet/security group with no DB access, no access to app VPC services except the private worker protocol endpoint, no instance profile or cloud credentials and IMDS disabled entirely. Ensure disk encryption and deny worker-host egress other than the approved TLS API, time/DNS/patch infrastructure as needed; never give sandbox egress.
2. Install supported Docker and gVisor from reviewed signed distribution packages, pin reviewed versions, configure Docker runtime `runsc`, and verify gVisor's real binary/path and production flags. Keep kernel/runtime/image security patches and scanning current. Use no debug/host-network runtime flags, no insecure registry, no insecure Docker TCP socket. Configure only the local Unix Docker control socket; local access is effectively privileged and must be restricted to the trusted service UID on this dedicated instance. No student-controlled host process receives it.
3. Pre-pull an independently scanned/pinned Java 25 JDK OCI image. Choose a verified digest from the official publisher (e.g. Eclipse Temurin JDK Java 25); never paste a mutable tag into the worker environment. Confirm correct OS/architecture and Java 25 compiler/runtime, shell, `head`, `cat`, and `jar` commands. Verify the exact digest is present in `docker image inspect` repository digests, no image-declared writable volumes, no sensitive environment. Update the immutable runtime version on both backend and worker when changing image/config; test and drain old jobs before activating.
4. **Public app ingress denies every `/api/judge` and `/api/judge/*` route**. Configure a separate private HTTPS endpoint on a private IP:8443 or equivalent private load balancer/security group, accessible only from the worker. Its certificate must validate using the host's trusted CA, with a matching DNS name; no TLS bypass. Proxy only exact POST paths `/api/judge/claim`, `/api/judge/renew` and `/api/judge/result` to the app's internal backend service. Reject every other method/path; never expose the backend 8080 or PostgreSQL directly. The standard production Compose/Caddy setup intentionally provides no such ingress. If private TLS access is unavailable, leave judge disabled. Validate from a worker vantage point and prove that these routes cannot be reached from public internet, while normal Pro/Nano traffic still works.
5. Rotate a dedicated high-entropy worker bearer token (32–512 characters from the backend-approved token alphabet (generate a random base64url token)) and inject it via an owner-controlled secret facility or root-owned protected service EnvironmentFile. Do not put it into image/build arguments, command history, CI logs, source control, browser environment or student containers. Use a single process per dedicated host; explicit horizontal expansion only after load/security review.

## Configuration — no real secrets in repository

Backend (disabled by default):
- `JUDGE_ENABLED=false`
- `JUDGE_ISOLATION_VERIFIED=false`
- `JUDGE_WORKER_TOKEN`: reviewed high-entropy secret shared only with trusted worker.
- `JUDGE_RUNTIME_VERSION=java25-v1` (must match worker; update for changes)
- Only Java is enabled by the backend implementation; Python/C++ remain editor-only.

Dedicated worker environment:
- `JUDGE_API_URL=https://judge-private.example.internal:8443` (example only, replace with trusted private origin; no path or query).
- `JUDGE_WORKER_TOKEN`: same dedicated token; no reuse of app credentials.
- `JUDGE_WORKER_ID`: unique safe short identifier, e.g. `staging-judge-01`.
- `JUDGE_JAVA_IMAGE`: exact reviewed locally present `repository@sha256:<64 hex>` digest, never a tag.
- `JUDGE_RUNTIME_VERSION=java25-v1`.
- `JUDGE_WORKER_ISOLATION_VERIFIED=false` initially. Only set true after successful independent review and staging gates below.
- `JUDGE_STAGING_TESTS_ACK=true` only for owner-run synthetic checks on reviewed dedicated staging host.

Worker uses Python standard library, no network dependency install. From the repo root:

```bash
# Any dev/CI computer; pure mocked unit checks, no sandbox execution
python3 -m unittest discover -s judge -p 'test_*.py' -v

# Dedicated staging host only, with the approved image already pulled and
# JUDGE_STAGING_TESTS_ACK=true. No live API calls or student code:
python3 judge/worker.py --check
python3 judge/staging_checks.py
```

The synthetic staging script tests actual Java25 compile/run, stdin framing, compile failure, root write/access denial, no worker token/socket, no metadata network, fresh filesystem, timeout, output cap, heap pressure and cleanup. It does not certify the runtime. Review host metrics and additional stress cases separately.

Only after all gates pass and owner explicitly approves activation, set worker/backend isolation flags true, set backend enabled true, and start `python3 judge/worker.py` using a trusted service supervisor (e.g. dedicated systemd unit, unprivileged service user explicitly authorized for that host's Docker control socket, protected EnvironmentFile, restart backoff, no shared Docker workloads, read-only code). Don't expose a worker web port; it polls private HTTPS. Startup preflight checks runsc, image and leftover containers and executes an in-sandbox synthetic Java smoke test before polling. A failed check stops the worker. On interrupted workers, inspect and remove only labeled orphan judge sandboxes after confirming the process is stopped; never broadly prune unrelated containers.

## Release gates

- [ ] Independent runtime/host/network threat review, test actual gVisor versions, kernel and enabled limits; penetration/security testing appropriate for untrusted-code service, including Java subprocess/thread/file bomb resistance, CPU/memory pressure and cleanup after kill/reboot. Run synthetic script with all checks passing; verify memory/cgroup accounting independently. Review trusted image signatures/source and vulnerability scan.
- [ ] Prove sandbox access denial to host filesystem, Docker/metadata, DB, other private systems, network and credentials. Confirm no service credential can reach student processes, no production VPC path from sandbox, no cross-job data residue; rootless container user and gVisor verified. API route private-only and TLS certificate validation.
- [ ] Backend/worker end-to-end private route: claim, lease renewal, result, duplicate/stale receipt, worker termination mid-job/requeue, queue saturation, disabled gate and ordinary Pro/Nano availability while judge is down. Synthetic student accounts only. Verify accepted submission counts once in streak and private history remains isolated.
- [ ] Benchmark realistic Java problems and per-test startup overhead (including staged timeouts), queue lag, max concurrency, cost and memory. Keep capacity to one job per worker and scale only after measurement. Configure alarms for queue, failures, cleanup, host resource spikes, worker liveness and budget. Confirm backups/restore and retention/deletion of stored student source and logs.
- [ ] Kill switch: turn `JUDGE_ENABLED=false` first, stop worker supervisor, verify running sandboxes removed and no further jobs claimed. Rotate worker token if any suspicion of compromise. Keep placement/SSO deferred.
- [ ] Update roadmap with evidence and owner sign-off. Neither mocked unit tests nor a local synthetic smoke test authorizes exposing live execution. Do not merge into production branch until whole product's production gates are met.

## Scope limits

This implementation intentionally excludes Python/C++ execution, contests, plagiarism detection, AI verdicts, public custom tests, interactive problems, arbitrary file/Unicode-binary output checkers, live AWS provisioning and actual host certification. Worker output/time telemetry is bounded and intentionally honest; production memory metrics and more sophisticated semantic checkers require separate reviewed implementation.
