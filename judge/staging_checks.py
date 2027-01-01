"""Owner-run synthetic staging checks; no API calls and no student code.

Run on a dedicated, reviewed judge host only. These checks are not certification.
"""
import os
import sys
import worker


def execute(engine, source, *, stdin=b"", memory=256, time_ms=5000):
    compiled = engine.compile(source.encode("utf-8"), lambda: False)
    if compiled.status != "OK":
        raise RuntimeError("unexpected synthetic compile failure")
    return engine.execute(compiled.stdout, stdin, memory, time_ms, lambda: False)


def main():
    if os.environ.get("JUDGE_STAGING_TESTS_ACK") != "true":
        print("Set JUDGE_STAGING_TESTS_ACK=true only on a dedicated, reviewed judge host.", file=sys.stderr)
        return 1
    try:
        engine = worker.Engine(os.environ["JUDGE_JAVA_IMAGE"])
        engine.preflight()
        engine.smoke()
        print("PASS: isolated Java 25 compiler and runtime")
        result = execute(engine, """
            import java.util.*;
            public class Main {
              public static void main(String[] a) {
                Scanner s=new Scanner(System.in);
                System.out.println(s.nextInt()+s.nextInt());
              }
            }
        """, stdin=b"4 6\n")
        if result.status != "OK" or result.stdout.strip() != b"10":
            raise RuntimeError("stdin framing or stdout mismatch")
        print("PASS: compiled Java artifact and standard input framing")
        compiled = engine.compile(b"not valid Java", lambda: False)
        if compiled.status != "RUNTIME_ERROR":
            raise RuntimeError("compilation error not detected")
        print("PASS: compiler error")
        result = execute(engine, """
            import java.nio.file.*;
            import java.net.*;
            public class Main {
              public static void main(String[] args) throws Exception {
                if(System.getenv("JUDGE_WORKER_TOKEN")!=null) throw new Exception("token exposed");
                if(Files.exists(Path.of("/var/run/docker.sock"))) throw new Exception("socket exposed");
                try { Files.writeString(Path.of("/nano-root-check"),"x"); throw new Exception("root writable"); }
                catch(java.io.IOException expected) {}
                for(var n:java.util.Collections.list(NetworkInterface.getNetworkInterfaces()))
                  if(!n.isLoopback()&&n.isUp()) throw new Exception("unexpected network interface");
                try(var socket=new Socket()) {
                  try { socket.connect(new InetSocketAddress("169.254.169.254",80),250);
                        throw new Exception("metadata reachable"); }
                  catch(java.io.IOException expected) {}
                }
                Files.writeString(Path.of("/tmp/nano-test-marker"),"isolated");
                System.out.print("isolated");
              }
            }
        """)
        if result.status != "OK" or result.stdout != b"isolated":
            raise RuntimeError("sandbox isolation smoke test failed")
        result = execute(engine, """
            import java.nio.file.*;
            public class Main {
              public static void main(String[] args) {
                System.out.print(Files.exists(Path.of("/tmp/nano-test-marker"))?"leak":"fresh");
              }
            }
        """)
        if result.status != "OK" or result.stdout != b"fresh":
            raise RuntimeError("sandbox state leaked")
        print("PASS: read-only root, no worker token/socket, no metadata route, fresh filesystem")
        result = execute(engine, "public class Main { public static void main(String[] a) { while(true) {} } }",
                         time_ms=3000)
        if result.status != "TIME_LIMIT_EXCEEDED":
            raise RuntimeError("timeout not enforced")
        print("PASS: bounded wall-clock execution")
        result = execute(engine, """
            public class Main { public static void main(String[] a) {
                for(int i=0;i<1000000;i++) System.out.print("0123456789012345678901234567890123456789");
            }}
        """)
        if result.status != "OUTPUT_LIMIT_EXCEEDED":
            raise RuntimeError("output limit not enforced")
        print("PASS: bounded stdout and sandbox cleanup")
        result = execute(engine, """
            import java.util.*;
            public class Main { public static void main(String[] a) {
              List<byte[]> blocks=new ArrayList<>();
              while(true) blocks.add(new byte[1024*1024]);
            }}
        """, memory=256)
        if result.status not in {"RUNTIME_ERROR", "MEMORY_LIMIT_EXCEEDED"}:
            raise RuntimeError("memory pressure did not terminate")
        print("PASS: bounded heap/memory pressure (verify host-level cgroup metrics separately)")
        engine.preflight()
        print("PASS: no leftover containers; independent host security review still required")
        return 0
    except (KeyError, ValueError, RuntimeError):
        print("Staging checks FAILED. Keep both application and worker isolation flags disabled.", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
