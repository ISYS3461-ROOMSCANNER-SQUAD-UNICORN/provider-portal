# How to Rebuild the Design Report

The report is `docs/design-report-rewrite.md`. It holds every section itself; diagrams are linked from `docs/diagrams/`, so a new PNG shows up on the next build. The cover page is `docs/report/cover.html` (RMIT logo: `docs/report/rmit-logo.png`).

Run `python3 report/build_report.py` from `docs/`. It prints twice so the contents page gets page numbers. The steps it runs:

1. Turn it into a web page, with the cover first:

   ```bash
   pandoc design-report-rewrite.md -f gfm -t html5 -s --toc --toc-depth=3 --metadata pagetitle="RoomScanner Provider Portal: Milestone 1 Design Report" --metadata toc-title="Contents" -c report/design-report-print.css --include-before-body=report/cover.html -o design-report.tmp.html
   ```

2. Print it to PDF with Chrome, then delete the web page:

   ```bash
   "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome" --headless=new --no-pdf-header-footer --print-to-pdf="$PWD/report/design-report.pdf" "file://$PWD/design-report.tmp.html" && rm design-report.tmp.html
   ```

Needs pandoc and Google Chrome. `design-report-print.css` sets A4 pages, page numbers (none on the cover), the cover layout and table styles.
