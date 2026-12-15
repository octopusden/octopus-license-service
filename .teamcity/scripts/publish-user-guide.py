"""
Points a Confluence page at the user guide of a released version.

The page holds one Markdown Renderer macro (octopus-confluence-markdown-renderer-plugin) whose Plain
URL reads docs/user-guide.md at the release tag on GitHub, so the page shows what production runs,
not what main says. Confluence renders the Markdown when the page is viewed; this script only moves
the tag.

A failure warns and exits 0: the deploy has already happened, and a stale wiki page must not turn
it red.

Environment: WIKI_URL, WIKI_PAGE_ID, VERSION, and either WIKI_TOKEN or WIKI_USER with WIKI_PASSWORD.
"""

import base64
import html
import json
import os
import sys
import urllib.request

RAW_URL = "https://raw.githubusercontent.com/octopusden/octopus-license-service/v{version}/docs/user-guide.md"
SOURCE_NAME = "Plain URL"


def warn(message):
    print(f"##teamcity[message text='{teamcity_escape(message)}' status='WARNING']")


def teamcity_escape(text):
    for raw, escaped in (("|", "||"), ("'", "|'"), ("\n", "|n"), ("\r", "|r"), ("[", "|["), ("]", "|]")):
        text = text.replace(raw, escaped)
    return text


def authorization():
    token = os.environ.get("WIKI_TOKEN", "")
    if token:
        return f"Bearer {token}"
    credentials = f"{os.environ['WIKI_USER']}:{os.environ['WIKI_PASSWORD']}"
    return "Basic " + base64.b64encode(credentials.encode("utf-8")).decode("ascii")


def call(method, url, payload=None):
    request = urllib.request.Request(
        url,
        data=json.dumps(payload).encode("utf-8") if payload is not None else None,
        method=method,
        headers={"Accept": "application/json", "Content-Type": "application/json", "Authorization": authorization()},
    )
    with urllib.request.urlopen(request, timeout=60) as response:
        return json.load(response)


def body(version):
    markdown_url = RAW_URL.format(version=version)
    return (
        f"<p>Rendered from <a href=\"{html.escape(markdown_url)}\">docs/user-guide.md</a> "
        f"of license service {html.escape(version)}, the version deployed to production.</p>"
        '<ac:structured-macro ac:name="mdrenderer-macro" ac:schema-version="1">'
        f'<ac:parameter ac:name="sourceName">{SOURCE_NAME}</ac:parameter>'
        f'<ac:parameter ac:name="plainUrl">{html.escape(markdown_url)}</ac:parameter>'
        "</ac:structured-macro>"
    )


def publish():
    version = os.environ["VERSION"]
    page_url = f"{os.environ['WIKI_URL'].rstrip('/')}/rest/api/content/{os.environ['WIKI_PAGE_ID']}"
    page = call("GET", f"{page_url}?expand=version")
    call(
        "PUT",
        page_url,
        {
            "id": page["id"],
            "type": page["type"],
            "title": page["title"],
            "version": {"number": page["version"]["number"] + 1, "message": f"License service {version}"},
            "body": {"storage": {"value": body(version), "representation": "storage"}},
        },
    )
    print(f"User guide page {page['id']} now shows license service {version}")


def main():
    if not os.environ.get("WIKI_PAGE_ID"):
        warn("User guide not published: WIKI_PAGE_ID is not set")
        return
    try:
        publish()
    except Exception as e:  # noqa: BLE001 - any failure is a warning, see the module docstring
        warn(f"User guide not published: {e}")


if __name__ == "__main__":
    main()
    sys.exit(0)
