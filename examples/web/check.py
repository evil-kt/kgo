"""Exercise the same HTTP contract on Gin and Fiber. Requires only Python 3 and a built kgo."""
import argparse
from concurrent.futures import ThreadPoolExecutor
from http.client import HTTPConnection
import json
import os
from pathlib import Path
import socket
import subprocess
import tempfile
import time


HERE = Path(__file__).resolve().parent
KGO = HERE.parents[1] / "kgo"


def check(port):
    def send(method, path, body=None):
        if body is not None and not isinstance(body, bytes):
            body = json.dumps(body, ensure_ascii=False).encode()
        conn = HTTPConnection("127.0.0.1", port, timeout=8)
        try:
            conn.request(method, path, body, {"Content-Type": "application/json"})
            response = conn.getresponse()
            raw = response.read()
            content_type = response.getheader("Content-Type", "")
            if path == "/":
                assert content_type.startswith("text/html") and "日和咖啡" in raw.decode()
                return response.status, None
            assert "application/json" in content_type, (path, response.status, raw[:100])
            assert response.getheader("Cache-Control") == "no-store"
            return response.status, json.loads(raw)
        finally:
            conn.close()

    def expect(status, method, path, body=None):
        code, data = send(method, path, body)
        assert code == status, (method, path, status, code, data)
        return data

    path = "/v1/orders"
    expect(200, "GET", "/")
    menu = expect(200, "GET", "/v1/menu")
    prices = {drink["sku"]: drink["cents"] for drink in menu}
    assert len(prices) == 6 and prices["tea"] == 350 and prices["coffee"] == 450
    assert expect(200, "GET", path) == []
    items = [{"sku": "tea", "quantity": 2}, {"sku": "coffee", "quantity": 1}]
    # A client-provided total must never override the price on the server.
    order = {"name": "  小夏  ", "items": items, "total": 1}
    ticket = expect(201, "POST", path, order)
    assert ticket == {"id": 1, "name": "小夏", "items": items, "status": "waiting", "total": 1150}, ticket
    assert expect(200, "GET", path) == [ticket]
    one = path + "/1"
    expect(409, "PATCH", one, {"status": "ready"})
    expect(422, "PATCH", one, {"status": "cancelled"})
    expect(400, "PATCH", one, b"{")
    expect(400, "DELETE", path + "/abc")
    expect(400, "POST", path, b"{")
    for payload in [
        {}, {"items": [None]}, {"items": items * 2},
        {"items": [{"sku": "none", "quantity": 1}]},
        {"items": [{"sku": "tea", "quantity": 0}]},
        {"items": [{"sku": "tea", "quantity": 100}]},
        {"name": "a" * 21, "items": items},
    ]:
        expect(422, "POST", path, payload)
    assert expect(200, "GET", path) == [ticket]
    assert expect(200, "PATCH", one, {"status": "making"})["status"] == "making"
    expect(409, "DELETE", one)
    for status in ("ready", "done"):
        assert expect(200, "PATCH", one, {"status": status})["status"] == status
    expect(404, "PATCH", one, {"status": "done"})
    assert expect(200, "GET", path) == []
    second = expect(201, "POST", path, order)
    assert second["id"] == 2
    assert expect(200, "DELETE", path + "/2")["status"] == "cancelled"
    assert expect(200, "GET", path) == []
    print("PASS menu, JSON validation, prices, transitions, pickup and cancellation", flush=True)

    def create(i):
        return expect(201, "POST", path, {"name": str(i), "items": [{"sku": "tea", "quantity": i + 1}]})

    with ThreadPoolExecutor(max_workers=8) as pool:
        created = list(pool.map(create, range(32)))
        assert len({t["id"] for t in created}) == 32
        for i, t in enumerate(created):
            assert t["name"] == str(i) and t["total"] == (i + 1) * 350
        assert expect(200, "GET", path) == sorted(created, key=lambda t: t["id"])
        target = path + "/" + str(created[0]["id"])
        results = list(pool.map(lambda _: send("PATCH", target, {"status": "making"})[0], range(16)))
        assert sorted(results) == [200] + [409] * 15, results
        snapshot = expect(200, "GET", path)
        assert len(snapshot) == 32 and sum(t["status"] == "making" for t in snapshot) == 1
        # Read and write the queue simultaneously. JSON must always see a coherent snapshot.
        def traffic(i):
            if i % 2:
                return create(i)
            view = expect(200, "GET", path)
            assert len(view) == len({t["id"] for t in view})
            assert all(t["total"] == t["items"][0]["quantity"] * 350 for t in view)
        list(pool.map(traffic, range(32)))
        assert len(expect(200, "GET", path)) == 48
        list(pool.map(create, range(52)))
        full = expect(200, "GET", path)
        assert len(full) == 100 and len({t["id"] for t in full}) == 100
        assert expect(409, "POST", path, order) == {"error": "queue_full"}
        expect(200, "DELETE", path + "/" + str(full[-1]["id"]))
        assert expect(201, "POST", path, order)["id"] > full[-1]["id"]
    print("PASS concurrent orders, one winner among 16 updates, simultaneous snapshots", flush=True)
    print("PASS queue capacity and recovery after cancellation", flush=True)


def serve(binary):
    with socket.socket() as s:
        s.bind(("127.0.0.1", 0))
        port = s.getsockname()[1]
    with tempfile.TemporaryFile() as log:
        proc = subprocess.Popen([binary], stdout=log, stderr=log,
                                env=dict(os.environ, PORT=str(port), GORACE="halt_on_error=1"))
        try:
            for _ in range(100):
                if proc.poll() is not None:
                    raise RuntimeError("Web server exited early")
                try:
                    with socket.create_connection(("127.0.0.1", port), timeout=0.1):
                        break
                except OSError:
                    time.sleep(0.05)
            else:
                raise TimeoutError("Web server did not start")
            check(port)
        finally:
            if proc.poll() is None:
                proc.terminate()
                try:
                    proc.wait(timeout=5)
                except subprocess.TimeoutExpired:
                    proc.kill()
                    proc.wait()
            log.seek(0)
            output = log.read()
            if b"WARNING: DATA RACE" in output or proc.returncode > 0:
                raise RuntimeError(output.decode(errors="replace"))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--race", action="store_true", help="build with the Go race detector")
    options = parser.parse_args()
    with tempfile.TemporaryDirectory(prefix="kgo-web-") as tmp:
        for framework in ("gin", "fiber"):
            print("Checking", framework, flush=True)
            binary = Path(tmp) / framework
            flags = ["-race"] if options.race else []
            subprocess.run([KGO, "-C", HERE / framework, "build", *flags, "-o", binary, "."], check=True)
            serve(binary)
