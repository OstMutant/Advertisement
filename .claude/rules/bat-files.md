---
paths: ["**/*.bat"]
---

# Windows batch files

## `.bat` files — ASCII only, no em-dashes or other Unicode punctuation
`cmd.exe` reads `.bat` files in a legacy codepage, not UTF-8. A multi-byte UTF-8 character (em-dash
`—`, smart quotes, etc.) anywhere in the file — even inside a `::`/`REM` comment — can corrupt
`cmd.exe`'s own batch-label parsing, producing `The system cannot find the batch label specified`
errors on real Windows for labels that exist in the file. Use plain ASCII `-`/`--` instead of `—`/`–` in every `.bat` file,
including comments. Not an issue in `.sh` files (bash reads UTF-8 natively).
