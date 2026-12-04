"""Build the Milestone 1 submission folder and its zip from the repo.

Run from the repo root:  python3 submission/build_submission.py
Needs pandoc, Google Chrome and the GitHub CLI (gh). Rebuild the report first
(docs/report/build_report.py) if any report file changed.
"""
import csv
import json
import shutil
import subprocess
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DOCS = ROOT / "docs"
OUT = ROOT / "submission" / "milestone-1"
CONTRACT_REPO = ROOT.parent / "api-contracts" / "api-contract"
CSS = DOCS / "report" / "design-report-print.css"
DOC_CSS = ROOT / "submission" / "doc-print.css"  # no page break before every section
CHROME = "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"

DIAGRAMS = {
    "01-system-context.png": "system-context",
    "02-backend-container.png": "backend-container",
    "03-frontend-container.png": "frontend-container",
    "04-backend-component-booking.png": "backend-component-booking",
    "05-backend-component-payment.png": "backend-component-payment",
    "06-frontend-component-bookings.png": "frontend-component-bookings",
    "07-frontend-component-property.png": "frontend-component-property",
    "08-backend-module-dependencies.png": "backend-module-dependencies",
}


def md_to_pdf(src: Path, dest: Path, title: str) -> None:
    """Markdown to PDF with the report's print style (no cover, no contents)."""
    tmp = src.parent / (src.stem + ".tmp.html")
    subprocess.run(["pandoc", str(src), "-f", "gfm", "-t", "html5", "-s",
                    "--metadata", f"pagetitle={title}", "-c", str(CSS), "-c", str(DOC_CSS), "-o", str(tmp)],
                   check=True, cwd=src.parent)
    subprocess.run([CHROME, "--headless=new", "--no-pdf-header-footer",
                    f"--print-to-pdf={dest}", f"file://{tmp}"], check=True, capture_output=True)
    tmp.unlink()


def export_tasks(dest: Path) -> None:
    """Every GitHub ticket with its owner, state and dates (TW task records)."""
    fields = "number,title,state,assignees,labels,createdAt,closedAt,url"
    issues = json.loads(subprocess.run(
        ["gh", "issue", "list", "--state", "all", "--limit", "500", "--json", fields],
        check=True, capture_output=True, text=True, cwd=ROOT).stdout)
    with dest.open("w", newline="") as f:
        w = csv.writer(f)
        w.writerow(["number", "title", "state", "assignees", "labels", "created", "closed", "url"])
        for i in sorted(issues, key=lambda i: i["number"]):
            w.writerow([i["number"], i["title"], i["state"],
                        " ".join(a["login"] for a in i["assignees"]),
                        " ".join(l["name"] for l in i["labels"]),
                        i["createdAt"][:10], (i["closedAt"] or "")[:10], i["url"]])


def main() -> None:
    shutil.rmtree(OUT, ignore_errors=True)
    for d in ["02-data-model", "03-diagrams", "04-api-contract", "05-teamwork", "06-decisions"]:
        (OUT / d).mkdir(parents=True)

    shutil.copy(DOCS / "report" / "design-report.pdf", OUT / "01-design-report.pdf")

    shutil.copy(DOCS / "diagrams" / "entities-erd.drawio.png", OUT / "02-data-model" / "pp-er-diagram.png")
    shutil.copy(DOCS / "diagrams" / "squad-data-model.drawio.png", OUT / "02-data-model" / "squad-data-model.png")
    md_to_pdf(DOCS / "entities-rationale.md", OUT / "02-data-model" / "data-model-explained.pdf",
              "Provider Portal data model explained")

    for name, stem in DIAGRAMS.items():
        shutil.copy(DOCS / "diagrams" / f"{stem}.drawio.png", OUT / "03-diagrams" / name)

    # The published contract is what is on the api-contract main branch, not a local draft.
    subprocess.run(["git", "fetch", "-q", "origin"], check=True, cwd=CONTRACT_REPO)
    contract = DOCS / "api-contract.tmp.md"
    contract.write_text(subprocess.run(["git", "show", "origin/main:README.md"], check=True,
                                       capture_output=True, text=True, cwd=CONTRACT_REPO).stdout)
    md_to_pdf(contract, OUT / "04-api-contract" / "api-contract.pdf", "RoomScanner API contract")
    contract.unlink()

    team = DOCS / "teamwork"
    shutil.copy(team / "squad2_team3_projectcharter.docx", OUT / "05-teamwork" / "project-charter.docx")
    shutil.copy(team / "squad2_team3_contribution.xlsx", OUT / "05-teamwork" / "contribution-tasks.xlsx")
    md_to_pdf(team / "m1-contribution-declaration.md", OUT / "05-teamwork" / "contribution-declaration.pdf",
              "Milestone 1 contribution declaration")
    md_to_pdf(team / "sprint-1-review.md", OUT / "05-teamwork" / "sprint-1-review.pdf",
              "Sprint 1 review and retrospective")
    minutes = team / "minutes"
    if minutes.is_dir():
        shutil.copytree(minutes, OUT / "05-teamwork" / "stand-up-minutes")
    export_tasks(OUT / "05-teamwork" / "github-task-records.csv")

    md_to_pdf(DOCS / "decisions.md", OUT / "06-decisions" / "decisions.pdf", "Provider Portal decisions")

    shutil.copy(ROOT / "submission" / "README.md", OUT / "README.md")
    zip_path = shutil.make_archive(str(ROOT / "submission" / "squad2_team3_milestone1"), "zip",
                                   OUT.parent, OUT.name)
    print("built", OUT.relative_to(ROOT), "and", Path(zip_path).name)


if __name__ == "__main__":
    main()
