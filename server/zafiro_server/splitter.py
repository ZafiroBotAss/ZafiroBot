import re

ABBREVIATIONS = {
    "sr", "sra", "srta", "dr", "dra", "lic", "ing", "prof", "av", "avda", "ud", "uds",
    "núm", "num", "pág", "pag", "etc", "vs", "gral", "cap", "tel", "dpto", "ee", "uu",
}
MAX_SENTENCE_CHARS = 300

_BOUNDARY = re.compile(r"(?<=[.!?…])[\"')\]»”]*\s+|\n+")
_TAIL_WORD = re.compile(r"([\wáéíóúüñÁÉÍÓÚÜÑ]+)\.$")


def _ends_with_abbreviation(piece: str) -> bool:
    match = _TAIL_WORD.search(piece.rstrip())
    return bool(match) and match.group(1).lower() in ABBREVIATIONS


def _split_long(sentence: str) -> list[str]:
    if len(sentence) <= MAX_SENTENCE_CHARS:
        return [sentence]
    parts = re.split(r"(?<=[,;:])\s+(?!\d)", sentence)
    out: list[str] = []
    current = ""
    for part in parts:
        if current and len(current) + len(part) + 1 > MAX_SENTENCE_CHARS:
            out.append(current)
            current = part
        else:
            current = f"{current} {part}".strip()
    if current:
        out.append(current)
    return out


def split_sentences(text: str) -> list[str]:
    pieces = [p.strip() for p in _BOUNDARY.split(text) if p and p.strip()]
    merged: list[str] = []
    for piece in pieces:
        if merged and _ends_with_abbreviation(merged[-1]):
            merged[-1] = f"{merged[-1]} {piece}"
        else:
            merged.append(piece)
    result: list[str] = []
    for sentence in merged:
        result.extend(_split_long(sentence))
    return [s for s in result if re.search(r"\w", s)]
