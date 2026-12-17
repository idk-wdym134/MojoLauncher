#!/usr/bin/env python3
"""Print the actual desktop GL 3.0--3.3 version predicates; never change caps."""
import json
import re
import sys
from pathlib import Path

p = Path(sys.argv[1]) / "src/mesa/main/version.c"
s = p.read_text()
start = s.index("compute_version(const struct gl_extensions *extensions,")
end = s.index("compute_version_es2(", start)
part = s[start:end]
marker = "   /* ARB_sampler_objects is always enabled in mesa */"
if part.count(marker) != 1 or "MJ_GL_GATE" in part:
    raise SystemExit("Unexpected Mesa version.c source")
def split_terms(expr):
    depth = 0
    begin = 0
    terms = []
    i = 0
    while i < len(expr):
        c = expr[i]
        if c == "(":
            depth += 1
        elif c == ")":
            depth -= 1
        elif depth == 0 and expr[i:i+2] == "&&":
            terms.append(expr[begin:i].strip())
            i += 2
            begin = i
            continue
        i += 1
    terms.append(expr[begin:].strip())
    if depth != 0:
        raise ValueError("Unbalanced GL version predicate")
    return terms

lines = ['   if (os_get_option("MJ_VIRGL_VERSION_TRACE")) {',
         '      fprintf(stderr, "MJ_GL_LIMITS api=%u GLSL=%u attachments=%u samples=%u\\n",',
         '              (unsigned)api, (unsigned)consts->GLSLVersion,',
         '              (unsigned)consts->MaxColorAttachments, (unsigned)consts->MaxSamples);']
for minor in range(4):
    name = f"ver_3_{minor}"
    found = re.search(r"const bool " + name + r"\s*=\s*\((.*?)\);", part, re.S)
    if not found:
        raise SystemExit("Missing pinned version gate " + name)
    terms = split_terms(found.group(1))
    if len(terms) < 5:
        raise SystemExit("Unexpected number of gate terms: " + name)
    lines.append(f'      fprintf(stderr, "MJ_GL_GATE 3.{minor} pass=%d\\n", (int){name});')
    for term in terms:
        term = " ".join(term.split())
        lines.append(f"      if (!({term}))")
        lines.append("         fprintf(stderr, %s);" % json.dumps(f"MJ_GL_MISSING 3.{minor}: {term}\n"))
lines.extend(["      fflush(stderr);", "   }", ""])
part = part.replace(marker, "\n".join(lines) + marker)
p.write_text(s[:start] + part + s[end:])
print("Instrumented Mesa desktop version predicates; no caps or overrides changed")
