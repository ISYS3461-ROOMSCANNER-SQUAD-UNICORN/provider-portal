# How to Rebuild the Design Report

The report is `docs/design-report-draft.md`. Its section 3 (tables), 5 (walk-throughs) and 6 (qualities) are copies of the files in `docs/report/`. Diagrams are linked from `docs/diagrams/`, so a new PNG shows up on the next build.

Run these from the repo root after any section file changes:

1. Copy the latest section files into the report:

   ```bash
   python3 docs/report/refresh_report.py .
   ```

2. Turn it into a web page:

   ```bash
   cd docs && pandoc design-report-draft.md -f gfm -t html5 -s --toc --toc-depth=3 --metadata pagetitle="RoomScanner Provider Portal: Milestone 1 Design Report" --metadata toc-title="Contents" -c report/design-report-print.css -o design-report.tmp.html
   ```

3. Print it to PDF with Chrome, then delete the web page:

   ```bash
   "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome" --headless=new --no-pdf-header-footer --print-to-pdf="$PWD/report/design-report.pdf" "file://$PWD/design-report.tmp.html" && rm design-report.tmp.html
   ```

Needs pandoc and Google Chrome. `design-report-print.css` sets A4 pages, page numbers and table styles.
