# shellcheck shell=sh
# ── Header ──────────────────────────────────────────────────────────────────
# Description: Creates the SeaweedFS storage bucket; a bucket that already exists counts as success.
#   POSIX shell, as it runs inside the SeaweedFS container.
# Usage: source it, or place its text in front of a "sh -c" command, then call
#   create_seaweedfs_bucket <master host:port>.
# Uses: sh, weed shell, grep.
# Env: S3_BUCKET (required).
# Input: that variable and the SeaweedFS master.
# Outputs: the bucket; the weed shell output on stdout.
# Returns: 0 when the bucket was created or already exists, otherwise non-zero.
# ────────────────────────────────────────────────────────────────────────────

#######################################
# Creates the bucket through weed shell.
# Globals: reads S3_BUCKET; sets bucket_output.
# Arguments: $1 - the master as host:port.
# Outputs: the weed shell output.
# Returns: 0 on success or an existing bucket, otherwise non-zero.
#######################################
create_seaweedfs_bucket() {
  if bucket_output=$(echo "s3.bucket.create -name $S3_BUCKET" | weed shell -master="$1" 2>&1); then
    echo "$bucket_output"
  else
    echo "$bucket_output"
    echo "$bucket_output" | grep -q 'already exists'
  fi
}
