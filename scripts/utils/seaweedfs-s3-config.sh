# shellcheck shell=sh
# ── Header ──────────────────────────────────────────────────────────────────
# Description: The SeaweedFS access settings (s3.json): one admin identity with the configured keys
#   and anonymous read of the bucket. POSIX shell, as it also runs inside the SeaweedFS container.
# Usage: source it, or place its text in front of a "sh -c" command, then call
#   write_s3_config <target file>.
# Uses: sh, sed, printf.
# Env: S3_ACCESS_KEY, S3_SECRET_KEY, S3_BUCKET (all required).
# Input: those variables.
# Outputs: the target file, overwritten, with no trailing newline.
# Returns: the status of the write.
# ────────────────────────────────────────────────────────────────────────────

# Escapes backslashes and double quotes so a value can stand inside a JSON string.
s3_json_escape() { printf '%s' "$1" | sed 's/\\/\\\\/g; s/"/\\"/g'; }

#######################################
# Writes the identities document to a file.
# Globals: reads S3_ACCESS_KEY, S3_SECRET_KEY, S3_BUCKET.
# Arguments: $1 - the target file.
# Outputs: the file, overwritten.
# Returns: the status of the write.
#######################################
write_s3_config() {
  printf '{"identities":[{"name":"admin","credentials":[{"accessKey":"%s","secretKey":"%s"}],"actions":["Admin","Read","Write","List","Tagging"]},{"name":"anonymous","actions":["Read:%s"]}]}' \
    "$(s3_json_escape "$S3_ACCESS_KEY")" "$(s3_json_escape "$S3_SECRET_KEY")" "$(s3_json_escape "$S3_BUCKET")" > "$1"
}
