"""Copy Java files without their comments:  python3 tools/strip_java_comments.py <from dir> <to dir>

Text inside "strings" and 'characters' is left alone, so a // or /* in a string is not taken for a comment.
Lines that held only a comment disappear, and runs of blank lines are squeezed to one.
"""
import os
import sys


def strip(src: str) -> str:
    out = []
    i, n = 0, len(src)
    while i < n:
        c = src[i]
        two = src[i:i + 2]
        if two == "//":
            while i < n and src[i] != "\n":
                i += 1
        elif two == "/*":
            end = src.find("*/", i + 2)
            i = n if end < 0 else end + 2
        elif c in "\"'":
            j = i + 1
            while j < n and src[j] != c:
                j += 2 if src[j] == "\\" else 1
            out.append(src[i:j + 1])
            i = j + 1
        else:
            out.append(c)
            i += 1
    lines = [line.rstrip() for line in "".join(out).split("\n")]
    kept = []
    for line in lines:
        if line == "" and (not kept or kept[-1] == ""):
            continue
        kept.append(line)
    # No blank line straight after an opening brace or straight before a closing one.
    tidy = []
    for k, line in enumerate(kept):
        if line == "" and tidy and tidy[-1].endswith("{"):
            continue
        if line == "" and k + 1 < len(kept) and kept[k + 1].strip().startswith("}"):
            continue
        tidy.append(line)
    return "\n".join(tidy).strip("\n") + "\n"


def main() -> None:
    source, target = sys.argv[1], sys.argv[2]
    for folder, _, files in os.walk(source):
        for name in files:
            if not name.endswith(".java"):
                continue
            path = os.path.join(folder, name)
            dest = os.path.join(target, os.path.relpath(path, source))
            os.makedirs(os.path.dirname(dest), exist_ok=True)
            with open(path, encoding="utf-8") as f:
                text = strip(f.read())
            with open(dest, "w", encoding="utf-8") as f:
                f.write(text)
            print(dest)


if __name__ == "__main__":
    main()
