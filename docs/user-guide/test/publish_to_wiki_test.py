"""Runs publishToWiki against a local stand-in for Confluence: python3 docs/user-guide/test/publish_to_wiki_test.py"""

import json
import os
import subprocess
import threading
import unittest
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

REPOSITORY = Path(__file__).resolve().parents[3]
GUIDE = REPOSITORY / "docs/user-guide/src/license-service-user-guide.adoc"
PAGE_ID = "42"
PAGE = f"/rest/api/content/{PAGE_ID}"


class Confluence(BaseHTTPRequestHandler):
    """Holds one page, which has an attachment the guide doesn't know."""

    requests = []

    def answer(self):
        body = self.read_body().decode()
        path = self.path.split("?")[0]
        self.requests.append((self.command, path, body))
        status, response = 200, {}
        if self.command == "GET" and "/property/" in path:
            status = 404
        elif path.endswith("/child/attachment"):
            attachment = {"id": "att1", "title": "mine.png", "version": {"number": 1}, "_links": {"download": "/mine.png"}}
            response = {"results": [attachment], "size": 1}
        elif path.endswith("/label"):
            response = {"results": [], "size": 0}
        elif path == PAGE:
            response = {"id": PAGE_ID, "title": "Old title", "version": {"number": 3}, "body": {"storage": {"value": "old"}}}
        elif path == "/rest/api/content":
            response = {"id": "43", "results": [], "size": 0}
        content = json.dumps(response).encode()
        self.send_response(status)
        self.send_header("Content-Length", str(len(content)))
        self.end_headers()
        self.wfile.write(content)

    def read_body(self):
        if self.headers.get("Transfer-Encoding") != "chunked":
            return self.rfile.read(int(self.headers.get("Content-Length") or 0))
        body = b""
        while size := int(self.rfile.readline(), 16):
            body += self.rfile.read(size)
            self.rfile.readline()
        self.rfile.readline()
        return body

    do_GET = do_PUT = do_POST = do_DELETE = answer

    def log_message(self, *args):
        pass


class PublishToWikiTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        server = ThreadingHTTPServer(("127.0.0.1", 0), Confluence)
        threading.Thread(target=server.serve_forever, daemon=True).start()
        cls.addClassCleanup(server.server_close)
        cls.addClassCleanup(server.shutdown)
        subprocess.run(
            [
                "./gradlew", "-p", "docs/user-guide", "publishToWiki",
                f"-PWIKI_URL=http://127.0.0.1:{server.server_port}",
                f"-POCTOPUS_LICENSE_SERVICE_WIKI_PAGE_ID={PAGE_ID}",
            ],
            cwd=REPOSITORY,
            env={**os.environ, "WIKI_USERNAME": "ci", "WIKI_PASSWORD": "ci"},
            check=True,
        )

    def test_updates_the_given_page_and_creates_none(self):
        updates = [(path, json.loads(body)) for method, path, body in Confluence.requests if method == "PUT"]
        self.assertEqual([PAGE], [path for path, _ in updates])
        title = GUIDE.read_text(encoding="utf-8").splitlines()[0].removeprefix("= ")
        self.assertEqual(title, updates[0][1]["title"])
        self.assertNotIn(("POST", "/rest/api/content"), [(method, path) for method, path, _ in Confluence.requests])

    def test_keeps_the_attachments_of_the_page(self):
        deleted = [path for method, path, _ in Confluence.requests if method == "DELETE"]
        self.assertEqual([f"{PAGE}/property/content-hash"], deleted)


if __name__ == "__main__":
    unittest.main()
