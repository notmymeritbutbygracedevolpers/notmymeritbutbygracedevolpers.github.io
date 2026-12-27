"""
Looks into the finished APK for parts that are only made by their names. The build cannot see that they are needed, and may throw
their constructors away. Then the app closes, or something does not work, in the finished app and nowhere else. Usage: parts_check.py APK
"""
import sys
import dex

GOOGLE = "com.google.firebase.components:"
KIND = "com.google.firebase.components.ComponentRegistrar"  # Only says of what kind the part in front of the colon is.
# Found by their class inside a library, with what each constructor takes.
PDF = "Lcom/tom_roush/pdfbox/pdmodel/encryption/"
INSIDE = {f"{PDF}StandardSecurityHandler;": ("", f"{PDF}StandardProtectionPolicy;")}

constructors = {name: {m[6:] for m in methods if m.startswith("<init>")} for name, _, methods in dex.classes(sys.argv[1])}
wrong, seen = [], 0
for text in set(dex.manifest_texts(sys.argv[1])) - {KIND}:
    name = f"L{text.removeprefix(GOOGLE).replace('.', '/')};"
    if name in constructors:
        seen += 1
        if "()" not in constructors[name]:
            wrong.append(f"{name} cannot be made, its constructor is gone")
    elif text.startswith(GOOGLE):
        wrong.append(f"{name} is gone")
for name, needs in INSIDE.items():
    seen += 1
    for need in needs:
        if f"({need})" not in constructors.get(name, ()):
            wrong.append(f"{name} has no constructor for ({need})")
print(f"{seen} parts are made by their names")
if seen < 10:
    wrong.append("The manifest was not understood")
if wrong:
    raise SystemExit("PARTS CHECK FAILED\n" + "\n".join(sorted(wrong)))
print("PARTS CHECK PASSED")
