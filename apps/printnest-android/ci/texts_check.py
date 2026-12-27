"""Finds texts that would say "1 pages". A module with a text for many needs one for a single thing as well. Run it in the folder of the project."""
import glob, re, sys, xml.etree.ElementTree as tree

ONE = {"pages": "page", "sheets": "sheet", "photos": "photo", "files": "file", "months": "month", "copies": "copy", "printers": "printer", "folders": "folder", "contacts": "contact", "jobs": "job", "days": "day", "covers": "cover"}
# These are never shown for one: the field is hidden for a single page, and a poster starts with two sheets.
NEVER_ONE = {"preview_document_has_pages", "preview_there_only_pages", "preview_x_sheets"}

files = [f for f in glob.glob("**/src/main/res/values/strings.xml", recursive=True) if "/build/" not in f]
texts, wrong = 0, []
for file in files:
    named = {s.get("name"): "".join(s.itertext()) for s in tree.parse(file).getroot().iter("string")}
    texts += len(named)
    for name, text in named.items():
        for many in re.findall(r"%(?:\d\$)?d ([a-z]+)", text):
            if many in ONE and name not in NEVER_ONE and not any(re.search(rf"(^|\D)1 {ONE[many]}\b", other) for other in named.values()):
                wrong.append(f"{file}: {name} has no text for 1 {ONE[many]}")
print("\n".join(wrong) or f"TEXT CHECK PASSED: {texts} texts in {len(files)} files")
sys.exit(bool(wrong) or not files)
