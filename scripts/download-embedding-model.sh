#!/usr/bin/env bash
# Downloads the embedding model the API uses for semantic search (docs/semanticSearch.md §10.3):
# BAAI/bge-small-en-v1.5, the same pinned revision and checksums as the Dockerfile.
#
#   scripts/download-embedding-model.sh [target-dir]
#
# Default target: ~/.cache/jlearning/models/bge-small-en-v1.5. Then run the API with
#   EMBEDDING_ENABLED=true EMBEDDING_MODEL_DIR=<target-dir>
set -euo pipefail

REVISION=5c38ec7c405ec4b44b94cc5a9bb96e735b38267a
ONNX_SHA256=828e1496d7fabb79cfa4dcd84fa38625c0d3d21da474a00f08db0f559940cf35
TOKENIZER_SHA256=d241a60d5e8f04cc1b2b3e9ef7a4921b27bf526d9f6050ab90f9267a1f9e5c66
BASE="https://huggingface.co/BAAI/bge-small-en-v1.5/resolve/${REVISION}"
DIR="${1:-${HOME}/.cache/jlearning/models/bge-small-en-v1.5}"

fetch() { # url file sha256
  local url=$1 file=$2 sha=$3
  if [[ -f "$file" ]] && echo "${sha}  ${file}" | sha256sum -c --status -; then
    echo "ok       $file"
    return
  fi
  echo "fetching $url"
  curl -fsSL -o "${file}.part" "$url"
  echo "${sha}  ${file}.part" | sha256sum -c --status - || { echo "checksum mismatch for $file" >&2; rm -f "${file}.part"; exit 1; }
  mv "${file}.part" "$file"
}

mkdir -p "$DIR"
fetch "${BASE}/onnx/model.onnx" "${DIR}/model.onnx" "$ONNX_SHA256"
fetch "${BASE}/tokenizer.json" "${DIR}/tokenizer.json" "$TOKENIZER_SHA256"
echo
echo "Model ready. Start the API with:"
echo "  EMBEDDING_ENABLED=true EMBEDDING_MODEL_DIR=${DIR}"
