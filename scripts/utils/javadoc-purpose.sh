# shellcheck shell=bash
# ── Header ──────────────────────────────────────────────────────
# Description: Reads the class comment of a Java file: the Javadoc of the type named after the file, as one line,
#   markup stripped.
# Usage: source scripts/utils/javadoc-purpose.sh, then javadoc_purpose_for <java-file>.
# Uses: bash, awk.
# Env: None.
# Input: the Java file given to the function, named after its top-level type.
# Outputs: the comment text on stdout, nothing when the type has none.
# Returns: (via javadoc_purpose_for) the status of awk.
# ─────────────────────────────────────────────────────────────────

#######################################
# Prints the Javadoc text of the type a file is named after.
# Arguments: $1 - the Java file.
# Outputs: the text on one line; nothing when the type has no Javadoc.
# Returns: the status of awk.
#######################################
javadoc_purpose_for() {
  local file="$1" name="${1##*/}"
  awk -v name="${name%.java}" '
    !found && !/^[[:space:]]*[\/*]/ && $0 ~ "(^|[^[:alnum:]_$])(class|interface|record|enum)[[:space:]]+" name "([^[:alnum:]_$]|$)" { target=NR; found=1 }
    { lines[NR] = $0 }
    END {
      if (!found) { exit }
      i = target - 1
      while (i > 0 && lines[i] !~ /^[[:space:]]*\/\*\*/ && lines[i] !~ /^(import|package)[[:space:]]/) i--
      if (lines[i] !~ /^[[:space:]]*\/\*\*/) exit
      start = end = i
      while (end < target - 1 && lines[end] !~ /\*\//) end++
      out = ""
      for (j = start; j <= end; j++) {
        line = lines[j]
        gsub(/^[[:space:]]*\/\*\*[[:space:]]*/, "", line)
        gsub(/[[:space:]]*\*\/[[:space:]]*$/, "", line)
        gsub(/^[[:space:]]*\*[[:space:]]?/, "", line)
        if (line != "") {
          out = (out == "" ? line : out " " line)
        }
      }
      gsub(/\{@code /, "", out); gsub(/\{@link /, "", out); gsub(/\}/, "", out)
      print out
    }
  ' "$file"
}
