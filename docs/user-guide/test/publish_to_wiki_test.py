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
LICENSE_REGISTRY = "license registry"
TRUSTED_LIST = "Trusted List and Block List of ThirdParty Licenses"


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
        cls.wiki_url = f"http://127.0.0.1:{server.server_port}"

    def setUp(self):
        Confluence.requests.clear()

    def publish(self, **properties):
        subprocess.run(
            [
                "./gradlew", "-p", "docs/user-guide", "publishToWiki",
                f"-PWIKI_URL={self.wiki_url}",
                f"-POCTOPUS_LICENSE_SERVICE_WIKI_PAGE_ID={PAGE_ID}",
                *(f"-P{name}={value}" for name, value in properties.items()),
            ],
            cwd=REPOSITORY,
            env={**os.environ, "WIKI_USERNAME": "ci", "WIKI_PASSWORD": "ci"},
            check=True,
        )

    def published_guide(self):
        return next(json.loads(body) for method, _, body in Confluence.requests if method == "PUT")["body"]["storage"]["value"]

    def assert_plain_text(self, guide):
        for text in (LICENSE_REGISTRY, TRUSTED_LIST):
            self.assertIn(text, guide)
            self.assertNotIn(f"{text}</a>", guide)
            # Link markup without a URL is published as literal text: "[license registry]".
            self.assertNotIn(f"[{text}]", guide)

    def test_updates_the_given_page_and_creates_none(self):
        self.publish()
        updates = [(path, json.loads(body)) for method, path, body in Confluence.requests if method == "PUT"]
        self.assertEqual([PAGE], [path for path, _ in updates])
        title = GUIDE.read_text(encoding="utf-8").splitlines()[0].removeprefix("= ")
        self.assertEqual(title, updates[0][1]["title"])
        self.assertNotIn(("POST", "/rest/api/content"), [(method, path) for method, path, _ in Confluence.requests])

    def test_keeps_the_attachments_of_the_page(self):
        self.publish()
        deleted = [path for method, path, _ in Confluence.requests if method == "DELETE"]
        self.assertEqual([f"{PAGE}/property/content-hash"], deleted)

    def test_links_the_internal_pages_the_build_names(self):
        self.publish(LICENSE_REGISTRY_URL="https://registry.invalid/browse", THIRD_PARTY_TRUSTED_LIST_WIKI_PAGE_ID="7")
        guide = self.published_guide()
        self.assertIn(f'<a href="https://registry.invalid/browse">{LICENSE_REGISTRY}</a>', guide)
        self.assertIn(f'<a href="{self.wiki_url}/pages/viewpage.action?pageId=7">{TRUSTED_LIST}</a>', guide)

    def test_keeps_plain_text_without_link_properties(self):
        self.publish()
        self.assert_plain_text(self.published_guide())

    def test_keeps_plain_text_for_blank_link_properties(self):
        self.publish(LICENSE_REGISTRY_URL="", THIRD_PARTY_TRUSTED_LIST_WIKI_PAGE_ID=" ")
        self.assert_plain_text(self.published_guide())


if __name__ == "__main__":
    unittest.main()
