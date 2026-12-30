"""Read-only analysis of the uncommitted working tree.

Categorises the 266 deleted tracked files and the untracked/ignored sets without
touching Git state. Output is Markdown to stdout.
"""
import hashlib
import os
import subprocess
from collections import Counter, defaultdict
from pathlib import Path

ROOT = Path(".")


def git(*args: str) -> str:
    return subprocess.run(["git", *args], capture_output=True, text=True, check=True).stdout


def sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


deleted = [p for p in git("ls-files", "-d").splitlines() if p.strip()]
modified = [p for p in git("diff", "--name-only").splitlines() if p.strip()]
staged = [p for p in git("diff", "--cached", "--name-only").splitlines() if p.strip()]
untracked = [p for p in git("ls-files", "--others", "--exclude-standard").splitlines() if p.strip()]

# Index every file currently on disk that a deletion could have been replaced by.
current: dict[str, list[tuple[str, str]]] = defaultdict(list)
for dirpath, dirnames, filenames in os.walk("."):
    dirnames[:] = [d for d in dirnames if d not in {".git", "node_modules", "venv", ".next", "build", ".gradle", ".freebuff"}]
    for name in filenames:
        p = Path(dirpath, name)
        try:
            raw = p.read_bytes()
        except OSError:
            continue
        rel = str(p).replace("\\", "/").lstrip("./")
        current[name].append((rel, sha256(raw)))

HEAD = git("rev-parse", "HEAD").strip()

rows = []
for path in deleted:
    head_bytes = subprocess.run(["git", "show", f"{HEAD}:{path}"], capture_output=True).stdout
    h = sha256(head_bytes) if head_bytes else ""
    name = Path(path).name
    same_name = [p for p, _ in current.get(name, [])]
    identical = [p for p, digest in current.get(name, []) if digest == h]
    anywhere = [p for files in current.values() for p, digest in files if digest == h and p != path]
    if identical:
        verdict = "RELOCATED_IDENTICAL"
    elif same_name:
        verdict = "RELOCATED_SIMILAR_NAME"
    elif anywhere:
        verdict = "CONTENT_EXISTS_ELSEWHERE"
    else:
        verdict = "ONLY_IN_GIT_HISTORY"
    rows.append((path, verdict, identical[0] if identical else (same_name[0] if same_name else "")))

print("# Deletion analysis\n")
print(f"Deleted: {len(deleted)} · Modified: {len(modified)} · Staged additions: {len(staged)} · Untracked: {len(untracked)}\n")

print("## Verdict counts\n")
for verdict, count in Counter(r[1] for r in rows).most_common():
    print(f"- {verdict}: {count}")

print("\n## By directory and verdict\n")
table = Counter((r[0].split("/")[0] if "/" in r[0] else "<root>", r[1]) for r in rows)
for (top, verdict), count in sorted(table.items()):
    print(f"- `{top}` — {verdict}: {count}")

print("\n## Files that exist nowhere else on disk (would need restore)\n")
only = [r for r in rows if r[1] == "ONLY_IN_GIT_HISTORY"]
if only:
    for path, _, _ in only:
        print(f"- `{path}`")
else:
    print("None — every deleted file's content still exists at another path or is archived.")

print("\n## Relocated files (deleted path → current path)\n")
for path, verdict, match in rows:
    if verdict.startswith("RELOCATED"):
        print(f"- `{path}` → `{match}`")

print("\n## All deletions by top-level directory\n")
for top, count in Counter(p.split("/")[0] if "/" in p else "<root>" for p in deleted).most_common():
    print(f"- `{top}`: {count}")

print("\n## Untracked files\n")
for p in untracked:
    size = (ROOT / p).stat().st_size if (ROOT / p).exists() else 0
    print(f"- `{p}` ({size:,} bytes)")

print("\n## Modified files\n")
for p in modified:
    print(f"- `{p}`")

print("\n## Staged additions\n")
for p in staged:
    print(f"- `{p}`")
