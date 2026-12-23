"""Picks the pictures for the documents out of the test results. Usage: screenshots.py RESULTS FOLDER"""
import glob, os, sys
from PIL import Image

results, folder = sys.argv[1:3]
WANTED = {
    "home": "usb-10-next-time", "usb-plugged-in": "usb-01-home-plugged-in", "usb-question": "usb-02-android-asks", "usb-help": "usb-11-help", "usb-no-paper": "usb-07-no-paper", "preview": "usb-05-preview",
    "photos": "light-20-photos", "photos-other": "light-20-photos-other", "photos-by-hand": "light-23-photo-tools", "photos-moving": "light-22-photos-dragging", "photos-spaces": "light-21-photos-spaces",
    "crop": "light-24-crop", "filters": "light-25-filters", "words": "light-28-words", "files": "light-33-files-folder", "home-files": "light-34-home-files", "downloads": "30-android-downloads",
    "create": "light-03-create", "calendar": "light-05-make-calendar", "home-dark": "dark-17-home-recent", "tablet": "tablet-20-photos-other", "system-dialog": "system-dialog",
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
