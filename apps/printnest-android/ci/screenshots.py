"""Picks the pictures for the documents out of the test results. Usage: screenshots.py RESULTS FOLDER"""
import glob, os, sys
from PIL import Image

results, folder = sys.argv[1:3]
WANTED = {
    "home": "usb-10-next-time", "preview": "usb-05-preview", "policy": "agent-01-policy", "cover": "agent-02-cover",
    "cover-step": "agent-05-place-the-cover", "scan-glass": "usb-14-scan-looked", "tools": "tools-01-all", "write": "tools-22-write",
    "photos": "light-20-photos-other", "funeral-cards": "design-08-memorials", "calendars": "design-05-calendar-styles", "home-dark": "dark-17-home-recent",
    "photos-by-hand": "light-22-photos-dragging", "files": "light-33-files-folder", "create": "light-03-create", "hidden-number": "agent-20-hidden-number", "calendar-editor": "design-06-calendar-editor",
    "card-editor": "design-09-memorial-editor", "viewer": "tools-20-viewer", "printing": "agent-04-printing", "tablet": "tablet-20-photos-other", "usb-question": "usb-02-android-asks", "usb-no-paper": "usb-07-no-paper",
    "hub": "hub-01-hub", "hub-client": "hub-06-client", "hub-papers": "hub-33-papers-page", "hub-renewals": "hub-09-renewals", "hub-register": "hub-16-book", "hub-portals": "hub-21-portals",
    "hub-notices": "hub-50-notices", "hub-widget": "hub-widget-home",
}
for name, picture in WANTED.items():
    # The newest Android version that has this picture. Those of Android 14 have the most.
    found = sorted(glob.glob(f"{results}/*/**/{picture}.png", recursive=True), key=lambda f: ("-34" not in os.path.dirname(f), f))
    if not found:
        print("missing:", picture)
        continue
    img = Image.open(found[0]).convert("RGB")
    width = 1000 if img.width > img.height else 540
    img.resize((width, img.height * width // img.width), Image.LANCZOS).save(f"{folder}/{name}.webp", quality=82, method=6)
print(sorted(os.listdir(folder)))
