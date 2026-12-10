import json, os, sys, urllib.request

OUT = "app/src/main/assets/fonts"
os.makedirs(OUT, exist_ok=True)
token = os.environ.get("GH_TOKEN", "")


def get(url, binary=False):
    req = urllib.request.Request(url, headers={"User-Agent": "rin-golos", "Authorization": f"Bearer {token}"} if token else {"User-Agent": "rin-golos"})
    with urllib.request.urlopen(req, timeout=60) as r:
        data = r.read()
    return data if binary else json.loads(data)


def pick(files):
    ttf = [f for f in files if f["name"].lower().endswith(".ttf") and "italic" not in f["name"].lower()]
    if not ttf:
        return None
    for f in ttf:
        if f["name"].endswith("-Regular.ttf"):
            return f
    for f in ttf:
        if "[wght]" in f["name"]:
            return f
    return ttf[0]


used = set()
missing = []
for i, line in enumerate(open("fonts.txt", encoding="utf-8").read().split()):
    got = None
    for d in line.split("|"):
        try:
            files = get(f"https://api.github.com/repos/google/fonts/contents/ofl/{d}")
            f = pick(files)
            if f and d not in used:
                data = get(f["download_url"], True)
                open(f"{OUT}/f{i + 1:02d}.ttf", "wb").write(data)
                used.add(d)
                got = f["name"]
                break
        except Exception as e:
            print("skip", d, e)
    if got:
        print(f"font {i + 1:02d}: {got}")
    else:
        missing.append(line)
        print(f"::error::font {i + 1} not downloaded: {line}")
sys.exit(0)
