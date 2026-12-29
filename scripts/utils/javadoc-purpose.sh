# shellcheck shell=bash
# ── Header ──────────────────────────────────────────────────────
# Description: Reads the class comment of a Java file: the Javadoc above the type declaration as one line, markup
#   stripped.
# Usage: source scripts/utils/javadoc-purpose.sh, then javadoc_purpose_for <java-file>.
# Uses: bash, awk.
# Env: None.
# Input: the Java file given to the function.
# Outputs: the comment text on stdout, nothing when the type has none.
# Returns: (via javadoc_purpose_for) the status of awk.
# ─────────────────────────────────────────────────────────────────

#######################################
# Prints the Javadoc text above the first type declaration of a file.
# Arguments: $1 - the Java file.
# Outputs: the text on one line; nothing when the type has no Javadoc.
# Returns: the status of awk.
#######################################
javadoc_purpose_for() {
  local file="$1"
  awk '
    /^[[:space:]]*(public[[:space:]]+)?(final[[:space:]]+)?(abstract[[:space:]]+)?(static[[:space:]]+)?(class|interface|record|enum)[[:space:]]+/ && !found { target=NR; found=1 }
    { lines[NR] = $0 }
    END {
      if (!found) { exit }
      i = target - 1
      while (i > 0 && (lines[i] ~ /^[[:space:]]*$/ || lines[i] ~ /^[[:space:]]*@/)) i--
      if (lines[i] !~ /\*\/[[:space:]]*$/) exit
      end = i
      while (i > 0 && lines[i] !~ /^[[:space:]]*\/\*\*/) i--
      start = i
      if (lines[start] !~ /^[[:space:]]*\/\*\*/) exit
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
