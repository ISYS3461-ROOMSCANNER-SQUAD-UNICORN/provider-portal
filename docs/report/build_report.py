"""Build docs/report/design-report.pdf from docs/design-report-rewrite.md.

Two passes: Chrome cannot print page numbers into a table of contents, so the
first print finds the page of every heading (pdftotext), and the second print
writes those numbers into the contents page. Needs pandoc, pdftotext, Chrome.
Run from docs/:  python3 report/build_report.py
"""
import html
import re
import subprocess
from pathlib import Path

DOCS = Path(__file__).resolve().parent.parent
SRC = DOCS / "design-report-rewrite.md"
TMP = DOCS / "design-report.tmp.html"
PDF = DOCS / "report" / "design-report.pdf"
CHROME = "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"


def pandoc() -> str:
    subprocess.run([
        "pandoc", str(SRC), "-f", "gfm", "-t", "html5", "-s", "--toc", "--toc-depth=3",
        "--metadata", "pagetitle=RoomScanner Provider Portal: Milestone 1 Design Report",
        "--metadata", "toc-title=Contents",
        "-c", "report/design-report-print.css",
        "--include-before-body=report/cover.html", "-o", str(TMP),
    ], check=True, cwd=DOCS)
    return TMP.read_text()


def print_pdf(page: str) -> list[str]:
    TMP.write_text(page)
    subprocess.run([CHROME, "--headless=new", "--no-pdf-header-footer",
                    f"--print-to-pdf={PDF}", f"file://{TMP}"],
                   check=True, capture_output=True)
    text = subprocess.run(["pdftotext", "-layout", str(PDF), "-"],
                          check=True, capture_output=True, text=True).stdout
    return text.split("\f")


def norm(s: str) -> str:
    return re.sub(r"\s+", " ", s).strip().lower()


def add_page_slots(page: str) -> tuple[str, list[str]]:
    """Wrap each contents entry so CSS can draw dot leaders, and add an empty page slot."""
    titles = []

    def repl(m):
        titles.append(html.unescape(re.sub(r"<[^>]+>", "", m.group(3))))
        return (f'<a href="{m.group(1)}" id="{m.group(2)}"><span class="toc-t">{m.group(3)}</span>'
                f'<span class="toc-p">{{PG{len(titles) - 1}}}</span></a>')

    nav_start = page.index('<nav id="TOC"')
    nav_end = page.index("</nav>", nav_start)
    nav = re.sub(r'<a href="([^"]+)"\s+id="([^"]+)">(.*?)</a>', repl, page[nav_start:nav_end], flags=re.S)
    return page[:nav_start] + nav + page[nav_end:], titles


def find_pages(pages: list[str], titles: list[str]) -> list[str]:
    """Page of each heading: first page, after the contents, with a line starting with its title."""
    body_start = next(i for i, p in enumerate(pages) if norm(titles[0]) in [norm(l) for l in p.splitlines()] and i > 1)
    found, cur = [], body_start
    for t in titles:
        key = norm(t)[:40]
        for i in range(cur, len(pages)):
            if any(norm(l).startswith(key) for l in pages[i].splitlines()):
                cur = i
                break
        found.append(str(cur + 1))
    return found


def main():
    page, titles = add_page_slots(pandoc())
    blank = page
    for i in range(len(titles)):
        blank = blank.replace(f"{{PG{i}}}", "00")  # same width as the real numbers
    numbers = find_pages(print_pdf(blank), titles)
    for i, n in enumerate(numbers):
        page = page.replace(f"{{PG{i}}}", n)
    pages = print_pdf(page)
    TMP.unlink()
    print(f"{PDF.name}: {len(pages) - 1} pages, {len(titles)} contents entries")


if __name__ == "__main__":
    main()
