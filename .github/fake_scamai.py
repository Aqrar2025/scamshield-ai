"""Stand-in for https://api.scam.ai/v1/checks, used only by the device test. It answers in the documented shape.
The real service needs a paid key, so the test never calls it and proves nothing about scam.ai's own accuracy."""
import json
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer


class H(BaseHTTPRequestHandler):
    def do_POST(self):
        body = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
        bad = "quiet-shop" in json.dumps(body)
        ok = self.path == "/v1/checks" and self.headers.get("x-api-key") == "stand-in" and self.headers.get("X-Check-Keep") == "no"
        out = {"id": "chk_test", "status": "done", "verdict": "LIKELY_SCAM" if bad else "NO_SCAM_SIGNS", "score": .91 if bad else .05, "summary": "Stand-in answer", "visited_page": bad,
               "reasons": [{"about": "link", "text": "The page copies a login form.", "from": "link_check", "code": "test", "decisive": True, "source": {"name": "Test stand-in", "url": None}}] if bad else []}
        self.send_response(200 if ok else 401)
        self.send_header("Content-Type", "application/json")
        self.end_headers()
        self.wfile.write(json.dumps(out if ok else {"success": False}).encode())

    def log_message(self, *a): ...


ThreadingHTTPServer(("127.0.0.1", 8099), H).serve_forever()
